package com.sjtu.wananxiaoji;

import android.Manifest;
import android.app.*;
import android.appwidget.AppWidgetManager;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.*;
import org.json.JSONObject;

final class SystemFeatures {
    private final MainActivity activity;
    SystemFeatures(MainActivity activity){this.activity=activity;}
    void show(){
        new AlertDialog.Builder(activity).setTitle("晚安小记 · 1.8.0-cn")
                .setItems(new String[]{"通知与提醒","添加日程小部件","小米睡眠自动同步","云端同步与换机","应用与后台设置","校园连接：早八／考试／预约／学习通","待办来源 · Canvas、日历、笔记","主动建议 · DeepSeek","使用条款与隐私"},(d,n)->{
                    if(n==0)reminders();if(n==1)pinWidget();if(n==2)activity.openXiaomi();if(n==3)activity.openCloud();if(n==4)appSettings();if(n==5)new CampusConnections(activity).show();if(n==6)new TodoConnections(activity).show();if(n==7)new SupportSettings(activity).show();if(n==8)PrivacyGate.settings(activity);
                }).setNegativeButton("关闭",null).show();
    }
    private void launch(Intent intent){
        try{activity.startActivity(intent);}catch(RuntimeException error){Toast.makeText(activity,"这台系统没有提供此入口，可从应用信息中打开。",Toast.LENGTH_LONG).show();}
    }
    void appSettings(){launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+activity.getPackageName())));}
    void requestNotifications(){
        if(Build.VERSION.SDK_INT>=33&&activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
            activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},150);
        else launch(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,activity.getPackageName()));
    }
    private void exactSettings(){
        if(Build.VERSION.SDK_INT>=31)launch(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+activity.getPackageName())));
    }
    private TextView text(LinearLayout parent,String label,int size){
        TextView t=new TextView(activity);t.setText(label);t.setTextSize(size);t.setPadding(0,10,0,8);parent.addView(t);return t;
    }
    private CheckBox check(LinearLayout parent,String label,boolean value){
        CheckBox check=new CheckBox(activity);check.setText(label);check.setChecked(value);parent.addView(check);return check;
    }
    private void button(LinearLayout parent,String label,Runnable click){
        Button b=new Button(activity);b.setText(label);b.setAllCaps(false);b.setOnClickListener(v->click.run());parent.addView(b);
    }
    void reminders(){
        JSONObject opt=ReminderScheduler.options(activity),profile=new JSONObject();
        try{profile=new JSONObject(ReminderScheduler.data(activity).getString("records","{}")).optJSONObject("profile");}catch(Exception ignored){}
        if(profile==null)profile=new JSONObject();
        LinearLayout box=new LinearLayout(activity);box.setOrientation(LinearLayout.VERTICAL);int pad=Math.round(20*activity.getResources().getDisplayMetrics().density);box.setPadding(pad,0,pad,pad);
        text(box,"通知："+(ReminderScheduler.permitted(activity)?"系统已允许":"尚未允许")+"\n时间精度："+(ReminderScheduler.exact(activity)?"可准时提醒":"未获准时提醒权限，可能延后"),14);
        button(box,"允许通知／查看系统通知设置",this::requestNotifications);
        if(Build.VERSION.SDK_INT>=31)button(box,"允许准时提醒",this::exactSettings);
        text(box,"睡前提醒",16);
        CheckBox sleep=check(box,"收拾上床时提醒（"+profile.optString("windDownTime","23:00")+"）",opt.optBoolean("sleepEnabled",false));
        CheckBox bedtime=check(box,"到休息时间再次提醒（"+profile.optString("targetBedtime","23:30")+"）",opt.optBoolean("bedtimeEnabled",false));
        CheckBox early=check(box,"明天有早八时，在睡前通知中提示",opt.optBoolean("earlyClassEnabled",true));
        text(box,"时间沿用 App 偏好设置；修改后会重新安排。",12);
        text(box,"日程提醒",16);
        CheckBox ddl=check(box,"为未完成日程开启通知",opt.optBoolean("ddlEnabled",false));
        CheckBox due=check(box,"到点提醒",opt.optBoolean("atDue",true));
        CheckBox before=check(box,"提前提醒",opt.optBoolean("beforeDue",true));
        CheckBox campus=check(box,"同时提醒导入的考试和已确认预约（按开始时间）",opt.optBoolean("campusEnabled",false));
        CheckBox examWeek=check(box,"考试提前一周提醒（按考试开始时间）",opt.optBoolean("examWeekEnabled",true));
        text(box,"导入的考试、学习通作业和预约需先核对名称、完整日期与时间；未核对的记录不发提醒。",12);
        int[] minutes={5,15,30,60,1440};String[] labels={"提前 5 分钟","提前 15 分钟","提前 30 分钟","提前 1 小时","提前 1 天"};
        Spinner lead=new Spinner(activity);lead.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,labels));
        int selected=1;for(int i=0;i<minutes.length;i++)if(minutes[i]==opt.optInt("leadMinutes",15))selected=i;lead.setSelection(selected);box.addView(lead);
        text(box,"提示方式",16);
        CheckBox sound=check(box,"声音",opt.optBoolean("sound",true)),vibrate=check(box,"振动",opt.optBoolean("vibrate",true));
        text(box,"通知栏和锁屏显示由系统通知设置控制，声音和振动也会遵循静音／勿扰设置。设置好后无需一直打开 App。",12);
        text(box,"测试通知使用上一次保存的声音、振动设置。",12);
        button(box,"立即发送测试通知",()->{
            if(!ReminderScheduler.permitted(activity)){requestNotifications();return;}
            ReminderScheduler.notify(activity,new ReminderPlan.Entry("manual-test:"+System.currentTimeMillis(),"winddown","晚安小记测试通知","能看到这条消息，就说明当前通知通道可用。","tonight",System.currentTimeMillis()));
        });
        button(box,"30 秒后测试（可回桌面等待）",()->{
            if(!ReminderScheduler.permitted(activity)){requestNotifications();return;}
            ReminderScheduler.testAfter30Seconds(activity);Toast.makeText(activity,ReminderScheduler.exact(activity)?"测试已安排，可返回桌面等待。":"测试已安排；未授权准时提醒，可能延后。",Toast.LENGTH_LONG).show();
        });
        text(box,"小米手机若限制后台，请在应用信息中允许自启动，并检查省电策略。系统强行停止 App 后，需要重新打开才能恢复提醒。",12);
        button(box,"打开应用与后台设置",this::appSettings);
        ScrollView scroll=new ScrollView(activity);scroll.addView(box);
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("通知与提醒").setView(scroll).setPositiveButton("保存",null).setNegativeButton("取消",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if((ddl.isChecked()||campus.isChecked())&&!due.isChecked()&&!before.isChecked()){Toast.makeText(activity,"请选到点提醒或提前提醒。",Toast.LENGTH_SHORT).show();return;}
            try{
                JSONObject next=new JSONObject().put("sleepEnabled",sleep.isChecked()).put("bedtimeEnabled",bedtime.isChecked())
                        .put("ddlEnabled",ddl.isChecked()).put("atDue",due.isChecked()).put("beforeDue",before.isChecked())
                        .put("leadMinutes",minutes[lead.getSelectedItemPosition()]).put("sound",sound.isChecked()).put("vibrate",vibrate.isChecked());
                next.put("campusEnabled",campus.isChecked()).put("earlyClassEnabled",early.isChecked()).put("examWeekEnabled",examWeek.isChecked());
                if(!ReminderScheduler.preferences(activity).edit().putString("options",next.toString()).commit())throw new IllegalStateException();
                activity.recordsChanged();dialog.dismiss();
                if((sleep.isChecked()||bedtime.isChecked()||ddl.isChecked()||campus.isChecked()||examWeek.isChecked())&&!ReminderScheduler.permitted(activity))requestNotifications();
                else Toast.makeText(activity,"提醒设置已保存。",Toast.LENGTH_SHORT).show();
            }catch(Exception error){Toast.makeText(activity,"这次没有保存，请重试。",Toast.LENGTH_SHORT).show();}
        }));dialog.show();
    }
    void pinWidget(){
        AppWidgetManager manager=AppWidgetManager.getInstance(activity);
        ComponentName provider=new ComponentName(activity,AgendaWidget.class);
        int count=manager.getAppWidgetIds(provider).length;
        if(count>0)AgendaWidget.updateAll(activity);
        boolean requested=false;
        if(count==0)try{
            PendingIntent callback=PendingIntent.getBroadcast(activity,167,
                new Intent(activity,AgendaWidget.class).setAction(AgendaWidget.PINNED),
                PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            requested=manager.isRequestPinAppWidgetSupported()&&manager.requestPinAppWidget(provider,null,callback);
        }catch(RuntimeException ignored){}
        String manual="\n\n没出现弹窗？在桌面留出 4 × 2 空间，双指捏合 → 添加小部件 → 搜索 → 安卓小部件，找到「晚安小记·日程」并拖到桌面。";
        String waiting=requested?"已请求添加，尚未检测到日程小部件。":"暂未检测到小部件，请手动添加。";
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("日程小部件")
            .setMessage((count>0?"检测到 "+count+" 个小部件，已刷新。":waiting)+manual)
            .setNeutralButton("重新检测",null).setPositiveButton("关闭",null).show();
        Runnable check=()->{
            int n=manager.getAppWidgetIds(provider).length;
            if(n>0)AgendaWidget.updateAll(activity);
            dialog.setMessage(n>0?"检测到 "+n+" 个日程小部件，已刷新。点圆圈完成，点右上角添加，点标题进入待办。":"尚未检测到日程小部件。"+manual);
        };
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->check.run());
        if(requested)dialog.getButton(AlertDialog.BUTTON_NEUTRAL).postDelayed(()->{if(dialog.isShowing()&&!activity.isDestroyed())check.run();},4500);
    }
}
