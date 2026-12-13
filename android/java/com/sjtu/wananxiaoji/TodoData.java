package com.sjtu.wananxiaoji;

import java.net.URI;
import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/** Small, source-specific adapters. Credentials and event details never go into records. */
final class TodoData {
    static final String CANVAS="sjtu-ics", CAL="android-cal", NOTE="shared-note";
    static String subscription(String raw){
        try{
            URI u=URI.create(raw.trim().replaceFirst("(?i)^webcal://","https://"));
            if("https".equals(u.getScheme())&&"oc.sjtu.edu.cn".equalsIgnoreCase(u.getHost())
              &&u.getRawUserInfo()==null&&u.getPort()==-1&&u.getRawQuery()==null&&u.getFragment()==null
              &&u.getRawPath().matches("/feeds/calendars/user_[a-zA-Z0-9_-]{6,180}\\.ics"))
                return "https://oc.sjtu.edu.cn"+u.getRawPath();
        }catch(Exception ignored){}
        throw new IllegalArgumentException("请粘贴交大 Canvas 个人日历的完整 .ics 链接。");
    }
    static JSONObject item(String origin,String key,String title,String due)throws Exception{
        String id=origin+"-"+CampusData.id(key);
        return new JSONObject().put("id",id).put("syncOrigin",origin)
                .put("source",origin.equals(CANVAS)?"canvas":"xiaomi")
                .put("title",title.substring(0,Math.min(title.length(),240)))
                .put("courseOrGroup",origin.equals(CANVAS)?"交大 Canvas":origin.equals(CAL)?"系统日历":"笔记待办")
                .put("dueAt",due).put("scheduledToday",false).put("completed",false).put("completedAt",JSONObject.NULL);
    }
    static String stamp(String field,String raw){
        try{
            boolean utc=raw.endsWith("Z");
            String digits=utc?raw.substring(0,raw.length()-1):raw;
            ZoneId zone=CampusData.CN;
            Matcher m=Pattern.compile("(?i)TZID=\"?([^;\"]+)").matcher(field);
            if(utc)zone=ZoneOffset.UTC;else if(m.find())zone=ZoneId.of(m.group(1));
            DateTimeFormatter f=DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmm[ss]",Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
            return LocalDateTime.parse(digits,f).atZone(zone).toInstant().toString();
        }catch(Exception e){return "";}
    }
    static final class Rows {
        final List<JSONObject> items=new ArrayList<>();
        final Set<String> cancelled=new HashSet<>();
        final Set<String> calendarScope=new HashSet<>();
        int other,missing;
        String summary(){
            return "读到 "+items.size()+" 项"+(other>0?"，跳过 "+other+" 项其他日程":"")
                +(missing>0?"，"+missing+" 项缺少具体时间":"")+(cancelled.isEmpty()?"":"，取消 "+cancelled.size()+" 项");
        }
    }
    static Rows canvas(String raw,long now)throws Exception{
        String ics=raw.replace("\uFEFF","").replace("\r\n","\n").replace('\r','\n').replaceAll("\n[ \t]","").trim();
        if(!ics.startsWith("BEGIN:VCALENDAR")||!ics.endsWith("END:VCALENDAR"))throw new IllegalArgumentException("未收到完整的 Canvas 日历，请检查订阅链接。");
        Rows rows=new Rows();Set<String> seen=new HashSet<>();
        Map<String,String> v=null;String type="";
        boolean alarm=false;
        for(String line:ics.split("\n")){
            if(line.equals("BEGIN:VEVENT")||line.equals("BEGIN:VTODO")){
                if(v!=null)throw new IllegalArgumentException("日历内容不完整。");
                type=line.substring(6);v=new HashMap<>();continue;
            }
            if(v==null)continue;
            if(line.equals("BEGIN:VALARM")){alarm=true;continue;}
            if(line.equals("END:VALARM")){alarm=false;continue;}
            if(alarm)continue;
            if(!line.equals("END:"+type)){
                int i=line.indexOf(':');if(i<1)continue;
                String field=line.substring(0,i),key=field.split(";",2)[0].toUpperCase(Locale.ROOT);
                String value=line.substring(i+1).trim();
                if(key.equals("DUE")||key.equals("DTSTART"))v.put(key,stamp(field,value));
                else if(Arrays.asList("UID","SUMMARY","URL","STATUS","DESCRIPTION").contains(key))v.put(key,value);
                continue;
            }
            Map<String,String> e=v;v=null;
            String uid=e.getOrDefault("UID",""),title=e.getOrDefault("SUMMARY","").replaceAll("\\\\[nN]"," ").replace("\\,",",").replace("\\;",";").trim();
            String evidence=uid+" "+e.getOrDefault("URL","")+" "+e.getOrDefault("DESCRIPTION","");
            if(!type.equals("VTODO")&&!evidence.matches("(?is).*(?:assignment[s]?[-_/:=]|quizzes/|quiz[-_:]|discussion_topics/).*")
                &&!title.matches("(?i).*(作业|提交截止|截止提交|assignment|homework|quiz|测验).*")){rows.other++;continue;}
            if(uid.isEmpty()||!seen.add(uid))continue;
            if("CANCELLED".equals(e.get("STATUS"))){rows.cancelled.add(CANVAS+"-"+CampusData.id(uid));continue;}
            String due=e.getOrDefault("DUE",e.getOrDefault("DTSTART",""));
            if(title.isEmpty()||due.isEmpty()){rows.missing++;continue;}
            if(Instant.parse(due).toEpochMilli()<now)continue;
            rows.items.add(item(CANVAS,uid,title,due).put("uid",uid));
        }
        if(v!=null)throw new IllegalArgumentException("日历未加载完整。");
        return rows;
    }
    static Rows notes(String text,long now)throws Exception{
        Rows rows=new Rows();
        LocalDate today=Instant.ofEpochMilli(now).atZone(CampusData.CN).toLocalDate();
        Pattern pattern=Pattern.compile("(?<!\\d)(今天|明天|后天|20\\d\\d[-./年]\\d{1,2}[-./月]\\d{1,2}日?)\\s*(\\d{1,2})[:：](\\d{2})(?!\\d)");
        for(String line:text.split("\\r?\\n")){
            String title=line.trim().replaceFirst("^[-•*]\\s*","");
            if(title.matches("^(?:\\[[xX✓✔]\\]|☑|✅|已完成).*"))continue;
            title=title.replaceFirst("^(?:\\[\\s*\\]|☐|□)\\s*","").trim();if(title.isEmpty())continue;
            String due="";Matcher m=pattern.matcher(title);
            if(m.find())try{
                String day=m.group(1);
                LocalDate d=day.startsWith("20")?CampusData.date(day):today.plusDays(day.equals("明天")?1:day.equals("后天")?2:0);
                LocalTime t=LocalTime.of(Integer.parseInt(m.group(2)),Integer.parseInt(m.group(3)));
                if(!m.find())due=d.atTime(t).atZone(CampusData.CN).toInstant().toString();
            }catch(Exception ignored){}
            if(due.isEmpty())rows.missing++;
            rows.items.add(item(NOTE,title+"|"+due,title,due));
        }return rows;
    }
    static String equivalent(JSONObject o){return o.optString("title").trim()+"|"+ReminderPlan.parseTime(o.optString("dueAt"));}
    static JSONObject merge(JSONObject root,Rows rows,long now)throws Exception{
        JSONArray list=root.getJSONArray("ddlItems");
        Map<String,Integer> index=new HashMap<>(),oldCanvas=new HashMap<>();Set<String> existing=new HashSet<>();
        for(int i=0;i<list.length();i++){
            JSONObject o=list.getJSONObject(i);index.put(o.optString("id"),i);
            if("canvas".equals(o.optString("source"))&&!o.optString("uid").isEmpty())oldCanvas.put(o.optString("uid"),i);
            if(rows.cancelled.contains(o.optString("id")))o.put("sourceMissing",true);
            // Mark missing occurrences only after a successful query of the same time window.
            if(CAL.equals(o.optString("syncOrigin"))&&!o.optBoolean("completed")
                    &&rows.calendarScope.contains(o.optString("calendarKey"))){
                long at=ReminderPlan.parseTime(o.optString("dueAt"));
                if(at>=now&&at<=now+30L*86400000)o.put("sourceMissing",true);
            }
            if(!o.has("syncOrigin")||!CAL.equals(o.optString("syncOrigin")))existing.add(equivalent(o));
        }
        for(JSONObject fresh:rows.items){
            Integer i=index.get(fresh.getString("id"));
            if(i==null&&fresh.has("uid"))i=oldCanvas.get(fresh.optString("uid"));
            if(i!=null){
                JSONObject old=list.getJSONObject(i);
                if(NOTE.equals(fresh.optString("syncOrigin")))continue;
                for(String k:new String[]{"completed","completedAt","hidden","scheduledToday","scheduledForDate","scheduledAt"})
                    if(old.has(k))fresh.put(k,old.get(k));
                list.put(i,fresh);
            }else{
                if(CAL.equals(fresh.optString("syncOrigin"))&&existing.contains(equivalent(fresh)))continue;
                index.put(fresh.getString("id"),list.length());list.put(fresh);
            }
        }
        return root.put("updatedAt",Instant.ofEpochMilli(now).toString());
    }
}
