package cn.zhixi.review;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {
    private WebView web;
    private ProgressSync progress;
    private ValueCallback<Uri[]> chooser;
    private String pendingExport;
    private static final int PICK = 42, SAVE = 43;

    @Override public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        progress=new ProgressSync(this); progress.schedule();
        applyTheme(false);

        web = new WebView(this);
        setContentView(web);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setBlockNetworkLoads(true);
        settings.setBuiltInZoomControls(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest request) {
                return !request.getUrl().toString().startsWith("file:///android_asset/");
            }
            @Override public boolean shouldOverrideUrlLoading(WebView w, String url) {
                return !url.startsWith("file:///android_asset/");
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView w, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (chooser != null) chooser.onReceiveValue(null);
                chooser = callback;
                try {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*");
                    startActivityForResult(i, PICK);
                    return true;
                } catch (Exception e) { chooser.onReceiveValue(null); chooser = null; return false; }
            }
        });
        web.addJavascriptInterface(new Bridge(), "AndroidOffline");
        web.loadUrl("file:///android_asset/index.html");
    }
    private void applyTheme(boolean dark) {
        getWindow().setStatusBarColor(dark ? 0xff23334b : 0xffe2eaf9);
        getWindow().setNavigationBarColor(dark ? 0xff172130 : 0xffe7ecf7);
        int flags = 0;
        if (!dark && android.os.Build.VERSION.SDK_INT >= 23) flags |= android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (!dark && android.os.Build.VERSION.SDK_INT >= 26) flags |= android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }
    @Override protected void onResume(){super.onResume();if(progress!=null)progress.maybe();}
    private class Bridge {
        @JavascriptInterface public String syncStatus(){return progress.status();}
        @JavascriptInterface public String syncJournal(){return progress.journal();}
        @JavascriptInterface public String syncWriteJournal(String json){return progress.putJournal(json);}
        @JavascriptInterface public void syncConnect(String repo,String token){progress.connect(repo,token);}
        @JavascriptInterface public void syncLogout(){progress.logout();}
        @JavascriptInterface public void syncAuto(boolean auto){progress.setAuto(auto);}
        @JavascriptInterface public void syncNow(){progress.sync(null);}
        @JavascriptInterface public void syncMaybe(){progress.maybe();}
        @JavascriptInterface public void setDark(boolean dark) { runOnUiThread(() -> applyTheme(dark)); }
        @JavascriptInterface public void exportJson(String fileName, String json) {
            runOnUiThread(() -> {
                pendingExport = json;
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("application/json");
                i.putExtra(Intent.EXTRA_TITLE, fileName.replaceAll("[/\\\\]", "_"));
                try { startActivityForResult(i, SAVE); }
                catch (Exception e) { pendingExport = null; Toast.makeText(MainActivity.this,"无法打开文件保存窗口",Toast.LENGTH_LONG).show(); }
            });
        }
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request,result,data);
        if(request == PICK && chooser != null) {
            chooser.onReceiveValue(result == RESULT_OK && data != null && data.getData() != null ? new Uri[]{data.getData()} : null);
            chooser = null;
        } else if(request == SAVE) {
            if(result == RESULT_OK && data != null && data.getData() != null && pendingExport != null) {
                try(OutputStream os = getContentResolver().openOutputStream(data.getData(),"w")) {
                    if(os == null) throw new Exception("No output stream");
                    os.write(pendingExport.getBytes(StandardCharsets.UTF_8));
                    Toast.makeText(this,"已保存学习备份",Toast.LENGTH_SHORT).show();
                } catch(Exception e) { Toast.makeText(this,"保存失败，请重试",Toast.LENGTH_LONG).show(); }
            }
            pendingExport = null;
        }
    }
    @Override public void onBackPressed() {
        web.evaluateJavascript("typeof view!=='undefined' && view!=='home' ? (go('home'), true) : false", value -> {
            if(!"true".equals(value)) super.onBackPressed();
        });
    }
    @Override protected void onDestroy() {
        if(chooser!=null) { chooser.onReceiveValue(null); chooser=null; }
        if(web!=null) { web.removeJavascriptInterface("AndroidOffline"); web.destroy(); }
        super.onDestroy();
    }
}


