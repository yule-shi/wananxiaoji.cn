package com.sjtu.wananxiaoji;

import android.app.*;
import android.app.job.JobScheduler;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import com.sjtu.wananxiaoji.cn.R;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Local-only first screen. No WebView, remote assets or device identifiers. */
final class Consent {
    private static final String VERSION="2026-12-14.1";
    static final String[] KEYS={"mi","history","ai","cloud","campus","todo","screen"};
    static final String[] NAMES={"小米睡眠","长期健康档案","DeepSeek 主动建议","坚果云同步","校园连接","待办来源","收尾核对"};
    static final String[] PURPOSES={
        "使用小米登录会话读取敏感的睡眠记录，返回应用时可自动更新。实验接口可能失效。",
        "按勾选项目从小米补读运动、心率、体重、饮食或经期等敏感记录，本机加密保存，可在后台更新。需另开小米睡眠。",
        "开启后会用你的 API Key 向深度求索发送作息、体感、日程时间和统计摘要，生成建议。时间组合可能识别个人，会产生 API 费用。",
        "开启后坚果云将收到整份日记状态，可能包括睡眠、体感、日程与地点。云文件未经端到端加密，账号泄露可能暴露这些内容。",
        "登录后可读取课程、考试、作业和预约，并保存会话用于同步。请先确认学校与平台允许。会话泄露可能影响账号安全。",
        "按选择读取系统日历、分享的文字或向交大请求 Canvas 日程。保存的订阅链接可访问私人日历，连接后可能自动更新。",
        "授权后在本机核对收尾到起床间的亮屏与解锁状态，保存核对结果。系统授予的访问范围更广，可在系统设置撤销。"
    };
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("wanan-privacy",Context.MODE_PRIVATE);}
    static boolean ok(Context c){return VERSION.equals(prefs(c).getString("terms",""));}
    static boolean has(Context c,String key){return ok(c)&&VERSION.equals(prefs(c).getString(key,""));}
    static boolean ask(Activity a,String key,Runnable next){
        if(!ok(a)||a.isFinishing()||a.isDestroyed())return false;
        if(has(a,key))return true;
        for(int i=0;i<KEYS.length;i++)if(KEYS[i].equals(key)){
            new AlertDialog.Builder(a).setTitle(NAMES[i]).setMessage(PURPOSES[i]+"\n\n如曾配置，同意后可能恢复原设置。拒绝不影响手动记录。")
              .setPositiveButton("单独同意",(d,b)->{
                  if(ok(a)&&prefs(a).edit().putString(key,VERSION).putLong(key+"-time",System.currentTimeMillis()).commit())next.run();
              }).setNegativeButton("暂不开启",null).show();
            break;
        }
        return false;
    }
    private static int dp(Context a,int v){return Math.round(a.getResources().getDisplayMetrics().density*v);}
    private static TextView text(Activity a,LinearLayout parent,String label,int sp,int color,boolean bold){
        TextView t=new TextView(a);t.setText(label);t.setTextSize(sp);t.setTextColor(color);t.setLineSpacing(dp(a,3),1);
        t.setGravity(Gravity.CENTER);if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        parent.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;
    }
    static void document(Activity a,boolean privacy){
        String title=privacy?"隐私政策":"使用条款";
        StringBuilder body=new StringBuilder();
        try(BufferedReader r=new BufferedReader(new InputStreamReader(a.getAssets().open("legal/"+(privacy?"privacy":"terms")+".txt"),StandardCharsets.UTF_8))){
            String s;while((s=r.readLine())!=null)body.append(s).append('\n');
        }catch(IOException e){Toast.makeText(a,"文档不可用，请重新下载安装包",Toast.LENGTH_LONG).show();return;}
        ScrollView scroll=new ScrollView(a);TextView t=new TextView(a);t.setText(body);t.setTextIsSelectable(true);t.setTextSize(16);t.setLineSpacing(dp(a,5),1);
        int p=dp(a,22);t.setPadding(p,p,p,p);scroll.addView(t);
        new AlertDialog.Builder(a).setTitle(title).setView(scroll).setPositiveButton("返回",null).show();
    }
    static void start(Activity a){
        int ink=0xff222328,accent=0xff655492,p=dp(a,24);
        a.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        ScrollView scroll=new ScrollView(a);scroll.setBackgroundColor(0xfffaf9f5);scroll.setFillViewport(true);scroll.setFitsSystemWindows(true);
        LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);box.setGravity(Gravity.CENTER);box.setPadding(p,p,p,p);
        scroll.addView(box);a.setContentView(scroll);
        ImageView logo=new ImageView(a);logo.setImageResource(R.drawable.privacy_pet);box.addView(logo,dp(a,132),dp(a,96));
        text(a,box,"晚安小记",26,ink,true).setPadding(0,dp(a,12),0,dp(a,8));
        text(a,box,"今晚，给自己留一点时间",16,0xff56555d,false);
        TextView intro=text(a,box,"作息和待办默认留在手机里。睡眠和体感属于敏感信息，用于回顾你的作息，泄露可能暴露生活规律。\n\n手环、校园、云备份和智能建议由你单独决定，稍后可在设置中撤回。",15,ink,false);
        intro.setGravity(Gravity.START);intro.setPadding(0,p,0,dp(a,12));
        LinearLayout links=new LinearLayout(a);links.setOrientation(LinearLayout.HORIZONTAL);box.addView(links,-1,-2);
        for(boolean privacy:new boolean[]{false,true}){
            TextView link=text(a,links,privacy?"隐私政策  ›":"使用条款  ›",16,accent,true);
            link.setLayoutParams(new LinearLayout.LayoutParams(0,dp(a,52),1));link.setOnClickListener(v->document(a,privacy));
        }
        CheckBox basic=new CheckBox(a);basic.setText("我已满 18 岁，已阅读并同意上述条款和政策");basic.setTextSize(14);basic.setTextColor(ink);basic.setMinHeight(dp(a,48));box.addView(basic,-1,-2);
        CheckBox local=new CheckBox(a);local.setText("单独同意在本机处理我记录的睡眠与体感");local.setTextSize(14);local.setTextColor(ink);local.setMinHeight(dp(a,48));box.addView(local,-1,-2);
        Button yes=new Button(a);yes.setText("同意并开始");yes.setTextSize(16);yes.setTextColor(Color.WHITE);
        GradientDrawable bg=new GradientDrawable();bg.setColor(ink);bg.setCornerRadius(dp(a,28));yes.setBackground(bg);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(a,54));lp.topMargin=dp(a,16);box.addView(yes,lp);
        CompoundButton.OnCheckedChangeListener change=(v,b)->{boolean ready=basic.isChecked()&&local.isChecked();yes.setEnabled(ready);yes.setAlpha(ready?1f:.42f);};
        basic.setOnCheckedChangeListener(change);local.setOnCheckedChangeListener(change);change.onCheckedChanged(basic,false);
        yes.setOnClickListener(v->{
            if(!basic.isChecked()||!local.isChecked())return;
            if(prefs(a).edit().clear().putString("terms",VERSION).putLong("at",System.currentTimeMillis()).commit()){
                yes.setEnabled(false);a.recreate();
            }else Toast.makeText(a,"无法保存，请检查手机存储空间",Toast.LENGTH_LONG).show();
        });
        TextView no=text(a,box,"不同意并退出",15,0xff56555d,false);no.setMinHeight(dp(a,54));no.setOnClickListener(v->a.finishAndRemoveTask());
    }
    static void manage(Activity a){
        String[] list=new String[KEYS.length+4];list[0]="使用条款";list[1]="隐私政策";
        for(int i=0;i<KEYS.length;i++)list[i+2]=NAMES[i]+(has(a,KEYS[i])?"  ·  撤回授权":"  ·  未授权");
        list[list.length-2]="管理本机数据与系统权限";list[list.length-1]="撤回全部同意并退出";
        new AlertDialog.Builder(a).setTitle("使用条款与隐私").setItems(list,(d,n)->{
            if(n<2){document(a,n==1);return;}
            if(n==list.length-2){a.startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+a.getPackageName())));return;}
            boolean all=n==list.length-1;
            if(!all&&!has(a,KEYS[n-2])){new AlertDialog.Builder(a).setMessage(PURPOSES[n-2]+"\n\n如需授权，请到相应功能中开启。").setPositiveButton("知道了",null).show();return;}
            new AlertDialog.Builder(a).setTitle(all?"撤回全部同意？":"撤回"+NAMES[n-2]+"授权？")
            .setMessage("将停止后续处理并退出。已发送的请求无法撤销，记录、连接配置及系统权限仍保留。彻底清除请在系统应用信息中清除数据，并到各平台撤销授权。")
            .setNegativeButton("取消",null).setPositiveButton("撤回并退出",(x,y)->{
                SharedPreferences.Editor ed=prefs(a).edit();
                if(all)ed.clear();else{ed.remove(KEYS[n-2]).remove(KEYS[n-2]+"-time");if("mi".equals(KEYS[n-2]))ed.remove("history").remove("history-time");}
                if(!ed.commit()){Toast.makeText(a,"撤回未保存，请重试",Toast.LENGTH_LONG).show();return;}
                if(all){
                    a.getSystemService(JobScheduler.class).cancelAll();
                    a.getSystemService(NotificationManager.class).cancelAll();
                }
                ReminderScheduler.reschedule(a);AgendaWidget.updateAll(a);
                a.finishAffinity();
            }).show();
        }).setNegativeButton("关闭",null).show();
    }
}
