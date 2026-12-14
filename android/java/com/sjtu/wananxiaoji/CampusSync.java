package com.sjtu.wananxiaoji;

import android.content.*;
import android.app.job.*;
import android.webkit.CookieManager;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;

final class CampusSync {
    static final String ACTION="com.sjtu.wananxiaoji.CAMPUS_CHANGED";
    static final String[] SOURCES={"courses","exams","venues","chaoxing"};
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
    private static boolean busy;
    interface Done {void done(String message);}
    static boolean valid(String id){return Arrays.asList(SOURCES).contains(id);}
    static String label(String id){switch(id){case "courses":return "早八 · 学在交大";case "exams":return "我的考试 · 学在交大";case "venues":return "场馆预约";default:return "学习通作业";}}
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("wanan-campus",Context.MODE_PRIVATE);}
    static JSONObject term(Context c){
        try{JSONObject r=new JSONObject(ReminderScheduler.data(c).getString("records","{}"));JSONObject t=r.optJSONObject("campusTerm");if(t!=null)return t;return CampusData.defaultTerm(System.currentTimeMillis());}
        catch(Exception e){return new JSONObject();}
    }
    static JSONObject capture(String source){return capture(source,"https://i.sjtu.edu.cn/");}
    static JSONObject capture(String source,String current){
        boolean study=current.startsWith("https://j.sjtu.edu.cn/");
        JSONObject out=new JSONObject(),paths=new JSONObject();for(String host:CampusHttp.HOSTS)try{
            boolean relevant=source.equals("chaoxing")?host.endsWith(".chaoxing.com"):source.equals("venues")?host.equals("sports.sjtu.edu.cn"):host.equals(study?"j.sjtu.edu.cn":"i.sjtu.edu.cn");
            if(!relevant)continue;JSONObject scoped=new JSONObject();
            for(String path:CampusCookies.paths(host)){String value=CookieManager.getInstance().getCookie("https://"+host+path);scoped.put(path,value==null?"":value);}
            paths.put(host,scoped);out.put(host,scoped.optString(host.equals("j.sjtu.edu.cn")?"/app/":"/"));
        }catch(Exception ignored){}try{out.put("_pathCookies",paths);if(source.equals("courses")||source.equals("exams"))out.put("_academicRoute",study?"study":"legacy");}catch(Exception ignored){}return out;
    }
    static JSONObject status(Context c){
        JSONObject all=new JSONObject();for(String source:SOURCES)try{all.put(source,new JSONObject(prefs(c).getString("status-"+source,"{}")));}catch(Exception ignored){}
        return all;
    }
    private static void status(Context c,String source,String state,String message,int count,boolean success){
        try{JSONObject s=new JSONObject(prefs(c).getString("status-"+source,"{}")).put("state",state).put("message",message).put("items",count);
            if(success)s.put("lastSuccess",System.currentTimeMillis()).put("authenticated",true);
            prefs(c).edit().putString("status-"+source,s.toString()).apply();broadcast(c);
        }catch(Exception ignored){}
    }
    static Future<?> sync(Context context,String source,JSONObject captured,Done done){
        return sync(context,source,captured,done,null,0);
    }
    static void fromChaoxingPage(Context c,String html,JSONObject captured,Done done){
        sync(c,"chaoxing",captured,done,html,System.currentTimeMillis());
    }
    private static synchronized Future<?> sync(Context context,String source,JSONObject captured,Done done,String html,long readAt){
        if(!Consent.has(context,"campus"))return null;
        
        Context c=context.getApplicationContext();if(busy){if(done!=null)done.done("已有同步在进行，请稍后查看状态。");return null;}
        if(source!=null&&!valid(source)){if(done!=null)done.done("未知校园来源。");return null;}
        busy=true;
        final String[] message={"本轮检查已完成。"};
        FutureTask<Void> task=new FutureTask<Void>(()->{
            try{
                if(source!=null)message[0]=read(c,source,captured,html,readAt);
                else {
                    TodoConnections.sync(c,null,null,false);
                    for(String s:SOURCES){if(Thread.currentThread().isInterrupted())break;if(prefs(c).getBoolean("enabled-"+s,false))message[0]=read(c,s,null,null,0);}
                }
            }catch(Exception ignored){message[0]="这次检查未完成，原有记录已保留。";}return null;
        }){@Override protected void done(){synchronized(CampusSync.class){busy=false;}if(done!=null)done.done(isCancelled()?"本轮同步已停止。":message[0]);}};
        WORKER.execute(task);return task;
    }
    private static String read(Context c,String source,JSONObject captured,String html,long readAt){
        if(!Consent.has(c,"campus"))return "已暂停";
        
        long generation=prefs(c).getLong("generation-"+source,0);
        status(c,source,"reading","正在核对登录与读取数据…",0,false);
        prefs(c).edit().putLong("attempt-"+source,System.currentTimeMillis()).apply();
        try{
            SecureStore secure=new SecureStore(c);
            String stored=captured==null?secure.get("campus-"+source):captured.toString();
            if(stored.isEmpty())throw new IllegalStateException("请先打开对应的官方页面登录。");
            JSONObject settings=term(c);
            CampusHttp client=new CampusHttp(new JSONObject(stored),message->status(c,source,"reading",message,0,false));
            CampusData.Batch batch=html==null?client.read(source,settings):ChaoxingData.fromListHtml(html,client,readAt);
            SharedPreferences data=ReminderScheduler.data(c);
            synchronized(CampusSync.class){
              if(Thread.currentThread().isInterrupted()||generation!=prefs(c).getLong("generation-"+source,0))return "已停止这次读取，原有记录已保留。";
              synchronized(data){
                String raw=data.getString("records","");if(raw.isEmpty())throw new IllegalStateException("请先进入一次主页，再读取校园数据。");
                if((source.equals("courses")||source.equals("exams"))&&!settings.toString().equals(term(c).toString()))throw new IllegalStateException("教学周设置刚有变化，请重新读取。");
                JSONObject next=CampusData.merge(new JSONObject(raw),batch,settings,System.currentTimeMillis());
                if(!data.edit().putString("records",next.toString()).commit())throw new IllegalStateException("这次未保存成功，原有数据已保留。");
              }
              secure.put("campus-"+source,client.session().toString());
              prefs(c).edit().putBoolean("enabled-"+source,true).apply();
            }
            String note=source.equals("courses")?batch.courseSummary():"读取成功，返回 "+batch.count()+" 项。";
            if(batch.count()==0&&!source.equals("courses"))note+="已有记录暂保留。";
            if(source.equals("courses")&&!(batch.term==null?settings:batch.term).optBoolean("confirmed",false))note+="请先确认教学周，才能判断明天是否有早八。";
            if(source.equals("venues")){
                int complete=0,missing=0;
                for(int j=0;j<batch.events.length();j++){
                    JSONObject e=batch.events.getJSONObject(j);
                    if("cancelled".equals(e.optString("status")))continue;
                    if(e.optBoolean("venueIncomplete"))missing++;
                    else if(ImportReview.exact(e)&&java.time.Instant.parse(e.getString("endsAt")).toEpochMilli()>=System.currentTimeMillis())complete++;
                }
                note="读取成功，近期有 "+complete+" 条预约已取得项目和时段。";
                if(complete>0)note+="请在待办核对后保存。";
                if(batch.events.length()==0)note+="列表为空，已保留原有记录。";
                if(missing>0)batch.partial=true;
            }
            if(source.equals("exams"))note+="请在待办核对考试名称和起止时间，确认后提前一周提醒。";
            if(source.equals("chaoxing"))note+="请在待办核对作业名称和完整截止时间。";
            if(!batch.warnings.isEmpty())note+=" "+String.join("；",batch.warnings.subList(0,Math.min(3,batch.warnings.size())));
            synchronized(CampusSync.class){if(generation!=prefs(c).getLong("generation-"+source,0))return "已停止同步，导入记录保留。";status(c,source,batch.partial?"partial":"ready",note,batch.count(),true);}
            changed(c);scheduleJob(c);return note;
        }catch(Exception error){
            String detail=error.getMessage();String message=detail!=null&&detail.matches("(?s).*[\\u4e00-\\u9fff].*")?detail:"连接暂未完成，请检查网络并在官方页面重新登录。原有数据已保留。";
            if(generation==prefs(c).getLong("generation-"+source,0))status(c,source,"error",message,0,false);return message;
        }
    }
    static String fromPage(Context c,String source,JSONObject payload,JSONObject captured,JSONObject settings){
        try{
            JSONObject verified=CampusData.object(payload.toString());
            CampusData.Batch batch=verified.optBoolean("_study")?StudyAtSjtu.parse(source,verified,settings):source.equals("courses")?CampusData.courses(verified,settings):CampusData.exams(verified.getJSONArray("items"),settings);
            batch.partial|=verified.optBoolean("partial",false);
            synchronized(CampusSync.class){
                SharedPreferences data=ReminderScheduler.data(c);synchronized(data){
                    if(!settings.toString().equals(term(c).toString()))throw new IllegalStateException("教学周设置刚有变化，请重新读取。");
                    String raw=data.getString("records","");if(raw.isEmpty())throw new IllegalStateException("请先进入一次主页。");
                    if(!data.edit().putString("records",CampusData.merge(new JSONObject(raw),batch,settings,System.currentTimeMillis()).toString()).commit())throw new IllegalStateException("这次没有保存成功，请重试。");
                }
                new SecureStore(c).put("campus-"+source,captured.toString());prefs(c).edit().putBoolean("enabled-"+source,true).putLong("attempt-"+source,System.currentTimeMillis()).apply();
                String note=source.equals("courses")?batch.courseSummary():"读取成功，官方页面返回 "+batch.count()+" 项。";
                if(batch.count()==0&&!source.equals("courses"))note+="已有记录保留。";
                if(source.equals("courses")&&!(batch.term==null?settings:batch.term).optBoolean("confirmed"))note+="请确认教学第1周周一后补全具体日期。";
                else if(source.equals("courses")&&batch.term!=null)note+="日期使用学校实际教学周校历。";
                if(source.equals("exams"))note+="请在待办核对考试名称和起止时间，确认后提前一周提醒。";
                status(c,source,batch.partial?"partial":"ready",note,batch.count(),true);changed(c);scheduleJob(c);return note;
            }
        }catch(Exception failure){String msg=failure.getMessage();String note=msg!=null&&msg.matches("(?s).*[\\u4e00-\\u9fff].*")?msg:"本次导入没有完成，已有记录保留。";status(c,source,"error",note,0,false);return note;}
    }
    static synchronized void stop(Context c,String source){
        prefs(c).edit().putLong("generation-"+source,prefs(c).getLong("generation-"+source,0)+1).putBoolean("enabled-"+source,false).apply();
        new SecureStore(c).remove("campus-"+source);status(c,source,"stopped","已停止自动同步，导入记录保留。",0,false);
    }
    static void auto(Context c){
        if(!Consent.has(c,"campus"))return;
        
        long now=System.currentTimeMillis();boolean due=false;
        for(String s:SOURCES)if(prefs(c).getBoolean("enabled-"+s,false)&&now-prefs(c).getLong("attempt-"+s,0)>15*60_000L)due=true;
        if(due)sync(c,null,null,null);scheduleJob(c);
    }
    static boolean migrate(Context c){
        SharedPreferences data=ReminderScheduler.data(c);synchronized(data){try{
            String raw=data.getString("records","");if(raw.isEmpty())return false;JSONObject root=new JSONObject(raw);
            boolean changed=EarlyClasses.normalize(root);changed=ImportReview.normalize(root)||changed;
            if(changed){root.put("updatedAt",java.time.Instant.now().toString());if(!data.edit().putString("records",root.toString()).commit())return false;}
            if(!prefs(c).getBoolean("full-course-170",false))prefs(c).edit().putBoolean("full-course-170",true).putLong("attempt-courses",0).apply();
            if(!prefs(c).getBoolean("cx-deadline-166",false))prefs(c).edit().putBoolean("cx-deadline-166",true).putLong("attempt-chaoxing",0).apply();
            if(!prefs(c).getBoolean("venue-detail-165",false))prefs(c).edit().putBoolean("venue-detail-165",true).putLong("attempt-venues",0).apply();
            return changed;
        }catch(Exception ignored){return false;}}
    }
    static void changed(Context c){ReminderScheduler.reschedule(c);AgendaWidget.updateAll(c);broadcast(c);}
    private static void broadcast(Context c){c.sendBroadcast(new Intent(ACTION).setPackage(c.getPackageName()));}
    static void scheduleJob(Context c){
        if(!Consent.has(c,"campus"))return;
        
        JobScheduler jobs=(JobScheduler)c.getSystemService(Context.JOB_SCHEDULER_SERVICE);if(jobs==null)return;
        if(!prefs(c).getBoolean("background",false)){jobs.cancel(16001);return;}
        if(jobs.getPendingJob(16001)!=null)return;
        jobs.schedule(new JobInfo.Builder(16001,new ComponentName(c,CampusSyncJob.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true).setRequiresBatteryNotLow(true).setPeriodic(60*60_000L,15*60_000L).build());
    }
}
