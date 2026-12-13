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
        long now=System.currentTimeMillis();ZoneId zone=ZoneId.systemDefault();
        List<JSONObject> items=ReminderPlan.agenda(ReminderScheduler.data(c).getString("records",""),now);
        RemoteViews views=new RemoteViews(c.getPackageName(),R.layout.widget_agenda);
        views.setTextViewText(R.id.widget_date,Instant.ofEpochMilli(now).atZone(zone).format(DateTimeFormatter.ofPattern("M月d日 E",Locale.SIMPLIFIED_CHINESE)));
        views.setTextViewText(R.id.widget_count,items.isEmpty()?"留一点空白":"日程与未完成事项 "+items.size());
        views.setViewVisibility(R.id.widget_empty,items.isEmpty()?View.VISIBLE:View.GONE);
        views.setTextViewText(R.id.widget_empty,"没有待办事项\n可在 App 中连接校园日程或导入 DDL");
        int height=m.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,160);
        float scale=c.getResources().getConfiguration().fontScale;
        int count=Math.max(1,Math.min(5,(height-(int)(42*scale+28))/(int)(34*scale+10)));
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
            boolean show=i<count&&i<items.size();views.setViewVisibility(rows[i],show?View.VISIBLE:View.GONE);
            if(!show)continue;
            JSONObject item=items.get(i);views.setTextViewText(titles[i],item.optString("title"));
            String when=item.optBoolean("ongoing")?"进行中":ReminderPlan.agendaDate(ReminderPlan.parseTime(item.optString("dueAt")),now,zone);
            views.setTextViewText(dates[i],when+(item.optString("location").isEmpty()?"":" · "+item.optString("location")));
            views.setOnClickPendingIntent(rows[i],item.optBoolean("campusEvent")?campusClick:click);
        }
        Intent refresh=new Intent(c,AgendaWidget.class).setAction("com.sjtu.wananxiaoji.WIDGET_REFRESH");
        views.setOnClickPendingIntent(R.id.widget_refresh,PendingIntent.getBroadcast(c,73,refresh,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
        m.updateAppWidget(id,views);
    }
}
