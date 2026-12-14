package com.sjtu.wananxiaoji;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import org.json.*;
import java.time.ZoneId;
import java.util.*;
import com.sjtu.wananxiaoji.cn.R;

final class ReminderScheduler {
    static SharedPreferences data(Context c){return c.getSharedPreferences("wanan-state",Context.MODE_PRIVATE);}
    static SharedPreferences preferences(Context c){return c.getSharedPreferences("wanan-reminders",Context.MODE_PRIVATE);}
    static JSONObject options(Context c){try{return new JSONObject(preferences(c).getString("options","{}"));}catch(Exception ignored){return new JSONObject();}}
    static boolean permitted(Context c){
        NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm!=null&&nm.areNotificationsEnabled()&&(Build.VERSION.SDK_INT<33||c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED);
    }
    static boolean exact(Context c){
        AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        return am!=null&&(Build.VERSION.SDK_INT<31||am.canScheduleExactAlarms());
    }
    private static PendingIntent alarm(Context c,String key){
        Intent i=new Intent(c,ReminderReceiver.class).setAction("com.sjtu.wananxiaoji.REMIND")
                .setData(new Uri.Builder().scheme("wanan").authority("reminder").appendPath(key).build()).putExtra("key",key);
        return PendingIntent.getBroadcast(c,0,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    static synchronized void reschedule(Context c){
        AlarmManager manager=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);if(manager==null)return;
        SharedPreferences prefs=preferences(c);
        for(String key:new HashSet<>(prefs.getStringSet("scheduled",Collections.emptySet())))manager.cancel(alarm(c,key));
        Set<String> scheduled=new HashSet<>();
        if(Consent.ok(c)&&permitted(c)){
            List<ReminderPlan.Entry> queue=new ArrayList<>(ReminderPlan.build(data(c).getString("records",""),options(c),System.currentTimeMillis(),ZoneId.systemDefault(),0));
            boolean replace=SupportJob.enabled(c)&&SupportJob.prefs(c).getBoolean("night",true);
            if(replace)queue.removeIf(e->"winddown".equals(e.kind));
            queue.addAll(SupportJob.alarms(c,System.currentTimeMillis()));
            for(ReminderPlan.Entry e:queue){
                try{set(manager,c,e.at,alarm(c,e.key));scheduled.add(e.key);}catch(RuntimeException ignored){}
            }
        }
        prefs.edit().putStringSet("scheduled",scheduled).apply();
    }
    private static void set(AlarmManager manager,Context c,long at,PendingIntent intent){
        if(exact(c)){
            try{manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,intent);return;}catch(SecurityException ignored){}
        }
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,intent);
    }
    static void testAfter30Seconds(Context c){
        if(!permitted(c))return;
        long at=System.currentTimeMillis()+30_000;
        preferences(c).edit().putLong("test-at",at).apply();
        AlarmManager am=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        if(am!=null)set(am,c,at,alarm(c,"test"));
    }
    static void receive(Context c,String key){
        long now=System.currentTimeMillis();
        if(key.startsWith("support:")){SupportJob.receive(c,key);reschedule(c);return;}
        if("test".equals(key)){
            long at=preferences(c).getLong("test-at",0);
            if(at>0&&now>=at-3000&&now<at+86_400_000L){
                preferences(c).edit().remove("test-at").apply();
                notify(c,new ReminderPlan.Entry("test:"+at,"winddown","晚安小记测试通知","后台提醒测试已送达。","tonight",at));
            }
            return;
        }
        for(ReminderPlan.Entry e:ReminderPlan.build(data(c).getString("records",""),options(c),now,ZoneId.systemDefault(),86_400_000L)){
            if(!e.key.equals(key)||e.at>now+3000)continue;
            Set<String> delivered=new HashSet<>(preferences(c).getStringSet("delivered",Collections.emptySet()));
            if(!delivered.contains(key)&&permitted(c)){
                notify(c,e);delivered.add(key);
                if(delivered.size()>500){delivered.clear();delivered.add(key);}
                preferences(c).edit().putStringSet("delivered",delivered).apply();
            }
            break;
        }
        reschedule(c);AgendaWidget.updateAll(c);
    }
    static void notify(Context c,ReminderPlan.Entry entry){
        if(!Consent.ok(c))return;
        
        if(!permitted(c))return;
        JSONObject opt=options(c);boolean sound=opt.optBoolean("sound",true),vibrate=opt.optBoolean("vibrate",true);
        String group=entry.kind.equals("ddl")?"ddl":"sleep";
        String id="wanan-"+group+"-"+(sound?"s":"q")+(vibrate?"v":"n");
        NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel channel=new NotificationChannel(id,group.equals("ddl")?"日程提醒":"睡眠与主动建议",NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription((sound?"有声音":"无声音")+" · "+(vibrate?"振动":"无振动"));
        channel.enableVibration(vibrate);channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        channel.setSound(sound?RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION):null,
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        nm.createNotificationChannel(channel);
        Intent open=new Intent(c,MainActivity.class).setAction("com.sjtu.wananxiaoji.OPEN")
                .setData(new Uri.Builder().scheme("wanan").authority("open").appendPath(entry.page).build())
                .putExtra("open-page",entry.page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent click=PendingIntent.getActivity(c,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification publicVersion=new Notification.Builder(c,id).setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("晚安小记").setContentText("有一条"+(group.equals("ddl")?"日程":"生活")+"提醒").build();
        Notification notification=new Notification.Builder(c,id).setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(entry.title).setContentText(entry.body).setStyle(new Notification.BigTextStyle().bigText(entry.body))
                .setCategory(Notification.CATEGORY_REMINDER).setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(publicVersion)
                .setAutoCancel(true).setContentIntent(click).setShowWhen(true).setWhen(entry.at).build();
        try{nm.notify(entry.key,1,notification);}catch(SecurityException ignored){}
    }
}
