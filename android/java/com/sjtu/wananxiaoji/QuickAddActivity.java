package com.sjtu.wananxiaoji;
import android.app.*;
import android.content.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import org.json.JSONObject;

/** A small standalone dialog above the launcher, without starting the WebView. */
public final class QuickAddActivity extends Activity {
    private final LocalDateTime initial=LocalDateTime.now(CampusData.CN).plusMinutes(30);
    private LocalDate date=initial.toLocalDate();
    private LocalTime start=initial.toLocalTime().withMinute(initial.getMinute()/30*30).withSecond(0).withNano(0);
    private LocalTime end;
    private Button day,from,to,clear;
    private EditText title;
    private void refresh(){
        day.setText(date.format(DateTimeFormatter.ofPattern("M月d日")));
        from.setText((end==null?"时间  ":"开始  ")+start);
        clear.setVisibility(end==null?View.GONE:View.VISIBLE);
        to.setText(end==null?"＋ 结束时间":(end.isBefore(start)?"次日结束  ":"结束  ")+end);
    }
    private void time(boolean finish){
        LocalTime initial=finish?(end==null?start.plusHours(1):end):start;
        new TimePickerDialog(this,(v,h,m)->{if(finish)end=LocalTime.of(h,m);else start=LocalTime.of(h,m);refresh();},initial.getHour(),initial.getMinute(),true).show();
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);if(!PrivacyGate.accepted(this)){startActivity(new Intent(this,MainActivity.class));finish();return;}setTitle("添加日程");
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(16*getResources().getDisplayMetrics().density);box.setPadding(pad,pad/2,pad,pad);
        title=new EditText(this);title.setHint("要做什么？");title.setSingleLine();title.setId(android.R.id.edit);
        title.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(140)});
        box.addView(title);
        day=new Button(this);from=new Button(this);to=new Button(this);
        LinearLayout line=new LinearLayout(this);box.addView(line);
        line.addView(day,new LinearLayout.LayoutParams(0,-2,1));line.addView(from,new LinearLayout.LayoutParams(0,-2,1));
        box.addView(to);
        day.setOnClickListener(v->new DatePickerDialog(this,(w,y,m,d)->{date=LocalDate.of(y,m+1,d);refresh();},date.getYear(),date.getMonthValue()-1,date.getDayOfMonth()).show());
        from.setOnClickListener(v->time(false));to.setOnClickListener(v->time(true));
        clear=new Button(this);clear.setText("只保留开始时间");clear.setOnClickListener(v->{end=null;refresh();clear.setVisibility(View.GONE);});box.addView(clear);
        clear.setVisibility(View.GONE);
        LinearLayout buttons=new LinearLayout(this);box.addView(buttons);
        Button close=new Button(this),save=new Button(this);close.setText("取消");save.setText("添加");save.setTextColor(0xff2f5e40);
        buttons.addView(close,new LinearLayout.LayoutParams(0,-2,1));buttons.addView(save,new LinearLayout.LayoutParams(0,-2,1));
        close.setOnClickListener(v->finish());save.setOnClickListener(v->save());
        ScrollView scroll=new ScrollView(this);scroll.addView(box);setContentView(scroll);
        getWindow().setLayout((int)(getResources().getDisplayMetrics().widthPixels*0.92),-2);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        title.requestFocus();refresh();
    }
    private void save(){
        String name=title.getText().toString().trim();
        if(name.isEmpty()){title.setError("写下日程名称");return;}
        if(start.equals(end)){Toast.makeText(this,"起止时间不能相同",Toast.LENGTH_SHORT).show();return;}
        Instant a=date.atTime(start).atZone(CampusData.CN).toInstant();
        Instant z=end==null?null:date.plusDays(end.isBefore(start)?1:0).atTime(end).atZone(CampusData.CN).toInstant();
        SharedPreferences prefs=ReminderScheduler.data(this);
        try{
            synchronized(prefs){
                JSONObject root=new JSONObject(prefs.getString("records","{}"));
                if(!root.has("profile"))root.put("widgetDraft",true);
                WidgetItems.add(root,name,a,z,System.currentTimeMillis());
                if(!prefs.edit().putString("records",root.toString()).commit())throw new Exception();
            }
            CampusSync.changed(this);finish();
        }catch(Exception e){Toast.makeText(this,"保存失败，请再试一次",Toast.LENGTH_SHORT).show();}
    }
}
