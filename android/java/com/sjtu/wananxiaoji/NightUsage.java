package com.sjtu.wananxiaoji;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Process;
import android.os.SystemClock;
import android.provider.Settings;
import android.widget.Toast;
import org.json.JSONObject;
final class NightUsage {
    static boolean granted(Context c){
        if(!Consent.has(c,"screen"))return false;
        
        if(Build.VERSION.SDK_INT<28)return false;
        try{
            AppOpsManager ops=c.getSystemService(AppOpsManager.class);
            return ops!=null && ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),c.getPackageName())==AppOpsManager.MODE_ALLOWED;
        }catch(RuntimeException e){return false;}
    }
    static void settings(Context c){
        if(Build.VERSION.SDK_INT<28){Toast.makeText(c,"需要 Android 9 或更高版本",Toast.LENGTH_SHORT).show();return;}
        Intent i=new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
        try{c.startActivity(i.setData(Uri.parse("package:"+c.getPackageName())));}
        catch(RuntimeException ex){
            try{c.startActivity(i.setData(null));}
            catch(RuntimeException e){Toast.makeText(c,"请在系统设置搜索「使用情况访问权限」",Toast.LENGTH_LONG).show();}
        }
    }
    // Only aggregate device state transitions. Never inspect app/package names.
    static int check(Context c,String raw,long start,long end){
        long now=System.currentTimeMillis();
        if(!granted(c)||end<=start||end>now+1500||now-start>36*3600000L||
            end-start>24*3600000L||start<now-SystemClock.elapsedRealtime())return -1;
        try{
            JSONObject pending=new JSONObject(raw).optJSONObject("nightPending");
            if(pending==null||pending.optLong("at")!=start||!pending.optBoolean("monitor"))return -1;
            UsageStatsManager sm=c.getSystemService(UsageStatsManager.class);
            UsageEvents events=sm.queryEvents(start,end);
            if(events==null)return -1;
            UsageEvents.Event ev=new UsageEvents.Event();
            NightIntervals counter=new NightIntervals(start);
            while(events.hasNextEvent()){
                if(!events.getNextEvent(ev))return -1;
                int type=ev.getEventType();long at=ev.getTimeStamp();
                if(at>=start&&at<end&&((type>=15&&type<=18)||type==26||type==27))counter.event(at,type);
            }
            return NightIntervals.verdict(counter.duration(end));
        }catch(Exception e){return -1;}
    }
}
