package com.sjtu.wananxiaoji;
import org.json.*;
import java.time.*;
public class WidgetItemsCheck {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        long now=Instant.parse("2031-01-04T10:00:00Z").toEpochMilli();
        JSONObject root=new JSONObject().put("profile",new JSONObject());
        WidgetItems.add(root,"复习笔记",Instant.ofEpochMilli(now-3600000),Instant.ofEpochMilli(now+3600000),now);
        JSONObject row=ReminderPlan.agenda(root.toString(),now).get(0);
        check(row.optBoolean("ongoing"));
        now+=7200000;
        check(!ReminderPlan.agenda(root.toString(),now).get(0).optBoolean("ongoing"));
        String token=WidgetItems.token(row);
        root=WidgetItems.mark(root.toString(),token,"",now);
        check(ReminderPlan.agenda(root.toString(),now).isEmpty());
        check(WidgetItems.mark(root.toString(),token,"",now)==null);
        check(WidgetItems.mark(root.toString(),CampusData.id(row.getString("id")),"stale",now)==null);
        root=WidgetItems.mark(root.toString(),CampusData.id(row.getString("id")),Instant.ofEpochMilli(now).toString(),now);
        check(ReminderPlan.agenda(root.toString(),now).size()==1);
        root.getJSONObject("profile").put("ddlDeleteOnComplete",true);
        root=WidgetItems.mark(root.toString(),token,"",now);
        check(root.getJSONArray("ddlItems").getJSONObject(0).optBoolean("hidden"));
        root=WidgetItems.mark(root.toString(),CampusData.id(row.getString("id")),Instant.ofEpochMilli(now).toString(),now);
        check(ReminderPlan.agenda(root.toString(),now).size()==1);
        root.getJSONArray("ddlItems").getJSONObject(0).put("title","改过");
        check(WidgetItems.mark(root.toString(),token,"",now)==null);
        JSONObject exam=new JSONObject().put("kind","exam").put("id","exam1").put("title","期末").put("status","active").put("timeConfirmed",true).put("reviewSource","v").put("reviewedSource","v").put("reviewedAt","yes").put("startsAt","2031-01-03T08:00:00Z").put("endsAt","2031-01-03T10:00:00Z");
        root.put("campusEvents",new JSONArray().put(exam));
        String examToken=WidgetItems.token(ReminderPlan.agenda(root.toString(),now).get(1));
        root=WidgetItems.mark(root.toString(),examToken,"",now);
        check(root.getJSONArray("campusEvents").getJSONObject(0).optBoolean("completed"));
        System.out.println("PASS widget 10 checks");
    }
}
