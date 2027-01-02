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

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 「服务器」页：真的开一个局域网 HTTP 服务器，别的手机/电脑连同一个 WiFi 就能打开。
 * 页面本体是 assets/server.html，通过 SV 桥接取状态、改设置、踢人、改网页代码。
 */
public class ServerActivity extends Activity {

    private static LanServer srv = new LanServer();   // 页面关掉服务器继续跑
    private WebView web;
    private final Handler ui = new Handler(Looper.getMainLooper());

    public static final String SERVER_VERSION = "1.61.4";
    private static final int REQ_UP = 7501;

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
        srv.setDir(new File(getFilesDir(), "pool"));
        List<String> bans = new ArrayList<String>();
        String bj = sp().getString("srv_ban", "");
        for (String t : bj.split(",")) if (t.trim().length() > 0) bans.add(t.trim());
        srv.setBanList(bans);
        copyRemoteAssets();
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

        @JavascriptInterface public String start(String portStr) { return startMore(portStr, "0"); }

        @JavascriptInterface public String startMore(String portStr, String extraStr) {
            try {
                int want = 8080;
                try { want = Integer.parseInt(portStr == null ? "8080" : portStr.trim()); } catch (Throwable ignored) { }
                if (want < 1024 || want > 65535) want = 8080;
                int extra = 0;
                try { extra = Integer.parseInt(extraStr == null ? "0" : extraStr.trim()); } catch (Throwable ignored) { }
                if (extra < 0) extra = 0; if (extra > 8) extra = 8;
                long t0 = System.currentTimeMillis();
                int p = srv.start(want, extra);
                if (p == want) { /* 端口就是他要的 */ }
                sp().edit().putInt("srv_port", p).putInt("srv_block", 0).apply();
                srv.setBlockAll(false);
                JSONObject o = new JSONObject();
                o.put("ok", 1);
                o.put("port", p);
                JSONArray ea = new JSONArray();
                for (Integer x : srv.getExtraPorts()) ea.put(x.intValue());
                o.put("extra", ea);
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
                o.put("blocked", srv.getTotalBlocked());
                JSONArray ea = new JSONArray();
                for (Integer x : srv.getExtraPorts()) ea.put(x.intValue());
                o.put("extra", ea);
                JSONArray ba = new JSONArray();
                for (String b : srv.getBanList()) ba.put(b);
                o.put("bans", ba);
                File pd = srv.getDir();
                File[] fs = pd == null ? null : pd.listFiles();
                JSONArray fa = new JSONArray();
                if (fs != null) for (File f : fs) if (f.isFile()) {
                    JSONObject jf = new JSONObject();
                    jf.put("n", f.getName());
                    jf.put("kb", f.length() / 1024);
                    fa.put(jf);
                }
                o.put("files", fa);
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
                        j.put("rate", srv.rateForIp(c.ip));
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

        @JavascriptInterface public String kickBan(String idStr) {
            try { srv.kickAndBan(Integer.parseInt(idStr.trim())); saveBans(); return "{\"ok\":1}"; }
            catch (Throwable t) { return "{\"ok\":0,\"msg\":\"弄不了这一个\"}"; }
        }

        @JavascriptInterface public String ban(String ip) {
            if (srv.ban(ip)) { saveBans(); return "{\"ok\":1}"; }
            return "{\"ok\":0,\"msg\":\"没有这个地址\"}";
        }

        @JavascriptInterface public String unban(String ip) {
            srv.unban(ip); saveBans();
            return "{\"ok\":1}";
        }

        @JavascriptInterface public String forgive(String ip) {
            srv.forgive(ip); saveBans();
            return "{\"ok\":1}";
        }

        @JavascriptInterface public String rateIp(String ip, String kb) {
            int v = 0;
            try { v = Integer.parseInt(kb == null ? "0" : kb.trim()); } catch (Throwable ignored) { }
            srv.setRateForIp(ip, v);
            return "{\"ok\":1,\"rate\":" + srv.rateForIp(ip) + "}";
        }

        @JavascriptInterface public String up() {
            try {
                startActivityForResult(Intent.createChooser(pickIntent(), "选要放进文件池的文件"), REQ_UP);
                return "{\"ok\":1,\"pick\":1}";
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"打不开选择器\"}"; }
        }

        @JavascriptInterface public String files() {
            try {
                JSONObject o = new JSONObject();
                o.put("ok", 1);
                JSONArray a = new JSONArray();
                File pd = srv.getDir();
                File[] fs = pd == null ? null : pd.listFiles();
                if (fs != null) for (File f : fs) {
                    if (!f.isFile()) continue;
                    JSONObject j = new JSONObject();
                    j.put("n", f.getName());
                    j.put("kb", f.length() / 1024);
                    a.put(j);
                }
                o.put("list", a);
                String ip = LanServer.lanIp();
                o.put("url", "http://" + (ip == null ? "手机IP" : ip) + ":" + srv.getPort() + "/files/");
                return o.toString();
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"读不到文件池\"}"; }
        }

        @JavascriptInterface public String delFile(String n) {
            try {
                File pd = srv.getDir();
                File f = pd == null ? null : new File(pd, n.replace("..", "_"));
                if (f != null && f.isFile() && f.delete()) return "{\"ok\":1}";
                return "{\"ok\":0,\"msg\":\"删不掉\"}";
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"删不掉\"}"; }
        }

        /** 真测：RTT + 吞吐（拉 /__probe 256KB）+ 12 个并发连接，返回分数。 */
        @JavascriptInterface public String test() {
            if (!srv.isRunning()) return "{\"ok\":0,\"msg\":\"先启动服务器再测，测的是这台手机自己的端口\"}";
            int port = srv.getPort();
            try {
                long t0 = System.currentTimeMillis();
                int okRtt = 0;
                long rttSum = 0;
                for (int i = 0; i < 3; i++) {
                    long a = System.currentTimeMillis();
                    String r = httpGet("http://127.0.0.1:" + port + "/health");
                    if (r != null && r.indexOf("ok") >= 0) { okRtt++; rttSum += System.currentTimeMillis() - a; }
                }
                long dl0 = System.currentTimeMillis();
                String probe = httpGet("http://127.0.0.1:" + port + "/__probe?n=262144");
                long dlMs = Math.max(1, System.currentTimeMillis() - dl0);
                int bytes = probe == null ? 0 : probe.length();
                int kbs = (int) ((bytes / 1024.0) / (dlMs / 1000.0));
                final int[] conc = new int[]{0};
                Thread[] ts = new Thread[12];
                for (int i = 0; i < ts.length; i++) {
                    ts[i] = new Thread(new Runnable() {
                        @Override public void run() {
                            String r = httpGet("http://127.0.0.1:" + srv.getPort() + "/health");
                            if (r != null && r.indexOf("ok") >= 0) synchronized (conc) { conc[0]++; }
                        }
                    });
                    ts[i].start();
                }
                for (Thread t : ts) t.join(4000);
                int rtt = okRtt == 0 ? 0 : (int) (rttSum / okRtt);
                int score = 0;
                if (okRtt == 3) score += 30;
                if (kbs > 6000) score += 40; else if (kbs > 2000) score += 30; else if (kbs > 800) score += 20; else if (kbs > 200) score += 10;
                if (conc[0] >= 12) score += 30; else if (conc[0] >= 9) score += 20; else if (conc[0] >= 6) score += 10;
                if (rtt < 20) score += 0;
                JSONObject o = new JSONObject();
                o.put("ok", 1);
                o.put("rtt", rtt);
                o.put("kbs", Math.max(0, kbs));
                o.put("bytes", bytes);
                o.put("dlMs", dlMs);
                o.put("conc", conc[0]);
                o.put("total", ts.length);
                o.put("ms", System.currentTimeMillis() - t0);
                o.put("score", Math.min(100, score));
                o.put("grade", score >= 90 ? "很稳" : score >= 70 ? "够用" : score >= 50 ? "有点慢" : "不太行");
                return o.toString();
            } catch (Throwable t) {
                return "{\"ok\":0,\"msg\":\"测不起来：" + JSONObject.quote(String.valueOf(t.getMessage())) + "\"}";
            }
        }

        /** 操控电脑：把被控端脚本放进文件池，返回地址和说明。 */
        @JavascriptInterface public String remote() {
            try {
                copyRemoteAssets();
                String ip = LanServer.lanIp();
                JSONObject o = new JSONObject();
                o.put("ok", 1);
                o.put("files", "http://" + (ip == null ? "手机IP" : ip) + ":" + srv.getPort() + "/files/");
                o.put("port", 8770);
                o.put("running", srv.isRunning() ? 1 : 0);
                return o.toString();
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"取不到地址\"}"; }
        }

        @JavascriptInterface public String closePage() {
            ui.post(new Runnable() { @Override public void run() { finish(); } });
            return "{\"ok\":1}";
        }
    }

    private void saveBans() {
        StringBuilder sb = new StringBuilder();
        for (String b : srv.getBanList()) { if (sb.length() > 0) sb.append(','); sb.append(b); }
        sp().edit().putString("srv_ban", sb.toString()).apply();
    }

    private String httpGet(String url) {
        java.net.HttpURLConnection c = null;
        try {
            c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            c.setConnectTimeout(2500);
            c.setReadTimeout(6000);
            c.setRequestMethod("GET");
            int code = c.getResponseCode();
            if (code != 200) return null;
            InputStream in = c.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            return bo.toString("UTF-8");
        } catch (Throwable t) {
            return null;
        } finally {
            try { if (c != null) c.disconnect(); } catch (Throwable ignored) { }
        }
    }

    private Intent pickIntent() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        return i;
    }

    private void copyRemoteAssets() {
        String[] names = {"pc_agent.py", "启动被控端.bat", "说明.md"};
        try {
            File pd = srv.getDir();
            if (pd == null) return;
            if (!pd.exists()) pd.mkdirs();
            for (String n : names) {
                File out = new File(pd, n);
                if (out.exists() && out.length() > 0) continue;
                InputStream in = null;
                try {
                    in = getAssets().open("pack/remote/" + n);
                    FileOutputStream fo = new FileOutputStream(out);
                    byte[] buf = new byte[8192];
                    int c;
                    while ((c = in.read(buf)) > 0) fo.write(buf, 0, c);
                    fo.close();
                } catch (Throwable ignored) {
                } finally {
                    try { if (in != null) in.close(); } catch (Throwable ignored) { }
                }
            }
        } catch (Throwable ignored) { }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_UP || res != RESULT_OK || data == null || data.getData() == null) return;
        try {
            final android.net.Uri uri = data.getData();
            String nm = "上传-" + System.currentTimeMillis() + ".bin";
            try {
                android.database.Cursor cur = getContentResolver().query(uri, null, null, null, null);
                if (cur != null && cur.moveToFirst()) {
                    int i = cur.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                    if (i >= 0) nm = cur.getString(i);
                    cur.close();
                }
            } catch (Throwable ignored) { }
            InputStream in = getContentResolver().openInputStream(uri);
            File pd = srv.getDir();
            if (pd != null && in != null) {
                File out = new File(pd, nm);
                FileOutputStream fo = new FileOutputStream(out);
                byte[] buf = new byte[8192];
                int c;
                while ((c = in.read(buf)) > 0) fo.write(buf, 0, c);
                fo.close();
                in.close();
                Ui.toast(this, "已放进文件池：" + nm);
            }
        } catch (Throwable t) {
            Ui.toast(this, "放不进文件池：" + t.getMessage());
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
