package com.sjtu.wananxiaoji;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import java.util.Base64;
import org.json.JSONObject;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.HttpsURLConnection;

final class CloudConnection {
    private static final String ENDPOINT="https://dav.jianguoyun.com/dav/wanan-xiaoji-state-v1.json";
    private final Activity activity;
    private final SharedPreferences state;
    private final SecureStore secure;
    private final ExecutorService executor;
    private final Runnable changed;
    private final AtomicBoolean busy=new AtomicBoolean();
    private volatile String message="云端尚未连接。";
    private long lastAttempt;
    private boolean closed;
    private boolean conflict;
    private String conflictRemote,conflictEtag;

    CloudConnection(Activity activity,SharedPreferences state,SecureStore secure,ExecutorService executor,Runnable changed){
        this.activity=activity;this.state=state;this.secure=secure;this.executor=executor;this.changed=changed;
    }

    private final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable pending=()->sync(false);
    String summary(){
        if(!state.getBoolean("cloud-configured",false))return "本机记录 · 云端尚未连接";
        return message;
    }
    void close(){closed=true;handler.removeCallbacks(pending);}
    void queue(){
        if(!Consent.has(activity,"cloud"))return;
        
        if(closed)return;
        handler.removeCallbacks(pending);
        handler.postDelayed(pending,Math.max(1000,lastAttempt+31_000-System.currentTimeMillis()));
    }

    void sync(boolean manual){
        if(!Consent.has(activity,"cloud"))return;
        
        if(closed)return;
        if(!manual&&System.currentTimeMillis()-lastAttempt<30_000)return;
        JSONObject credentials;
        try{String text=secure.get("cloud");if(text.isEmpty())return;credentials=new JSONObject(text);}
        catch(Exception invalid){message="云端凭据暂不可用，请重新配置。";return;}
        if(!busy.compareAndSet(false,true))return;
        lastAttempt=System.currentTimeMillis();message="正在与云端核对…";
        executor.execute(()->{
            try{reconcile(credentials,manual);}
            catch(Exception unavailable){message="这次未连通云端，本机记录已保留。请在设置里重试。";}
            finally{busy.set(false);changed.run();}
        });
    }

    private void reconcile(JSONObject credentials,boolean manual)throws Exception{
        Result remote=get(credentials);
        if(remote.code==401||remote.code==403){message="云端未授权，请使用坚果云生成的应用密码。";return;}
        if(remote.code!=200&&remote.code!=404){message="云服务返回 "+remote.code+"，本机记录已保留。";return;}
        String local=state.getString("records",""),base=state.getString("cloud-base","");
        if(remote.code==404){
            if(!base.isEmpty()){message="云端记录文件已移除。请重新配置连接后再创建。";return;}
            if(local.isEmpty()){message="云端已连接，下一次保存记录时会创建云端副本。";return;}
            upload(credentials,local,"*");
            return;
        }
        validate(remote.body);
        String localHash=hash(local),remoteHash=hash(remote.body);
        if(localHash.equals(remoteHash)){ack(remote.body);return;}
        if(local.isEmpty()||!base.isEmpty()&&base.equals(localHash)){
            synchronized(state){
                if(!state.getString("records","").equals(local)){message="手机记录有新改动，稍后再次核对。";return;}
                state.edit().putString("records",remote.body).putString("cloud-base",remoteHash)
                        .putLong("cloud-synced",System.currentTimeMillis()).commit();
            }
            message="云端记录已取回。";changed.run();return;
        }
        if(!base.isEmpty()&&base.equals(remoteHash)){
            if(remote.etag.isEmpty()){message="云服务未返回版本标记，本次未覆盖云端文件。";return;}
            upload(credentials,local,remote.etag);return;
        }
        conflict=true;conflictRemote=remote.body;conflictEtag=remote.etag;
        message="手机和云端都有改动，请选择要继续使用的记录。";
        if(manual)activity.runOnUiThread(()->{if(!activity.isDestroyed())resolve();});
    }

    private void upload(JSONObject credentials,String local,String match)throws Exception{
        Result answer=request(credentials,"PUT",local,match);
        if(answer.code==412){message="云端出现新改动，请再同步一次后选择记录。";return;}
        if(answer.code<200||answer.code>=300){message="云端写入未完成（"+answer.code+"），本机记录已保留。";return;}
        ack(local);
        if(!hash(state.getString("records","")).equals(hash(local))){
            message="这一批已同步，手机的新改动等待下一次同步。";
            handler.postDelayed(pending,31000);
        }
    }

    private void ack(String text)throws Exception{
        state.edit().putString("cloud-base",hash(text)).putLong("cloud-synced",System.currentTimeMillis()).commit();
        conflict=false;message="已同步到云端。";
    }

    private void resolve(){
        if(!conflict){show();return;}
        final String remote=conflictRemote,etag=conflictEtag;
        new AlertDialog.Builder(activity).setTitle("有两份不同的记录")
                .setMessage("两份记录已保留。选择要继续使用的一份。")
                .setPositiveButton("使用云端记录",(dialog,which)->{
                    state.edit().putString("cloud-local-backup",state.getString("records",""))
                            .putString("records",remote).commit();
                    try{ack(remote);}catch(Exception ignored){}
                    changed.run();show();
                })
                .setNeutralButton("使用手机记录",(dialog,which)->{
                    if(etag==null||etag.isEmpty()){message="云服务缺少版本标记，本次未覆盖。";show();return;}
                    state.edit().putString("cloud-remote-backup",remote).commit();
                    executor.execute(()->{
                        try{upload(new JSONObject(secure.get("cloud")),state.getString("records",""),etag);}
                        catch(Exception error){message="上传未完成，另一份记录已留在手机。";}
                        activity.runOnUiThread(this::show);
                    });
                }).setNegativeButton("稍后决定",null).show();
    }

    void show(){
        if(!Consent.ask(activity,"cloud",this::show))return;
        
        String configured="";
        try{configured=secure.get("cloud");}catch(Exception ignored){}
        if(configured.isEmpty()){configure();return;}
        long last=state.getLong("cloud-synced",0);
        String details=message+(last>0?"\n最近完成 "+Instant.ofEpochMilli(last).atOffset(java.time.ZoneOffset.ofHours(8)).toLocalDateTime().toString().replace('T',' '):"");
        new AlertDialog.Builder(activity).setTitle("云端同步与换机").setMessage(details)
                .setPositiveButton(conflict?"处理两份记录":"立即同步",(dialog,which)->{if(conflict)resolve();else{sync(true);statusSoon();}})
                .setNeutralButton("连接设置",(dialog,which)->configure()).setNegativeButton("关闭",null).show();
    }

    private void statusSoon(){
        activity.runOnUiThread(()->new AlertDialog.Builder(activity).setTitle("正在同步").setMessage("同步完成情况会保存在此页。稍后可重新打开查看。").setPositiveButton("知道了",null).show());
    }

    private void configure(){
        LinearLayout form=new LinearLayout(activity);form.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(activity.getResources().getDisplayMetrics().density*20);form.setPadding(pad,8,pad,0);
        EditText account=new EditText(activity);account.setHint("坚果云账号邮箱");account.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText password=new EditText(activity);password.setHint("为晚安小记生成的应用密码");password.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        form.addView(account);form.addView(password);
        new AlertDialog.Builder(activity).setTitle("连接国内云端")
                .setMessage("注册坚果云后，在「第三方应用管理」为晚安小记生成应用密码。换手机时连接同一个账号即可取回云端记录。当前网页版尚未连接这份云端副本。")
                .setView(form)
                .setPositiveButton("保存连接",(dialog,which)->{
                    String user=account.getText().toString().trim(),pass=password.getText().toString().trim();
                    if(user.isEmpty()||pass.isEmpty()){message="请填写账号和应用密码。";show();return;}
                    try{
                        secure.put("cloud",new JSONObject().put("account",user).put("password",pass).toString());
                        state.edit().remove("cloud-base").remove("cloud-synced").putBoolean("cloud-configured",true).commit();
                        message="连接已保存，正在验证云端…";conflict=false;sync(true);statusSoon();
                    }catch(Exception error){message="未保存连接。";}
                    password.setText("");
                })
                .setNeutralButton("打开坚果云",(dialog,which)->activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.jianguoyun.com/"))))
                .setNegativeButton("关闭",null).show();
    }

    private Result get(JSONObject credentials)throws Exception{return request(credentials,"GET",null,null);}

    private static Result request(JSONObject credentials,String method,String body,String match)throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)new java.net.URI(ENDPOINT).toURL().openConnection();
        c.setInstanceFollowRedirects(false);c.setRequestMethod(method);c.setConnectTimeout(10000);c.setReadTimeout(15000);
        String auth=credentials.getString("account")+":"+credentials.getString("password");
        c.setRequestProperty("Authorization","Basic "+Base64.getEncoder().encodeToString(auth.getBytes(StandardCharsets.UTF_8)));
        c.setRequestProperty("Content-Type","application/json; charset=utf-8");c.setRequestProperty("Cache-Control","no-cache");
        if(match!=null)c.setRequestProperty("*".equals(match)?"If-None-Match":"If-Match",match);
        try{
            if(body!=null){c.setDoOutput(true);c.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));}
            int code=c.getResponseCode();
            String etag=c.getHeaderField("ETag");
            String text="";
            if(code==200&&"GET".equals(method))try(InputStream input=c.getInputStream()){text=NativeHttp.read(input,8_000_000);}
            return new Result(code,text,etag==null?"":etag);
        }finally{c.disconnect();}
    }

    private static String hash(String raw)throws Exception{
        // Hash the stored transport bytes. ETags guard conditional writes on the server.
        byte[] hash=MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
        StringBuilder text=new StringBuilder(64);for(byte value:hash)text.append(String.format(java.util.Locale.ROOT,"%02x",value&255));return text.toString();
    }

    private static void validate(String raw)throws Exception{
        JSONObject value=new JSONObject(raw);
        if(!value.has("profile")||!value.has("tonightPlan")||!value.has("latestWakeEvent")||!value.has("calendarDays")||!value.has("ddlItems")||!value.has("reasonPresets"))
            throw new IllegalArgumentException("Not a sleep record");
    }

    private static final class Result {
        final int code;final String body,etag;
        Result(int code,String body,String etag){this.code=code;this.body=body;this.etag=etag;}
    }
}
