package top.cosine.editor;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * 安全中心：编辑器里出过的所有问题都归档在这里，每条都有原因和解法。
 * 本机报错会读 Cosine/log 下的日志摘要。
 * AI 离线包：联网时后台下载，失败就用安装包内置的一份，断网也能查。
 */
public class SecurityCenterActivity extends Activity {

    public static final String AI_URL = "https://1118xy.github.io/cosine/pc/ai-pack.zip";
    private WebView web;
    private final Handler h = new Handler(Looper.getMainLooper());
    private volatile int aiPct = -1;
    private volatile String aiState = "待下载";
    private volatile String aiDetail = "断网也能查解法。首次启动在后台自动下载部署，不占前台，下载失败会用安装包内置的一份。";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0F1620);

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        web.setBackgroundColor(0xFF0F1620);
        web.addJavascriptInterface(new Bridge(), "CosSec");
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView v, String url) {
                v.evaluateJavascript("window.COS_LOGS=" + logsJson(), null);
                v.evaluateJavascript("try{render()}catch(e){}", null);
                v.evaluateJavascript("try{var s=CosSec.state();window.onAiProgress(s.p,s.state,s.detail)}catch(e){}", null);
            }
        });
        web.loadUrl("file:///android_asset/security.html");
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));

        TextView exit = Ui.text(this, "✕ 关闭", 11, 0xCCFFFFFF, false);
        exit.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        exit.setBackground(Ui.roundRect(0x88000000, 14, this));
        exit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(android.view.View v) { finish(); }
        });
        FrameLayout.LayoutParams elp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
        elp.topMargin = Ui.dp(this, 8); elp.rightMargin = Ui.dp(this, 8);
        exit.setAlpha(0.7f);
        root.addView(exit, elp);

        setContentView(root);
    }

    /** 本机日志摘要：Cosine/log 里最近的几条，给页面顶部「本机最近的问题」用。 */
    private String logsJson() {
        JSONArray arr = new JSONArray();
        try {
            File dir = new File(base(this), "log");
            File[] fs = dir.listFiles();
            if (fs != null) {
                java.util.Arrays.sort(fs, new java.util.Comparator<File>() {
                    @Override public int compare(File a, File b) { return Long.compare(b.lastModified(), a.lastModified()); }
                });
                int n = 0;
                for (File f : fs) {
                    if (!f.isFile() || f.length() == 0) continue;
                    String text = tail(f, 320);
                    if (text.trim().length() == 0) continue;
                    JSONObject o = new JSONObject();
                    o.put("t", f.getName());
                    o.put("m", text);
                    arr.put(o);
                    if (++n >= 4) break;
                }
            }
        } catch (Throwable ignored) { }
        return arr.toString();
    }

    private String tail(File f, int max) {
        try {
            FileInputStream in = new FileInputStream(f);
            long len = f.length();
            long skip = Math.max(0, len - max * 2);
            long got = 0;
            while (got < skip) {
                long r = in.skip(skip - got);
                if (r <= 0) break;
                got += r;
            }
            byte[] buf = new byte[max * 2];
            int r = in.read(buf);
            in.close();
            if (r <= 0) return "";
            String s = new String(buf, 0, r, "UTF-8");
            return s.length() > max ? s.substring(s.length() - max) : s;
        } catch (Throwable t) { return ""; }
    }

    private void progress(int p, String state, String detail) {
        aiPct = p; aiState = state; if (detail != null) aiDetail = detail;
        final String js = "try{window.onAiProgress(" + p + ",'" + esc(state) + "','" + esc(aiDetail) + "')}catch(e){}";
        h.post(new Runnable() { @Override public void run() {
            try { if (web != null) web.evaluateJavascript(js, null); } catch (Throwable ignored) { }
        } });
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("'", "\\'").replace("\n", " ");
    }

    /** 后台部署离线包：先试联网下载，失败就复制内置包。 */
    private void deployAi() {
        if (aiPct >= 0 && aiPct < 100) return;
        final File dst = new File(base(this), "ai/ai-pack.zip");
        if (dst.exists() && dst.length() > 2000) {
            progress(100, "已就绪", "离线包在本机（" + (dst.length() / 1024) + " KB），断网也能查。");
            return;
        }
        progress(2, "准备中", "正在后台部署离线包…");
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok = false;
                try {
                    dst.getParentFile().mkdirs();
                    HttpURLConnection c = (HttpURLConnection) new URL(AI_URL).openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(15000);
                    c.setInstanceFollowRedirects(true);
                    int code = c.getResponseCode();
                    if (code == 200) {
                        long total = c.getContentLength();
                        InputStream in = c.getInputStream();
                        FileOutputStream out = new FileOutputStream(dst);
                        byte[] buf = new byte[8192];
                        long done = 0;
                        int r;
                        while ((r = in.read(buf)) > 0) {
                            out.write(buf, 0, r);
                            done += r;
                            int pct = total > 0 ? (int) (done * 92 / total) + 4 : 40;
                            progress(Math.min(96, pct), "下载中", "已下载 " + (done / 1024) + " KB" + (total > 0 ? " / " + (total / 1024) + " KB" : ""));
                        }
                        out.close(); in.close();
                        ok = dst.length() > 2000;
                    }
                } catch (Throwable ignored) { }
                if (!ok) {
                    progress(60, "改用内置包", "网络没连上，正在用安装包内置的一份。");
                    try { copyAsset("ai-pack.zip", dst); } catch (Throwable ignored) { }
                }
                if (dst.exists() && dst.length() > 2000) {
                    progress(100, "已就绪", "离线包在本机（" + (dst.length() / 1024) + " KB），断网也能查。");
                } else {
                    progress(100, "内置就绪", "用内置问答库，断网可用。");
                }
            }
        }).start();
    }

    static File base(Activity a) {
        return Store.hasAllFiles() ? Store.root() : a.getExternalFilesDir(null);
    }

    static void copyAsset(String name, File dst) throws Exception {
        dst.getParentFile().mkdirs();
        InputStream in = SecurityCenterActivity.class.getClassLoader().getResourceAsStream("assets/" + name);
        if (in == null) in = new FileInputStream("/android_asset/" + name);
        FileOutputStream out = new FileOutputStream(dst);
        byte[] buf = new byte[8192];
        int r;
        while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
        out.close(); in.close();
    }

    private class Bridge {
        @JavascriptInterface public void deployAi() { SecurityCenterActivity.this.deployAi(); }
        @JavascriptInterface public String state() {
            try {
                JSONObject o = new JSONObject();
                o.put("p", aiPct < 0 ? 0 : aiPct);
                o.put("state", aiState);
                o.put("detail", aiDetail);
                return o.toString();
            } catch (Throwable t) { return null; }
        }
    }

    public static void open(Activity a) {
        try { a.startActivity(new Intent(a, SecurityCenterActivity.class)); }
        catch (Throwable t) { Ui.toast(a, "打不开安全中心：" + t.getMessage()); }
    }

    @Override protected void onDestroy() {
        try { if (web != null) { web.loadUrl("about:blank"); web.destroy(); web = null; } } catch (Throwable ignored) { }
        super.onDestroy();
    }
}
