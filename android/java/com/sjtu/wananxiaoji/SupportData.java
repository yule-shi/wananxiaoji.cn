package com.sjtu.wananxiaoji;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.json.*;

/** All free text, identifiers and locations stay outside the model input. */
final class SupportData {
    static final ZoneId CN=CampusData.CN;
    static final long MIN=60000L,DAY=1440*MIN;
    static final DateTimeFormatter HM=DateTimeFormatter.ofPattern("HH:mm",Locale.ROOT);
    static ZonedDateTime local(long n){return Instant.ofEpochMilli(n).atZone(CN);}
    static String hm(long n){return HM.format(local(n));}
    static String clock(String s,String fallback){try{return LocalTime.parse(s).format(HM);}catch(Exception e){return fallback;}}
    static long at(LocalDate date,String clock){return date.atTime(LocalTime.parse(clock)).atZone(CN).toInstant().toEpochMilli();}
    static String one(String v,String... allowed){return Arrays.asList(allowed).contains(v)?v:"";}
    static JSONArray list(JSONObject r,String field){JSONArray a=r.optJSONArray(field);return a==null?new JSONArray():a;}
    static boolean usable(JSONObject o){
        return !o.optBoolean("hidden")&&!o.optBoolean("sourceMissing")&&!o.optBoolean("completed")
            &&!"cancelled".equals(o.optString("status"))&&!ImportReview.pending(o);
    }
    static long due(JSONObject o){return ReminderPlan.parseTime(o.optString("dueAt",o.optString("startsAt")));}
    static boolean planned(JSONObject o,LocalDate date){return o.optBoolean("scheduledToday")&&date.toString().equals(o.optString("scheduledForDate"));}
    static final class View {
        final JSONObject packet=new JSONObject();
        final List<JSONObject> tasks=new ArrayList<>();
        final List<long[]> busy=new ArrayList<>();
        final List<Integer> candidates=new ArrayList<>();
        final Map<Integer,String> slots=new HashMap<>();
        long now,stop;LocalDate day;
        boolean risk,early,examSoon;int minutes,done,nights,feelCount;String feel="",week="",movement="";
        boolean available(long t,long end,String ignore){
            for(long[] b:busy)if(t<b[1]&&end>b[0])return false;
            for(JSONObject e:tasks)if(!ignore.equals(e.optString("id"))&&planned(e,day)){
                long p=ReminderPlan.parseTime(e.optString("scheduledAt"));if(t<p+25*MIN&&end>p)return false;
            }
            return true;
        }
        String digest(){
            // Time proposals are recalculated on display. Do not expire a message just because the next slot moved.
            return CampusData.id(packet.toString().replaceAll(",\\\"freeStart\\\":\\\"[0-9:]+\\\"",""));
        }
        String fallback(String scene){
            if(scene.equals("week"))return nights==0?"这周先看自己的感受。":"回看这一周，找一个容易坚持的习惯。";
            if(scene.equals("night"))return early?"明早有课，今晚先收好手边的事。":"给明天留个开头，今天就到这里。";
            if(scene.equals("morning"))return feel.equals("groggy")?"早上有点沉，先从轻松的事开始。":done>0?"昨晚的小动作做到了。今天按自己的节奏来。":"早安，先给自己留点缓冲。";
            if(examSoon&&candidates.isEmpty())return "考试临近，给复习留个收尾时间。";
            return candidates.isEmpty()?"今天给自己留一段空白。":"先做一小段，晚上能从容些。";
        }
    }
    static View build(JSONObject root,JSONObject steps,long now,String scene,int mode)throws Exception{
        View v=new View();v.now=now;v.day=local(now).toLocalDate();JSONObject profile=root.getJSONObject("profile");
        if(profile.optBoolean("isDemoData"))throw new IllegalArgumentException("示例数据");
        String wind=clock(profile.optString("windDownTime"),"23:00");v.stop=at(v.day,wind);
        if(v.stop<at(v.day,"05:00"))v.stop+=DAY;
        v.packet.put("scene",scene).put("mode",mode).put("today",v.day.toString()).put("windDown",wind)
            .put("bedTarget",clock(profile.optString("targetBedtime"),"23:30"))
            .put("wakeTarget",clock(profile.optString("wakeTimeTarget"),"07:00"));
        JSONObject tonight=root.optJSONObject("tonightPlan");
        if(tonight!=null&&v.day.toString().equals(tonight.optString("date")))v.packet.put("reason",reason(tonight)).put("finished",tonight.optBoolean("completed"));
        history(root,steps,v);
        JSONArray times=new JSONArray(),all=list(root,"supportCourses");
        JSONObject term=root.optJSONObject("campusTerm");
        boolean full=term!=null&&term.optBoolean("confirmed")&&all.length()>0;
        JSONArray lessons=full?CampusData.expand(all,term):new JSONArray();
        v.packet.put("semesterAvailable",full);
        for(String field:new String[]{"lessons","campusEvents","ddlItems"}){
            JSONArray a=field.equals("lessons")?lessons:list(root,field);
            for(int i=0;i<a.length();i++){
                JSONObject e=a.optJSONObject(i);if(e==null||!usable(e))continue;
                boolean lesson=EarlyClasses.course(e);
                if(full&&lesson&&field.equals("campusEvents"))continue;
                long start=due(e),end=ReminderPlan.parseTime(e.optString("endsAt",e.optString("busyUntil")));
                if(start<=0||start>now+14*DAY||Math.max(start,end)<now)continue;
                if(lesson||field.equals("campusEvents")||end>start||"android-cal".equals(e.optString("syncOrigin"))){
                    if(end<=start)end=start+30*MIN;
                    String kind=lesson?"课":"exam".equals(e.optString("kind"))?"考试":"reservation".equals(e.optString("kind"))?"预约":"日程";
                    if(kind.equals("考试")&&start>now&&start<=now+2*DAY)v.examSoon=true;
                    times.put(new JSONArray().put(kind).put(local(start).toLocalDate().toString()).put(hm(start)).put(hm(end)));
                    v.busy.add(new long[]{start,end});
                    if(lesson&&local(start).toLocalDate().equals(v.day.plusDays(1))&&hm(start).equals("08:00"))v.early=true;
                }else v.tasks.add(e);
            }
        }
        v.tasks.sort(Comparator.comparingLong(SupportData::due));
        JSONArray tasks=new JSONArray();int soon=0;
        for(int i=0;i<v.tasks.size();i++){
            JSONObject e=v.tasks.get(i);long t=due(e);
            boolean fixed=planned(e,v.day);
            long p=ReminderPlan.parseTime(e.optString("scheduledAt"));
            JSONObject row=new JSONObject().put("n",i).put("due",local(t).toLocalDate()+" "+hm(t)).put("planned",fixed)
                .put("kind",one(e.optString("source"),"canvas","chaoxing").isEmpty()?"待办":"作业");
            if(fixed&&p>0)row.put("planTime",hm(p));
            if(!fixed&&t>now+15*MIN&&t<=now+3*DAY){
                if(t<=now+DAY)soon++;
                long first=Math.max(at(v.day,"08:00"),((now+24*MIN)/(15*MIN))*15*MIN);
                for(long x=first;x+25*MIN<=Math.min(Math.min(v.stop,at(v.day,"23:59")),t);x+=15*MIN){
                    if(v.available(x-5*MIN,x+30*MIN,"")){
                        v.candidates.add(i);v.slots.put(i,hm(x));row.put("freeStart",hm(x));break;
                    }
                }
            }
            tasks.put(row);
        }
        v.packet.put("schedule",times).put("tasks",tasks).put("choices",new JSONArray(v.candidates));
        v.risk=v.examSoon||!v.candidates.isEmpty()&&(soon>0||v.early&&due(v.tasks.get(v.candidates.get(0)))<=now+2*DAY);
        return v;
    }
    static String reason(JSONObject e){return one(e.optString("reasonId"),"ddl_rush","busy_phone","low_mood","depleted_revenge");}
    static void history(JSONObject root,JSONObject steps,View v)throws Exception{
        Map<String,JSONObject> days=new HashMap<>();JSONArray a=list(root,"calendarDays");
        for(int i=0;i<a.length();i++){JSONObject d=a.optJSONObject(i);if(d!=null)days.put(d.optString("date"),d);}
        JSONObject feelings=root.optJSONObject("morningFeels");JSONArray recent=new JSONArray();
        int count=0,total=0,fresh=0,feel=0,success=0,attempts=0,weekTotal=0;
        Map<String,int[]> reasons=new TreeMap<>();List<int[]> pairs=new ArrayList<>();
        for(int n=0;n<90;n++){
            LocalDate date=v.day.minusDays(n);String key=date.toString();
            JSONObject d=days.getOrDefault(key,new JSONObject()),before=days.getOrDefault(date.minusDays(1).toString(),new JSONObject());
            String f=one(feelings==null?d.optString("morningEnergy"):feelings.optString(key,d.optString("morningEnergy")),"fresh","okay","groggy");
            JSONObject sample=new JSONObject().put("daysAgo",n);
            if(!f.isEmpty()){sample.put("feel",f);feel++;if(n<7)v.feelCount++;if(f.equals("fresh"))fresh++;}
            if(n==0)v.feel=f;
            long start=d.optLong("xiaomiStart"),end=d.optLong("xiaomiEnd");int duration=d.optInt("xiaomiSleepMinutes");
            if(start>0&&end>start&&end<=v.now/1000&&duration>=90&&duration<=960&&local(end*1000).toLocalDate().equals(date)){
                count++;total+=duration;if(n==0)v.minutes=duration;
                if(n<7){v.nights++;weekTotal+=duration;}
                sample.put("minutes",duration).put("bed",hm(start*1000)).put("wake",hm(end*1000));
                int deep=d.optInt("xiaomiDeepMinutes",-1),awake=d.optInt("xiaomiAwakeCount",-1);
                if(deep>=0&&deep<=duration)sample.put("estimatedDeepMinutes",deep);
                if(awake>=0&&awake<=100)sample.put("estimatedAwakenings",awake);
                int stepsBefore=steps.optInt(date.minusDays(1).toString(),-1);
                if(stepsBefore>=0&&stepsBefore<=120000)pairs.add(new int[]{stepsBefore,duration});
            }
            // 1.8 records attach the result to wake day. Never count unknown coverage as failure.
            if(d.has("screenResult"))before=d;
            else if(before.has("screenResult"))before=new JSONObject();
            if(!before.optString("actionId").isEmpty()&&before.optInt("screenResult",1)>=0){
                attempts++;boolean done=before.optBoolean("actionCompleted");if(done)success++;
                if(n==0&&done)v.done=1;
                String r=reason(before);sample.put("priorActionDone",done).put("priorReason",r);
                if(!r.isEmpty()){int[] stat=reasons.computeIfAbsent(r,k->new int[2]);stat[0]++;if(done)stat[1]++;}
            }
            if(n<7&&sample.length()>1)recent.put(sample);
        }
        JSONObject memory=new JSONObject().put("measuredNights",count).put("mornings",feel).put("fresh",fresh)
            .put("actions",attempts).put("done",success);
        if(count>0)memory.put("averageMinutes",total/count);
        for(String r:reasons.keySet())if(reasons.get(r)[0]>=3)memory.put(r,new JSONArray().put(reasons.get(r)[0]).put(reasons.get(r)[1]));
        v.packet.put("last7",recent).put("summary90",memory);
        v.week=v.nights>0?"近7天 · "+v.nights+" 晚实测，平均 "+duration(weekTotal/v.nights):"近7天 · "+v.feelCount+" 次体感记录";
        // Exercise stays on device. Compare only paired days, no causal interpretation.
        if(pairs.size()>=14){
            pairs.sort(Comparator.comparingInt(p->p[0]));int k=pairs.size()/3,x=0,y=0;
            if(pairs.get(pairs.size()-k)[0]-pairs.get(k-1)[0]>=1000){
                for(int i=0;i<k;i++){x+=pairs.get(i)[1];y+=pairs.get(pairs.size()-1-i)[1];}
                v.movement="近90天，步数较多和较少的各"+k+"天，当晚平均睡眠分别为"+duration(y/k)+"和"+duration(x/k)+"。仅为同期观察。";
            }
        }
    }
    static String duration(int m){return m/60+"小时"+(m%60==0?"":m%60+"分");}
    static JSONObject answer(View v,String content)throws Exception{
        JSONObject result=new JSONObject(content);String line=result.optString("message").trim();
        if(line.length()<3||line.length()>32||line.matches("(?s).*[0-9０-９\\r\\n<>#*]|(?s).*(必须|保证|一定|诊断|熬夜后悔|运动|步数|用药|http|自律|导致|怪你|失败|治愈).*")
            ||!line.matches("[\\p{IsHan}，。、！？‘’「」；：… ]+"))throw new IllegalArgumentException();
        int choice=result.optInt("task",-1);
        if(!v.candidates.contains(choice))choice=-1;
        JSONObject answer=new JSONObject().put("message",line);
        if(choice>=0&&"day".equals(v.packet.optString("scene"))&&v.packet.optInt("mode")>0)
            answer.put("id",v.tasks.get(choice).optString("id"));
        return answer;
    }
    static String schedule(JSONObject root,String id,String when,String date,long now)throws Exception{
        LocalDate today=local(now).toLocalDate();if(!today.toString().equals(date))return "日期已变化，请刷新";
        for(String field:new String[]{"ddlItems","campusEvents"}){
            JSONArray rows=list(root,field);
            for(int i=0;i<rows.length();i++){
                JSONObject e=rows.getJSONObject(i);
                if(!id.equals(e.optString("id"))||!usable(e)||EarlyClasses.course(e))continue;
                if("undo".equals(when)){
                    e.put("scheduledToday",false);e.remove("scheduledForDate");e.remove("scheduledAt");
                }else{
                    if(!when.isEmpty()){
                        if(!when.matches("(?:[01]\\d|2[0-3]):[0-5]\\d"))return "请检查时间";
                        long at=at(today,when);if(at<=now)return "请选择今天稍后的时间";
                        if(due(e)>0&&at>=due(e))return "安排要早于截止或开始时间";
                        View v=build(root,new JSONObject(),now,"day",1);
                        if(!v.available(at,at+25*MIN,id))return "这段时间与已有安排重叠，换个时间试试";
                        e.put("scheduledAt",Instant.ofEpochMilli(at).toString());
                    }else e.remove("scheduledAt");
                    e.put("scheduledToday",true).put("scheduledForDate",date);
                }
                root.put("updatedAt",Instant.ofEpochMilli(now).toString());return "";
            }
        }return "事项已变化，请刷新";
    }
}
