package com.sjtu.wananxiaoji;

import org.json.JSONArray;
import org.json.JSONObject;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Pure scheduling rules; timestamps are absolute, daily sleep times follow the phone zone. */
final class ReminderPlan {
    static final class Entry {
        final String key,kind,title,body,page;
        final long at;
        Entry(String key,String kind,String title,String body,String page,long at){
            this.key=key;this.kind=kind;this.title=title;this.body=body;this.page=page;this.at=at;
        }
    }
    static long parseTime(String text){
        try{return Instant.parse(text).toEpochMilli();}catch(Exception ignored){}
        try{return OffsetDateTime.parse(text).toInstant().toEpochMilli();}catch(Exception ignored){return -1;}
    }
    static List<Entry> build(String records,JSONObject options,long now,ZoneId zone,long grace){
        ArrayList<Entry> result=new ArrayList<>();
        try{
            JSONObject root=new JSONObject(records),profile=root.getJSONObject("profile");
            if(profile.optBoolean("isDemoData",false))return result;
            LocalDate today=Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
            JSONObject plan=root.optJSONObject("tonightPlan");
            for(int day=-1;day<=1;day++){
                LocalDate date=today.plusDays(day);
                String action=plan!=null&&date.toString().equals(plan.optString("date"))?plan.optString("actionLabel",""):"";
                boolean early=options.optBoolean("earlyClassEnabled",true)&&EarlyClasses.tomorrow(root,date)!=null;
                String earlyCopy=early?"明早8:00有课，今晚早点收尾。":"";
                daily(result,options.optBoolean("sleepEnabled",false),"winddown",date,
                        profile.optString("windDownTime","23:00"),"一起收尾吧",
                        earlyCopy+(action.isEmpty()?"给今晚留一点收尾时间，慢慢准备休息。":"今晚的小动作："+action),"tonight",now,zone,grace);
                daily(result,options.optBoolean("bedtimeEnabled",false),"bedtime",date,
                        profile.optString("targetBedtime","23:30"),early?"明早有早八，准备休息吧":"到你预留的休息时间了",
                        earlyCopy+"今天可以先到这里。把还没做完的事留给明天。","tonight",now,zone,grace);
            }
            JSONObject pending=root.optJSONObject("nightPending");
            if(pending!=null){
                long start=pending.optLong("at");
                result.removeIf(e->e.at>=start&&e.at-start<12*3600000L&&("bedtime".equals(e.kind)||"winddown".equals(e.kind)));
            }
            if(options.optBoolean("ddlEnabled",false))for(String group:new String[]{"ddlItems","campusEvents"}){
                JSONArray rows=root.optJSONArray(group);if(rows==null)continue;
                for(int i=0;i<rows.length();i++){
                    JSONObject e=rows.optJSONObject(i);
                    if(e==null||!SupportData.usable(e)||EarlyClasses.course(e)||!e.optBoolean("scheduledToday"))continue;
                    long when=parseTime(e.optString("scheduledAt"));long due=SupportData.due(e);
                    if(when<=0||due>0&&due<=when||when<now-30*60000||!SupportData.planned(e,SupportData.local(when).toLocalDate()))continue;
                    add(result,new Entry("plan:"+e.optString("id")+":"+when,"ddl","今天的安排",e.optString("title"),"ddl",when),now,grace);
                }
            }
            JSONArray items=root.optJSONArray("ddlItems");
            if(options.optBoolean("ddlEnabled",false)&&items!=null){
                int lead=options.optInt("leadMinutes",15);
                if(!Arrays.asList(5,15,30,60,1440).contains(lead))lead=15;
                for(int i=0;i<items.length();i++){
                    JSONObject item=items.optJSONObject(i);
                    if(item==null||EarlyClasses.course(item)||ImportReview.pending(item)||item.optBoolean("completed",false)||item.optBoolean("sourceMissing",false)||item.optBoolean("hidden",false))continue;
                    long due=parseTime(item.optString("dueAt"));
                    String id=item.optString("id"),title=item.optString("title","").trim();
                    if(due<=0||id.isEmpty()||title.isEmpty())continue;
                    if(options.optBoolean("atDue",true))add(result,new Entry("ddl:"+id+":due:"+due,"ddl","日程到点提醒",title,"ddl",due),now,grace);
                    if(options.optBoolean("beforeDue",true)){
                        long at=due-lead*60_000L;
                        String label=lead==1440?"1 天":lead+" 分钟";
                        add(result,new Entry("ddl:"+id+":before:"+at,"ddl","还有 "+label,title,"ddl",at),now,grace);
                    }
                }
            }
            JSONArray campus=root.optJSONArray("campusEvents");
            if(campus!=null)for(int i=0;i<campus.length();i++){
                JSONObject e=campus.optJSONObject(i);if(e==null||EarlyClasses.course(e)||ImportReview.pending(e)||!e.optBoolean("timeConfirmed")||e.optBoolean("hidden")||e.optBoolean("completed")||!e.optString("status").equals("active"))continue;
                String kind=e.optString("kind");
                long start=parseTime(e.optString("startsAt")),end=parseTime(e.optString("endsAt"));if(start<=0||end>0&&end<now)continue;
                String title=kind.equals("class")?"课程开始提醒":kind.equals("exam")?"考试开始提醒":"预约开始提醒";
                String body=e.optString("title")+(e.optString("location").isEmpty()?"":" · "+e.optString("location"));
                String when=Instant.ofEpochMilli(start).atZone(CampusData.CN).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
                if(kind.equals("exam")&&options.optBoolean("examWeekEnabled",true))add(result,new Entry("exam:"+e.optString("id")+":week:"+start,"ddl","【考试】提前一周提醒",body+" · 考试开始："+when,"ddl",start-7*86_400_000L),now,grace);
                if(!options.optBoolean("campusEnabled",false))continue;
                if(options.optBoolean("atDue",true))add(result,new Entry("campus:"+e.optString("id")+":start:"+start,"ddl",title,body,"ddl",start),now,grace);
                int lead=options.optInt("leadMinutes",15);if(!Arrays.asList(5,15,30,60,1440).contains(lead))lead=15;
                if(options.optBoolean("beforeDue",true))add(result,new Entry("campus:"+e.optString("id")+":before:"+(start-lead*60_000L),"ddl",title+" · 提前"+(lead==1440?"1天":lead+"分钟"),body,"ddl",start-lead*60_000L),now,grace);
            }
        }catch(Exception ignored){}
        result.sort(Comparator.comparingLong(e->e.at));
        return grace==0&&result.size()>240?new ArrayList<>(result.subList(0,240)):result;
    }
    private static void daily(List<Entry> list,boolean enabled,String kind,LocalDate day,String clock,String title,String body,String page,long now,ZoneId zone,long grace){
        if(!enabled)return;
        try{
            long at=day.atTime(LocalTime.parse(clock)).atZone(zone).toInstant().toEpochMilli();
            add(list,new Entry(kind+":"+day+":"+clock,kind,title,body,page,at),now,grace);
        }catch(Exception ignored){}
    }
    private static void add(List<Entry> list,Entry item,long now,long grace){if(item.at>now-grace)list.add(item);}

    static List<JSONObject> agenda(String records,long now){
        ArrayList<JSONObject> future=new ArrayList<>(),previous=new ArrayList<>();
        try{
            JSONArray items=new JSONObject(records).optJSONArray("ddlItems");
            if(items==null)return future;
            for(int i=0;i<items.length();i++){
                JSONObject item=items.optJSONObject(i);
                if(item==null||EarlyClasses.course(item)||ImportReview.pending(item)||item.optBoolean("completed",false)||item.optBoolean("sourceMissing",false)||item.optBoolean("hidden",false)||parseTime(item.optString("dueAt"))<=0)continue;
                long start=parseTime(item.optString("dueAt")),end=parseTime(item.optString("busyUntil"));
                item.put("ongoing",start<now&&end>=now);
                (Math.max(start,end)>=now?future:previous).add(item);
            }
            JSONArray events=new JSONObject(records).optJSONArray("campusEvents");
            if(events!=null)for(int i=0;i<events.length();i++){
                JSONObject e=events.optJSONObject(i);if(e==null||EarlyClasses.course(e)||ImportReview.pending(e)||!e.optBoolean("timeConfirmed")||e.optBoolean("hidden")||e.optBoolean("completed")||!"active".equals(e.optString("status")))continue;
                long start=parseTime(e.optString("startsAt")),end=parseTime(e.optString("endsAt"));if(start<=0||end<=start)continue;
                String label=e.optString("kind").equals("class")?"课程":e.optString("kind").equals("exam")?"考试":"预约";
                JSONObject item=new JSONObject(e.toString()).put("dueAt",e.optString("startsAt")).put("campusEvent",true).put("ongoing",start<now&&end>=now).put("title",label+" · "+e.optString("title"));
                (end>=now?future:previous).add(item);
            }
        }catch(Exception ignored){}
        Comparator<JSONObject> byTime=Comparator.comparingLong(e->parseTime(e.optString("dueAt")));
        future.sort(byTime);previous.sort(byTime.reversed());future.addAll(previous);return future;
    }
    static String agendaDate(long at,long now,ZoneId zone){
        ZonedDateTime time=Instant.ofEpochMilli(at).atZone(zone);
        LocalDate today=Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        String day=time.toLocalDate().equals(today)?"今天":time.toLocalDate().equals(today.plusDays(1))?"明天":time.format(DateTimeFormatter.ofPattern("M/d"));
        return (at<now?"之前未完成 · ":"")+day+" "+time.format(DateTimeFormatter.ofPattern("HH:mm"));
    }
}
