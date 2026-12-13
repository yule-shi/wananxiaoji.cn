package com.sjtu.wananxiaoji;
import org.json.*;
import java.time.*;
import java.util.*;
public class ImportReviewCheck {
    static int checks;static void check(boolean b,String label){checks++;if(!b)throw new AssertionError(label);}
    static JSONObject root(){return new JSONObject().put("profile",new JSONObject()).put("ddlItems",new JSONArray()).put("campusEvents",new JSONArray());}
    static JSONObject exam()throws Exception{return CampusData.event("exam-fixture","exams","exam","合成考试","合成考场").put("startsAt","2027-01-13T02:30:00Z").put("endsAt","2027-01-13T04:30:00Z").put("timeConfirmed",true);}
    static JSONObject confirm(JSONObject root,String field,int index,long now)throws Exception{JSONObject e=root.getJSONArray(field).getJSONObject(index);return ImportReview.confirm(root,e.getString("id"),new JSONObject(e.toString()),now);}
    public static void main(String[] args)throws Exception{
        long now=Instant.parse("2027-01-05T13:00:00Z").toEpochMilli();JSONObject options=new JSONObject().put("campusEnabled",true).put("ddlEnabled",true);ZoneId sh=CampusData.CN;
        JSONObject r=root();JSONObject e=exam();r.getJSONArray("campusEvents").put(e);ImportReview.normalize(r);
        check(ImportReview.pending(e),"Existing exams migrate into content/time review");
        check(ReminderPlan.build(r.toString(),options,now,sh,0).isEmpty()&&ReminderPlan.agenda(r.toString(),now).isEmpty(),"Unreviewed exams cannot alarm or populate widget");
        JSONObject edits=new JSONObject(e.toString()).put("title","核对后的考试名称");r=ImportReview.confirm(r,e.getString("id"),edits,now);e=r.getJSONArray("campusEvents").getJSONObject(0);
        check(!ImportReview.pending(e)&&e.optString("title").equals("核对后的考试名称"),"Name and range confirmed together");
        List<ReminderPlan.Entry> plan=ReminderPlan.build(r.toString(),options,now,sh,0);ReminderPlan.Entry week=plan.stream().filter(p->p.key.startsWith("exam:")).findFirst().orElseThrow();
        check(week.at==Instant.parse("2027-01-06T02:30:00Z").toEpochMilli(),"Week alarm exactly seven days before exam starts, not ends");
        check(week.title.contains("考试")&&week.body.contains("2027-01-13 10:30")&&week.page.equals("ddl"),"Exam notification names exam, full local date and Todo destination");
        check(ReminderPlan.build(r.toString(),new JSONObject().put("examWeekEnabled",false),now,sh,0).isEmpty(),"Week reminder can be disabled independently");
        check(ReminderPlan.build(r.toString(),new JSONObject(),now,sh,0).size()==1,"Week reminder independent of optional minutes-before event alarms");
        check(ReminderPlan.agenda(r.toString(),now).get(0).getString("title").startsWith("考试"),"Widget exam label explicit");
        CampusData.Batch b=new CampusData.Batch("exams");b.events.put(exam());r=CampusData.merge(r,b,new JSONObject(),now+1);e=r.getJSONArray("campusEvents").getJSONObject(0);
        check(!ImportReview.pending(e)&&e.optString("title").equals("核对后的考试名称"),"Unchanged source preserves reviewed manual content");
        b.events.getJSONObject(0).put("startsAt","2027-01-13T03:00:00Z");r=CampusData.merge(r,b,new JSONObject(),now+2);e=r.getJSONArray("campusEvents").getJSONObject(0);
        check(ImportReview.pending(e)&&ReminderPlan.build(r.toString(),options,now,sh,0).isEmpty(),"Changed source invalidates review and cancels obsolete alarms");
        boolean rejected=false;try{ImportReview.confirm(r,e.getString("id"),edits,now);}catch(Exception expected){rejected=true;}check(rejected,"Concurrent source change blocks stale confirmation");
        edits=new JSONObject(e.toString()).put("endsAt",e.getString("startsAt"));rejected=false;try{ImportReview.confirm(r,e.getString("id"),edits,now);}catch(Exception expected){rejected=true;}check(rejected,"Invalid exam interval cannot be confirmed");
        JSONObject task=new JSONObject().put("id","cx").put("source","chaoxing").put("title","合成学习通作业").put("dueAt","");r.getJSONArray("ddlItems").put(task);ImportReview.normalize(r);
        check(ImportReview.pending(task),"Missing-year homework stays pending with no invented deadline");
        edits=new JSONObject(task.toString()).put("dueAt","2027-01-20T15:59:00Z");r=ImportReview.confirm(r,"cx",edits,now);check(!ImportReview.pending(r.getJSONArray("ddlItems").getJSONObject(0)),"Owner can verify full homework deadline");
        CampusData.Batch work=new CampusData.Batch("chaoxing");work.ddls.put(new JSONObject().put("id","cx").put("source","chaoxing").put("title","合成学习通作业").put("dueAt",""));r=CampusData.merge(r,work,new JSONObject(),now+3);
        check(!ImportReview.pending(r.getJSONArray("ddlItems").getJSONObject(0))&&r.getJSONArray("ddlItems").getJSONObject(0).getString("dueAt").equals("2027-01-20T15:59:00Z"),"Manual homework deadline survives same unknown-time source snapshot");
        JSONArray rows=new JSONArray();for(int status:new int[]{19,2,1})rows.put(new JSONObject().put("pOrderid","order"+status).put("venuename","合成学生中心").put("scDate","2027-01-10").put("spaceInfo","健身房 18:00-19:00").put("orderstateid",status));
        CampusData.Batch venues=VenueData.parse(rows);check(venues.events.getJSONObject(0).optString("status").equals("cancelled")&&venues.events.getJSONObject(1).optString("status").equals("cancelled"),"Screenshot states19 signed-out and2 cancelled are not upcoming bookings");
        JSONObject booking=venues.events.getJSONObject(2);check(booking.getString("title").equals("合成学生中心 · 健身房")&&booking.getString("startsAt").equals("2027-01-10T10:00:00Z")&&booking.getString("endsAt").equals("2027-01-10T11:00:00Z"),"Official lowercase venuename/scDate/spaceInfo parsed with exact times");
        r=CampusData.merge(root(),venues,new JSONObject(),now);check(ImportReview.pending(r.getJSONArray("campusEvents").getJSONObject(2)),"Upcoming booking also needs content/range review");
        JSONObject legacy=root();legacy.getJSONArray("campusEvents").put(new JSONObject().put("origin","venues").put("sourceStatus","19").put("title","")).put(new JSONObject().put("origin","venues").put("sourceStatus","1").put("userMuted",true));legacy.getJSONArray("ddlItems").put(new JSONObject().put("id","course-old").put("title","旧课表"));ImportReview.normalize(legacy);
        check(legacy.getJSONArray("campusEvents").getJSONObject(0).optString("status").equals("cancelled")&&!legacy.getJSONArray("campusEvents").getJSONObject(1).has("userMuted"),"Migration closes old malformed history and removes legacy mute flag");
        check(legacy.getJSONArray("ddlItems").length()==0,"Legacy course rows also removed from DDL array");
        check(!ImportReview.normalize(legacy),"Migration idempotent");
        check(CampusData.absoluteDeadline("截止时间 2027-01-20 23:59 <script>var endTime=1797778800000;</script>").equals("2027-01-20T15:59:00Z"),"Visible labelled deadline takes precedence over unrelated script timestamp");
        check(CampusData.absoluteDeadline("{\"endTime\":1797778800000,\"deadline\":1897778800000}").isEmpty(),"Conflicting timestamps never silently pick one");
        check(CampusData.absoluteDeadline("截止时间 01-20 23:59").isEmpty(),"Generic parser leaves abbreviated date to Chaoxing detail logic");
        System.out.println("PASS import review and exam week: "+checks+" assertions; source parsing, migration, full name/range/deadline confirmation, resync preservation/invalidation, concurrent changes, exact weekly alarm and cancelled-booking filtering");
    }
}
