package com.dongwon.sleeptimeline;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.provider.Settings;
import android.text.Html;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.net.URL;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** Local UI. Incoming shares only prefill a Play link. All writes require a native confirmation. */
public final class BlockActivity extends Activity {
    private WebView web;
    private boolean ready, confirming;
    private String shared;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (Intent.ACTION_SEND.equals(getIntent().getAction())) {
            CharSequence raw = getIntent().getCharSequenceExtra(Intent.EXTRA_TEXT);
            String id = raw == null ? null : BlockCatalog.fromPlay(raw.toString());
            shared = id == null ? "" : "https://play.google.com/store/apps/details?id=" + id;
        }
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(0xff10131b);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            frame.setOnApplyWindowInsetsListener((v, in) -> {
                android.graphics.Insets bars = in.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return in;
            });
        }
        web = new WebView(this);
        frame.addView(web);
        setContentView(frame);
        web.setBackgroundColor(0xff10131b);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setBlockNetworkLoads(true);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r){return true;}
            @Override public void onPageFinished(WebView v, String url) {
                if (!"file:///android_asset/block.html".equals(url)) return;
                ready = true;
                send("start",shared == null ? "null" : JSONObject.quote(shared));
                refresh();
            }
        });
        web.addJavascriptInterface(new Bridge(),"Block");
        web.loadUrl("file:///android_asset/block.html");
    }
    @Override protected void onResume() { super.onResume(); if (ready) refresh(); }
    @Override protected void onDestroy() {
        ready = false;
        worker.shutdownNow();
        web.removeJavascriptInterface("Block");
        web.destroy();
        super.onDestroy();
    }

    private void send(String method, String args) {
        runOnUiThread(() -> {
            if (ready && !isFinishing() && !isDestroyed()) web.evaluateJavascript(method+"("+args+")",null);
        });
    }
    private void message(String value) { send("notifyUser",JSONObject.quote(value)); }
    private void refresh() {
        JSONArray items = new JSONArray();
        for (Map.Entry<String,String> e: BlockStore.load(this).entries().entrySet())
            items.put(new JSONArray().put(e.getKey()).put(e.getValue()));
        send("statusChanged",AppBlockService.connected+","+items+","+EatsReward.left(this));
    }

    private final class Bridge {
        @JavascriptInterface public void closePage() { runOnUiThread(() -> finish()); }
        @JavascriptInterface public void settings() {
            runOnUiThread(() -> {
                try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
                catch(ActivityNotFoundException e) { message("휴대폰 설정에서 접근성을 열어 줘."); }
            });
        }
        @JavascriptInterface public String parse(String text) {
            String pkg = BlockCatalog.fromPlay(text);
            return pkg == null ? "" : pkg;
        }
        @JavascriptInterface public void installed() {
            worker.execute(() -> {
                try {
                    PackageManager pm = getPackageManager();
                    Set<String> skip = BlockStore.protectedApps(BlockActivity.this);
                    Intent launch = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                    JSONArray result = new JSONArray();
                    for (ResolveInfo r : pm.queryIntentActivities(launch,0)) {
                        if (r.activityInfo == null) continue;
                        String pkg = r.activityInfo.packageName;
                        if (!BlockCatalog.allowed(pkg) || !skip.add(pkg)) continue;
                        String label = r.activityInfo.applicationInfo.loadLabel(pm).toString().trim();
                        if (BlockCatalog.validTitle(label)) result.put(new JSONArray().put(pkg).put(label));
                    }
                    send("installedReady",result.toString());
                } catch (RuntimeException e) { send("installedReady","null"); }
            });
        }
        @JavascriptInterface public void lookup(String link) {
            String pkg = BlockCatalog.fromPlay(link);
            if (!BlockCatalog.allowed(pkg)) { send("lookupDone","'',''"); return; }
            worker.execute(() -> send("lookupDone",JSONObject.quote(pkg)+","+JSONObject.quote(playTitle(pkg))));
        }
        @JavascriptInterface public void propose(String pkg, String name, String link) {
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || confirming) return;
                if (!BlockCatalog.allowed(pkg) || BlockStore.protectedApps(BlockActivity.this).contains(pkg)) {
                    message("기본 기능에 필요한 앱은 차단할 수 없어."); return;
                }
                if (BlockStore.load(BlockActivity.this).contains(pkg)) { message("이미 등록된 앱이야."); return; }
                if (!link.isEmpty()) {
                    if (!pkg.equals(BlockCatalog.fromPlay(link))) { message("Play 스토어 링크를 확인해 줘."); return; }
                } else {
                    try {
                        PackageManager pm = getPackageManager();
                        String actual = pm.getApplicationInfo(pkg,0).loadLabel(pm).toString().trim();
                        if (!actual.equals(name)) { message("설치된 앱을 다시 선택해 줘."); return; }
                    } catch (PackageManager.NameNotFoundException e) { message("설치된 앱을 찾지 못했어."); return; }
                }
                if (!BlockCatalog.validTitle(name)) { message("Play 스토어에 표시되는 앱 이름을 확인해 줘."); return; }
                confirming = true;
                AlertDialog dialog = new AlertDialog.Builder(BlockActivity.this)
                    .setTitle("차단 목록에 추가할까?")
                    .setMessage(name+"\n"+pkg+"\n\n등록하면 앱 안에서 해제할 수 없어. 삭제하고 다시 설치해도 차단 대상이야.")
                    .setNegativeButton("취소",null)
                    .setPositiveButton("차단 추가",(d,w) -> {
                        if (!BlockStore.prefs(BlockActivity.this).edit().putString(pkg,name.trim()).commit()) {
                            message("저장하지 못했어. 다시 시도해 줘."); return;
                        }
                        refresh();
                        send("added",JSONObject.quote(name));
                    }).create();
                dialog.setOnDismissListener(d -> confirming = false);
                dialog.show();
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setFilterTouchesWhenObscured(true);
            });
        }
    }

    // Fetch just the public listing chosen by the user. No caller URL, tracking fields or redirects.
    private static String playTitle(String pkg) {
        HttpsURLConnection connection = null;
        try {
            connection = (HttpsURLConnection)new URL(
                "https://play.google.com/store/apps/details?hl=ko&gl=KR&id="+pkg).openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setConnectTimeout(4500);
            connection.setReadTimeout(4500);
            if (connection.getResponseCode() != 200) return "";
            Pattern title = Pattern.compile("<title[^>]*>([^<]{1,400})</title>",Pattern.CASE_INSENSITIVE);
            try (Reader in = new InputStreamReader(connection.getInputStream(),"UTF-8")) {
                char[] buf = new char[8192];
                StringBuilder page = new StringBuilder();
                while (page.length() < 512*1024) {
                    int n = in.read(buf);
                    if (n < 0) break;
                    page.append(buf,0,n);
                    if (page.indexOf("</title>") >= 0) break;
                }
                Matcher matcher = title.matcher(page);
                if (matcher.find()) {
                    String value = Html.fromHtml(matcher.group(1),Html.FROM_HTML_MODE_LEGACY).toString().trim();
                    String name = value.replaceFirst("(?i)\\s*[-–—]\\s*(?:Google Play 앱|Apps on Google Play)$","").trim();
                    if (!name.equals(value) && BlockCatalog.validTitle(name)) return name;
                }
            }
        } catch (Exception ignored) { /* Manual title entry remains available. */ }
        finally { if (connection != null) connection.disconnect(); }
        return "";
    }
}
