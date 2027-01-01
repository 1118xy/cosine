package top.cosine.editor;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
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

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * 多样式版：电脑 / 手表 / 平板 / 手机 / 电视 / 三折屏 六种屏幕形态，
 * 可以改型号、系统版本、屏幕、电池；切换前检查系统文件，没下载就在后台补。
 */
public class StyleCenterActivity extends Activity {

    public static final String SYS_URL = "https://1118xy.github.io/cosine/pc/sys-pack.zip";
    public static final String K_MODE = "style_mode";
    public static final String K_DEVICE = "style_device";
    public static final String K_SYS = "style_sys";

    private WebView web;
    private final Handler h = new Handler(Looper.getMainLooper());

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
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        web.setBackgroundColor(0xFF0F1620);
        web.addJavascriptInterface(new Bridge(), "CosStyle");
        web.setWebViewClient(new WebViewClient());
        web.loadUrl("file:///android_asset/styles.html");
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

    static String mode(Context c) {
        return c.getSharedPreferences("cosine", Context.MODE_PRIVATE).getString(K_MODE, "pc");
    }

    static String device(Context c) {
        return c.getSharedPreferences("cosine", Context.MODE_PRIVATE).getString(K_DEVICE, "");
    }

    private SharedPreferences sp() {
        return getSharedPreferences("cosine", Context.MODE_PRIVATE);
    }

    private File sysFile() {
        File base = Store.hasAllFiles() ? Store.root() : getExternalFilesDir(null);
        return new File(new File(base, "style"), "sys-pack.zip");
    }

    private void downloadSys() {
        final File dst = sysFile();
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok = false;
                try {
                    dst.getParentFile().mkdirs();
                    HttpURLConnection c = (HttpURLConnection) new URL(SYS_URL).openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(20000);
                    c.setInstanceFollowRedirects(true);
                    if (c.getResponseCode() == 200) {
                        long total = c.getContentLength();
                        InputStream in = c.getInputStream();
                        FileOutputStream out = new FileOutputStream(dst);
                        byte[] buf = new byte[8192];
                        long done = 0;
                        int r;
                        while ((r = in.read(buf)) > 0) {
                            out.write(buf, 0, r);
                            done += r;
                            int pct = total > 0 ? (int) (done * 100 / total) : 40;
                            post(Math.min(99, pct), "下载中 " + (done / 1024) + " KB");
                        }
                        out.close(); in.close();
                        ok = dst.length() > 500;
                    }
                } catch (Throwable ignored) { }
                if (!ok) {
                    // 下载不到就用内置基础版，不让功能卡死
                    post(100, "内置版已启用（网络不通）");
                    return;
                }
                sp().edit().putBoolean(K_SYS, true).apply();
                post(100, "系统文件就绪 " + (dst.length() / 1024) + " KB");
            }
        }).start();
    }

    private void post(final int p, final String text) {
        h.post(new Runnable() { @Override public void run() {
            try { if (web != null) web.evaluateJavascript("window.onSysProgress(" + p + ",'" + esc(text) + "')", null); }
            catch (Throwable ignored) { }
        } });
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("'", "\\'").replace("\n", " ");
    }

    private class Bridge {
        @JavascriptInterface public String state() {
            try {
                JSONObject o = new JSONObject();
                o.put("mode", mode(StyleCenterActivity.this));
                o.put("device", device(StyleCenterActivity.this));
                o.put("sys", sp().getBoolean(K_SYS, false) || sysFile().exists());
                o.put("size", sysFile().exists() ? (sysFile().length() / 1024 + " KB") : "");
                return o.toString();
            } catch (Throwable t) { return null; }
        }

        @JavascriptInterface public void applyMode(String k) {
            sp().edit().putString(K_MODE, k).apply();
        }

        @JavascriptInterface public void saveDevice(String json) {
            sp().edit().putString(K_DEVICE, json).apply();
        }

        @JavascriptInterface public void downloadSys() { StyleCenterActivity.this.downloadSys(); }

        @JavascriptInterface public void toast(String s) { Ui.toast(StyleCenterActivity.this, s); }
    }

    public static void open(Activity a) {
        try { a.startActivity(new Intent(a, StyleCenterActivity.class)); }
        catch (Throwable t) { Ui.toast(a, "打不开多样式：" + t.getMessage()); }
    }

    @Override protected void onDestroy() {
        try { if (web != null) { web.loadUrl("about:blank"); web.destroy(); web = null; } } catch (Throwable ignored) { }
        super.onDestroy();
    }
}
