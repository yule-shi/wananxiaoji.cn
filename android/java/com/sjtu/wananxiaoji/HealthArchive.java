package com.sjtu.wananxiaoji;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.widget.*;
import java.time.*;
import java.util.concurrent.*;
import org.json.*;

/** Separate encrypted archive. Never included in the ordinary records or cloud payload. */
final class HealthArchive {
    static final ExecutorService executor=Executors.newSingleThreadExecutor();
    static final int JOB=17242;
    static final String NAME="local-health-v1";
    static volatile String progress="";
    static SharedPreferences prefs(Context c){return c.getSharedPreferences(NAME,Context.MODE_PRIVATE);}
    static synchronized JSONObject read(Context c)throws Exception{
        String s=new SecureStore(c).get(NAME);return s.isEmpty()?new JSONObject():new JSONObject(s);
    }
    static synchronized void stop(Context c){
        prefs(c).edit().putBoolean("shareActivity",false).putBoolean("enabled",false).putLong("generation",prefs(c).getLong("generation",0)+1).apply();
        schedule(c);
    }
    static void schedule(Context c){
        if(!Consent.has(c,"history")||!Consent.has(c,"mi"))return;
        
        JobScheduler jobs=c.getSystemService(JobScheduler.class);
        if(!prefs(c).getBoolean("enabled",false)){jobs.cancel(JOB);return;}
        if(jobs.getPendingJob(JOB)==null)jobs.schedule(new JobInfo.Builder(JOB,new ComponentName(c,HealthJob.class))
             .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(12*3600000L).setPersisted(true).build());
    }
    static void start(Context c,boolean manual){
        if(!Consent.has(c,"history")||!Consent.has(c,"mi"))return;
        
        Context app=c.getApplicationContext();
        if(prefs(app).getBoolean("enabled",false))executor.execute(()->sync(app,manual));
    }
    static boolean valid(SharedPreferences p,long gen){
        return p.getBoolean("enabled",false)&&p.getLong("generation",0)==gen&&!Thread.currentThread().isInterrupted();
    }
    static void sync(Context c,boolean manual){
        if(!Consent.has(c,"history")||!Consent.has(c,"mi"))return;
        
        SharedPreferences p=prefs(c);long gen=p.getLong("generation",0),now=System.currentTimeMillis();
        if(!valid(p,gen)||(!manual&&now-p.getLong("last",0)<4*3600000L))return;
        p.edit().putLong("last",now).apply();
        SecureStore secure=new SecureStore(c);
        try{
            JSONObject session=new JSONObject(secure.get("xiaomi"));
            if(!p.getString("owner","").equals(CampusData.id(session.getString("user"))))throw new IllegalStateException();
            LocalDate today=LocalDate.now(HealthLog.Z),start=LocalDate.parse(p.getString("since",today.minusYears(1).toString()));
            int errors=0;
            for(int i=0;i<HealthLog.SOURCES.length;i++){
                String k=HealthLog.SOURCES[i];if(!p.getBoolean(k,false))continue;
                if(!valid(p,gen))return;
                progress="正在读取"+HealthLog.LABELS[i];
                try{
                    LocalDate cursor=LocalDate.parse(p.getString("cursor-"+k,today.toString()));
                    if(cursor.isAfter(today))cursor=today;
                    LocalDate left=cursor.minusDays(27);if(left.isBefore(start))left=start;
                    LocalDate recent=today.minusDays(6);if(recent.isBefore(start))recent=start;
                    // Re-read recent dates for changes and move one older window per sync.
                    if(!cursor.equals(today))update(c,p,gen,session,k,recent,today);
                    if(!cursor.isBefore(start)&&valid(p,gen)){
                        update(c,p,gen,session,k,left,cursor);
                        if(valid(p,gen))p.edit().putString("cursor-"+k,left.minusDays(1).toString()).apply();
                    }
                    if(valid(p,gen))p.edit().remove("error-"+k).apply();
                }catch(XiaomiWire.LoginExpired e){throw e;}
                catch(Exception e){errors++;if(valid(p,gen))p.edit().putBoolean("error-"+k,true).apply();}
            }
            if(valid(p,gen))p.edit().putString("status",errors==0?"本轮检查完成，记录天数见下方。":errors+" 项读取未完成，已保留原记录。").apply();
        }catch(Exception e){if(valid(p,gen))p.edit().putString("status","请检查小米登录状态，原记录已保留。").apply();}
        finally{progress="";}
    }
    private static void update(Context c,SharedPreferences p,long gen,JSONObject session,String key,LocalDate from,LocalDate to)throws Exception{
        JSONArray rows=XiaomiWire.history(session,key,from,to);
        synchronized(HealthArchive.class){
            if(!valid(p,gen))return;
            JSONObject days=read(c);
            if(HealthLog.merge(days,key,rows,from,to)>0)new SecureStore(c).put(NAME,days.toString());
        }
    }
    static void message(Activity a,String msg){Toast.makeText(a,msg,Toast.LENGTH_LONG).show();}
    static TextView line(LinearLayout box,String s){
        TextView t=new TextView(box.getContext());t.setText(s);t.setPadding(0,12,0,12);t.setTextSize(14);box.addView(t);return t;
    }
    static void show(Activity a){
        if(!Consent.ask(a,"history",()->show(a)))return;
        
        try{panel(a,read(a));}catch(Exception e){message(a,"本机记录暂时无法打开，已保留原文件。");}
    }
    static void panel(Activity a,JSONObject days)throws Exception{
        SharedPreferences p=prefs(a);LocalDate today=LocalDate.now(HealthLog.Z);
        ScrollView scroll=new ScrollView(a);LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);scroll.addView(box);
        int pad=(int)(20*a.getResources().getDisplayMetrics().density);box.setPadding(pad,0,pad,0);
        line(box,"新增原始记录在本机加密保存，不随备份上传。默认不向 DeepSeek 发送新增内容。原来的睡眠同步和建议设置不变。");
        TextView status=line(box,progress.isEmpty()?p.getString("status","先连接小米睡眠，再选择要读取的项目。"):progress);
        status.setTextColor(0xff315c41);
        line(box,"实验同步 · 选中睡眠历史才能进行配对分析。每轮向前补读最多 28 天，逐步回溯到指定日期。返回应用和系统允许的后台时段会尝试更新。0 天表示还没有可用记录。");
        EditText since=new EditText(a);since.setSingleLine();since.setHint("起始日期 YYYY-MM-DD");
        line(box,"从这一天开始回溯");
        since.setText(p.getString("since",today.minusYears(1).toString()));box.addView(since);
        CheckBox[] checks=new CheckBox[HealthLog.SOURCES.length];
        for(int i=0;i<checks.length;i++){
            String key=HealthLog.SOURCES[i];CheckBox b=new CheckBox(a);checks[i]=b;
            String cursor=p.getString("cursor-"+key,"");
            String hint=p.getBoolean("error-"+key,false)?" · 未读全":cursor.isEmpty()?"":LocalDate.parse(cursor).isBefore(LocalDate.parse(p.getString("since",today.toString())))?" · 已查至起始日":" · 已查到 "+LocalDate.parse(cursor).plusDays(1);
            b.setText(HealthLog.LABELS[i]+" · "+HealthLog.count(days,key)+" 天"+hint);
            b.setChecked(p.getBoolean("enabled",false)&&p.getBoolean(key,false));box.addView(b);
        }
        line(box,"已识别明确千卡单位的饮食记录 "+HealthLog.count(days,"loggedKcal")+" 天，另有补记 "+HealthLog.count(days,"intake")+" 天。明确的经期或非经期标记 "+HealthLog.count(days,"period")+" 天。仅有记录日期时不推算摄入量或经期。");
        CheckBox share=new CheckBox(a);share.setText("允许周回顾把活动与睡眠的分组对照发给 DeepSeek");share.setChecked(p.getBoolean("shareActivity",false));box.addView(share);
        line(box,"需先开启主动建议。仅含步数、活动次数和时长与睡眠的分组统计，不含每日明细、体重、饮食、经期、心率或日期。");
        Button preview=new Button(a);preview.setText("预览可分享的统计");box.addView(preview);
        preview.setOnClickListener(v->{
            JSONArray lines=HealthLog.weekly(days);
            new AlertDialog.Builder(a).setTitle("统计预览 · 未发送").setMessage(lines.length()==0?"没有足够的配对记录，目前不发送新增统计。":lines.toString()).setPositiveButton("关闭",null).show();
        });
        line(box,"长期观察").setTextColor(0xff315c41);
        line(box,HealthLog.summary(days));
        line(box,"至少 28 对记录才比较当天记录与当晚睡眠，取两端各三分之一，缺失值不算零。体重按记录日单独汇总。差异只用于观察，不能说明原因。");
        Button manual=new Button(a);manual.setText("补记或粘贴多天数据");box.addView(manual);
        Button clear=new Button(a);clear.setText("清空本机长期记录并停止读取");box.addView(clear);
        AlertDialog dlg=new AlertDialog.Builder(a).setTitle("长期健康记录").setView(scroll)
            .setPositiveButton("保存并读取",null).setNeutralButton("刷新显示",null).setNegativeButton("关闭",null).create();
        dlg.show();
        dlg.getButton(-3).setOnClickListener(v->{
            boolean dirty=share.isChecked()!=p.getBoolean("shareActivity",false)||!since.getText().toString().equals(p.getString("since",today.minusYears(1).toString()));
            for(int n=0;n<checks.length;n++)dirty|=checks[n].isChecked()!=(p.getBoolean("enabled",false)&&p.getBoolean(HealthLog.SOURCES[n],false));
            if(dirty){message(a,"选项已修改，请先保存。");return;}
            dlg.dismiss();show(a);
        });
        manual.setOnClickListener(v->{dlg.dismiss();supplement(a);});
        clear.setOnClickListener(v->new AlertDialog.Builder(a).setTitle("清空长期健康记录？")
            .setMessage("仅删除这里的新增记录。原睡眠日历和小米云数据保留。").setPositiveButton("清空",(d,n)->{
                synchronized(HealthArchive.class){
                    stop(a);long gen=p.getLong("generation",0);
                    new SecureStore(a).remove(NAME);p.edit().clear().putLong("generation",gen).apply();
                    SupportJob.prefs(a).edit().remove("week-copy").remove("week-at").apply();
                }
                dlg.dismiss();show(a);
            }).setNegativeButton("取消",null).show());
        dlg.getButton(-1).setOnClickListener(v->{
            boolean any=false;for(CheckBox b:checks)any|=b.isChecked();
            if(!any){stop(a);p.edit().putString("status","长期读取已停止。").apply();dlg.dismiss();message(a,"已停止长期读取，原记录保留。");return;}
            LocalDate begin;
            try{begin=LocalDate.parse(since.getText().toString().trim());if(begin.getYear()<2010||begin.isAfter(today))throw new Exception();}
            catch(Exception e){since.setError("请填写 2010 年至今天的日期，例如 2026-01-01");return;}
            try{
                String owner=CampusData.id(new JSONObject(new SecureStore(a).get("xiaomi")).getString("user"));
                if(!owner.equals(p.getString("owner",owner))){message(a,"小米账号已切换，请先处理原账号的长期记录。");return;}
                synchronized(HealthArchive.class){
                    SharedPreferences.Editor edit=p.edit().putBoolean("shareActivity",share.isChecked()).putString("owner",owner).putBoolean("enabled",true)
                        .putLong("generation",p.getLong("generation",0)+1).putString("since",begin.toString());
                    for(int i=0;i<checks.length;i++){
                        String k=HealthLog.SOURCES[i];edit.putBoolean(k,checks[i].isChecked());
                        if(!begin.toString().equals(p.getString("since",""))||!p.getBoolean(k,false))edit.remove("cursor-"+k);
                    }
                    edit.apply();
                }
                schedule(a);start(a,true);dlg.dismiss();message(a,"已开始读取，稍后回这里查看各项天数。");
            }catch(Exception e){message(a,"请先在设置中连接小米睡眠。");}
        });
    }
    static void supplement(Activity a){
        EditText input=new EditText(a);input.setMinLines(4);input.setMaxLines(9);input.setHint("日期 项目 数值");
        AlertDialog d=new AlertDialog.Builder(a).setTitle("补充每日记录").setMessage("每行一项，重复日期和项目会更新。饮食为全天千卡，经期 1 表示是、0 表示否。没有记录的日期请留空。\n\n2026-12-01 饮食 2000\n2026-12-01 经期 1\n2026-12-01 运动 30\n\n也支持体重（千克）、步数。").setView(input)
            .setPositiveButton("保存",null).setNegativeButton("取消",null).create();d.show();
        d.getButton(-1).setOnClickListener(v->{
            try{synchronized(HealthArchive.class){
                JSONObject days=read(a);HealthLog.supplement(days,input.getText().toString(),LocalDate.now(HealthLog.Z));
                new SecureStore(a).put(NAME,days.toString());
            }d.dismiss();show(a);}catch(Exception e){input.setError("未保存，请检查每行日期、项目和数值");}
        });
    }
}
