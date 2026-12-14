package com.sjtu.wananxiaoji;
import org.json.*;
import java.time.*;
import java.util.*;

public class ReminderPlanCheck {
    static void check(boolean okay,String label){if(!okay)throw new AssertionError(label);}
    static JSONObject task(String id,String date,boolean completed){return new JSONObject().put("id",id).put("title",id).put("dueAt",date).put("completed",completed);}
    public static void main(String[] args){
        ZoneId sh=ZoneId.of("Asia/Shanghai");long now=Instant.parse("2026-12-08T13:00:00Z").toEpochMilli();
        JSONObject profile=new JSONObject().put("isDemoData",false).put("windDownTime","23:00").put("targetBedtime","23:30");
        JSONArray tasks=new JSONArray().put(task("done","2026-12-08T14:00:00Z",true))
                .put(task("past","2026-12-07T14:00:00Z",false)).put(task("next","2026-12-08T14:00:00Z",false))
                .put(task("far","2026-12-18T14:00:00Z",false));
        JSONObject root=new JSONObject().put("profile",profile).put("ddlItems",tasks);
        check(ReminderPlan.build(root.toString(),new JSONObject(),now,sh,0).isEmpty(),"Opt-in reminders");
        JSONObject options=new JSONObject().put("sleepEnabled",true).put("bedtimeEnabled",true).put("ddlEnabled",true).put("atDue",true).put("beforeDue",true).put("leadMinutes",15);
        List<ReminderPlan.Entry> entries=ReminderPlan.build(root.toString(),options,now,sh,0);
        root.put("nightPending",new JSONObject().put("at",now));
        List<ReminderPlan.Entry> resting=ReminderPlan.build(root.toString(),options,now,sh,0);
        check(resting.stream().noneMatch(e->e.at<now+12*3600000L&&e.page.equals("tonight"))&&resting.stream().anyMatch(e->e.page.equals("ddl")),"Rest does not duplicate sleep prompts or silence tasks");
        root.remove("nightPending");
        check(entries.stream().noneMatch(e->e.key.contains(":past:")||e.key.contains(":done:")),"No past/completed alarms");
        ReminderPlan.Entry before=entries.stream().filter(e->e.key.startsWith("ddl:next:before:")).findFirst().orElseThrow();
        check(before.at==Instant.parse("2026-12-08T13:45:00Z").toEpochMilli(),"Advance reminder in absolute time");
        check(entries.stream().anyMatch(e->e.kind.equals("winddown")&&e.at==Instant.parse("2026-12-08T15:00:00Z").toEpochMilli()),"Sleep time follows phone zone");
        check(entries.stream().anyMatch(e->e.kind.equals("bedtime")&&e.at==Instant.parse("2026-12-08T15:30:00Z").toEpochMilli()),"Independent second sleep reminder");
        options.put("atDue",false);check(ReminderPlan.build(root.toString(),options,now,sh,0).stream().noneMatch(e->e.key.contains(":due:")),"Before-only preference");
        options.put("atDue",true).put("beforeDue",false);check(ReminderPlan.build(root.toString(),options,now,sh,0).stream().noneMatch(e->e.key.contains(":before:")),"At-time-only preference");
        tasks.getJSONObject(2).put("completed",true);
        check(ReminderPlan.build(root.toString(),options,before.at+10_000,sh,86_400_000).stream().noneMatch(e->e.key.startsWith("ddl:next:")),"Receiver revalidation cancels newly completed item");
        tasks.getJSONObject(2).put("completed",false);
        List<JSONObject> agenda=ReminderPlan.agenda(root.toString(),now);
        check(agenda.size()==3&&agenda.get(0).getString("id").equals("next")&&agenda.get(1).getString("id").equals("far")&&agenda.get(2).getString("id").equals("past"),"Widget future unfinished first, completed absent");
        check(ReminderPlan.agendaDate(ReminderPlan.parseTime("2026-12-07T14:00:00Z"),now,sh).startsWith("之前未完成 · 12/7"),"Old dates never labelled today");
        profile.put("isDemoData",true);check(ReminderPlan.build(root.toString(),options,now,sh,0).isEmpty(),"No fake demo reminders");
        profile.put("isDemoData",false);
        check(ReminderPlan.build(root.toString(),options,now,ZoneId.of("Europe/London"),0).stream().anyMatch(e->e.kind.equals("winddown")&&e.at==Instant.parse("2026-12-08T23:00:00Z").toEpochMilli()),"Timezone change replans local clock");
        check(ReminderPlan.build("broken",options,now,sh,0).isEmpty(),"Bad records are safe");
        JSONObject event=new JSONObject().put("id","campus-fixture").put("title","合成考试").put("kind","exam").put("status","active").put("timeConfirmed",true).put("startsAt","2026-12-08T14:00:00Z").put("endsAt","2026-12-08T15:00:00Z");
        event.put("reviewSource","fixture").put("reviewedSource","fixture").put("reviewedAt","2026-12-08T00:00:00Z");
        root.put("campusEvents",new JSONArray().put(event));
        check(ReminderPlan.build(root.toString(),options,now,sh,0).stream().noneMatch(e->e.key.startsWith("campus:")),"Imported event reminders are also opt in");
        options.put("campusEnabled",true);
        check(ReminderPlan.build(root.toString(),options,now,sh,0).stream().anyMatch(e->e.key.startsWith("campus:")),"Imported event starts produce reminder");
        for(String flag:new String[]{"hidden","completed"}){
            event.put(flag,true);
            check(ReminderPlan.build(root.toString(),options,now,sh,0).stream().noneMatch(e->e.key.startsWith("campus:")),flag+" cancels event notification");
            if(!flag.equals("userMuted"))check(ReminderPlan.agenda(root.toString(),now).stream().noneMatch(e->e.optBoolean("campusEvent")),flag+" excluded from widget");
            event.put(flag,false);
        }
        event.put("status","needs_confirmation");
        check(ReminderPlan.build(root.toString(),options,now,sh,0).stream().noneMatch(e->e.key.startsWith("campus:")),"Unconfirmed numerical reservation status cannot alarm");
        event.put("status","active").put("timeConfirmed",false);
        check(ReminderPlan.build(root.toString(),options,now,sh,0).stream().noneMatch(e->e.key.startsWith("campus:")),"Unknown event time cannot alarm");
        event.put("timeConfirmed",true).put("startsAt","2026-12-08T12:00:00Z");
        check(ReminderPlan.agenda(root.toString(),now).get(0).optBoolean("ongoing"),"Ongoing event remains first in widget");
        event.put("endsAt","2026-12-08T12:30:00Z");
        check(ReminderPlan.build(root.toString(),options,now,sh,86_400_000).stream().noneMatch(e->e.key.startsWith("campus:")),"Delayed receiver does not announce an ended class");
        tasks.getJSONObject(2).put("hidden",true);
        check(ReminderPlan.build(root.toString(),options,now,sh,0).stream().noneMatch(e->e.key.startsWith("ddl:next:")),"Hidden imported task cannot alarm");
        System.out.println("PASS reminder opt-in, sleep times, advance/at-time preferences, completed/past exclusion, delivery revalidation, widget ordering, campus time/status/hidden/completion guards, old-date labels, demo exclusion and timezone changes");
    }
}
