package com.sjtu.wananxiaoji;

import android.app.Activity;
import android.os.Bundle;
import android.os.Message;
import android.content.*;
import android.net.Uri;
import android.net.http.SslError;
import android.view.ViewGroup;
import android.webkit.*;
import android.widget.*;
import java.util.*;

/** Official-site login surface, intentionally without any JavascriptInterface. */
public final class CampusLoginActivity extends Activity {
    private WebView web;
    private TextView status;
    private Button read;
    private String source;
    private boolean waitingForApp;
    private final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final ArrayList<WebView> popups=new ArrayList<>();
    private boolean academic(){return source.equals("courses")||source.equals("exams");}
    private String safeLabel(String value){try{java.net.URI uri=java.net.URI.create(value);return uri.getScheme()+"://"+(uri.getHost()==null?"":uri.getHost());}catch(Exception invalid){return "无法识别的地址";}}
    private void returnToApp(){
        startActivity(new Intent(this,MainActivity.class).putExtra("open-page",source.equals("courses")?"tonight":"ddl").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));finish();
    }
    private void status(String message){if(!isDestroyed())status.setText(message);}
    private org.json.JSONObject capture(){org.json.JSONObject value=CampusSync.capture(source,web.getUrl()==null?"":web.getUrl());try{value.put("_userAgent",web.getSettings().getUserAgentString());}catch(Exception ignored){}return value;}
    private void result(String message){
        if(isDestroyed())return;read.setEnabled(true);status(message);
        if(message.startsWith("读取成功"))new android.app.AlertDialog.Builder(this).setTitle("读取结果").setMessage(message)
            .setPositiveButton(source.equals("courses")?"返回今晚":"返回查看待办",(d,w)->returnToApp()).setNegativeButton("留在这里",null).show();
    }
    private boolean navigate(WebView view,String url){
        String parent=web.getUrl();
        if(CampusNavigation.appLogin(parent==null?"":parent,url)){
            try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE));waitingForApp=true;status("请在交我办确认登录，完成后返回此页。网页会继续完成登录。");}
            catch(ActivityNotFoundException unavailable){status("暂未找到可接收登录的交我办。可以在官方页面切换为 jAccount 密码／短信登录。");}
            return true;
        }
        String safe=CampusNavigation.https(url);
        if(safe.isEmpty()){status("没有打开这次跳转（"+safeLabel(url)+"）。仅支持学校／学习通官方网页，以及官方页面发起的交我办登录确认。");return true;}
        if(view!=web||!safe.equals(url)){web.loadUrl(safe);return true;}
        return false;
    }
    private WebViewClient client(){return new WebViewClient(){
        @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){return navigate(view,request.getUrl().toString());}
        @Override public boolean shouldOverrideUrlLoading(WebView view,String url){return navigate(view,url);}
        @Override public void onReceivedError(WebView view,WebResourceRequest request,WebResourceError error){if(request.isForMainFrame())status("网页暂未打开（"+error.getErrorCode()+"）："+error.getDescription()+"。可换入口或重试。");}
        @Override public void onReceivedHttpError(WebView view,WebResourceRequest request,WebResourceResponse response){if(request.isForMainFrame())status("官方页面暂时返回 "+response.getStatusCode()+"。可换入口或重试。");}
        @Override public void onReceivedSslError(WebView view,SslErrorHandler handler,SslError error){handler.cancel();status("此页面的安全连接未通过验证，已停止加载。请检查手机时间或网络后重试。");}
    };}
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        if(!Consent.has(this,"campus")){finish();return;}
        source=getIntent().getStringExtra("source");if(!CampusSync.valid(source)){finish();return;}
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(0xFFFAF9F5);
        LinearLayout bar=new LinearLayout(this);bar.setPadding(10,8,10,4);
        Button back=new Button(this);back.setText("返回");back.setOnClickListener(v->finish());bar.addView(back);
        read=new Button(this);read.setText("登录后读取并导入");bar.addView(read,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));root.addView(bar);
        status=new TextView(this);status.setTextSize(12);status.setPadding(16,4,16,8);status.setText("在官方页面完成本人登录，再点击上方读取。这里只导入课表、考试、已有预约或作业信息。");
        if(source.equals("venues")){
            Button orders=new Button(this);orders.setText("我的订单");
            orders.setOnClickListener(v->web.loadUrl("https://sports.sjtu.edu.cn/pc/#/Order"));
            root.addView(orders);
            status("登录交大体育后，点「我的订单」查看预约，再点「登录后读取并导入」。");
        }
        if(academic()){
            LinearLayout entries=new LinearLayout(this);
            Button portal=new Button(this);portal.setText("学在交大");entries.addView(portal,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));
            Button legacy=new Button(this);legacy.setText("教学信息服务网");entries.addView(legacy,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));root.addView(entries);
            portal.setOnClickListener(v->{status("请在学在交大官方页面完成登录。");web.loadUrl(source.equals("courses")?"https://j.sjtu.edu.cn/app/ui/timetable":"https://j.sjtu.edu.cn/app/ui/exam");});
            legacy.setOnClickListener(v->web.loadUrl("https://i.sjtu.edu.cn/jaccountlogin"));
        }
        if(source.equals("chaoxing")){
            LinearLayout entries=new LinearLayout(this);
            Button courses=new Button(this);courses.setText("我的课程");entries.addView(courses,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));
            Button tasks=new Button(this);tasks.setText("我的作业");entries.addView(tasks,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));root.addView(entries);
            courses.setOnClickListener(v->{status("在官方页面看到本人课程后，点击上方读取。");web.loadUrl("https://i.chaoxing.com/base?t="+System.currentTimeMillis());});
            tasks.setOnClickListener(v->{status("先读取列表。若缺少时间，可在网页打开作业详情再点读取，无需开始答题。");web.loadUrl("https://mooc1-api.chaoxing.com/mooc-ans/mooc2/work/all-task");});
        }
        root.addView(status);
        ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);root.addView(progress,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,5));
        web=new WebView(this);WebSettings settings=web.getSettings();settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);settings.setSupportMultipleWindows(true);
        CookieManager.getInstance().setAcceptCookie(true);CookieManager.getInstance().setAcceptThirdPartyCookies(web,true);
        web.setWebChromeClient(new WebChromeClient(){
            @Override public void onProgressChanged(WebView v,int p){progress.setProgress(p);}
            @Override public boolean onCreateWindow(WebView view,boolean dialog,boolean gesture,Message message){
                if(!gesture)return false;
                if(popups.size()>=8)return false;WebView popup=new WebView(CampusLoginActivity.this);popup.getSettings().setAllowFileAccess(false);popup.getSettings().setAllowContentAccess(false);popups.add(popup);popup.setWebViewClient(client());
                WebView.WebViewTransport transport=(WebView.WebViewTransport)message.obj;transport.setWebView(popup);message.sendToTarget();return true;
            }
        });
        web.setWebViewClient(client());
        web.setDownloadListener((url,ua,cd,mime,size)->status("这里用于登录和读取；资料下载请使用官方应用。"));
        root.addView(web,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1));setContentView(root);
        read.setOnClickListener(v->{
            if(academic()){
                String current=web.getUrl()==null?"":web.getUrl();
                if(!current.startsWith("https://i.sjtu.edu.cn/")&&!current.startsWith("https://j.sjtu.edu.cn/")){
                    // Use the same WebView cookie jar to complete the academic site's own SSO callback.
                    status("还停在登录页，请先在官方页面完成登录，看到自己的课表／考试后再读取。");return;
                }
            }
            CookieManager.getInstance().flush();read.setEnabled(false);status("正在验证登录和读取数据，请稍候…");
            String page=web.getUrl()==null?"":web.getUrl();
            if(source.equals("chaoxing")&&ChaoxingReader.detailUrl(page)){
                // Pick just the visible deadline label. Never invoke an answer button.
                web.evaluateJavascript("(document.body.innerText.match(/(?:截止时间|截至时间|结束时间)\\s*[:：]?\\s*(?:20\\d{2}[-.年\\/])?\\d{1,2}[-.月\\/]\\d{1,2}日?\\s+\\d{1,2}[:：]\\d{2}/g)||[]).join(' ')",value->{
                    if(isDestroyed())return;
                    try{
                        if(!page.equals(web.getUrl()))throw new IllegalStateException();
                        String label=(String)new org.json.JSONTokener(value).nextValue();
                        if(CampusData.absoluteDeadline(label).isEmpty()&&CampusData.shortDeadline(label).isEmpty())throw new IllegalStateException();
                        pickAssignment(label);
                    }catch(Exception e){result("本页没有读到明确截止时间。请返回「我的作业」读取列表。");}
                });return;
            }
            if(source.equals("chaoxing")&&ChaoxingPageScript.listUrl(page)){
                web.evaluateJavascript(ChaoxingPageScript.build(),value->{
                    if(isDestroyed())return;
                    if(!page.equals(web.getUrl())){result("读取时页面发生跳转，请先完成官方登录。");return;}
                    try{
                        Object decoded=new org.json.JSONTokener(value==null?"null":value).nextValue();org.json.JSONObject payload=new org.json.JSONObject((String)decoded);
                        if(payload.has("error")){result(payload.getString("error"));return;}
                        status("正在核对作业截止时间…");
                        CampusSync.fromChaoxingPage(this,payload.getString("html"),capture(),message->runOnUiThread(()->result(message)));
                    }catch(Exception error){result("当前作业列表未读取成功，请等待官方页面加载完成后再试。");}
                });return;
            }
            if(academic()){
                org.json.JSONObject term=CampusSync.term(this);
                CampusPageReader.read(this,web,source,term,(payload,error)->{
                    if(isDestroyed())return;read.setEnabled(true);
                    if(payload==null){status(error);return;}
                    String message=CampusSync.fromPage(this,source,payload,capture(),term);status(message);
                    if(message.startsWith("读取成功"))new android.app.AlertDialog.Builder(this).setTitle("读取结果").setMessage(message).setPositiveButton(source.equals("courses")?"返回今晚":"返回查看待办",(d,w)->returnToApp()).setNegativeButton("留在这里",null).show();
                });return;
            }
            CampusSync.sync(this,source,capture(),message->runOnUiThread(()->result(message)));
            handler.postDelayed(new Runnable(){public void run(){if(isDestroyed()||read.isEnabled())return;org.json.JSONObject info=CampusSync.status(CampusLoginActivity.this).optJSONObject(source);if(info!=null)status(info.optString("message"));handler.postDelayed(this,500);}},500);
        });
        String url=source.equals("chaoxing")?"https://passport2.chaoxing.com/login?loginType=1&newversion=true&fid=-1":source.equals("venues")?"https://sports.sjtu.edu.cn/pc/":source.equals("courses")?"https://j.sjtu.edu.cn/app/ui/timetable":"https://j.sjtu.edu.cn/app/ui/exam";
        web.loadUrl(url);
    }
    private void pickAssignment(String label)throws Exception{
        SharedPreferences records=ReminderScheduler.data(this);
        String snapshot=records.getString("records","");
        org.json.JSONObject root=new org.json.JSONObject(snapshot);
        org.json.JSONArray all=root.getJSONArray("ddlItems");
        List<Integer> indexes=new ArrayList<>();List<String> titles=new ArrayList<>();
        for(int i=0;i<all.length();i++){
            org.json.JSONObject row=all.getJSONObject(i);
            if("chaoxing".equals(row.optString("source"))&&!row.optBoolean("hidden")&&!row.optBoolean("completed")){
                indexes.add(i);titles.add(row.optString("title")+" · "+row.optString("courseOrGroup"));
            }
        }
        read.setEnabled(true);
        if(indexes.isEmpty()){status("请先从「我的作业」导入列表，再打开作业详情读取。");return;}
        status("请核对作业名称和时间。");
        new android.app.AlertDialog.Builder(this).setTitle(label+"\n选择对应的作业")
          .setItems(titles.toArray(new String[0]),(d,k)->{
            try{
                int index=indexes.get(k);
                org.json.JSONObject item=all.getJSONObject(index);
                org.json.JSONObject before=new org.json.JSONObject(item.toString());
                item.put("dueAt","");item.remove("deadlineNote");item.remove("partialDeadline");
                CampusData.detailTime(item,label,System.currentTimeMillis());
                ImportReview.prepare(item,before,System.currentTimeMillis());
                root.put("updatedAt",java.time.Instant.now().toString());
                synchronized(records){
                    if(!snapshot.equals(records.getString("records",""))||!records.edit().putString("records",root.toString()).commit())throw new IllegalStateException();
                }
                CampusSync.changed(this);result("读取成功，请到待办核对时间和年份，再保存。");
            }catch(Exception e){result("记录发生变更，请重新点击读取。");}
          }).setNegativeButton("取消",null).show();
    }
    @Override protected void onResume(){super.onResume();if(web!=null){web.onResume();if(waitingForApp){waitingForApp=false;status("已返回。请等待官方网页完成登录；若还停在确认页，可按页面提示重试。");}}}
    @Override protected void onPause(){if(web!=null)web.onPause();super.onPause();}
    @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);for(WebView popup:popups){popup.stopLoading();popup.destroy();}if(web!=null){web.stopLoading();web.destroy();}super.onDestroy();}
    @Override public void onBackPressed(){if(web!=null&&web.canGoBack())web.goBack();else super.onBackPressed();}
}
