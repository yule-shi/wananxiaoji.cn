package com.sjtu.wananxiaoji;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.widget.Toast;
import org.json.*;
import java.time.Instant;

public final class WidgetAction extends BroadcastReceiver {
    static PendingIntent button(Context c,String op,int widget,String token,String stamp){
        Intent i=new Intent(c,WidgetAction.class).setAction(op).setData(new Uri.Builder().scheme("wanan")
            .authority("agenda").appendPath(String.valueOf(widget)).appendPath(op).appendPath(token).appendPath(stamp).build())
            .putExtra("widget",widget).putExtra("token",token).putExtra("stamp",stamp);
        return PendingIntent.getBroadcast(c,0,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    @Override public void onReceive(Context c,Intent i){
        if(!PrivacyGate.accepted(c))return;
        SharedPreferences prefs=ReminderScheduler.data(c);
        String op=i.getAction(),token=i.getStringExtra("token"),stamp=i.getStringExtra("stamp");
        int wid=i.getIntExtra("widget",-1);
        try{
            if("page".equals(op)){
                prefs.edit().putInt("page"+wid,Integer.parseInt(token)).apply();
                AgendaWidget.updateAll(c);return;
            }
            boolean undo="undo".equals(op);
            if(!undo&&!"done".equals(op))return;
            synchronized(prefs){
                if(undo&&(!token.equals(prefs.getString("last-done",""))||!stamp.equals(prefs.getString("last-at",""))))return;
                String raw=prefs.getString("records","{}");long now=System.currentTimeMillis();
                JSONObject next=WidgetItems.mark(raw,token,undo?stamp:"",now);
                SharedPreferences.Editor ed=prefs.edit().remove("last-done").remove("last-at");
                if(next==null){if(undo)ed.apply();AgendaWidget.updateAll(c);return;}
                if(!undo)for(JSONObject e:ReminderPlan.agenda(raw,now))if(WidgetItems.token(e).equals(token)){
                    ed.putString("last-done",CampusData.id(e.getString("id"))).putString("last-at",Instant.ofEpochMilli(now).toString());break;
                }
                if(!ed.putString("records",next.toString()).commit())throw new Exception();
            }
            CampusSync.changed(c);
        }catch(Exception error){Toast.makeText(c,"日程有变动，请刷新后再试",Toast.LENGTH_SHORT).show();}
    }
}
