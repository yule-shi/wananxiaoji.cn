package com.sjtu.wananxiaoji;

import org.json.JSONArray;
import org.json.JSONObject;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.TreeMap;

final class XiaomiSleep {
    static final ZoneId SHANGHAI=ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter CLOCK=DateTimeFormatter.ofPattern("HH:mm");

    static Map<String,JSONObject> normalize(JSONArray rows){
        Map<String,JSONObject> records=new TreeMap<>();
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);
            if(row==null||row.optBoolean("deleted"))continue;
            try{
                Object raw=row.opt("value");
                JSONObject value=raw instanceof JSONObject?(JSONObject)raw:raw instanceof String?new JSONObject((String)raw):null;
                if(value==null)continue;
                JSONArray sessions=value.optJSONArray("segment_details");
                if(sessions==null)continue;
                for(int j=0;j<sessions.length();j++){
                    JSONObject segment=sessions.optJSONObject(j);if(segment==null)continue;
                    long start=segment.optLong("bedtime",0),end=segment.optLong("wake_up_time",0);
                    int minutes=segment.optInt("duration",0);
                    if(start<=0||end<=start||end-start>18*3600||minutes<90||minutes>960||minutes>(end-start)/60+5)continue;
                    String day=Instant.ofEpochSecond(end).atZone(SHANGHAI).toLocalDate().toString();
                    JSONObject record=new JSONObject().put("date",day).put("start",start).put("end",end).put("minutes",minutes)
                            .put("bedtime",CLOCK.format(Instant.ofEpochSecond(start).atZone(SHANGHAI)))
                            .put("wakeTime",CLOCK.format(Instant.ofEpochSecond(end).atZone(SHANGHAI)));
                    int deep=segment.optInt("sleep_deep_duration",-1),awake=segment.optInt("awake_count",-1);
                    if(deep>=0&&deep<=minutes)record.put("xiaomiDeepMinutes",deep);
                    if(awake>=0&&awake<=100)record.put("xiaomiAwakeCount",awake);
                    JSONObject prior=records.get(day);
                    if(prior==null||minutes>prior.optInt("minutes"))records.put(day,record);
                }
            }catch(Exception invalid){ /* An unreadable row leaves existing records intact. */ }
        }
        return records;
    }

    static String merge(String raw,Map<String,JSONObject> incoming)throws Exception{
        JSONObject state=new JSONObject(raw),profile=state.getJSONObject("profile");
        JSONArray original=state.getJSONArray("calendarDays");
        Map<String,JSONObject> days=new TreeMap<>();
        for(int i=0;i<original.length();i++){
            JSONObject record=original.optJSONObject(i);
            if(record!=null&&record.optString("date").matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))days.put(record.getString("date"),record);
        }
        for(Map.Entry<String,JSONObject> item:incoming.entrySet()){
            JSONObject previous=days.get(item.getKey()),night=item.getValue();
            JSONObject next=previous==null?new JSONObject():new JSONObject(previous.toString());
            if(!next.optBoolean("manualClock"))next.put("bedtime",night.getString("bedtime")).put("wakeTime",night.getString("wakeTime"));
            next.put("date",item.getKey())
                    .put("wearableSource","xiaomi_band").put("isEarlySleep",!next.optString("bedtime").isEmpty() && nightMinutes(next.getString("bedtime"))<=nightMinutes(next.optString("target",profile.optString("targetBedtime","23:30"))))
                    .put("xiaomiSleepMinutes",night.getInt("minutes")).put("xiaomiStart",night.getLong("start")).put("xiaomiEnd",night.getLong("end"));
            for(String k:new String[]{"xiaomiDeepMinutes","xiaomiAwakeCount"})next.put(k,night.opt(k));
            JSONObject feels=state.optJSONObject("morningFeels");
            if(feels!=null&&feels.has(item.getKey()))next.put("morningEnergy",feels.get(item.getKey()));
            if(previous==null){
                next.put("sleepQuality","suboptimal").put("reasonId","busy_phone").put("actionId","").put("actionLabel","未设置动作")
                        .put("actionShortTag","").put("actionCompleted",false).put("statusNote","已记录昨晚的睡眠");
            }
            days.put(item.getKey(),next);
        }
        JSONArray ordered=new JSONArray();for(JSONObject record:days.values())ordered.put(record);
        state.put("calendarDays",ordered);
        if(!incoming.isEmpty()){
            String latest=new TreeMap<>(incoming).lastKey();
            JSONObject previous=state.optJSONObject("latestWakeEvent");
            if(previous==null||latest.compareTo(previous.optString("date"))>=0){
                JSONObject day=days.get(latest);
                boolean done=day.optBoolean("actionCompleted");
                state.put("latestWakeEvent",new JSONObject().put("date",latest).put("bedtime",day.getString("bedtime"))
                        .put("wakeTime",day.getString("wakeTime")).put("isEarlySleep",day.optBoolean("isEarlySleep"))
                        .put("sleepQuality",day.optString("sleepQuality","suboptimal")).put("wearableSource","xiaomi_band")
                        .put("sourceDeviceLabel","小米运动健康").put("yesterdayActionLabel",day.optString("actionLabel"))
                        .put("yesterdayActionCompleted",done).put("headline","昨晚的睡眠记录到了")
                        .put("supportingCopy",done?"你完成了为自己留的小动作。今早感觉怎么样？":"记录已经记下，今早按自己的节奏来。")
                        .put("achievementTag",done?"我已经做到了":"已经记下").put("morningEnergy",day.opt("morningEnergy")));
            }
        }
        state.put("updatedAt",Instant.now().toString());
        return state.toString();
    }

    private static int nightMinutes(String text){
        if(!text.matches("[0-2][0-9]:[0-5][0-9]"))return 23*60+30;
        int hour=Integer.parseInt(text.substring(0,2));
        return (hour<12?hour+24:hour)*60+Integer.parseInt(text.substring(3));
    }
}
