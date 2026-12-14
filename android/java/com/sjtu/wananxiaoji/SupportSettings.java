package com.sjtu.wananxiaoji;

import android.app.*;
import android.content.*;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.time.*;


final class SupportSettings {
    final MainActivity a;final SharedPreferences p;
    SupportSettings(MainActivity a){this.a=a;p=SupportJob.prefs(a);}
    LinearLayout box(){
        LinearLayout x=new LinearLayout(a);x.setOrientation(LinearLayout.VERTICAL);
        int d=(int)(20*a.getResources().getDisplayMetrics().density);x.setPadding(d,0,d,d);return x;
    }
    TextView line(LinearLayout b,String msg){
        TextView t=new TextView(a);t.setTextSize(14);t.setText(msg);t.setPadding(0,16,0,10);b.addView(t);return t;
    }
    CheckBox check(LinearLayout b,String text,boolean on){
        CheckBox v=new CheckBox(a);v.setText(text);v.setChecked(on);b.addView(v);return v;
    }
    Button action(LinearLayout b,String label,Runnable r){
        Button x=new Button(a);x.setText(label);x.setAllCaps(false);x.setOnClickListener(v->r.run());b.addView(x);return x;
    }
    void show(){
        if(!Consent.ask(a,"ai",this::show))return;
        
        LinearLayout b=box();boolean active=SupportJob.enabled(a);
        CheckBox enabled=check(b,"启用 DeepSeek 主动建议",active);
        line(b,"个人密钥由本机加密保存。启用后会自动调用 DeepSeek V4 Pro，按你的账户计费。发送睡眠、体感、行动统计及未来两周的时段与事项类型，不发送原始名称、位置、笔记或账号信息。可在「长期健康记录」中单独允许周回顾使用活动分组统计。");
        EditText key=new EditText(a);key.setSingleLine();key.setHint(p.getBoolean("saved",false)?"已保存，留空继续使用":"粘贴 DeepSeek API Key");
        key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);key.setSaveEnabled(false);b.addView(key);
        TextView status=line(b,p.getString("status","尚未连接。密钥只发往 api.deepseek.com。"));
        action(b,"测试密钥（仅发送测试内容）",()->{
            String entered=key.getText().toString().trim();status.setText("正在测试…");
            SupportJob.WORK.execute(()->{
                String result;
                try{
                    String value=entered.isEmpty()?new SecureStore(a).get(SupportJob.KEY):entered;
                    if(value.isEmpty())throw new SupportJob.Failure("请先输入密钥");
                    new JSONObject(SupportJob.request(value,new JSONObject().put("scene","morning").put("test",true)));
                    result="连接成功，保存后生效。";
                }catch(Exception e){result=e instanceof SupportJob.Failure?e.getMessage():"测试未完成，请检查网络或密钥。";}
                String message=result;a.runOnUiThread(()->status.setText(message));
            });
        });
        action(b,"查看当前将发送的数据",()->{
            try{
                JSONObject root=SupportJob.state(a);long t=System.currentTimeMillis();
                SupportData.View view=SupportJob.view(a,root,SupportJob.scene(root.getJSONObject("profile"),t),t);
                new AlertDialog.Builder(a).setTitle("本机预览 · 未发送").setMessage(view.packet.toString(2)).setPositiveButton("关闭",null).show();
            }catch(Exception e){status.setText("请先进入主页并退出示例模式。");}
        });
        line(b,"建议方式");
        Spinner mode=new Spinner(a);mode.setAdapter(new ArrayAdapter<>(a,android.R.layout.simple_spinner_dropdown_item,new String[]{"温和陪伴 · 只给提示","主动规划 · 建议一项安排","动态调整 · 日程变化时再提醒"}));mode.setSelection(SupportJob.mode(a));b.addView(mode);
        line(b,"开启的时段会在主页和通知中显示。晨起按目标起床时间，睡前沿用收尾时间。白天有临近考试或紧迫待办才提醒，默认每天至多一次。");
        CheckBox[] choices=new CheckBox[4];
        for(int i=0;i<4;i++)choices[i]=check(b,SupportJob.LABELS[i],p.getBoolean(SupportJob.SCENES[i],true));
        CheckBox wake=check(b,"晨起前尝试刷新已连接的小米睡眠",p.getBoolean("wakeSync",false));
        line(b,"周日 19:30 回顾。近 90 天的记录用于观察规律。运动仅在本机做长期对照，不用于当天建议。");
        action(b,"导入每日步数（可选）",this::steps);
        if(p.getBoolean("saved",false))action(b,"移除密钥并停止建议",()->{
            p.edit().putBoolean("enabled",false).putBoolean("saved",false).putInt("generation",p.getInt("generation",0)+1).remove("status").apply();
            new SecureStore(a).remove(SupportJob.KEY);reset();a.recordsChanged();key.setText("");enabled.setChecked(false);
            key.setHint("粘贴 DeepSeek API Key");status.setText("密钥已移除。");
        });
        ScrollView scroll=new ScrollView(a);scroll.addView(b);
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle("主动建议").setView(scroll).setNegativeButton("取消",null).setPositiveButton("保存",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(click->{
            try{
                String entered=key.getText().toString().trim();
                if(!entered.isEmpty()&&!entered.matches("[A-Za-z0-9._-]{12,250}")){key.setError("请检查密钥");scroll.smoothScrollTo(0,0);return;}
                if(enabled.isChecked()&&entered.isEmpty()&&new SecureStore(a).get(SupportJob.KEY).isEmpty()){key.setError("请先填入密钥");scroll.smoothScrollTo(0,0);return;}
                if(!entered.isEmpty())new SecureStore(a).put(SupportJob.KEY,entered);
                SharedPreferences.Editor edit=p.edit().putBoolean("saved",!entered.isEmpty()||p.getBoolean("saved",false))
                    .putInt("mode",mode.getSelectedItemPosition()).putBoolean("enabled",enabled.isChecked())
                    .putInt("generation",p.getInt("generation",0)+1).putBoolean("wakeSync",wake.isChecked());
                for(int i=0;i<4;i++)edit.putBoolean(SupportJob.SCENES[i],choices[i].isChecked());
                edit.apply();reset();dialog.dismiss();a.recordsChanged();
                if(enabled.isChecked()){
                    SupportJob.foreground(a,true);
                    if(!ReminderScheduler.permitted(a))new SystemFeatures(a).requestNotifications();
                }
            }catch(Exception e){Toast.makeText(a,"未能保存密钥，请重试",Toast.LENGTH_SHORT).show();}
        }));dialog.show();
    }
    void reset(){
        SharedPreferences.Editor edit=p.edit().remove("week-copy").remove("week-at");
        for(String s:SupportJob.SCENES)edit.remove("result-"+s).remove("last-"+s);
        edit.apply();for(int i=0;i<4;i++)a.getSystemService(android.app.job.JobScheduler.class).cancel(SupportJob.BASE+i);
    }
    void steps(){
        EditText input=new EditText(a);input.setMinLines(4);input.setHint("2026-12-01,8200\n2026-12-02,6200");
        new AlertDialog.Builder(a).setTitle("每日步数").setMessage("粘贴日期和步数，每行一天。至少 14 天有对应的实测睡眠，且两组步数有明显差别时，才会显示对照。").setView(input)
        .setPositiveButton("合并",(d,i)->{
            try{
                JSONObject old=new JSONObject(p.getString("steps","{}")),next=new JSONObject();LocalDate today=LocalDate.now(SupportData.CN);
                for(int n=0;n<=90;n++){String day=today.minusDays(n).toString();if(old.has(day))next.put(day,old.get(day));}
                int added=0;
                for(String row:input.getText().toString().split("\\r?\\n"))try{
                    String[] parts=row.trim().split("[,，\\s]+");if(parts.length!=2)continue;
                    LocalDate day=LocalDate.parse(parts[0]);int steps=Integer.parseInt(parts[1]);
                    if(!day.isAfter(today)&&!day.isBefore(today.minusDays(90))&&steps>=0&&steps<=120000){next.put(day.toString(),steps);added++;}
                }catch(Exception ignored){}
                p.edit().putString("steps",next.toString()).remove("week-at").apply();
                Toast.makeText(a,"本次读入 "+added+" 行，共 "+next.length()+" 天",Toast.LENGTH_LONG).show();
            }catch(Exception ignored){}
        }).setNeutralButton("清空步数",(d,i)->p.edit().remove("steps").remove("week-at").remove("week-copy").apply()).setNegativeButton("取消",null).show();
    }
}
