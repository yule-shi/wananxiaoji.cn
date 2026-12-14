package com.sjtu.wananxiaoji;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.URI;
import java.security.SecureRandom;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;

final class XiaomiConnection {
    private final Activity activity;
    private final SharedPreferences state;
    private final SecureStore secure;
    private final ExecutorService executor;
    private final Runnable changed;
    private final AtomicBoolean syncing=new AtomicBoolean();
    private volatile String message="尚未连接小米账号。";
    private volatile int loginGeneration=0;
    private volatile boolean loggingIn;
    private volatile long lastAttempt=0;

    XiaomiConnection(Activity activity,SharedPreferences state,SecureStore secure,ExecutorService executor,Runnable changed){
        this.activity=activity;this.state=state;this.secure=secure;this.executor=executor;this.changed=changed;
    }

    void show(){
        if(!Consent.ask(activity,"mi",this::show))return;
        
        boolean connected=false;
        try{connected=!secure.get("xiaomi").isEmpty();}catch(Exception ignored){}
        if(connected&&message.equals("尚未连接小米账号。"))message="已保存小米连接。";
        String details=message+"\n\n连接后，在打开或回到 App 时自动读取近期睡眠，每 15 分钟最多自动检查一次。手表需先同步到小米运动健康云端。";
        if(connected){
            new AlertDialog.Builder(activity).setTitle("小米睡眠自动同步").setMessage(details)
                    .setPositiveButton("立即读取",(dialog,which)->{sync(true);showProgress();})
                    .setNeutralButton("断开连接",(dialog,which)->{
                        cancelLogin();HealthArchive.stop(activity);secure.remove("xiaomi");message="已断开小米连接。原有睡眠记录已保留。";show();
                    }).setNegativeButton("关闭",null).show();
        }else{
            new AlertDialog.Builder(activity).setTitle("实验连接小米云")
                    .setMessage("通过小米官方页面确认本人登录，默认只读取睡眠。其他项目需在「长期健康记录」中另行开启。这是非官方客户端协议，可能受小米版本和账号验证影响。\n\n用于续期的登录凭据属于小米账号级登录态，会加密保存在这台手机，不随睡眠记录上传云端。\n\n"+message)
                    .setPositiveButton(loggingIn?"重新开始登录":"我了解，继续",(dialog,which)->startLogin())
                    .setNegativeButton("关闭",null).show();
        }
    }

    private void showProgress(){
        new AlertDialog.Builder(activity).setTitle("正在读取").setMessage("结果会显示在此连接页。读取到真实记录后才会更新日历。").setPositiveButton("知道了",null).show();
    }

    void cancelLogin(){loginGeneration++;loggingIn=false;}

    private void startLogin(){
        final int generation=++loginGeneration;loggingIn=true;message="正在准备小米登录页面…";
        byte[] random=new byte[8];new SecureRandom().nextBytes(random);
        StringBuilder hex=new StringBuilder();for(byte b:random)hex.append(String.format(java.util.Locale.ROOT,"%02X",b&255));
        final String device=hex.toString();
        executor.execute(()->{
            try{
                XiaomiWire.Reply reply=XiaomiWire.get(XiaomiWire.accountUrl("https://account.xiaomi.com/longPolling/loginUrl?sid=miothealth&_json=true"),"deviceId="+device,15000);
                JSONObject qr=XiaomiWire.json(reply.body);
                if(reply.code!=200||qr.optInt("code",-1)!=0)throw new IllegalStateException("QR unavailable");
                URI approve=XiaomiWire.accountUrl(qr.getString("loginUrl")),poll=XiaomiWire.accountUrl(qr.getString("lp"));
                if(generation!=loginGeneration)return;
                activity.runOnUiThread(()->{
                    if(activity.isDestroyed()||generation!=loginGeneration)return;
                    new AlertDialog.Builder(activity).setTitle("在小米页面确认")
                            .setMessage("打开小米官方页面，确认本人登录，然后回到晚安小记。此链接几分钟内有效。")
                            .setPositiveButton("打开小米确认页",(dialog,which)->{
                                try{activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(approve.toString())));}
                                catch(RuntimeException unavailable){message="未打开系统浏览器，请重新开始连接。";}
                            }).setNegativeButton("取消",(dialog,which)->cancelLogin()).show();
                });
                XiaomiWire.Reply result=XiaomiWire.get(poll,"deviceId="+device,125000);
                if(generation!=loginGeneration)return;
                JSONObject resultBody=XiaomiWire.json(result.body);
                if(resultBody.optInt("securityStatus",0)!=0){
                    String url=resultBody.optString("notificationUrl","");
                    if(url.startsWith("/"))url="https://account.xiaomi.com"+url;
                    final URI confirmation=XiaomiWire.accountUrl(url);
                    loggingIn=false;message="小米要求额外的安全确认，完成后请重新开始连接。";
                    activity.runOnUiThread(()->{
                        if(activity.isDestroyed()||generation!=loginGeneration)return;
                        new AlertDialog.Builder(activity).setTitle("小米安全确认").setMessage(message)
                                .setPositiveButton("打开小米页面",(d,w)->activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(confirmation.toString()))))
                                .setNegativeButton("稍后",null).show();
                    });
                    return;
                }
                JSONObject session=XiaomiWire.exchange(XiaomiWire.accepted(result,null),device);
                if(generation!=loginGeneration)return;
                secure.put("xiaomi",session.toString());loggingIn=false;message="小米登录已确认，正在读取睡眠。";sync(true);
            }catch(Exception denied){
                if(generation!=loginGeneration)return;
                loggingIn=false;message="这次登录没有完成。若小米要求额外确认，请在小米页面处理后重试。";
            }
        });
    }

    void sync(boolean explicit){
        if(!Consent.has(activity,"mi"))return;
        
        JSONObject stored;
        try{String text=secure.get("xiaomi");if(text.isEmpty())return;stored=new JSONObject(text);}
        catch(Exception invalid){message="登录凭据暂不可用，请重新连接。";return;}
        if(!explicit&&System.currentTimeMillis()-lastAttempt<15*60_000)return;
        if(!syncing.compareAndSet(false,true))return;
        final int generation=loginGeneration;
        HealthArchive.start(activity,explicit);
        lastAttempt=System.currentTimeMillis();message="正在读取小米云睡眠…";
        executor.execute(()->{
            try{
                JSONObject session=stored;JSONArray rows;
                try{rows=XiaomiWire.sleepRows(session);}
                catch(XiaomiWire.LoginExpired expired){
                    session=XiaomiWire.renew(session);
                    if(generation!=loginGeneration)return;
                    secure.put("xiaomi",session.toString());rows=XiaomiWire.sleepRows(session);
                }
                if(generation!=loginGeneration)return;
                Map<String,JSONObject> parsed=XiaomiSleep.normalize(rows);
                if(parsed.isEmpty()){message="小米云已响应，但近一周没有读到可用的夜间睡眠。请确认运动健康已开启云同步。";return;}
                synchronized(state){
                    String current=state.getString("records","");
                    if(current.isEmpty()){message="请先返回主页，再读取睡眠。";return;}
                    String next=XiaomiSleep.merge(current,parsed);
                    if(!state.edit().putString("records",next).putLong("xiaomi-synced",System.currentTimeMillis()).commit())throw new IllegalStateException("Storage unavailable");
                }
                message="已从小米云读取 "+parsed.size()+" 晚睡眠。";changed.run();
            }catch(XiaomiWire.LoginExpired denied){message="小米登录已失效，请断开后重新确认登录。";}
            catch(Exception unavailable){message="这次没有读到完整的睡眠数据。原有记录已保留，可稍后重试。";}
            finally{syncing.set(false);}
        });
    }
}
