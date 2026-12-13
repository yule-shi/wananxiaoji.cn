package com.sjtu.wananxiaoji;

import java.time.*;
import org.json.*;


public class SupportCheck {
    static int n;
    static void ok(boolean cond,String message){if(!cond)throw new AssertionError(message);n++;}
    public static void main(String[] args)throws Exception{
        long now=Instant.parse("2026-09-07T01:40:00Z").toEpochMilli();
        JSONObject root=ImportReviewCheck.root();
        root.getJSONObject("profile").put("displayName","测试同学").put("id","123456789").put("pushChannels","https://example.com");
        JSONObject course=CampusDataCheck.course().put("jcs","3-4").put("kcmc","特殊课程名");
        JSONObject term=CampusDataCheck.term();CampusData.Batch batch=CampusData.courses(new JSONObject().put("kbList",new JSONArray().put(course)),term);
        root=CampusData.merge(root,batch,term,now);
        ok(root.getJSONArray("supportCourses").length()==1&&root.getJSONArray("campusEvents").length()==0,"retain full timetable away from todos");
        ok(ReminderPlan.agenda(root.toString(),now).isEmpty(),"no lecture on widget");
        String due="2026-09-07T14:30:00Z";
        JSONObject task=TodoData.item(TodoData.CANVAS,"abc","测试同学 123456789 特殊课程名 在东上院",due);
        root.getJSONArray("ddlItems").put(task);
        root.getJSONArray("ddlItems").put(new JSONObject(task.toString()).put("id","old").put("completed",true))
            .put(new JSONObject(task.toString()).put("id","xx").put("source","chaoxing"));
        root.put("tonightPlan",new JSONObject().put("date","2026-09-07").put("reasonId","测试同学").put("actionLabel","东上院"));
        root.put("morningFeels",new JSONObject().put("2026-09-07","groggy"));
        JSONObject steps=new JSONObject();SupportData.View v=SupportData.build(root,steps,now,"day",1);
        ok(v.risk&&v.candidates.size()==1&&v.tasks.size()==1,"exclude unreviewed, completed");
        ok(v.slots.get(0).equals("11:45"),"skip class");
        ok(v.minutes==0&&v.feel.equals("groggy"),"feel without fabricated sleep");
        String payload=v.packet.toString();
        for(String raw:new String[]{"测试同学","123456789","东上院","特殊课程名","example.com",task.getString("id"),"steps","location"})
            ok(!payload.contains(raw),"payload contains private text");
        String answer="{\"message\":\"先做一小段，给晚上留点余地。\",\"task\":0}";
        ok(SupportData.answer(v,answer).getString("id").equals(task.optString("id")),"select available local id");
        ok(!SupportData.answer(v,answer.replace(":0",":50")).has("id"),"reject nonexistent task");
        ok(!SupportData.answer(SupportData.build(root,steps,now,"day",0),answer).has("id"),"gentle mode");
        boolean bad=false;try{SupportData.answer(v,answer.replace("一小段","运动"));}catch(Exception ex){bad=true;}ok(bad,"no short term exercise");
        String id=task.getString("id"),date="2026-09-07";
        ok(!SupportData.schedule(root,id,"10:20",date,now).isEmpty(),"no class overlap");
        ok(!SupportData.schedule(root,id,"23:00",date,now).isEmpty(),"not after deadline");
        ok(!SupportData.schedule(root,id,"09:30",date,now).isEmpty(),"no past");
        ok(SupportData.schedule(root,id,"13:30",date,now).isEmpty()&&task.getString("dueAt").equals(due),"accept separately");
        JSONObject opt=new JSONObject().put("ddlEnabled",true);
        ok(ReminderPlan.build(root.toString(),opt,now,SupportData.CN,0).stream().anyMatch(e->e.key.startsWith("plan:")&&e.at==Instant.parse("2026-09-07T05:30:00Z").toEpochMilli()),"plan time alarm");
        ok(!SupportData.build(root,steps,now,"day",1).risk,"no nudge after scheduled");
        SupportData.schedule(root,id,"undo",date,now);
        ok(!task.has("scheduledAt")&&!task.optBoolean("scheduledToday")&&task.optString("dueAt").equals(due),"undo");
        JSONArray nights=new JSONArray();root.put("calendarDays",nights);
        for(int i=0;i<14;i++){
            long end=now/1000-i*86400-7200;
            LocalDate day=Instant.ofEpochSecond(end).atZone(SupportData.CN).toLocalDate();
            nights.put(new JSONObject().put("date",day).put("xiaomiStart",end-30000).put("xiaomiEnd",end).put("xiaomiSleepMinutes",400+i));
            steps.put(day.minusDays(1).toString(),i*1000);
            if(i==12)ok(SupportData.build(root,steps,now,"week",1).movement.isEmpty(),"no short term movement");
        }
        v=SupportData.build(root,steps,now,"week",1);
        ok(!v.movement.isEmpty()&&v.packet.toString().equals(SupportData.build(root,new JSONObject(),now,"week",1).packet.toString()),"movement local only");
        ok(v.minutes==400&&v.nights==7,"measured durations");
        System.out.println("PASS "+n+" checks for privacy, step aggregation, timetable, planning, mode and reminders");
    }
}
