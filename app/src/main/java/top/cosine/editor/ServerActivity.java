package top.cosine.editor;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.FrameLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

/**
 * 「服务器」页：真的开一个局域网 HTTP 服务器，别的手机/电脑连同一个 WiFi 就能打开。
 * 页面本体是 assets/server.html，通过 SV 桥接取状态、改设置、踢人、改网页代码。
 */
public class ServerActivity extends Activity {

    private static LanServer srv = new LanServer();   // 页面关掉服务器继续跑
    private WebView web;
    private final Handler ui = new Handler(Looper.getMainLooper());

    public static final String SERVER_VERSION = "1.61.3";

    private SharedPreferences sp() { return getSharedPreferences("toolbox", MODE_PRIVATE); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);

        FrameLayout root = new FrameLayout(this);
        web = new WebView(this);
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        try {
            s.setAllowFileAccessFromFileURLs(true);
            s.setAllowUniversalAccessFromFileURLs(true);
        } catch (Throwable ignored) { }
        try { WebView.setWebContentsDebuggingEnabled(false); } catch (Throwable ignored) { }
        web.setBackgroundColor(0xFFFFFFFF);
        web.addJavascriptInterface(new Bridge(), "SV");

        // 上次的配置
        srv.setPwd(sp().getString("srv_pwd", ""));
        srv.setRateKB(sp().getInt("srv_rate", 0));
        srv.setBlockAll(sp().getInt("srv_block", 0) == 1);
        String html = sp().getString("srv_html", null);
        srv.setHtml(html == null || html.length() == 0 ? defaultHtml() : html);
        applyOrient(sp().getInt("srv_orient", 1));

        web.setWebViewClient(new android.webkit.WebViewClient() {
            @Override public void onReceivedError(WebView v, int code, String desc, String url) {
                Ui.toast(ServerActivity.this, "页面加载失败：" + desc);
            }
        });
        web.loadUrl("file:///android_asset/server.html");
    }

    private void applyOrient(int mode) {
        // 0 = 跟随系统，1 = 强制横屏
        try {
            setRequestedOrientation(mode == 1
                    ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        } catch (Throwable ignored) { }
    }

    private String defaultHtml() {
        return "<!doctype html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>我的文件</title><style>"
                + "body{margin:0;min-height:100vh;background:linear-gradient(160deg,#0B1020,#16203C 60%,#0B1020);"
                + "color:#EAF2FF;font-family:system-ui,-apple-system,\"PingFang SC\",sans-serif;padding:26px 18px}"
                + "h1{font-size:22px;margin:0 0 6px}p.s{font-size:12.5px;color:#8FA6C8;margin:0 0 20px}"
                + ".c{background:rgba(255,255,255,.06);border:1px solid rgba(255,255,255,.12);border-radius:16px;"
                + "padding:16px;backdrop-filter:blur(12px);margin-bottom:12px}"
                + ".c b{display:block;font-size:14px;margin-bottom:4px}.c i{font-style:normal;font-size:12px;color:#8FA6C8}"
                + ".tag{display:inline-block;margin-top:10px;font-size:11px;padding:4px 10px;border-radius:20px;"
                + "background:linear-gradient(135deg,#37C6FF,#7A5CFF);color:#fff;font-weight:700}"
                + "</style></head><body><h1>我的文件</h1>"
                + "<p class=\"s\">这台手机开的局域网服务器 · 点下面的区块看你有什么</p>"
                + "<div class=\"c\"><b>默认页</b><i>你现在看到的就是默认页，机主可以在 App 的「修改」里把它换掉。</i>"
                + "<div class=\"tag\">cosine 服务器</div></div>"
                + "<div class=\"c\"><b>怎么换内容</b><i>打开 cosine 增强 → 服务器 → 修改，改完点保存，刷新这一页就变了。</i></div>"
                + "<div class=\"c\"><b>注意</b><i>这是局域网地址，只有连同一个 WiFi 的设备能打开。</i></div>"
                + "</body></html>";
    }

    @Override protected void onDestroy() {
        try { if (web != null) web.destroy(); } catch (Throwable ignored) { }
        super.onDestroy();
    }

    /* ================= 桥 ================= */
    private class Bridge {

        @JavascriptInterface public String ver() {
            return "{\"ok\":1,\"app\":\"1.61.3\",\"server\":\"" + SERVER_VERSION + "\"}";
        }

        @JavascriptInterface public String start(String portStr) {
            try {
                int want = 8080;
                try { want = Integer.parseInt(portStr == null ? "8080" : portStr.trim()); } catch (Throwable ignored) { }
                if (want < 1024 || want > 65535) want = 8080;
                long t0 = System.currentTimeMillis();
                int p = srv.start(want);
                if (p == want) { /* 端口就是他要的 */ }
                sp().edit().putInt("srv_port", p).putInt("srv_block", 0).apply();
                srv.setBlockAll(false);
                JSONObject o = new JSONObject();
                o.put("ok", 1);
                o.put("port", p);
                String ip = LanServer.lanIp();
                o.put("ip", ip == null ? "" : ip);
                o.put("ms", System.currentTimeMillis() - t0);
                return o.toString();
            } catch (Throwable t) {
                String m = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
                if (m != null && m.indexOf("EADDRINUSE") >= 0) m = "端口被别的应用占了，换个端口再启动";
                return "{\"ok\":0,\"msg\":" + JSONObject.quote(m) + "}";
            }
        }

        @JavascriptInterface public String stop() {
            srv.stop();
            return "{\"ok\":1}";
        }

        @JavascriptInterface public String restart(String portStr) {
            srv.stop();
            try { Thread.sleep(120); } catch (Throwable ignored) { }
            return start(portStr);
        }

        @JavascriptInterface public String status() {
            try {
                JSONObject o = new JSONObject();
                o.put("ok", 1);
                o.put("running", srv.isRunning() ? 1 : 0);
                o.put("port", srv.getPort());
                String ip = LanServer.lanIp();
                o.put("ip", ip == null ? "" : ip);
                o.put("hits", srv.getTotalHits());
                o.put("bytes", srv.getTotalBytes());
                o.put("pwd", srv.getPwd().length() > 0 ? 1 : 0);
                o.put("block", srv.isBlockAll() ? 1 : 0);
                o.put("rate", srv.getRateKB());
                o.put("err", srv.getLastError() == null ? "" : srv.getLastError());
                o.put("htmlLen", srv.getHtml() == null ? 0 : srv.getHtml().length());
                List<LanServer.Client> cs = srv.clients();
                JSONArray a = new JSONArray();
                synchronized (cs) {
                    int n = 0;
                    for (int i = cs.size() - 1; i >= 0 && n < 40; i--, n++) {
                        LanServer.Client c = cs.get(i);
                        JSONObject j = new JSONObject();
                        j.put("id", c.id);
                        j.put("ip", c.ip == null ? "?" : c.ip);
                        j.put("ua", shortUa(c.ua));
                        j.put("path", c.path);
                        j.put("sec", Math.max(0, (System.currentTimeMillis() - c.since) / 1000));
                        j.put("bytes", c.bytes);
                        a.put(j);
                    }
                }
                o.put("clients", a);
                o.put("n", a.length());
                return o.toString();
            } catch (Throwable t) {
                return "{\"ok\":0,\"msg\":\"状态读不出来\"}";
            }
        }

        @JavascriptInterface public String kick(String idStr) {
            try { srv.kick(Integer.parseInt(idStr.trim())); return "{\"ok\":1}"; }
            catch (Throwable t) { return "{\"ok\":0,\"msg\":\"踢不掉这一个\"}"; }
        }

        @JavascriptInterface public String setPwd(String p) {
            String v = p == null ? "" : p.trim();
            srv.setPwd(v);
            sp().edit().putString("srv_pwd", v).apply();
            return "{\"ok\":1}";
        }

        @JavascriptInterface public String setBlock(String on) {
            boolean b = "1".equals(on) || "true".equals(on);
            srv.setBlockAll(b);
            sp().edit().putInt("srv_block", b ? 1 : 0).apply();
            return "{\"ok\":1}";
        }

        @JavascriptInterface public String setRate(String kb) {
            int v = 0;
            try { v = Integer.parseInt(kb == null ? "0" : kb.trim()); } catch (Throwable ignored) { }
            srv.setRateKB(v);
            sp().edit().putInt("srv_rate", v).apply();
            return "{\"ok\":1}";
        }

        @JavascriptInterface public String html() {
            String h = srv.getHtml();
            try {
                JSONObject o = new JSONObject();
                o.put("ok", 1);
                o.put("html", h == null ? "" : h);
                return o.toString();
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"读不到\"}"; }
        }

        @JavascriptInterface public String setHtml(String h) {
            try {
                srv.setHtml(h);
                sp().edit().putString("srv_html", h == null ? "" : h).apply();
                return "{\"ok\":1}";
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"存不进去\"}"; }
        }

        @JavascriptInterface public String resetHtml() {
            String d = defaultHtml();
            srv.setHtml(d);
            sp().edit().putString("srv_html", d).apply();
            return "{\"ok\":1,\"html\":" + JSONObject.quote(d) + "}";
        }

        @JavascriptInterface public String orient(String m) {
            int v = 0;
            try { v = Integer.parseInt(m == null ? "0" : m.trim()); } catch (Throwable ignored) { }
            sp().edit().putInt("srv_orient", v).apply();
            ui.post(new Runnable() {
                @Override public void run() { applyOrient(sp().getInt("srv_orient", 1)); }
            });
            return "{\"ok\":1}";
        }

        @JavascriptInterface public String share(String url) {
            try {
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("text/plain");
                i.putExtra(Intent.EXTRA_TEXT, "这是我手机开的服务器，连同一个 WiFi 就能打开：" + url);
                startActivity(Intent.createChooser(i, "分享服务器地址"));
                return "{\"ok\":1}";
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"没有能分享的应用\"}"; }
        }

        @JavascriptInterface public String openIn(String url) {
            try {
                WebViewActivity.open(ServerActivity.this, "服务器预览", url);
                return "{\"ok\":1}";
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"打不开\"}"; }
        }

        @JavascriptInterface public String closePage() {
            ui.post(new Runnable() { @Override public void run() { finish(); } });
            return "{\"ok\":1}";
        }
    }

    private String shortUa(String ua) {
        if (ua == null || ua.length() == 0) return "未知设备";
        String u = ua;
        if (u.contains("Android")) {
            int i = u.indexOf("Android");
            String tail = u.substring(i);
            String[] p = tail.split(";");
            if (p.length > 1) {
                String m = p[1].trim();
                if (m.length() > 18) m = m.substring(0, 18);
                return m + " · Android";
            }
            return "Android 设备";
        }
        if (u.contains("iPhone") || u.contains("iPad")) return "iPhone / iPad";
        if (u.contains("Windows")) return "Windows 电脑";
        if (u.contains("Macintosh")) return "Mac";
        if (u.contains("curl")) return "curl 命令";
        return u.length() > 22 ? u.substring(0, 22) : u;
    }
}
