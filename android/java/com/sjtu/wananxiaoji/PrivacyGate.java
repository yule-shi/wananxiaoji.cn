package com.sjtu.wananxiaoji;
import android.app.*;
import android.app.job.JobScheduler;
import android.content.*;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;

/** Native, offline consent gate. No WebView or personal-record access before acceptance. */
final class PrivacyGate {
    private static final String VERSION="2026-12-14-draft-1";
    static final String TERMS="晚安小记 使用条款（测试版草案）\n适用版本：Android 1.8.0-cn｜拟定日期：2026年12月14日\n运营者：晚安小记个人开发者（正式发布前须填写真实姓名及有效的私密联系方式）。\n\n1. 服务范围\n晚安小记用于作息记录、睡前收尾、日程整理、提醒与一般性行为支持。测试阶段仅面向年满18周岁的用户。它不是医疗器械、诊疗、心理治疗或紧急救助服务，不提供疾病诊断或疗效保证；AI建议、睡眠分期和规律分析可能有误，请结合实际情况判断，必要时寻求专业帮助。\n\n2. 使用规则\n请仅导入您有权处理的记录、账号及资料，遵守第三方平台规则，不上传他人未经授权的信息，不利用本应用实施违法活动、破解或干扰第三方服务。请妥善保护设备、登录凭据及导出文件。\n\n3. 功能与风险\n校园、小米、Canvas、云盘和AI连接为可选功能；部分接入并非官方授权接口，不代表校方或平台背书。平台接口、网络或系统限制可能造成延迟、遗漏或中断，重要课程、考试、预约和截止日期应以官方信息为准。请勿依赖本应用完成紧急提醒。更新、卸载或设备故障可能导致本机记录丢失，请自行选择适当备份。\n\n4. 用户权利与责任\n您可以停止使用、关闭可选功能、删除或导出记录，具体见隐私政策。我们依法承担应由运营者承担的责任，不以本条款排除消费者法定权利或免除因故意、重大过失造成损害的责任。\n\n5. 条款变更及联系\n涉及处理目的、方式或信息种类等实质变化时，应重新告知并依法取得同意。争议适用中国大陆法律，依法协商或向有管辖权的人民法院处理。运营者联系方式待正式发布前补齐。";
    static final String POLICY="晚安小记 隐私政策（测试版草案）\n适用范围：Android 1.8.0-cn（117）及本次开屏修改，不适用于网页版。拟定日期：2026年12月14日。\n个人信息处理者：晚安小记个人开发者。真实姓名及有效私密联系方式须在正式发布前填写。\n\n一、基本记录\n本应用支持在本机保存您填写的作息目标、睡前微行动、熬夜原因、完成情况、晨起体感、睡眠记录、日程和待办、时间、偏好及提醒设置。用于记录、回顾、提醒和生成本机支持建议。您不需要注册晚安小记账号即可使用基本功能。睡眠、体感等健康相关资料按敏感个人信息审慎处理，需单独授权后处理；拒绝可选健康处理不应影响不依赖该资料的日程等功能。请不要输入身份证号码、病历或他人隐私。\n\n二、可选功能及信息流向\n以下功能须由您选择开启，拒绝不影响其他不依赖该功能的服务。\n（1）小米运动健康：通过小米登录/会话读取睡眠日期、起止时间、时长、分期等记录。长期健康记录模块可按所选类别读取睡眠历史、步数与距离、活动分钟、活动消耗、活动次数、运动记录、心率与静息心率、压力、血氧、体重、饮食记录及经期信息；也支持手动补充部分记录。处理目的是作息与活动规律回顾。健康及经期等信息属于或可能属于敏感个人信息；应逐类别单独同意。读取可能因非官方接口而失败；断开连接后原有记录可能保留在本机。\n（2）校园及Canvas：经您选择登录交大相关校园服务、学习通，保存必要的会话信息（如Cookie）；读取课表、考试、场地预约、作业、名称、起止时间及截止日期。Canvas 可使用您提供的个人日历订阅链接，链接是敏感凭据。相关请求发送给对应学校或学习平台。导入仅供日程核对与提醒，不代表官方记录。\n（3）系统日历及笔记：您授权后读取选中日历未来30天有明确时间的事项、名称和起止时间；不读取备注、不修改系统日历。通过分享或粘贴导入的笔记文字在本机解析，确认后存为待办。请勿分享无关私人资料。\n（4）坚果云：启用后使用您提供的账号及应用专用密码，通过HTTPS访问dav.jianguoyun.com，将应用的records记录文件同步到您的坚果云空间，可能包含睡眠、体感、待办、校园日程及设置；冲突时可在本机保留同步副本。此版本未实现记录文件的应用层端到端加密，云服务方可能接触文件内容。关闭同步不等于删除远端文件；请在自己的云盘删除相应文件及历史版本。长期健康档案是否包含在同步文件中须在正式发布前进一步验证。\n（5）DeepSeek主动建议：默认关闭。开启后通过api.deepseek.com向DeepSeek发送为晨起、白天、睡前或周回顾生成的结构化摘要，包括日期、作息目标、睡眠时长及起止、估算深睡/觉醒、晨起体感、熬夜原因与行动完成情况、近7日记录及90日统计、日程时间段和类型、待办序号/时间/安排状态。启用额外活动统计分享后，还可能发送活动与睡眠的分组对照。当前摘要构造未直接使用任务原始标题；不能承诺摘要匿名或无法重新识别。使用用户配置的API凭据进行请求，返回内容用于本机建议与通知。第三方保存期限、处理地点及权利渠道须在正式开放此功能前核实并告知，不能用本政策替代单独同意。\n（6）屏幕使用情况：您主动开启使用情况访问，并选择相关睡前监测时，使用Android系统提供的使用事件估算指定时段的屏幕/解锁使用时长，用于回顾睡前行动，不读取屏幕内容、聊天正文或按键内容。该权限范围较大，可在系统设置关闭。\n（7）通知、准时提醒、开机恢复和桌面小部件：用于按设置发送睡前、日程及AI建议提醒，恢复任务调度或展示待办。锁屏及桌面可能被他人看到。联网与网络状态权限用于可选联网功能及连接状态检查；震动用于提醒。此版声明的权限不包含摄像头、麦克风、通讯录、定位权限。\n\n三、存储及保护\n普通记录以应用私有存储内的可读JSON等形式保存，不等于所有数据均已加密；部分凭据由Android Keystore保护。应用禁止明文HTTP及系统自动备份。记录通常保留至您删除或清除应用数据；云端副本、导出文件、平台自身记录由相应存储方管理，具体删除及保存期限应在发布前确认。当前未发现核心本机记录自动提交给开发者专用服务器的机制；这不等于开启可选功能后数据不离开设备。第三方会按其服务规则处理网络请求及相关信息。未经授权不应出售、用于广告画像或公开个人记录；依法必须披露的除外。\n\n四、您的选择和权利\n您可以在应用设置或相应连接入口关闭同步、AI、通知等，在Android设置撤销系统日历和使用情况权限；撤回不影响此前合法处理。您有权查阅、复制、更正、删除个人信息及请求解释。可通过应用提供的记录编辑、导出和健康档案清除功能管理资料；清除应用数据会删除本机应用存储，请先按需备份。卸载/清除本机数据不删除云盘、第三方平台或已导出的文件。对于尚无应用内删除入口的缓存、凭据及权利请求，应由运营者提供可用的私密联系与处理渠道。开屏协议撤回后退出应用，暂停由本应用安排的后续任务；已提交第三方的请求不能保证撤回。\n\n五、第三方与敏感信息\n接收方包括您选择的小米服务、上海交通大学校园服务、Canvas、学习通、坚果云和DeepSeek；它们并非晚安小记运营者。发布前必须补齐各接收方准确主体、联系方式、隐私规则、数据保存期限、处理地点及境外提供情况，落实必要性说明、单独同意与个人信息保护影响评估。不能因您拒绝非必要处理而停用其他基础功能。未经核实的外部数据处理功能不得对外开放。\n\n六、未成年人、更新与联系\n本测试版仅供成年人试用，不主动面向未成年人。重大政策变更时重新征求同意。运营者身份、私密联系渠道、权利请求处理方式及期限待正式发布前补齐。本文件为源码测试草案，不可作为已经完成合规审查或可公开分发的声明。";
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("privacy-consent",Context.MODE_PRIVATE);}
    static boolean accepted(Context c){return VERSION.equals(prefs(c).getString("version",""));}
    static void pauseTasks(Context c){
        JobScheduler j=(JobScheduler)c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if(j!=null)j.cancelAll();
        NotificationManager n=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        if(n!=null)n.cancelAll();
        AgendaWidget.updateAll(c);
    }
    // Same design tokens as web/src/quiet.css (quiet180 warm theme).
    private static final int PAPER=0xfffaf9f6, INK=0xff202126, MUTED=0xff706f74,
        ACCENT=0xff6656a5, RULE=0xffe5e4df, FIELD=0xfff0efeb;
    private static int dp(Activity a,int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    private static TextView label(Activity a,String value,int size,int color){
        TextView v=new TextView(a);v.setText(value);v.setTextSize(size);v.setTextColor(color);
        v.setLineSpacing(dp(a,3),1f);v.setIncludeFontPadding(true);return v;
    }
    private static LinearLayout column(Activity a){
        LinearLayout v=new LinearLayout(a);v.setOrientation(LinearLayout.VERTICAL);return v;
    }
    private static android.graphics.drawable.GradientDrawable pill(int color,float radius){
        android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();
        d.setColor(color);d.setCornerRadius(radius);return d;
    }
    private static void gap(Activity a,LinearLayout parent,int height){
        parent.addView(new View(a),new LinearLayout.LayoutParams(-1,dp(a,height)));
    }
    private static void rule(Activity a,LinearLayout parent){
        View v=new View(a);v.setBackgroundColor(RULE);parent.addView(v,new LinearLayout.LayoutParams(-1,Math.max(1,dp(a,1))));
    }
    private static TextView action(Activity a,String title,int color){
        TextView t=label(a,title,15,color);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(a,48));
        t.setPadding(dp(a,10),dp(a,9),dp(a,10),dp(a,9));t.setClickable(true);t.setFocusable(true);
        return t;
    }
    private static void link(Activity a,LinearLayout parent,String title,Runnable open){
        LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);row.setMinimumHeight(dp(a,54));
        row.setPadding(0,dp(a,10),0,dp(a,10));row.setClickable(true);row.setFocusable(true);
        TextView text=label(a,title,16,INK);row.addView(text,new LinearLayout.LayoutParams(0,-2,1));
        TextView arrow=label(a,"›",24,MUTED);row.addView(arrow);
        row.setOnClickListener(v->open.run());parent.addView(row,new LinearLayout.LayoutParams(-1,-2));
    }
    static void document(Activity a,String title,String content){
        final Dialog dialog=new Dialog(a,android.R.style.Theme_DeviceDefault_Light_NoActionBar);
        LinearLayout page=column(a);page.setBackgroundColor(PAPER);page.setFitsSystemWindows(true);
        LinearLayout bar=new LinearLayout(a);bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(a,12),dp(a,4),dp(a,24),dp(a,4));
        TextView back=action(a,"‹ 返回",ACCENT);back.setOnClickListener(v->dialog.dismiss());bar.addView(back);
        TextView heading=label(a,title,18,INK);heading.setGravity(Gravity.CENTER);heading.setTypeface(null,Typeface.BOLD);
        bar.addView(heading,new LinearLayout.LayoutParams(0,-2,1));bar.addView(new View(a),new LinearLayout.LayoutParams(dp(a,52),1));page.addView(bar);
        rule(a,page);
        ScrollView scroll=new ScrollView(a);scroll.setFillViewport(true);
        TextView text=label(a,content,15,INK);int pad=dp(a,24);text.setPadding(pad,pad,pad,pad);text.setTextIsSelectable(true);
        scroll.addView(text);page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        dialog.setContentView(page);dialog.show();
        Window w=dialog.getWindow();if(w!=null){w.setLayout(-1,-1);w.setStatusBarColor(PAPER);w.setNavigationBarColor(PAPER);
            w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);}
    }
    static void show(Activity a,Runnable continueApp){
        Window window=a.getWindow();window.setStatusBarColor(PAPER);window.setNavigationBarColor(PAPER);
        window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        // A scrollable native screen: no WebView, no loading of records or connections.
        ScrollView scroll=new ScrollView(a);scroll.setBackgroundColor(PAPER);scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);scroll.setFitsSystemWindows(true);
        LinearLayout page=column(a);int pad=dp(a,24);page.setPadding(pad,dp(a,10),pad,dp(a,16));
        TextView brand=label(a,"晚安小记",17,INK);brand.setTypeface(null,Typeface.BOLD);
        page.addView(brand,new LinearLayout.LayoutParams(-1,-2));
        // Reuses the exact fourth pet from pets.ts, converted to Android vector.
        LinearLayout hero=column(a);hero.setGravity(Gravity.CENTER);hero.setPadding(0,dp(a,20),0,dp(a,18));
        ImageView pet=new ImageView(a);pet.setImageResource(com.sjtu.wananxiaoji.cn.R.drawable.privacy_hedgehog);
        pet.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        pet.setScaleType(ImageView.ScaleType.FIT_CENTER);
        hero.addView(pet,new LinearLayout.LayoutParams(dp(a,174),dp(a,126)));
        gap(a,hero,12);
        TextView title=label(a,"今晚，慢慢来。",27,INK);title.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        title.setGravity(Gravity.CENTER);hero.addView(title,new LinearLayout.LayoutParams(-1,-2));
        gap(a,hero,8);
        TextView subtitle=label(a,"给一天留一点收尾的时间。",15,MUTED);subtitle.setGravity(Gravity.CENTER);
        hero.addView(subtitle,new LinearLayout.LayoutParams(-1,-2));page.addView(hero,new LinearLayout.LayoutParams(-1,-2));
        // No features or permissions are requested on this page.
        page.addView(new View(a),new LinearLayout.LayoutParams(1,0,1));
        TextView heading=label(a,"开始之前",17,INK);heading.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));page.addView(heading);
        gap(a,page,5);
        TextView summary=label(a,"你的作息和日程主要记录在本机。连接小米、校园服务、云端同步或 AI，由你决定。请先阅读以下协议。",14,MUTED);
        page.addView(summary);gap(a,page,12);rule(a,page);
        link(a,page,"使用条款",()->document(a,"使用条款",TERMS));rule(a,page);
        link(a,page,"隐私政策",()->document(a,"隐私政策",POLICY));rule(a,page);
        gap(a,page,12);
        CheckBox checked=new CheckBox(a);checked.setText("我已阅读并同意基本服务的使用条款与隐私政策，且已满 18 周岁。");
        checked.setTextColor(INK);checked.setTextSize(14);checked.setChecked(false);
        checked.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT));checked.setMinHeight(dp(a,48));
        checked.setPadding(0,dp(a,3),0,dp(a,3));page.addView(checked,new LinearLayout.LayoutParams(-1,-2));
        gap(a,page,13);
        TextView agree=action(a,"同意并继续  →",0xffffffff);agree.setMinHeight(dp(a,55));agree.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        agree.setBackground(pill(INK,dp(a,40)));agree.setEnabled(false);agree.setAlpha(.42f);
        checked.setOnCheckedChangeListener((v,on)->{agree.setEnabled(on);agree.setAlpha(on?1f:.42f);});
        agree.setOnClickListener(v->{if(!checked.isChecked())return;
            if(prefs(a).edit().putString("version",VERSION).putLong("acceptedAt",System.currentTimeMillis()).commit())continueApp.run();
            else Toast.makeText(a,"未能保存选择，请重试。",Toast.LENGTH_SHORT).show();});
        page.addView(agree,new LinearLayout.LayoutParams(-1,-2));
        TextView reject=action(a,"不同意，退出",MUTED);reject.setOnClickListener(v->a.finishAndRemoveTask());page.addView(reject);
        TextView note=label(a,"成年人测试版 · 协议草案",11,MUTED);note.setGravity(Gravity.CENTER);page.addView(note);
        scroll.addView(page,new ScrollView.LayoutParams(-1,-2));a.setContentView(scroll);
    }
    static void settings(Activity a){
        new AlertDialog.Builder(a).setTitle("使用条款与隐私")
            .setItems(new String[]{"使用条款","隐私政策","撤回基本服务同意并退出"},(d,n)->{
                if(n==0)document(a,"使用条款",TERMS);
                if(n==1)document(a,"隐私政策",POLICY);
                if(n==2)new AlertDialog.Builder(a).setTitle("撤回同意？").setMessage("本机记录不会自动删除。应用将退出，后续后台任务暂停；已提交给第三方的数据不会自动删除。")
                    .setNegativeButton("取消",null).setPositiveButton("撤回并退出",(x,y)->{
                        if(prefs(a).edit().clear().commit()){pauseTasks(a);a.finishAndRemoveTask();}
                    }).show();
            }).setNegativeButton("关闭",null).show();
    }
}
