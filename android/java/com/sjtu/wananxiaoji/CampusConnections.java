package com.sjtu.wananxiaoji;

import android.app.*;
import android.content.*;
import android.widget.*;
import android.net.Uri;
import org.json.*;
import java.time.*;

final class CampusConnections {
    private final Activity activity;
    CampusConnections(Activity activity){this.activity=activity;}
    private TextView text(LinearLayout box,String text){TextView t=new TextView(activity);t.setText(text);t.setTextSize(13);t.setPadding(0,10,0,6);box.addView(t);return t;}
    private void button(LinearLayout box,String label,Runnable action){Button b=new Button(activity);b.setText(label);b.setAllCaps(false);b.setOnClickListener(v->action.run());box.addView(b);}
    void login(String source){
        if(!Consent.ask(activity,"campus",()->login(source)))return;
        if(!CampusSync.valid(source))return;activity.startActivity(new Intent(activity,CampusLoginActivity.class).putExtra("source",source));}
    void show(){
        if(!Consent.ask(activity,"campus",this::show))return;
        
        LinearLayout box=new LinearLayout(activity);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(24,0,24,18);
        text(box,"校本部 · 整学期课时用于建议，仅早八，在「今晚」提示明早有课，不放入待办。考试使用交我办「学在交大」，教务网保留为备用入口。场馆平台使用本人校园登录，学习通单独登录。首次读取后会显示实际返回的数量。登录态保存在本 App 内，不进入日程云备份。");
        JSONObject all=CampusSync.status(activity);
        for(String source:CampusSync.SOURCES){
            JSONObject s=all.optJSONObject(source);String note=s==null?"尚未验证登录":s.optString("message","尚未验证登录");
            text(box,CampusSync.label(source)+"\n"+note);
            button(box,"打开官方页面 · "+CampusSync.label(source),()->login(source));
        }
        button(box,"使用已保存会话检查更新",()->CampusSync.sync(activity,null,null,m->activity.runOnUiThread(()->{if(!activity.isDestroyed())new AlertDialog.Builder(activity).setTitle("同步结果").setMessage(m+"\n各来源的详细状态可回到连接页查看。").setPositiveButton("知道了",null).show();})));
        button(box,"学年、教学周与晚间时间",this::term);
        CheckBox background=new CheckBox(activity);background.setText("允许系统约每小时检查校园、Canvas 和所选日历");background.setChecked(CampusSync.prefs(activity).getBoolean("background",false));box.addView(background);
        background.setOnCheckedChangeListener((b,checked)->{CampusSync.prefs(activity).edit().putBoolean("background",checked).apply();CampusSync.scheduleJob(activity);});
        text(box,"后台检查由系统安排，网络和省电策略可能推迟；会话失效会保留旧数据，重新登录后再更新。场馆这里只读取已有预约。");
        button(box,"停止某一来源的自动同步",()->new AlertDialog.Builder(activity).setTitle("停止自动同步")
                .setItems(new String[]{"早八 · 学在交大","我的考试 · 学在交大","场馆预约","学习通作业"},(d,n)->{CampusSync.stop(activity,CampusSync.SOURCES[n]);Toast.makeText(activity,"已停止同步，导入记录保留。",Toast.LENGTH_LONG).show();})
                .setNegativeButton("取消",null).show());
        ScrollView scroll=new ScrollView(activity);scroll.addView(box);
        new AlertDialog.Builder(activity).setTitle("校园连接 · 1.8.1-cn").setView(scroll).setPositiveButton("关闭",null).show();
    }
    void term(){
        JSONObject current=CampusSync.term(activity);LinearLayout box=new LinearLayout(activity);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(28,0,28,12);
        EditText year=new EditText(activity);year.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);year.setText(String.valueOf(current.optInt("year",2026)));text(box,"学年起始年份，例如 2026 表示 2026–2027");box.addView(year);
        Spinner semester=new Spinner(activity);semester.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,new String[]{"秋季学期","春季学期","夏季学期"}));String code=current.optString("semester","3");semester.setSelection(code.equals("12")?1:code.equals("16")?2:0);box.addView(semester);
        final String[] selected={current.optString("weekOneMonday","")};Button day=new Button(activity);day.setText(selected[0].isEmpty()?"选择教学第1周的周一日期":selected[0]);box.addView(day);
        day.setOnClickListener(v->{LocalDate d=LocalDate.now();try{d=LocalDate.parse(selected[0]);}catch(Exception ignored){}
            new DatePickerDialog(activity,(view,y,m,n)->{LocalDate chosen=LocalDate.of(y,m+1,n);if(chosen.getDayOfWeek()!=DayOfWeek.MONDAY){Toast.makeText(activity,"请选择教学第1周的周一。",Toast.LENGTH_LONG).show();return;}selected[0]=chosen.toString();day.setText(selected[0]);},d.getYear(),d.getMonthValue()-1,d.getDayOfMonth()).show();});
        text(box,"此处日期设置用于教务网备用入口。学在交大优先使用学校返回的当前学期和逐日教学周校历。请以学校最新调课安排为准。");
        button(box,"查看教务处校历",()->activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://jwc.sjtu.edu.cn/jxxl/bnxlst.htm"))));
        Spinner evening=new Spinner(activity);evening.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,new String[]{"第11节 18:00 开始","第11节 18:30 开始"}));JSONObject oldTimes=current.optJSONObject("periodTimes");evening.setSelection(oldTimes!=null&&"18:30".equals(oldTimes.optString("start11"))?1:0);text(box,"晚间节次时间（按你当前的课表选择）");box.addView(evening);
        ScrollView scroll=new ScrollView(activity);scroll.addView(box);
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("教学周设置").setView(scroll).setPositiveButton("保存并更新课表日期",null).setNegativeButton("取消",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                int value=Integer.parseInt(year.getText().toString());if(value<2020||value>2100)throw new IllegalArgumentException();
                JSONObject t=new JSONObject().put("year",value).put("semester",new String[]{"3","12","16"}[semester.getSelectedItemPosition()]).put("weekOneMonday",selected[0]).put("confirmed",!selected[0].isEmpty());
                if(evening.getSelectedItemPosition()==1)t.put("periodTimes",new JSONObject().put("start11","18:30").put("end11","19:15").put("start12","19:25").put("end12","20:10").put("end13","20:50"));
                android.content.SharedPreferences data=ReminderScheduler.data(activity);synchronized(data){
                    JSONObject root=new JSONObject(data.getString("records","{}"));root.put("campusTerm",t);
                    CampusData.Batch b=new CampusData.Batch("courses");b.termKey=CampusData.termKey(t);JSONArray patterns=root.optJSONArray("supportCourses");if(patterns==null)patterns=root.optJSONArray("campusCoursePatterns");if(patterns!=null)for(int i=0;i<patterns.length();i++){JSONObject p=patterns.getJSONObject(i);if(b.termKey.equals(p.optString("termKey")))b.patterns.put(p);}
                    JSONArray expanded=CampusData.expand(b.patterns,t);for(int i=0;i<expanded.length();i++)b.events.put(expanded.getJSONObject(i));
                    if(!data.edit().putString("records",CampusData.merge(root,b,t,System.currentTimeMillis()).toString()).commit())throw new IllegalStateException();
                }
                CampusSync.changed(activity);dialog.dismiss();Toast.makeText(activity,"已保存。学期变化后请重新读取课表。",Toast.LENGTH_LONG).show();
            }catch(Exception invalid){Toast.makeText(activity,"请检查学年和日期后重试。",Toast.LENGTH_LONG).show();}
        }));dialog.show();
    }
}
