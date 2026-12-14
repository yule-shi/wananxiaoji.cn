package com.sjtu.wananxiaoji;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.json.JSONObject;
import com.sjtu.wananxiaoji.cn.R;

public final class AgendaWidget extends AppWidgetProvider {
    static final String PINNED="com.sjtu.wananxiaoji.cn.PINNED";
    @Override public void onUpdate(Context c,AppWidgetManager manager,int[] ids){for(int id:ids)update(c,manager,id);}
    @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager manager,int id,Bundle options){update(c,manager,id);}
    @Override public void onReceive(Context c,Intent i){
        super.onReceive(c,i);
        if(!PrivacyGate.accepted(c)){updateAll(c);return;}
        if(PINNED.equals(i.getAction())&&AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c,AgendaWidget.class)).length>0){
            updateAll(c);android.widget.Toast.makeText(c,"已添加晚安小记日程",android.widget.Toast.LENGTH_SHORT).show();
        }
        if("com.sjtu.wananxiaoji.WIDGET_REFRESH".equals(i.getAction())){updateAll(c);ReminderScheduler.reschedule(c);}
    }
    static void updateAll(Context c){
        AppWidgetManager m=AppWidgetManager.getInstance(c);
        for(int id:m.getAppWidgetIds(new ComponentName(c,AgendaWidget.class)))update(c,m,id);
    }
    private static void update(Context c,AppWidgetManager m,int id){
        if(!PrivacyGate.accepted(c)){
            RemoteViews locked=new RemoteViews(c.getPackageName(),R.layout.widget_agenda);
            locked.setTextViewText(R.id.widget_date,"晚安小记");
            locked.setTextViewText(R.id.widget_count,"尚未同意协议");
            locked.setTextViewText(R.id.widget_empty,"请打开晚安小记阅读协议");
            locked.setViewVisibility(R.id.widget_empty,View.VISIBLE);
            for(int row:new int[]{R.id.row1,R.id.row2,R.id.row3,R.id.row4,R.id.row5,R.id.widget_undo,R.id.widget_next,R.id.widget_add,R.id.widget_refresh})locked.setViewVisibility(row,View.GONE);
            Intent open=new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            locked.setOnClickPendingIntent(R.id.widget_root,PendingIntent.getActivity(c,72,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
            m.updateAppWidget(id,locked);return;
        }
        long now=System.currentTimeMillis();ZoneId zone=CampusData.CN;
        List<JSONObject> items=ReminderPlan.agenda(ReminderScheduler.data(c).getString("records",""),now);
        RemoteViews views=new RemoteViews(c.getPackageName(),R.layout.widget_agenda);
        views.setTextViewText(R.id.widget_date,Instant.ofEpochMilli(now).atZone(zone).format(DateTimeFormatter.ofPattern("M月d日 E",Locale.SIMPLIFIED_CHINESE)));
        SharedPreferences prefs=ReminderScheduler.data(c);
        Intent add=new Intent(c,QuickAddActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        views.setOnClickPendingIntent(R.id.widget_add,PendingIntent.getActivity(c,75,add,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        String last=prefs.getString("last-done",""),stamp=prefs.getString("last-at","");
        views.setViewVisibility(R.id.widget_undo,last.isEmpty()?View.GONE:View.VISIBLE);
        if(!last.isEmpty())views.setOnClickPendingIntent(R.id.widget_undo,WidgetAction.button(c,"undo",id,last,stamp));
        views.setViewVisibility(R.id.widget_empty,items.isEmpty()?View.VISIBLE:View.GONE);
        views.setTextViewText(R.id.widget_empty,"暂时没有未完成的日程");
        int height=m.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,160);
        float scale=c.getResources().getConfiguration().fontScale;
        int count=Math.max(1,Math.min(5,(height-76)/(int)(44*Math.max(scale,1f))));
        int pages=Math.max(1,(items.size()+count-1)/count);
        int page=Math.min(pages-1,Math.max(0,prefs.getInt("page"+id,0)));
        views.setTextViewText(R.id.widget_count,items.size()+" 项未完成"+(pages>1?"  "+(page+1)+"/"+pages:""));
        views.setViewVisibility(R.id.widget_next,pages>1?View.VISIBLE:View.GONE);
        views.setTextViewText(R.id.widget_next,page==pages-1?"首页":"下页");
        views.setOnClickPendingIntent(R.id.widget_next,WidgetAction.button(c,"page",id,""+((page+1)%pages),""));
        int[] checks={R.id.check1,R.id.check2,R.id.check3,R.id.check4,R.id.check5};
        int[] rows={R.id.row1,R.id.row2,R.id.row3,R.id.row4,R.id.row5};
        int[] titles={R.id.title1,R.id.title2,R.id.title3,R.id.title4,R.id.title5};
        int[] dates={R.id.date1,R.id.date2,R.id.date3,R.id.date4,R.id.date5};
        Intent open=new Intent(c,MainActivity.class).setAction("com.sjtu.wananxiaoji.OPEN")
                .putExtra("open-page","ddl").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent click=PendingIntent.getActivity(c,72,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Intent campusOpen=new Intent(c,MainActivity.class).setAction("com.sjtu.wananxiaoji.OPEN_CAMPUS").putExtra("open-page","campus").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent campusClick=PendingIntent.getActivity(c,74,campusOpen,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_root,click);
        for(int i=0;i<rows.length;i++){
            int pos=page*count+i;boolean show=i<count&&pos<items.size();views.setViewVisibility(rows[i],show?View.VISIBLE:View.GONE);
            if(!show)continue;
            JSONObject item=items.get(pos);
            views.setContentDescription(checks[i],"完成 "+item.optString("title"));
            views.setOnClickPendingIntent(checks[i],WidgetAction.button(c,"done",id,WidgetItems.token(item),""));
            views.setTextViewText(titles[i],item.optString("title"));
            String when=item.optBoolean("ongoing")?"进行中":ReminderPlan.agendaDate(ReminderPlan.parseTime(item.optString("dueAt")),now,zone);
            long end=ReminderPlan.parseTime(item.optString("endsAt",item.optString("busyUntil")));
            if(end>0){
                ZonedDateTime start=Instant.ofEpochMilli(ReminderPlan.parseTime(item.optString("dueAt"))).atZone(zone),z=Instant.ofEpochMilli(end).atZone(zone);
                DateTimeFormatter hm=DateTimeFormatter.ofPattern("HH:mm");
                if(item.optBoolean("ongoing"))when+=" "+start.format(hm);
                when+="–"+(start.toLocalDate().equals(z.toLocalDate())?"":"次日 ")+z.format(hm);
            }
            views.setTextViewText(dates[i],when+(item.optString("location").isEmpty()?"":" · "+item.optString("location")));
            views.setOnClickPendingIntent(rows[i],item.optBoolean("campusEvent")?campusClick:click);
        }
        Intent refresh=new Intent(c,AgendaWidget.class).setAction("com.sjtu.wananxiaoji.WIDGET_REFRESH");
        views.setOnClickPendingIntent(R.id.widget_refresh,PendingIntent.getBroadcast(c,73,refresh,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
        m.updateAppWidget(id,views);
    }
}
