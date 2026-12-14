package cn.wananxiaoji.campus;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.webkit.*;
import java.io.*;
import java.util.Locale;

/** No internet permission, login, persistent grant, JS interface or analytics. */
public final class Trial extends Activity {
    private WebView web;
    private int generation;
    private boolean picking, reading;
    private static final int CHOOSE=16;
    private static final int LIMIT=1024*1024;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private final Runnable clear=()->reset();
    private long pausedAt;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(null);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        web=new WebView(this);
        web.setBackgroundColor(0xfffaf9f5);
        web.setSaveEnabled(false);
        web.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        web.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i.consumeSystemWindowInsets();
        });
        CookieManager.getInstance().setAcceptCookie(false);
        WebSettings s=web.getSettings();
        s.setBlockNetworkLoads(true); s.setAllowFileAccess(false); s.setAllowContentAccess(false);
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(false); s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r){
                String target=r.getUrl().toString();
                if(r.isForMainFrame() && r.hasGesture() &&
                    ("https://oc.sjtu.edu.cn/calendar".equals(target) || "https://oc.sjtu.edu.cn/".equals(target))){
                    try{ startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl()).addCategory(Intent.CATEGORY_BROWSABLE)); }
                    catch(RuntimeException ex){notice("请在系统浏览器打开 oc.sjtu.edu.cn");}
                }
                return true;
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
                return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
            }
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> token,FileChooserParams opts) {
                token.onReceiveValue(null);
                if(picking || reading) return true;
                Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                  .setType("*/*").putExtra(Intent.EXTRA_LOCAL_ONLY,true);
                try {picking=true;startActivityForResult(i,CHOOSE);}
                catch(RuntimeException e){picking=false; notice("无法打开文件选择器，可手动核对");}
                return true;
            }
        });
        setContentView(web);
        reset();
    }
    private void notice(String msg){android.widget.Toast.makeText(this,msg,android.widget.Toast.LENGTH_LONG).show();}
    private void reset(){
        generation++; reading=false; picking=false;
        if(web==null)return;
        try(InputStream src=getAssets().open("index.html"); ByteArrayOutputStream html=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];int n;
            while((n=src.read(buf))>0)html.write(buf,0,n);
            web.loadDataWithBaseURL("https://offline.invalid/",html.toString("UTF-8"),"text/html","UTF-8",null);
        }catch(IOException e){finish();}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=CHOOSE || !picking)return;
        picking=false;
        if(result!=RESULT_OK || data==null)return;
        Uri uri=data.getData();
        if(uri==null || !"content".equals(uri.getScheme())){notice("请选手机里的 .ics 文件");return;}
        final int round=generation;
        reading=true;
        web.evaluateJavascript("window.busyFile()",null);
        new Thread(()->{
            String payload="";
            try {
                try(android.database.Cursor c=getContentResolver().query(uri,new String[]{"_display_name"},null,null,null)){
                    if(c==null || !c.moveToFirst() || !c.getString(0).toLowerCase(Locale.ROOT).endsWith(".ics"))throw new IOException();
                }
                try(InputStream in=getContentResolver().openInputStream(uri); ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    byte[] buf=new byte[8192];int n;
                    while((n=in.read(buf))>0){
                        if(out.size()+n>LIMIT)throw new IOException();
                        out.write(buf,0,n);
                    }
                    payload=android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP);
                }
            }catch(Exception ignored){}
            final String safe=payload;
            runOnUiThread(()->{
                if(web==null || generation!=round)return;
                reading=false;
                web.evaluateJavascript("window.fromPhone('"+safe+"')",null);
            });
        }).start();
    }
    @Override protected void onPause(){super.onPause();pausedAt=SystemClock.elapsedRealtime();timer.postDelayed(clear,300000);}
    @Override protected void onResume(){super.onResume();timer.removeCallbacks(clear);if(pausedAt>0 && SystemClock.elapsedRealtime()-pausedAt>=300000)reset();pausedAt=0;}
    @Override public void onBackPressed(){
        if(web!=null)web.evaluateJavascript("window.goBack()",v->{if("false".equals(v))finish();});
    }
    @Override protected void onDestroy(){
        timer.removeCallbacks(clear);generation++;
        if(web!=null){web.destroy();web=null;}
        super.onDestroy();
    }
}
