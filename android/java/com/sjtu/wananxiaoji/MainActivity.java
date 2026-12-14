package com.sjtu.wananxiaoji;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.SharedPreferences;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.BroadcastReceiver;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceResponse;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.Toast;

import java.util.Locale;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.io.OutputStream;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;


public class MainActivity extends Activity {

    private static final String ALLOWED_HOST = "appassets.androidplatform.net";
    private static final String ENTRY_URL = "https://appassets.androidplatform.net/sleep?client=android-apk";
    private static final String UA_SUFFIX = " WananXiaojiAndroid/1.8.1-cn";
    private static final String OFFLINE_BASE_URL = "https://offline.wananxiaoji.local/";
    private static final String OFFLINE_SCHEME = "wanan-offline";
    private static final String STATE_LAST_URL = "last_target_url";

    private static final int WARM_BG_COLOR = 0xFFFAF9F5;
    private static final int SAGE_ACCENT_COLOR = 0xFF2F5E40;
    private static final int PROGRESS_TRACK_COLOR = 0xFFE8E4D8;

    private final ExecutorService network = Executors.newFixedThreadPool(3);
    private SharedPreferences state;
    private XiaomiConnection xiaomi;
    private CloudConnection cloud;
    private SystemFeatures features;
    private BroadcastReceiver campusReceiver;
    private volatile String pendingOpenPage="";
    private String exportText;
    private ConnectivityManager connectivity;
    private ConnectivityManager.NetworkCallback networkCallback;
    private FrameLayout rootLayout;
    private WebView webView;
    private ProgressBar progressBar;
    private String lastTargetUrl = ENTRY_URL;
    private boolean showingOfflinePage = false;
    private boolean pendingMainFrameError = false;
    private int offlineRetryTapCount = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if(!Consent.ok(this)){Consent.start(this);return;}
        

        if (savedInstanceState != null) {
            String savedUrl = savedInstanceState.getString(STATE_LAST_URL);
            if (savedUrl != null && isAllowedAppUri(Uri.parse(savedUrl))) {
                lastTargetUrl = savedUrl;
            }
        }

        state = getSharedPreferences("wanan-state",MODE_PRIVATE);
        CampusSync.migrate(this);
        pendingOpenPage=getIntent().getStringExtra("open-page");
        features=new SystemFeatures(this);
        SecureStore secure = new SecureStore(this);
        cloud = new CloudConnection(this,state,secure,network,this::recordsChanged);
        xiaomi = new XiaomiConnection(this,state,secure,network,()->{ recordsChanged(); cloud.sync(false); });
        rootLayout = new FrameLayout(this);
        rootLayout.setBackgroundColor(WARM_BG_COLOR);
        rootLayout.setFitsSystemWindows(true);

        webView = new WebView(this);
        webView.setBackgroundColor(WARM_BG_COLOR);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        rootLayout.addView(
                webView,
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));

        progressBar = buildTopProgressBar();
        int barHeightPx = Math.max(2, Math.round(2.5f * getResources().getDisplayMetrics().density));
        FrameLayout.LayoutParams barParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                barHeightPx);
        barParams.gravity = Gravity.TOP;
        rootLayout.addView(progressBar, barParams);

        setContentView(rootLayout);
        if(savedInstanceState==null)rootLayout.post(()->new TodoConnections(this).shared(getIntent()));
        configureSystemBars(false);
        configureWebView();
        campusReceiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){recordsChanged();if(cloud!=null)cloud.queue();}};
        if(Build.VERSION.SDK_INT>=33)registerReceiver(campusReceiver,new IntentFilter(CampusSync.ACTION),Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(campusReceiver,new IntentFilter(CampusSync.ACTION));

        if (isNetworkAvailable()) webView.loadUrl(lastTargetUrl); else showOfflinePage();
        connectivity=(ConnectivityManager)getSystemService(Context.CONNECTIVITY_SERVICE);
        networkCallback=new ConnectivityManager.NetworkCallback(){
            @Override public void onLost(Network network){ checkOffline(); }
            @Override public void onCapabilitiesChanged(Network network,NetworkCapabilities capabilities){ checkOffline(); }
            private void checkOffline(){
                runOnUiThread(()->{if(webView!=null&&!showingOfflinePage&&!isNetworkAvailable())showOfflinePage();});
            }
        };
        if(connectivity!=null)try{connectivity.registerDefaultNetworkCallback(networkCallback);}catch(RuntimeException ignored){}
    }

    private ProgressBar buildTopProgressBar() {
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(0);
        bar.setVisibility(View.GONE);

        Drawable track = new ColorDrawable(PROGRESS_TRACK_COLOR);
        Drawable fill = new ClipDrawable(
                new ColorDrawable(SAGE_ACCENT_COLOR),
                Gravity.START,
                ClipDrawable.HORIZONTAL);
        LayerDrawable layers = new LayerDrawable(new Drawable[] { track, fill });
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.progress);
        bar.setProgressDrawable(layers);
        return bar;
    }

    @SuppressWarnings("deprecation")
    private void configureSystemBars(boolean dark) {
        Window window = getWindow();
        if (window == null) {
            return;
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS);
        int bg=dark?0xFF15161B:WARM_BG_COLOR;
        window.setStatusBarColor(bg);
        window.setNavigationBarColor(bg);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                int lightBars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(dark?0:lightBars, lightBars);
            }
        } else {
            View decor = window.getDecorView();
            int flags = decor.getSystemUiVisibility() | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            if(dark)flags &= ~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
            decor.setSystemUiVisibility(flags);
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @SuppressWarnings("deprecation")
    private void configureWebView() {
        WebSettings settings = webView.getSettings();
        String defaultUserAgent = settings.getUserAgentString();
        if (defaultUserAgent == null) {
            defaultUserAgent = "";
        }
        if (!defaultUserAgent.contains(UA_SUFFIX)) {
            settings.setUserAgentString(defaultUserAgent + UA_SUFFIX);
        }

        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        webView.addJavascriptInterface(new Bridge(),"WananNative");

        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        cookieManager.setAcceptThirdPartyCookies(webView, true);

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (showingOfflinePage) {
                    progressBar.setVisibility(View.GONE);
                    return;
                }
                if (newProgress >= 100) {
                    progressBar.setProgress(100);
                    progressBar.setVisibility(View.GONE);
                } else {
                    if (progressBar.getVisibility() != View.VISIBLE) {
                        progressBar.setVisibility(View.VISIBLE);
                    }
                    progressBar.setProgress(Math.max(8, newProgress));
                }
            }
        });

        webView.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri uri=request.getUrl();
                if (!ALLOWED_HOST.equalsIgnoreCase(uri.getHost()) || !"https".equalsIgnoreCase(uri.getScheme())) return null;
                String path=uri.getPath();
                String file;
                String mime;
                if ("/sleep".equals(path)||"/".equals(path)) { file="index.html";mime="text/html"; }
                else if ("/app.js".equals(path)) { file="app.js";mime="text/javascript"; }
                else if ("/app.css".equals(path)) { file="app.css";mime="text/css"; }
                else return new WebResourceResponse("text/plain","UTF-8",404,"Not Found",new HashMap<>(),new ByteArrayInputStream(new byte[0]));
                try {
                    Map<String,String> headers=new HashMap<>();headers.put("Cache-Control","no-store");
                    return new WebResourceResponse(mime,"UTF-8",200,"OK",headers,getAssets().open("app/"+file));
                } catch(Exception error) {
                    return new WebResourceResponse("text/plain","UTF-8",500,"Unavailable",new HashMap<>(),new ByteArrayInputStream(new byte[0]));
                }
            }
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (request == null || request.getUrl() == null) {
                    return false;
                }
                return handleUriNavigation(request.getUrl());
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                if (url != null && (url.startsWith(OFFLINE_BASE_URL) || "about:blank".equals(url))) {
                    progressBar.setVisibility(View.GONE);
                    return;
                }
                pendingMainFrameError = false;
                if (url != null) {
                    Uri parsed = Uri.parse(url);
                    if (isAllowedAppUri(parsed) && !isIcsDownloadUri(parsed)) {
                        lastTargetUrl = url;
                    }
                }
                progressBar.setVisibility(View.VISIBLE);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                progressBar.setVisibility(View.GONE);
                if (url != null && (url.startsWith(OFFLINE_BASE_URL) || "about:blank".equals(url))) {
                    if (pendingMainFrameError) {
                        showingOfflinePage = true;
                        pendingMainFrameError = false;
                    }
                    return;
                }
                if (url != null && !pendingMainFrameError) {
                    showingOfflinePage = false;
                    offlineRetryTapCount = 0;
                    if(webView!=null&&Consent.ok(MainActivity.this))CookieManager.getInstance().flush();
                    if(xiaomi!=null)xiaomi.sync(false);
                    if(cloud!=null)cloud.sync(false);
                }
            }

            @Override
            public void onReceivedError(
                    WebView view,
                    WebResourceRequest request,
                    WebResourceError error) {
                if (request == null || !request.isForMainFrame()) {
                    return;
                }
                Uri failedUri = request.getUrl();
                if (failedUri != null) {
                    String failedUrl = failedUri.toString();
                    if (failedUrl.startsWith(OFFLINE_BASE_URL) || "about:blank".equals(failedUrl)) {
                        return;
                    }
                    if (isAllowedAppUri(failedUri) && !isIcsDownloadUri(failedUri)) {
                        lastTargetUrl = failedUrl;
                    }
                }
                if (error != null && error.getDescription() != null) {
                    String desc = error.getDescription().toString();
                    if (desc.contains("ERR_ABORTED")) {
                        return;
                    }
                }
                showOfflinePage();
            }
        });

        webView.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(
                    String url,
                    String userAgent,
                    String contentDisposition,
                    String mimeType,
                    long contentLength) {
                if (url == null || url.isEmpty()) {
                    return;
                }
                openExternalUri(Uri.parse(url));
            }
        });
    }

    private boolean handleUriNavigation(Uri uri) {
        String scheme = uri.getScheme();
        if (scheme == null) {
            return false;
        }
        String lowerScheme = scheme.toLowerCase(Locale.US);

        if (OFFLINE_SCHEME.equals(lowerScheme)) {
            if ("retry".equalsIgnoreCase(uri.getHost())) {
                retryLastPage();
            }
            return true;
        }

        if ("bark".equals(lowerScheme)
                || "ntfy".equals(lowerScheme)
                || "mailto".equals(lowerScheme)
                || "tel".equals(lowerScheme)
                || "sms".equals(lowerScheme)) {
            openExternalUri(uri);
            return true;
        }

        if ("http".equals(lowerScheme) || "https".equals(lowerScheme)) {
            if (isIcsDownloadUri(uri)) {
                openExternalUri(uri);
                return true;
            }
            if (isAllowedAppUri(uri)) {
                showingOfflinePage = false;
                offlineRetryTapCount = 0;
                lastTargetUrl = uri.toString();
                return false;
            }
            openExternalUri(uri);
            return true;
        }

        if ("file".equals(lowerScheme)
                || "content".equals(lowerScheme)
                || "javascript".equals(lowerScheme)
                || "data".equals(lowerScheme)
                || "blob".equals(lowerScheme)) {
            return true;
        }

        openExternalUri(uri);
        return true;
    }

    private boolean isAllowedAppUri(Uri uri) {
        if (uri == null) {
            return false;
        }
        String scheme = uri.getScheme();
        String host = uri.getHost();
        return "https".equalsIgnoreCase(scheme)
                && ALLOWED_HOST.equalsIgnoreCase(host);
    }

    private boolean isIcsDownloadUri(Uri uri) {
        if (uri == null) {
            return false;
        }
        String path = uri.getPath();
        if (path == null) {
            return false;
        }
        String lowerPath = path.toLowerCase(Locale.US);
        return lowerPath.endsWith(".ics")
                || lowerPath.contains("/api/sleep-app/push/alarm.ics")
                || lowerPath.contains("/api/calendar/winddown.ics");
    }

    private void openExternalUri(Uri uri) {
        if (uri == null || uri.getScheme() == null) {
            return;
        }
        String lowerScheme = uri.getScheme().toLowerCase(Locale.US);
        if ("blob".equals(lowerScheme)) {
            Toast.makeText(this, "此类本地导出文件请用系统浏览器打开网页版保存", Toast.LENGTH_SHORT).show();
            return;
        }
        if ("file".equals(lowerScheme)
                || "javascript".equals(lowerScheme)
                || "data".equals(lowerScheme)) {
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, uri);
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, buildMissingAppMessage(lowerScheme), Toast.LENGTH_SHORT).show();
        }
    }

    private String buildMissingAppMessage(String scheme) {
        if ("bark".equals(scheme)) {
            return "未检测到 Bark 应用，可改用 ntfy 或日历闹钟提醒";
        }
        if ("ntfy".equals(scheme)) {
            return "未检测到 ntfy 应用，请先安装后再打开提醒链接";
        }
        if ("mailto".equals(scheme)) {
            return "未检测到系统邮件应用";
        }
        return "未找到可打开此链接的系统应用";
    }

    private void retryLastPage() {
        if (!isNetworkAvailable() && offlineRetryTapCount == 0) {
            offlineRetryTapCount++;
            webView.evaluateJavascript("window.showRetryNotice && window.showRetryNotice();", null);
            return;
        }
        offlineRetryTapCount = 0;
        showingOfflinePage = false;
        if (!isNetworkAvailable()) { showOfflinePage(); return; }
        progressBar.setVisibility(View.VISIBLE);
        webView.loadUrl(lastTargetUrl != null ? lastTargetUrl : ENTRY_URL);
    }

    private boolean isNetworkAvailable() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                return true;
            }
            Network active = cm.getActiveNetwork();
            if (active == null) {
                return false;
            }
            NetworkCapabilities caps = cm.getNetworkCapabilities(active);
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (RuntimeException e) {
            return true;
        }
    }

    private void showOfflinePage() {
        pendingMainFrameError = true;
        showingOfflinePage = true;
        offlineRetryTapCount = 0;
        progressBar.setVisibility(View.GONE);
        webView.stopLoading();
        webView.loadDataWithBaseURL(
                OFFLINE_BASE_URL,
                OFFLINE_HTML,
                "text/html",
                "UTF-8",
                OFFLINE_BASE_URL);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if(webView==null||!Consent.ok(this))return;
        
        ReminderScheduler.reschedule(this);
        AgendaWidget.updateAll(this);
        CampusSync.auto(this);
        TodoConnections.auto(this);
        SupportJob.foreground(this,false);
        if(webView!=null&&!showingOfflinePage)webView.evaluateJavascript("window.WananOpenPage&&window.WananOpenPage()",null);
        if (webView != null && !showingOfflinePage) {
            if (!isNetworkAvailable()) showOfflinePage();
            else { if(xiaomi != null) xiaomi.sync(false); if(cloud != null) cloud.sync(false); recordsChanged(); }
        }
        if (webView != null) {
            webView.onResume();
        }
    }

    @Override
    protected void onPause() {
        if(webView!=null&&Consent.ok(this))CookieManager.getInstance().flush();
        if (webView != null) {
            webView.onPause();
        }
        super.onPause();
    }

    @Override
    protected void onStop() {
        if(webView!=null&&Consent.ok(this))CookieManager.getInstance().flush();
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (lastTargetUrl != null) {
            outState.putString(STATE_LAST_URL, lastTargetUrl);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if(webView!=null&&!showingOfflinePage){
            webView.evaluateJavascript("window.QuietBack ? window.QuietBack() : false",v->{
                if(!"true".equals(v)&&!isFinishing())moveTaskToBack(true);
            });return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if(campusReceiver!=null)try{unregisterReceiver(campusReceiver);}catch(RuntimeException ignored){}
        if(connectivity!=null&&networkCallback!=null)try{connectivity.unregisterNetworkCallback(networkCallback);}catch(RuntimeException ignored){}
        if(cloud != null)cloud.close();
        if(xiaomi != null)xiaomi.cancelLogin();
        network.shutdownNow();
        if (webView != null) {
            if (rootLayout != null) {
                rootLayout.removeView(webView);
            }
            webView.stopLoading();
            webView.setWebChromeClient(null);
            webView.setWebViewClient(null);
            webView.setDownloadListener(null);
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    void recordsChanged() {
        CampusSync.migrate(this);
        ReminderScheduler.reschedule(this);
        AgendaWidget.updateAll(this);
        runOnUiThread(()->{
            if(webView != null && !showingOfflinePage)webView.evaluateJavascript("window.WananRecordsChanged&&window.WananRecordsChanged()",null);
        });
    }

    private void event(String name,JSONObject value) {
        runOnUiThread(()->{
            if(webView == null)return;
            webView.evaluateJavascript("window.WananResult&&window.WananResult("+JSONObject.quote(name)+","+value.toString()+")",null);
        });
    }

    void openXiaomi(){xiaomi.show();}
    void openCloud(){cloud.show();}

    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);
        if(webView==null||!Consent.ok(this))return;
        new TodoConnections(this).shared(intent);pendingOpenPage=intent.getStringExtra("open-page");
        if(webView!=null&&!showingOfflinePage)webView.evaluateJavascript("window.WananOpenPage&&window.WananOpenPage()",null);
    }

    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(webView==null||!Consent.ok(this))return;
        
        if(code==167){
            if(TodoConnections.allowed(this))new TodoConnections(this).calendar();
            else new android.app.AlertDialog.Builder(this).setTitle("未开启日历读取").setMessage("只有授权后才能选择系统日历。也可以分享或粘贴待办文本。")
                .setPositiveButton("应用设置",(d,i)->features.appSettings()).setNegativeButton("关闭",null).show();
        }
        if(code==150){
            ReminderScheduler.reschedule(this);
            Toast.makeText(this,ReminderScheduler.permitted(this)?"系统通知已允许，请再确认准时提醒权限。":"通知尚未允许，可在应用信息中开启。",Toast.LENGTH_LONG).show();
        }
    }

    public final class Bridge {
        @JavascriptInterface public String loadState() { CampusSync.migrate(MainActivity.this);return state.getString("records",""); }
        @JavascriptInterface public boolean saveState(String json,String expected) {
            if(json == null || json.length()>8_000_000)return false;
            try {
                JSONObject parsed=new JSONObject(json);
                if(!parsed.has("profile")||!parsed.has("calendarDays")||!parsed.has("ddlItems"))return false;
                boolean saved;
                synchronized(state){ if(!state.getString("records","").equals(expected))return false; saved=state.edit().putString("records",json).commit(); }
                if(saved){SupportJob.foreground(MainActivity.this,false);cloud.queue();ReminderScheduler.reschedule(MainActivity.this);AgendaWidget.updateAll(MainActivity.this);}
                return saved;
            } catch(Exception error){return false;}
        }
        @JavascriptInterface public void nightBars(boolean dark){runOnUiThread(()->configureSystemBars(dark));}
        @JavascriptInterface public void checkVersion(){
            runOnUiThread(()->Toast.makeText(MainActivity.this,"正在检查版本",Toast.LENGTH_SHORT).show());
            network.execute(()->{
                java.net.HttpURLConnection h=null;
                String message="未能连接 GitHub，可稍后重试";
                try{
                    h=(java.net.HttpURLConnection)new java.net.URL("https://raw.githubusercontent.com/yule-shi/wananxiaoji.cn/main/VERIFICATION.json").openConnection();
                    h.setInstanceFollowRedirects(false);h.setConnectTimeout(5000);h.setReadTimeout(6000);h.setUseCaches(false);
                    if(h.getResponseCode()==200){
                        java.io.ByteArrayOutputStream data=new java.io.ByteArrayOutputStream();
                        try(java.io.InputStream in=h.getInputStream()){
                            byte[] bytes=new byte[2048];int n;
                            while((n=in.read(bytes))!=-1){if(data.size()+n>65536)throw new java.io.IOException();data.write(bytes,0,n);}
                        }
                        JSONObject obj=new JSONObject(data.toString("UTF-8"));
                        if(getPackageName().equals(obj.getString("applicationId"))&&obj.getString("version").matches("[0-9.]{3,20}-cn"))
                            message=obj.getInt("versionCode")>118?"发现新版本 "+obj.getString("version"):"已经是最新版本";
                    }
                }catch(Exception ignored){}finally{if(h!=null)h.disconnect();}
                final String msg=message;
                runOnUiThread(()->{
                    if(isFinishing()||isDestroyed())return;
                    new android.app.AlertDialog.Builder(MainActivity.this).setTitle("版本 1.8.1").setMessage(msg)
                    .setPositiveButton("查看下载页",(dialog,button)->openExternalUri(Uri.parse("https://github.com/yule-shi/wananxiaoji.cn#readme")))
                    .setNegativeButton("关闭",null).show();
                });
            });
        }
        @JavascriptInterface public void openPrivacy(){runOnUiThread(()->Consent.manage(MainActivity.this));}
        @JavascriptInterface public boolean usageGranted(){return NightUsage.granted(MainActivity.this);}
        @JavascriptInterface public void usageSettings(){runOnUiThread(()->{Runnable open=()->NightUsage.settings(MainActivity.this);if(Consent.ask(MainActivity.this,"screen",open))open.run();});}
        @JavascriptInterface public int winddownResult(long start,long end){return NightUsage.check(MainActivity.this,state.getString("records",""),start,end);}
        @JavascriptInterface public void openHealthArchive(){runOnUiThread(()->HealthArchive.show(MainActivity.this));}
        @JavascriptInterface public void openXiaomi() { runOnUiThread(xiaomi::show); }
        @JavascriptInterface public String cloudSummary() { return cloud.summary(); }
        @JavascriptInterface public void openCloud() { runOnUiThread(cloud::show); }
        @JavascriptInterface public void openSystemFeatures() { runOnUiThread(features::show); }
        @JavascriptInterface public void openNotifications() { runOnUiThread(features::reminders); }
        @JavascriptInterface public void openSupport(){runOnUiThread(()->new SupportSettings(MainActivity.this).show());}
        @JavascriptInterface public String supportHome(){return SupportJob.home(MainActivity.this);}
        @JavascriptInterface public String scheduleSupport(String id,String clock,String date){
            if(id==null||id.length()>180||clock==null||date==null)return "请重新选择";
            try{
                synchronized(state){
                    JSONObject root=new JSONObject(state.getString("records",""));
                    String error=SupportData.schedule(root,id,clock,date,System.currentTimeMillis());
                    if(!error.isEmpty())return error;
                    if(!state.edit().putString("records",root.toString()).commit())return "保存失败";
                }
                recordsChanged();cloud.queue();SupportJob.foreground(MainActivity.this,false);return "";
            }catch(Exception e){return "请确认时间或刷新后重试";}
        }
        @JavascriptInterface public void openTodoSources() {runOnUiThread(()->new TodoConnections(MainActivity.this).show());}
        @JavascriptInterface public void addAgendaWidget() { runOnUiThread(features::pinWidget); }
        @JavascriptInterface public String appVersion() { return "1.8.1-cn"; }
        @JavascriptInterface public boolean examWeekReminderEnabled() { return ReminderScheduler.options(MainActivity.this).optBoolean("examWeekEnabled",true); }
        @JavascriptInterface public void openCampusConnections() { runOnUiThread(()->{pendingOpenPage="campus";new CampusConnections(MainActivity.this).show();}); }
        @JavascriptInterface public void openCampusSource(String source) { runOnUiThread(()->{if(CampusSync.valid(source)){pendingOpenPage="campus";new CampusConnections(MainActivity.this).login(source);}}); }
        @JavascriptInterface public void configureCampusTerm() { runOnUiThread(()->new CampusConnections(MainActivity.this).term()); }
        @JavascriptInterface public String campusStatus() { return CampusSync.status(MainActivity.this).toString(); }
        @JavascriptInterface public void syncCampus() { CampusSync.sync(MainActivity.this,null,null,null); }
        @JavascriptInterface public boolean updateCampusEvent(String id,boolean confirm) {
            if(id==null||id.length()>128)return false;
            try{synchronized(state){JSONObject root=new JSONObject(state.getString("records","{}"));org.json.JSONArray events=root.optJSONArray("campusEvents");if(events==null)return false;
                boolean found=false;for(int i=0;i<events.length();i++){JSONObject e=events.getJSONObject(i);if(!id.equals(e.optString("id")))continue;
                    if(confirm){if(!e.optBoolean("timeConfirmed")||"cancelled".equals(e.optString("status")))return false;e.put("status","active").put("userConfirmed",true);}
                    else e.put("userMuted",!e.optBoolean("userMuted",false));found=true;break;}
                root.put("updatedAt",java.time.Instant.now().toString());
                if(!found||!state.edit().putString("records",root.toString()).commit())return false;
            }CampusSync.changed(MainActivity.this);cloud.queue();return true;}catch(Exception failed){return false;}
        }
        @JavascriptInterface public boolean changeCampusItem(String id,String action) {
            if(id==null||id.length()>128||action==null)return false;
            try{synchronized(state){JSONObject next=CampusData.changeItem(new JSONObject(state.getString("records","{}")),id,action,System.currentTimeMillis());
                if(next==null||!state.edit().putString("records",next.toString()).commit())return false;
            }CampusSync.changed(MainActivity.this);cloud.queue();return true;}catch(Exception error){return false;}
        }
        @JavascriptInterface public String reviewImportedItem(String id,String payload) {
            if(id==null||id.length()>128||payload==null||payload.length()>8000)return "核对内容过长。";
            try{synchronized(state){JSONObject next=ImportReview.confirm(new JSONObject(state.getString("records","{}")),id,new JSONObject(payload),System.currentTimeMillis());
                if(!state.edit().putString("records",next.toString()).commit())return "这次没有保存，请重试。";
            }recordsChanged();cloud.queue();return "";}catch(Exception error){String message=error.getMessage();return message!=null&&message.matches("(?s).*[\\u4e00-\\u9fff].*")?message:"请检查名称、日期和时间是否完整。";}
        }
        @JavascriptInterface public String takeOpenPage() { synchronized(MainActivity.this){String page=pendingOpenPage;pendingOpenPage="";return page==null?"":page;} }
        @JavascriptInterface public void request(String identifier,String url,String method,String headers,String body) {
            if(identifier.length()>80||url.length()>2048||body.length()>1_000_000||headers.length()>5000)return;
            network.execute(()->{
                JSONObject result=new JSONObject();
                try { if(!Consent.has(MainActivity.this,"todo")||!"https://oc.sjtu.edu.cn".equals("https://"+android.net.Uri.parse(url).getHost()))throw new SecurityException();result=NativeHttp.perform(url,method,headers,body,state.getString("records","")); }
                catch(Exception error) {
                    try{result.put("error","没有连接到数据来源，请检查网络后重试。");}catch(Exception ignored){}
                }
                event(identifier,result);
            });
        }
        @JavascriptInterface public void exportFile(String name,String mime,String data) {
            if(!"sleep-bedtime-reminder.ics".equals(name)||!"text/calendar".equals(mime)||data.length()>300000)return;
            runOnUiThread(()->{
                if(exportText != null)return;
                exportText=data;
                Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType(mime).putExtra(Intent.EXTRA_TITLE,name);
                try {startActivityForResult(intent,110);}
                catch(RuntimeException unavailable){exportText=null;}
            });
        }
    }

    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(webView==null||!Consent.ok(this))return;
        
        if(request==110) {
            String content=exportText;exportText=null;
            if(result!=RESULT_OK||data==null||data.getData()==null||content==null)return;
            Uri destination=data.getData();
            network.execute(()->{
                try(OutputStream file=getContentResolver().openOutputStream(destination)) {
                    file.write(content.getBytes(StandardCharsets.UTF_8));
                    runOnUiThread(()->Toast.makeText(this,"已保存提醒日历",Toast.LENGTH_SHORT).show());
                } catch(Exception error) {
                    runOnUiThread(()->Toast.makeText(this,"这次没有写入文件",Toast.LENGTH_SHORT).show());
                }
            });
        }
    }

    private static final String OFFLINE_HTML = """
            <!doctype html>
            <html lang="zh-CN">
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover" />
              <title>晚安小记 离线安抚</title>
              <style>
                * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
                html, body {
                  margin: 0;
                  padding: 0;
                  min-height: 100%;
                  background: #FAF9F5;
                  color: #242925;
                  font-family: -apple-system, BlinkMacSystemFont, "Noto Sans SC", "PingFang SC", sans-serif;
                }
                body {
                  display: flex;
                  align-items: center;
                  justify-content: center;
                  padding: 24px 18px 32px;
                }
                .card {
                  width: 100%;
                  max-width: 390px;
                  background: #FFFFFF;
                  border: 1px solid #E7E3D7;
                  border-radius: 26px;
                  padding: 28px 22px 24px;
                  box-shadow: 0 10px 30px rgba(47, 94, 64, 0.06);
                  text-align: center;
                }
                .badge {
                  display: inline-block;
                  padding: 5px 12px;
                  border-radius: 999px;
                  background: #EEF3EF;
                  color: #2F5E40;
                  font-size: 12px;
                  font-weight: 600;
                  letter-spacing: 0.04em;
                }
                h1 {
                  margin: 14px 0 8px;
                  font-size: 21px;
                  line-height: 1.35;
                  font-weight: 700;
                  color: #1F2621;
                }
                .subtitle {
                  margin: 0;
                  font-size: 14px;
                  line-height: 1.65;
                  color: #5C675F;
                }
                .stage {
                  margin: 26px auto 14px;
                  width: 196px;
                  height: 196px;
                  display: flex;
                  align-items: center;
                  justify-content: center;
                  position: relative;
                }
                .ring-outer {
                  position: absolute;
                  width: 184px;
                  height: 184px;
                  border-radius: 50%;
                  background: #E7EFE9;
                  opacity: 0.72;
                  transform: scale(0.76);
                  will-change: transform, opacity;
                }
                .ring-inner {
                  position: relative;
                  width: 136px;
                  height: 136px;
                  border-radius: 50%;
                  background: #2F5E40;
                  color: #FAF9F5;
                  display: flex;
                  flex-direction: column;
                  align-items: center;
                  justify-content: center;
                  transform: scale(0.84);
                  will-change: transform;
                  box-shadow: 0 8px 22px rgba(47, 94, 64, 0.22);
                }
                .phase {
                  font-size: 16px;
                  font-weight: 600;
                  letter-spacing: 0.05em;
                }
                .count {
                  margin-top: 4px;
                  font-size: 28px;
                  font-weight: 700;
                  font-variant-numeric: tabular-nums;
                }
                .rhythm {
                  margin: 4px 0 0;
                  font-size: 13px;
                  color: #46574C;
                }
                .bar-wrap {
                  margin: 14px auto 8px;
                  width: 100%;
                  height: 6px;
                  border-radius: 999px;
                  background: #EFECE3;
                  overflow: hidden;
                }
                .bar-fill {
                  height: 100%;
                  width: 0%;
                  border-radius: 999px;
                  background: #2F5E40;
                }
                .meta {
                  font-size: 12px;
                  color: #6B756E;
                  min-height: 18px;
                }
                .note {
                  margin: 16px 0 18px;
                  padding: 11px 13px;
                  border-radius: 14px;
                  background: #F6F4EC;
                  color: #4B554E;
                  font-size: 13px;
                  line-height: 1.55;
                }
                .notice {
                  display: none;
                  margin: 0 0 12px;
                  padding: 9px 12px;
                  border-radius: 12px;
                  background: #EEF3EF;
                  color: #2F5E40;
                  font-size: 12.5px;
                  line-height: 1.5;
                }
                .actions {
                  display: flex;
                  gap: 10px;
                }
                .btn {
                  flex: 1;
                  display: inline-flex;
                  align-items: center;
                  justify-content: center;
                  min-height: 46px;
                  border-radius: 14px;
                  font-size: 15px;
                  font-weight: 600;
                  text-decoration: none;
                  border: 0;
                  cursor: pointer;
                }
                .btn-primary {
                  background: #2F5E40;
                  color: #FAF9F5;
                }
                .btn-secondary {
                  background: #EEF3EF;
                  color: #2F5E40;
                  max-width: 120px;
                }
              </style>
            </head>
            <body>
              <main class="card">
                <span class="badge">晚安小记 离线模式</span>
                <h1>暂时没有连上网络</h1>
                <p class="subtitle">你的记录不会丢失。先跟着做一轮 15 秒 4-4-7 慢呼吸，网络恢复后随时回到主页面。</p>

                <div class="stage" aria-live="polite">
                  <div class="ring-outer" id="ringOuter"></div>
                  <div class="ring-inner" id="ringInner">
                    <div class="phase" id="phaseText">慢慢吸气</div>
                    <div class="count" id="countText">4s</div>
                  </div>
                </div>

                <p class="rhythm" id="hintText">用鼻子轻柔吸气 4 秒 (4-4-7 共 15 秒)</p>
                <div class="bar-wrap"><div class="bar-fill" id="barFill"></div></div>
                <div class="meta" id="roundMeta">第 1 轮进行中，随时可暂停或重连</div>

                <div class="note">如果今晚没完成睡前小动作，我们又积累了一次经验。先让身体慢下来就好。</div>
                <div class="notice" id="retryNotice">目前还没检测到 Wi-Fi 或流量连接，呼吸节拍为你保留着；再点一次可强制尝试连接。</div>

                <div class="actions">
                  <button class="btn btn-secondary" type="button" id="toggleBtn">暂停</button>
                  <a class="btn btn-primary" href="wanan-offline://retry">重新连接</a>
                </div>
              </main>

              <script>
                (function () {
                  var CYCLE_MS = 15000;
                  var INHALE_MS = 4000;
                  var HOLD_MS = 4000;
                  var EXHALE_MS = 7000;

                  var ringOuter = document.getElementById("ringOuter");
                  var ringInner = document.getElementById("ringInner");
                  var phaseText = document.getElementById("phaseText");
                  var countText = document.getElementById("countText");
                  var hintText = document.getElementById("hintText");
                  var barFill = document.getElementById("barFill");
                  var roundMeta = document.getElementById("roundMeta");
                  var toggleBtn = document.getElementById("toggleBtn");
                  var retryNotice = document.getElementById("retryNotice");

                  var running = true;
                  var totalElapsed = 0;
                  var lastTick = Date.now();

                  function easeInOut(t) {
                    return 0.5 - 0.5 * Math.cos(Math.PI * t);
                  }

                  function render(ms) {
                    var completed = Math.floor(ms / CYCLE_MS);
                    var pos = ms % CYCLE_MS;
                    var progressPct = (pos / CYCLE_MS) * 100;
                    barFill.style.width = progressPct.toFixed(1) + "%";

                    var scaleInner = 0.84;
                    var scaleOuter = 0.76;
                    var outerOpacity = 0.58;

                    if (pos < INHALE_MS) {
                      var tIn = easeInOut(pos / INHALE_MS);
                      var remIn = Math.ceil((INHALE_MS - pos) / 1000);
                      phaseText.textContent = "慢慢吸气";
                      countText.textContent = remIn + "s";
                      hintText.textContent = "用鼻子轻柔吸气 4 秒 (4-4-7 共 15 秒)";
                      scaleInner = 0.84 + 0.20 * tIn;
                      scaleOuter = 0.76 + 0.28 * tIn;
                      outerOpacity = 0.58 + 0.30 * tIn;
                    } else if (pos < INHALE_MS + HOLD_MS) {
                      var remHold = Math.ceil((INHALE_MS + HOLD_MS - pos) / 1000);
                      phaseText.textContent = "轻柔停住";
                      countText.textContent = remHold + "s";
                      hintText.textContent = "放松肩膀与下巴，轻停 4 秒";
                      scaleInner = 1.04;
                      scaleOuter = 1.04;
                      outerOpacity = 0.88;
                    } else {
                      var exPos = pos - INHALE_MS - HOLD_MS;
                      var tEx = easeInOut(exPos / EXHALE_MS);
                      var remEx = Math.ceil((EXHALE_MS - exPos) / 1000);
                      phaseText.textContent = "缓缓呼气";
                      countText.textContent = remEx + "s";
                      hintText.textContent = "像吹凉热茶一样慢慢呼气 7 秒";
                      scaleInner = 1.04 - 0.20 * tEx;
                      scaleOuter = 1.04 - 0.28 * tEx;
                      outerOpacity = 0.88 - 0.30 * tEx;
                    }

                    ringInner.style.transform = "scale(" + scaleInner.toFixed(3) + ")";
                    ringOuter.style.transform = "scale(" + scaleOuter.toFixed(3) + ")";
                    ringOuter.style.opacity = outerOpacity.toFixed(3);

                    if (!running) {
                      roundMeta.textContent = "已暂停 (已完成 " + completed + " 轮)";
                    } else if (completed > 0) {
                      roundMeta.textContent = "已完成 " + completed + " 轮 15 秒慢呼吸，继续第 " + (completed + 1) + " 轮";
                    } else {
                      roundMeta.textContent = "第 1 轮进行中，随时可暂停或重连";
                    }
                  }

                  toggleBtn.addEventListener("click", function () {
                    running = !running;
                    lastTick = Date.now();
                    toggleBtn.textContent = running ? "暂停" : "继续";
                    render(totalElapsed);
                  });

                  window.showRetryNotice = function () {
                    retryNotice.style.display = "block";
                  };

                  render(0);
                  setInterval(function () {
                    var now = Date.now();
                    if (running) {
                      totalElapsed += Math.max(0, Math.min(250, now - lastTick));
                      render(totalElapsed);
                    }
                    lastTick = now;
                  }, 50);
                })();
              </script>
            </body>
            </html>
            """;
}
