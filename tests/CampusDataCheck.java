package com.sjtu.wananxiaoji;
import org.json.*;
import java.time.*;
import java.util.*;

/** Synthetic fixtures: no account cookies or private timetable are needed. */
public final class CampusDataCheck {
    static int assertions;
    static void check(boolean ok,String message){assertions++;if(!ok)throw new AssertionError(message);}
    static JSONObject root(){return new JSONObject().put("profile",new JSONObject()).put("ddlItems",new JSONArray());}
    static JSONObject course(){return new JSONObject().put("kcmc","物理课").put("jxb_id","synthetic-class").put("zcd","1-4周(单),2-4周(双)").put("xqj",1).put("jcs","1-2").put("cdmc","东上院");}
    static JSONObject term(){return new JSONObject().put("year",2026).put("semester","3").put("confirmed",true).put("weekOneMonday","2026-09-07");}
    static String homework(String status,String end){return "<ul><li onclick=\"goTask(this)\" data1=\"work42\" data=\"https%3A%2F%2Fmooc1.chaoxing.com%2Fwork%2Fdo%3FworkId%3D42%26enc%3Dprivate-fixture\"><p>测试作业</p><span>"+status+"</span><span>截止时间 "+end+"</span></li></ul>";}
    static JSONObject cxCourse(){return new JSONObject().put("id","c1").put("classId","cl1").put("title","测试课");}
    static CampusData.Batch cx(String status,String end)throws Exception{
        CampusData.Batch b=new CampusData.Batch("chaoxing");JSONArray list=CampusData.assignments(homework(status,end),cxCourse());for(int i=0;i<list.length();i++)b.ddls.put(list.getJSONObject(i));b.successfulCourses.add("c1:cl1");return b;
    }
    public static void main(String[] args)throws Exception{
        long now=Instant.parse("2026-12-09T07:00:00Z").toEpochMilli();
        check(CampusData.numbers("1-4周(单),2-4周(双)",40).equals(new TreeSet<>(Arrays.asList(1,2,3,4))),"Mixed odd/even week fragments");
        JSONObject unconfirmed=CampusData.defaultTerm(now);
        CampusData.Batch pending=CampusData.courses(new JSONObject().put("kbList",new JSONArray().put(course())),unconfirmed);
        check(pending.patterns.length()==1&&pending.events.length()==0,"No guessed semester dates");
        CampusData.Batch classes=CampusData.courses(new JSONObject().put("kbList",new JSONArray().put(course())),term());
        check(classes.events.length()==4,"Every selected teaching week expands once");
        check(classes.events.getJSONObject(0).getString("startsAt").equals("2026-09-07T00:00:00Z"),"Shanghai class start");
        check(classes.events.getJSONObject(0).getString("endsAt").equals("2026-09-07T01:40:00Z"),"Class end period");
        check(Arrays.equals(CampusData.periodClock(11,13,term()),new String[]{"18:00","20:20"}),"Special evening triple period");
        check(CampusData.periodClock(13,13,term())==null,"Unknown single period is not invented");
        CampusData.Batch exams=CampusData.exams(new JSONArray().put(new JSONObject().put("kcmc","物理考试").put("jxbmc","synthetic").put("kssj","2026-12-20(09:00-11:00)").put("cdmc","上院")),term());
        check(exams.events.getJSONObject(0).getString("startsAt").equals("2026-12-20T01:00:00Z"),"Exam time range parsed");
        JSONObject order=new JSONObject().put("pOrderid","synthetic-order").put("venueName","学生中心").put("orderstateid",1).put("spaces",new JSONArray().put(new JSONObject().put("scheduleId","one").put("scheduleDate","2026-12-20").put("scheduleTime","18:00-19:00").put("subSitename","健身房")));
        CampusData.Batch venue=CampusData.venues(new JSONArray().put(order));JSONObject event=venue.events.getJSONObject(0);
        check(event.getBoolean("timeConfirmed")&&event.getString("status").equals("needs_confirmation"),"Numerical booking status needs owner confirmation");
        check(event.getString("sourceId").equals("synthetic-order"),"Real upstream pOrderid field");
        JSONObject state=CampusData.merge(root(),venue,term(),now);JSONObject saved=state.getJSONArray("campusEvents").getJSONObject(0);state=ImportReview.confirm(state,saved.getString("id"),new JSONObject(saved.toString()).put("reviewSource",saved.getString("reviewSource")),now);
        state=CampusData.merge(state,venue,term(),now);
        check(state.getJSONArray("campusEvents").getJSONObject(0).optBoolean("userConfirmed"),"Confirmation survives same booking read");
        JSONObject statusChanged=new JSONObject(order.toString()).put("orderstateid",2);
        JSONObject statusState=CampusData.merge(state,CampusData.venues(new JSONArray().put(statusChanged)),term(),now);
        check(!statusState.getJSONArray("campusEvents").getJSONObject(0).optBoolean("userConfirmed"),"Changed numerical status requires owner reconfirmation");
        JSONObject changedOrder=new JSONObject(order.toString());changedOrder.getJSONArray("spaces").getJSONObject(0).put("scheduleTime","18:00-20:00");
        state=CampusData.merge(state,CampusData.venues(new JSONArray().put(changedOrder)),term(),now);
        check(!state.getJSONArray("campusEvents").getJSONObject(0).optBoolean("userConfirmed"),"Changed end time requires reconfirmation");
        JSONObject revised=state.getJSONArray("campusEvents").getJSONObject(0);state=ImportReview.confirm(state,revised.getString("id"),new JSONObject(revised.toString()),now);
        String id=event.getString("id");state=CampusData.changeItem(state,id,"schedule_today",now);
        check(state.getJSONArray("campusEvents").getJSONObject(0).getBoolean("scheduledToday"),"Unified schedule today");
        state=CampusData.changeItem(state,id,"schedule_today",now);
        check(!state.getJSONArray("campusEvents").getJSONObject(0).getBoolean("scheduledToday"),"Same button undoes schedule");
        state=CampusData.changeItem(state,id,"toggle",now);state=CampusData.merge(state,venue,term(),now);
        check(state.getJSONArray("campusEvents").getJSONObject(0).getBoolean("completed"),"Self completion survives sync");
        state=CampusData.changeItem(state,id,"delete",now);state=CampusData.merge(state,venue,term(),now);
        check(state.getJSONArray("campusEvents").getJSONObject(0).getBoolean("hidden"),"Deleted event does not reappear");
        JSONObject classState=CampusData.merge(root(),classes,term(),now);String patternId=classes.patterns.getJSONObject(0).getString("id");
        classState=CampusData.changeItem(classState,patternId,"delete",now);classState=CampusData.merge(classState,classes,term(),now);
        check(classState.getJSONArray("campusCoursePatterns").getJSONObject(0).getBoolean("hidden"),"Deleted week pattern remains hidden");
        check(classState.getJSONArray("campusEvents").getJSONObject(0).getBoolean("hidden"),"Hidden week pattern also hides expanded instances");
        CampusData.Batch empty=new CampusData.Batch("venues");check(CampusData.merge(state,empty,term(),now).getJSONArray("campusEvents").length()==1,"An empty response preserves old records");
        check(CampusData.absoluteDeadline("截止时间 12-20 18:00").isEmpty(),"Generic absolute parser only; Chaoxing-specific dates tested separately");
        check(CampusData.absoluteDeadline("作答时间 2026-12-01 08:00 至 2026-12-20 23:59").equals("2026-12-20T15:59:00Z"),"Deadline is end of range, not release time");
        check(CampusData.absoluteDeadline("{\"endTime\":1797778800000}").equals(Instant.ofEpochMilli(1797778800000L).toString()),"Quoted timestamp field");
        CampusData.Batch work=cx("未做","2026-12-20 23:59");JSONObject cxState=CampusData.merge(root(),work,term(),now);
        JSONObject task=cxState.getJSONArray("ddlItems").getJSONObject(0);String workId=task.getString("id");
        check(!cxState.toString().contains("private-fixture")&&!cxState.toString().contains("readUrl"),"Signed read links never enter stored records");
        task.put("completed",true).put("completedAt",Instant.ofEpochMilli(now).toString()).put("scheduledToday",true).put("hidden",true);
        cxState=CampusData.merge(cxState,cx("未做","12-20 23:59"),term(),now);
        task=cxState.getJSONArray("ddlItems").getJSONObject(0);
        check(task.optBoolean("completed")&&task.optBoolean("hidden")&&task.optBoolean("scheduledToday"),"Manual Chaoxing changes survive reimport");
        check(task.getString("dueAt").equals("2026-12-20T15:59:00Z"),"Known deadline preserved when later response lacks year");
        check(task.getString("id").equals(workId),"Stable assignment identifier");
        CampusData.Batch failed=new CampusData.Batch("chaoxing");failed.partial=true;cxState=CampusData.merge(cxState,failed,term(),now);
        check(!cxState.getJSONArray("ddlItems").getJSONObject(0).optBoolean("sourceMissing"),"Failed course is never treated as empty");
        CampusData.Batch absent=new CampusData.Batch("chaoxing");absent.successfulCourses.add("c1:cl1");cxState=CampusData.merge(cxState,absent,term(),now);
        check(cxState.getJSONArray("ddlItems").getJSONObject(0).getBoolean("sourceMissing"),"Confirmed absence preserves history and stops stale reminders");
        boolean denied=false;try{CampusData.assignments("<html>请先登录</html>",cxCourse());}catch(Exception e){denied=true;}check(denied,"Login HTML is not import success");
        denied=false;try{CampusData.assignments("<html>作业列表</html>",cxCourse());}catch(Exception e){denied=true;}check(denied,"Unrecognized HTML is not an empty success");
        denied=false;try{CampusData.object("{\"errno\":10002}");}catch(Exception e){denied=true;}check(denied,"Upstream auth error is rejected");
        check(CampusHttp.loginUrl("https://jaccount.sjtu.edu.cn/jaccount/jalogin"),"Official school sign in allowed");
        check(!CampusHttp.loginUrl("https://i.sjtu.edu.cn.evil.example/")&&!CampusHttp.loginUrl("http://i.sjtu.edu.cn/")&&!CampusHttp.loginUrl("https://token@i.sjtu.edu.cn/"),"Deceptive or insecure login URL blocked");
        System.out.println("PASS campus parsing, identity, no guessed dates, local actions, resync reconciliation, partial/error preservation, signed-link removal and official host restrictions: "+assertions+" assertions");
    }
}
