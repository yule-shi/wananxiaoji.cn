package com.sjtu.wananxiaoji;

import android.app.job.*;
import android.content.*;
import android.os.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import java.net.URI;
import javax.net.ssl.HttpsURLConnection;
import java.nio.charset.StandardCharsets;
import java.io.*;

public final class SupportJob extends JobService {
    static final ExecutorService WORK=Executors.newSingleThreadExecutor();
    static final String KEY="deepseek-v1";
    static final String[] SCENES={"morning","day","night","week"};
    static final String[] LABELS={"晨起","白天按需","睡前","周日回顾"};
    static final int BASE=17020;
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("support-v1",MODE_PRIVATE);}
    static boolean enabled(Context c){return Consent.has(c,"ai")&&prefs(c).getBoolean("enabled",false);}
    static JSONObject state(Context c)throws Exception{return new JSONObject(ReminderScheduler.data(c).getString("records",""));}
    static int mode(Context c){return prefs(c).getInt("mode",1);}
    static SupportData.View view(Context c,JSONObject root,String scene,long now)throws Exception{
        JSONObject steps=new JSONObject(prefs(c).getString("steps","{}"));
        JSONObject history=null;
        if(Consent.has(c,"history")&&"week".equals(scene))try{history=HealthArchive.read(c);HealthLog.steps(history,steps);}catch(Exception ignored){}
        SupportData.View view=SupportData.build(root,steps,now,scene,mode(c));
        if(history!=null&&HealthArchive.prefs(c).getBoolean("shareActivity",false)){
            JSONArray comparisons=HealthLog.weekly(history);
            if(comparisons.length()>0)view.packet.put("activityPatterns",comparisons);
        }
        return view;
    }
    static String request(String key,JSONObject data)throws Exception{
        String prompt="你为大学生提供睡眠支持。只用中文回复一个JSON对象，示例 {\"message\":\"先做一小段，给晚上留点余地。\",\"task\":-1}。"
          +"message是一句自然、简洁的建议或支持，限24个汉字，不用数字、英文、表情、感叹或空泛夸奖。不要转述具体日程或编造时间，客户端单独显示事实。"
          +"像理性细心的朋友，不施压、不归因、不做医疗判断。没有实际记录不评价睡眠。深睡和夜醒是设备估测，不评分，不评价好坏。feel为晨起体感，fresh清爽、okay平稳、groggy发沉。"
          +"last7按起床日期，priorActionDone为前一天的收尾；summary90原因计数为记录数与完成数，只看相关性。"
          +"scene为morning时回应体感或已做的小事；night时给一个简单收尾动作；week时指出一条有数据支持的观察，样本少就坦言不足。"
          +"day时结合课程、空档和任务轻重缓急，在choices里选一个task编号，没必要建议就填-1；其余场景填-1。mode为0只轻声支持，1建议下一步，2根据任务变化调整。"
          +"activityPatterns仅供周回顾了解长期背景，分组差异不能说明原因。不要推断个体健康或开运动处方。不要提及运动、步数、疾病或诊断。只输出JSON。";
        JSONArray messages=new JSONArray().put(new JSONObject().put("role","system").put("content",prompt))
            .put(new JSONObject().put("role","user").put("content",data.toString()));
        JSONObject req=new JSONObject().put("model","deepseek-v4-pro").put("messages",messages)
            .put("response_format",new JSONObject().put("type","json_object")).put("thinking",new JSONObject().put("type","disabled"))
            .put("max_tokens",220).put("stream",false);
        HttpsURLConnection conn=(HttpsURLConnection)URI.create("https://api.deepseek.com/chat/completions").toURL().openConnection();
        try{
            conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(9000);conn.setReadTimeout(24000);
            conn.setUseCaches(false);conn.setRequestMethod("POST");conn.setDoOutput(true);
            conn.setRequestProperty("Authorization","Bearer "+key);conn.setRequestProperty("Content-Type","application/json");
            try(OutputStream out=conn.getOutputStream()){out.write(req.toString().getBytes(StandardCharsets.UTF_8));}
            int status=conn.getResponseCode();
            if(status!=200)throw new Failure(status==401?"密钥无效":status==402?"余额不足":status==429?"请求过于频繁":"服务返回 "+status);
            try(InputStream in=conn.getInputStream()){
                return new JSONObject(NativeHttp.read(in,96000)).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
            }
        }finally{conn.disconnect();}
    }
    static final class Failure extends IOException {private static final long serialVersionUID=1L;Failure(String problem){super(problem);}}
    static String scene(JSONObject profile,long now){
        String t=SupportData.hm(now),wind=SupportData.clock(profile.optString("windDownTime"),"23:00");
        long start=SupportData.at(SupportData.local(now).toLocalDate(),wind);
        if(start<SupportData.at(SupportData.local(now).toLocalDate(),"05:00"))start+=SupportData.DAY;
        if(t.compareTo("05:00")<0||now>=start-90*SupportData.MIN)return "night";
        return t.compareTo("10:00")<0?"morning":"day";
    }
    static JSONObject cached(Context c,SupportData.View v,String s){
        try{
            JSONObject prev=new JSONObject(prefs(c).getString("result-"+s,""));
            if(v.day.toString().equals(prev.optString("date"))&&prev.optString("digest").equals(v.digest()))return prev;
        }catch(Exception ignored){}return null;
    }
    static boolean worth(SupportData.View v,String s){return !"day".equals(s)||v.risk;}
    static void generate(Context c,String s,boolean manual){
        SharedPreferences p=prefs(c);int generation=p.getInt("generation",0);
        if(!enabled(c)||!p.getBoolean(s,true))return;
        long now=System.currentTimeMillis();
        try{
            SupportData.View v=view(c,state(c),s,now);
            if(!worth(v,s)){
                if(manual)p.edit().putString("status","当前无需主动提醒，到下个开启时段再检查").apply();
                return;
            }
            if(!manual&&cached(c,v,s)!=null)return;
            if(!manual&&now-p.getLong("last-"+s,0)<(mode(c)==2?5:20)*60000L)return;
            String key=new SecureStore(c).get(KEY);if(key.isEmpty())return;
            if(!enabled(c)||generation!=p.getInt("generation",0))return;
            p.edit().putLong("last-"+s,now).apply();
            if(v.packet.has("activityPatterns")&&!HealthArchive.prefs(c).getBoolean("shareActivity",false))return;
            JSONObject a=SupportData.answer(v,request(key,v.packet));
            if(!enabled(c)||generation!=p.getInt("generation",0))return;
            a.put("date",v.day.toString()).put("digest",v.digest()).put("time",now);
            p.edit().putString("result-"+s,a.toString()).putString("status",TodoConnections.clock(now)+" · 已生成简短建议").apply();
            c.sendBroadcast(new Intent(CampusSync.ACTION).setPackage(c.getPackageName()));
        }catch(Exception e){
            if(generation==p.getInt("generation",0))p.edit().putString("status",TodoConnections.clock(now)+" · "+(e instanceof Failure?e.getMessage():"未取得可用建议")+"，使用本机提示").apply();
        }
    }
    static void foreground(Context context,boolean force){
        Context c=context.getApplicationContext();if(!enabled(c))return;
        WORK.execute(()->{try{generate(c,scene(state(c).getJSONObject("profile"),System.currentTimeMillis()),force);}catch(Exception ignored){}});
    }
    static JSONObject copy(Context c,SupportData.View v,String s)throws Exception{
        JSONObject hit=cached(c,v,s);
        JSONObject out=new JSONObject().put("scene",s).put("date",v.day.toString()).put("message",hit!=null?hit.getString("message"):v.fallback(s));
        if("day".equals(s)&&mode(c)>0&&!v.candidates.isEmpty()){
            for(int n:v.candidates){
                JSONObject e=v.tasks.get(n);
                if(hit!=null&&!hit.optString("id").equals(e.optString("id")))continue;
                out.put("id",e.optString("id")).put("title",e.optString("title")).put("slot",v.slots.get(n));break;
            }
        }
        if("morning".equals(s)&&v.minutes>0)out.put("fact","昨晚 "+SupportData.duration(v.minutes));
        if("night".equals(s)&&v.early&&ReminderScheduler.options(c).optBoolean("earlyClassEnabled",true))out.put("fact","明早 08:00 有课");
        if("week".equals(s))out.put("fact",v.week).put("movement",v.movement);
        return out;
    }
    static String home(Context c){
        if(!enabled(c))return "{}";
        try{
            long now=System.currentTimeMillis();JSONObject root=state(c);SharedPreferences p=prefs(c);
            String s=scene(root.getJSONObject("profile"),now);SupportData.View v=view(c,root,s,now);
            JSONObject out=p.getBoolean(s,true)&&worth(v,s)?copy(c,v,s):new JSONObject();
            if(p.getBoolean("week",true)&&now-p.getLong("week-at",0)<SupportData.DAY&&p.getLong("week-at",0)>0)
                out.put("week",new JSONObject(p.getString("week-copy","{}")));
            return out.toString();
        }catch(Exception ignored){return "{}";}
    }
    // Precompute ahead of the notification. Never wait for a network response in a receiver.
    static List<ReminderPlan.Entry> alarms(Context c,long now){
        List<ReminderPlan.Entry> alarms=new ArrayList<>();if(!enabled(c))return alarms;
        try{
            JSONObject root=state(c),f=root.getJSONObject("profile");if(f.optBoolean("isDemoData"))return alarms;
            LocalDate day=SupportData.local(now).toLocalDate();SharedPreferences p=prefs(c);
            for(int offset=0;offset<=1;offset++){
                LocalDate d=day.plusDays(offset);
                for(String s:SCENES){
                    if(!p.getBoolean(s,true)||s.equals("week")&&d.getDayOfWeek()!=DayOfWeek.SUNDAY)continue;
                    String[] clocks=s.equals("morning")?new String[]{SupportData.clock(f.optString("wakeTimeTarget"),"07:00")}:
                        s.equals("night")?new String[]{SupportData.clock(f.optString("windDownTime"),"23:00")}:
                        s.equals("week")?new String[]{"19:30"}:mode(c)==2?new String[]{"10:30","15:30","18:00"}:new String[]{"10:30","16:30"};
                    for(String clock:clocks){
                        long time=SupportData.at(d,clock);
                        for(int lead:new int[]{12,0}){
                            long at=time-lead*SupportData.MIN;
                            if(at>now)alarms.add(new ReminderPlan.Entry("support:"+s+":"+time+":"+lead,"support","","","tonight",at));
                        }
                    }
                }
            }
        }catch(Exception ignored){}return alarms;
    }
    static void receive(Context c,String key){
        if(!enabled(c))return;
        try{
            String[] args=key.split(":");String s=args[1];long target=Long.parseLong(args[2]),now=System.currentTimeMillis();
            SharedPreferences p=prefs(c);if(!p.getBoolean(s,true)||now-target>30*SupportData.MIN)return;
            JSONObject r=state(c);
            if("day".equals(s)&&!"day".equals(scene(r.getJSONObject("profile"),now)))return;

            SupportData.View v=view(c,r,s,now);if(!worth(v,s))return;
            if("day".equals(s)){
                if(v.busy.stream().anyMatch(b->now>=b[0]&&now<b[1]))return;
                String last=p.getString("day-sent","");
                if(last.equals(v.day.toString())&&(mode(c)!=2||p.getString("last-risk","").equals(v.digest())))return;
            }
            if(!args[3].equals("0")){
                if(now>=target)return;
                PersistableBundle extras=new PersistableBundle();extras.putString("scene",s);extras.putLong("target",target);
                int id=BASE+Arrays.asList(SCENES).indexOf(s);
                JobInfo job=new JobInfo.Builder(id,new ComponentName(c,SupportJob.class)).setExtras(extras)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setOverrideDeadline(180000).build();
                c.getSystemService(JobScheduler.class).schedule(job);return;
            }
            if(p.getLong("sent-"+s,0)==target||!ReminderScheduler.permitted(c))return;
            JSONObject out=copy(c,v,s);
            if("day".equals(s)&&mode(c)>0&&!out.has("id")&&!v.examSoon)return;
            String title=s.equals("morning")?"早安":s.equals("night")?"准备收尾":s.equals("week")?"这一周":"今天的安排";
            String body=out.optString("message");
            if(out.has("fact"))body=out.getString("fact")+"。"+body;
            if(out.has("id"))body=out.getString("slot")+" · "+out.getString("title")+"\n"+body;
            if(s.equals("night")){
                JSONObject plan=r.optJSONObject("tonightPlan");
                if(plan!=null&&v.day.toString().equals(plan.optString("date"))&&!plan.optBoolean("completed"))body+="\n"+plan.optString("actionLabel");
            }
            SharedPreferences.Editor edit=p.edit().putLong("sent-"+s,target);
            if("day".equals(s))edit.putString("day-sent",v.day.toString()).putString("last-risk",v.digest());
            if("week".equals(s))edit.putString("week-copy",out.toString()).putLong("week-at",now);
            edit.apply();ReminderScheduler.notify(c,new ReminderPlan.Entry(key,"support",title,body,"tonight",target));
            c.sendBroadcast(new Intent(CampusSync.ACTION).setPackage(c.getPackageName()));
        }catch(Exception ignored){}
    }
    static void refreshSleep(Context c){
        if(!Consent.has(c,"mi"))return;
        
        if(!enabled(c)||!prefs(c).getBoolean("wakeSync",false)||!prefs(c).getBoolean("morning",true))return;
        try{
            String raw=new SecureStore(c).get("xiaomi");
            if(raw.isEmpty())return;
            Map<String,JSONObject> nights=XiaomiSleep.normalize(XiaomiWire.sleepRows(new JSONObject(raw)));
            if(nights.isEmpty()||!enabled(c)||!prefs(c).getBoolean("wakeSync",false))return;
            SharedPreferences state=ReminderScheduler.data(c);
            synchronized(state){
                String next=XiaomiSleep.merge(state.getString("records",""),nights);
                state.edit().putString("records",next).putLong("xiaomi-synced",System.currentTimeMillis()).commit();
            }
            c.sendBroadcast(new Intent(CampusSync.ACTION).setPackage(c.getPackageName()));
        }catch(Exception ignored){}
    }
    private Future<?> task;
    public boolean onStartJob(JobParameters p){
        if(!Consent.has(this,"ai"))return false;
        
        task=WORK.submit(()->{try{
            if("morning".equals(p.getExtras().getString("scene"))&&System.currentTimeMillis()<p.getExtras().getLong("target"))refreshSleep(getApplicationContext());
            if(System.currentTimeMillis()<p.getExtras().getLong("target"))
                generate(getApplicationContext(),p.getExtras().getString("scene"),false);
        }finally{jobFinished(p,false);}});return true;
    }
    public boolean onStopJob(JobParameters p){if(task!=null)task.cancel(true);return false;}
}
