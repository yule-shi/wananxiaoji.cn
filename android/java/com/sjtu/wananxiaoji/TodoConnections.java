package com.sjtu.wananxiaoji;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract.Calendars;
import android.provider.CalendarContract.Instances;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;

final class TodoConnections {
    private static final ExecutorService WORK=Executors.newSingleThreadExecutor();
    private static final String KEY="canvas-personal-feed";
    private final MainActivity a;
    TodoConnections(MainActivity a){this.a=a;}
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("todo-connections",Context.MODE_PRIVATE);}
    static boolean allowed(Context c){return c.checkSelfPermission(Manifest.permission.READ_CALENDAR)==PackageManager.PERMISSION_GRANTED;}
    static String clock(long at){return Instant.ofEpochMilli(at).atZone(CampusData.CN).format(DateTimeFormatter.ofPattern("MM-dd HH:mm"));}
    void message(String title,String text){
        if(!a.isDestroyed()&&!a.isFinishing())new AlertDialog.Builder(a).setTitle(title).setMessage(text).setPositiveButton("知道了",null).show();
    }
    void show(){
        if(!Consent.ask(a,"todo",this::show))return;
        
        SharedPreferences p=prefs(a);
        List<String> entries=new ArrayList<>(Arrays.asList(
            "交大 Canvas 作业\n"+p.getString("canvas-status","连接个人日历订阅"),
            "小米日历\n"+(p.contains("calendars")&&!allowed(a)?"日历权限已关闭":p.getString("calendar-status","选择要同步的日历")),
            "小米笔记待办 · 分享或粘贴文本","立即刷新已连接的来源"));
        if(p.getBoolean("canvas",false))entries.add("断开 Canvas 订阅");
        if(p.contains("calendars"))entries.add("停止读取系统日历");
        ArrayAdapter<String> adapter=new ArrayAdapter<>(a,android.R.layout.simple_list_item_1,entries){
            @Override public View getView(int pos,View convert,android.view.ViewGroup parent){
                TextView view=(TextView)super.getView(pos,convert,parent);
                view.setSingleLine(false);view.setMaxLines(5);view.setTextSize(15);
                view.setLayoutParams(new AbsListView.LayoutParams(-1,-2));
                int pad=Math.round(14*a.getResources().getDisplayMetrics().density);
                view.setPadding(pad,pad,pad,pad);return view;
            }
        };
        new AlertDialog.Builder(a).setTitle("待办来源").setAdapter(adapter,(d,i)->{
            if(i==0)canvas();else if(i==1)calendar();else if(i==2)notes("");else if(i==3)refresh(null,null);
            else {
                boolean feed=entries.get(i).contains("Canvas");
                WORK.execute(()->{
                    synchronized(TodoConnections.class){
                    if(feed){new SecureStore(a).remove(KEY);p.edit().remove("canvas").remove("canvas-status").apply();}
                    else p.edit().remove("calendars").remove("calendar-status").apply();
                    }
                    a.runOnUiThread(()->message("已停止同步","已经导入的待办保留。"));
                });
            }
        }).setNegativeButton("关闭",null).show();
    }
    void canvas(){
        EditText url=new EditText(a);url.setHint("粘贴个人 .ics 链接");url.setSingleLine(true);
        url.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);url.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        new AlertDialog.Builder(a).setTitle("交大 Canvas 作业")
          .setMessage("从交大 Canvas 的「日历 → 日历订阅」复制个人链接。首次读取成功后加密保存在本机，打开应用时自动更新。只导入可识别且有具体时间的未来作业，不同步交卷状态。开启云备份后，导入的待办也会备份。")
          .setView(url).setPositiveButton("连接并读取",(d,i)->{
              try{refresh(TodoData.subscription(url.getText().toString()),null);}
              catch(Exception e){message("链接无效","请复制 oc.sjtu.edu.cn 的个人日历订阅链接。");}
          }).setNegativeButton("取消",null).show();
    }
    void calendar(){
        if(!allowed(a)){a.requestPermissions(new String[]{Manifest.permission.READ_CALENDAR},167);return;}
        WORK.execute(()->{
            List<String> names=new ArrayList<>(),ids=new ArrayList<>();
            try(Cursor cur=a.getContentResolver().query(Calendars.CONTENT_URI,new String[]{Calendars._ID,Calendars.CALENDAR_DISPLAY_NAME},Calendars.VISIBLE+"=1",null,null)){
                if(cur==null)throw new IllegalStateException();
                while(cur.moveToNext()){
                    ids.add(cur.getString(0));names.add(cur.getString(1)==null?"本机日历":cur.getString(1));
                }
            }catch(Exception e){a.runOnUiThread(()->message("无法读取日历","请检查系统日历权限，原有待办已保留。"));return;}
            a.runOnUiThread(()->{
                if(a.isDestroyed())return;
                if(ids.isEmpty()){message("没有可用日历","请在小米日历中打开要显示的日历，再回来选择。");return;}
                boolean[] checks=new boolean[ids.size()];
                Set<String> previous=prefs(a).getStringSet("calendars",Collections.emptySet());
                for(int i=0;i<ids.size();i++)checks[i]=previous.contains(ids.get(i));
                new AlertDialog.Builder(a).setTitle("选择日历 · 请跳过课表和已连接的 Canvas")
                   .setMultiChoiceItems(names.toArray(new String[0]),checks,(d,i,value)->checks[i]=value)
                   .setPositiveButton("下一步",(d,i)->{
                       Set<String> selected=new HashSet<>();for(int j=0;j<ids.size();j++)if(checks[j])selected.add(ids.get(j));
                       if(selected.isEmpty()){message("未选择日历","原有设置保持不变。");return;}
                       new AlertDialog.Builder(a).setTitle("同步选中的日历？")
                        .setMessage("读取未来 30 天有明确开始时间的事项，按开始时间提醒。跳过全天事项，不读取备注，不修改系统日历。只有系统日历对外提供的笔记提醒才能一起读到。开启云备份后待办也会备份。")
                        .setPositiveButton("读取并同步",(x,y)->refresh(null,selected)).setNegativeButton("取消",null).show();
                   }).setNegativeButton("取消",null).show();
            });
        });
    }
    static TodoData.Rows instances(Context c,Set<String> ids,long now)throws Exception{
        if(!allowed(c))throw new SecurityException();
        TodoData.Rows result=new TodoData.Rows();
        Uri.Builder uri=Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(uri,now);ContentUris.appendId(uri,now+30L*86400000);
        String selection=Instances.CALENDAR_ID+" IN ("+String.join(",",Collections.nCopies(ids.size(),"?"))+")";
        for(String id:ids)result.calendarScope.add(CampusData.id("cal:"+id));
        String[] cols={Instances.CALENDAR_ID,Instances.EVENT_ID,Instances.TITLE,Instances.BEGIN,Instances.ALL_DAY,Instances.STATUS,Instances.RRULE,Instances.RDATE,Instances.END};
        try(Cursor cur=c.getContentResolver().query(uri.build(),cols,selection,ids.toArray(new String[0]),Instances.BEGIN+" ASC")){
            if(cur==null)throw new IllegalStateException();
            while(cur.moveToNext()){
                long t=cur.getLong(3);String title=cur.getString(2);
                if(!ids.contains(cur.getString(0))||t<now||t>now+30L*86400000||title==null||title.trim().isEmpty())continue;
                if(cur.getInt(4)!=0||title.matches(".*(?:课表|第[0-9一二三四五六七八九十至~—\\\\-]+节课?).*")){result.other++;continue;}
                String key=cur.getString(0)+"/"+cur.getString(1);
                if(!cur.isNull(6)||!cur.isNull(7))key+="/"+t;
                JSONObject row=TodoData.item(TodoData.CAL,key,title.trim(),Instant.ofEpochMilli(t).toString()).put("calendarKey",CampusData.id("cal:"+cur.getString(0)));
                if(cur.getLong(8)>t)row.put("busyUntil",Instant.ofEpochMilli(cur.getLong(8)).toString());
                if(cur.getInt(5)==Instances.STATUS_CANCELED)result.cancelled.add(row.getString("id"));
                else result.items.add(row);
            }
        }return result;
    }
    void shared(Intent intent){
        if(!Intent.ACTION_SEND.equals(intent.getAction())||!"text/plain".equals(intent.getType()))return;
        if(!Consent.ask(a,"todo",()->shared(intent)))return;
        
        CharSequence text=intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        intent.removeExtra(Intent.EXTRA_TEXT);
        if(text!=null&&text.length()>0&&text.length()<=20000)notes(text.toString());
        else message("无法读取分享内容","请分享纯文本，或分段粘贴到「待办来源」。");
    }
    void notes(String text){
        EditText edit=new EditText(a);edit.setHint("明天 18:00 提交报告\n整理书包");edit.setMinLines(3);edit.setMaxLines(7);edit.setText(text);
        new AlertDialog.Builder(a).setTitle("从笔记添加待办")
            .setMessage("从小米笔记分享纯文本到晚安小记，或粘贴到下方。每行一项，删去不需要的内容。没有完整时间的待办不会发提醒。")
            .setView(edit).setPositiveButton("预览",(d,i)->{
                try{
                    String raw=edit.getText().toString();if(raw.length()>20000)throw new IllegalArgumentException();
                    TodoData.Rows rows=TodoData.notes(raw,System.currentTimeMillis());
                    if(rows.items.isEmpty()||rows.items.size()>200)throw new IllegalArgumentException();
                    StringBuilder preview=new StringBuilder();
                    for(JSONObject e:rows.items){
                        String due=e.optString("dueAt");
                        preview.append(e.optString("title")).append("\n").append(due.isEmpty()?"时间待补充":Instant.parse(due).atZone(CampusData.CN).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))).append("\n\n");
                    }
                    new AlertDialog.Builder(a).setTitle("核对 "+rows.items.size()+" 项 · 北京时间").setMessage(preview.toString())
                        .setPositiveButton("加入待办",(x,y)->{
                            try{save(a,rows);message("已导入","重复的分享不会再次添加。没有时间的事项可以在待办里补充。");}
                            catch(Exception e){message("未能保存","请先进入一次主页，再重新导入。");}
                        }).setNeutralButton("修改",(x,y)->notes(raw)).setNegativeButton("取消",null).show();
                }catch(Exception e){message("请检查内容","每次可导入 1 至 200 条未完成待办。");}
            }).setNegativeButton("取消",null).show();
    }
    static void save(Context c,TodoData.Rows rows)throws Exception{
        if(rows.items.isEmpty()&&rows.cancelled.isEmpty()&&rows.calendarScope.isEmpty())return;
        SharedPreferences data=ReminderScheduler.data(c);
        synchronized(data){
            JSONObject root=new JSONObject(data.getString("records",""));
            String next=TodoData.merge(root,rows,System.currentTimeMillis()).toString();
            if(next.length()>8000000||!data.edit().putString("records",next).commit())throw new IllegalStateException();
        }CampusSync.changed(c);
    }
    void refresh(String url,Set<String> ids){
        Toast.makeText(a,"正在读取待办…",Toast.LENGTH_SHORT).show();
        WORK.execute(()->{
            String msg=sync(a.getApplicationContext(),url,ids,true);
            a.runOnUiThread(()->message("待办同步",msg));
        });
    }
    static void auto(Context context){
        if(!Consent.has(context,"todo"))return;
        
        Context c=context.getApplicationContext();
        WORK.execute(()->sync(c,null,null,false));
    }
    static synchronized String sync(Context c,String url,Set<String> selected,boolean force){
        if(!Consent.has(c,"todo"))return "";
        
        SharedPreferences p=prefs(c);long now=System.currentTimeMillis();
        if(!force&&now-p.getLong("last",0)<900000)return "";
        p.edit().putLong("last",now).apply();
        List<String> messages=new ArrayList<>();
        if(url!=null||selected==null&&p.getBoolean("canvas",false)){
            String result;
            try{
                SecureStore secure=new SecureStore(c);
                String feed=TodoData.subscription(url==null?secure.get(KEY):url);
                JSONObject response=NativeHttp.perform(feed,"GET","{\"accept\":\"text/calendar\"}","","");
                if(response.optInt("status")!=200)throw new IllegalArgumentException();
                TodoData.Rows tasks=TodoData.canvas(response.getString("body"),now);
                save(c,tasks);
                if(url!=null)secure.put(KEY,feed);
                p.edit().putBoolean("canvas",true).apply();
                result=tasks.summary()+" · "+clock(now);
            }catch(Exception e){result="读取失败，请检查网络及订阅链接。已有记录保留。";}
            p.edit().putString("canvas-status",result).apply();messages.add("Canvas\n"+result);
        }
        if(selected!=null||url==null&&p.contains("calendars")){
            String result;
            try{
                Set<String> ids=selected!=null?selected:p.getStringSet("calendars",Collections.emptySet());
                TodoData.Rows rows=instances(c,ids,now);save(c,rows);
                p.edit().putStringSet("calendars",new HashSet<>(ids)).apply();result=rows.summary()+" · "+clock(now);
            }catch(Exception e){result=allowed(c)?"系统未能返回日历，保留原记录。":"请重新允许读取日历。";}
            p.edit().putString("calendar-status",result).apply();messages.add("系统日历\n"+result);
        }
        return messages.isEmpty()?"请先连接 Canvas 或系统日历。":String.join("\n\n",messages);
    }
}
