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

/**
 * 「服务器机房 1.1」：一次在手机上开几十到几百个真端口，放文件、转网址。
 * 页面是本包里的 assets/room.html，桥名叫 SR。
 */
public class RoomActivity extends Activity {

    public static final String ROOM_VERSION = "1.1";
    public static final String APP_VERSION = "1.61.3";

    private static RoomFarm farm;      // 页面关掉，机房继续跑
    private WebView web;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private static final int REQ_PICK = 7401;

    private SharedPreferences sp() { return getSharedPreferences("toolbox", MODE_PRIVATE); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);
        if (farm == null) farm = new RoomFarm();
        farm.init(this);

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
        web.setBackgroundColor(0xFFFFFFFF);
        web.addJavascriptInterface(new Bridge(), "SR");
        applyOrient(sp().getInt("room_orient", 1));
        web.loadUrl("file:///android_asset/room.html");
    }

    private void applyOrient(int mode) {
        try {
            setRequestedOrientation(mode == 1
                    ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        } catch (Throwable ignored) { }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK) return;
        if (res != RESULT_OK || data == null || data.getData() == null) {
            js("roomPick(" + JSONObject.quote("{\"ok\":0,\"cancel\":1}") + ")");
            return;
        }
        final Uri u = data.getData();
        new Thread(new Runnable() {
            @Override public void run() {
                File f = farm.copyIn(RoomActivity.this, u);
                String payload;
                if (f == null) {
                    payload = "{\"ok\":0,\"msg\":" + JSONObject.quote(farm.getLastError()) + "}";
                } else {
                    farm.addFile(f, f.getName());
                    try {
                        JSONObject o = new JSONObject();
                        o.put("ok", 1);
                        o.put("name", f.getName());
                        o.put("size", f.length());
                        payload = o.toString();
                    } catch (Throwable t) { payload = "{\"ok\":1}"; }
                }
                js("roomPick(" + JSONObject.quote(payload) + ")");
            }
        }).start();
    }

    private void js(final String code) {
        ui.post(new Runnable() {
            @Override public void run() {
                try { web.evaluateJavascript(code, null); } catch (Throwable ignored) { }
            }
        });
    }

    @Override protected void onDestroy() {
        try { if (web != null) web.destroy(); } catch (Throwable ignored) { }
        super.onDestroy();
    }

    /* ================= 桥 ================= */
    private class Bridge {

        @JavascriptInterface public String ver() {
            try {
                JSONObject o = new JSONObject();
                o.put("ok", 1);
                o.put("app", APP_VERSION);
                o.put("room", ROOM_VERSION);
                return o.toString();
            } catch (Throwable t) { return "{\"ok\":0}"; }
        }

        @JavascriptInterface public String start(String countStr, String baseStr) {
            try {
                int count = 64, base = 8100;
                try { count = Integer.parseInt(countStr.trim()); } catch (Throwable ignored) { }
                try { base = Integer.parseInt(baseStr.trim()); } catch (Throwable ignored) { }
                if (count < 1) count = 1;
                if (count > 300) count = 300;
                if (base < 1024 || base > 64000) base = 8100;
                long t0 = System.currentTimeMillis();
                int n = farm.start(base, count);
                JSONObject o = new JSONObject();
                o.put("ok", n > 0 ? 1 : 0);
                o.put("opened", n);
                o.put("want", count);
                o.put("base", farm.getBasePort());
                o.put("ip", farm.getIp());
                o.put("ms", System.currentTimeMillis() - t0);
                if (n == 0) o.put("msg", farm.getLastError().length() == 0 ? "开不起来" : farm.getLastError());
                sp().edit().putInt("room_count", count).putInt("room_base", base).apply();
                return o.toString();
            } catch (Throwable t) {
                return "{\"ok\":0,\"msg\":" + JSONObject.quote(String.valueOf(t.getClass().getSimpleName())) + "}";
            }
        }

        @JavascriptInterface public String stop() {
            try { farm.stop(); } catch (Throwable ignored) { }
            return "{\"ok\":1}";
        }

        @JavascriptInterface public String status() {
            try {
                JSONObject o = farm.statsJson();
                o.put("running", farm.isRunning() ? 1 : 0);
                o.put("err", farm.getLastError());
                JSONArray arr = farm.slotsJson();
                o.put("items", arr);
                o.put("count", arr.length());
                return o.toString();
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"状态读不出来\"}"; }
        }

        @JavascriptInterface public String addUrl(String u) {
            try {
                RoomFarm.Slot s = farm.addUrl(u);
                if (s == null) return "{\"ok\":0,\"msg\":\"网址是空的\"}";
                JSONObject o = new JSONObject();
                o.put("ok", 1);
                o.put("name", s.name);
                return o.toString();
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"加不进去\"}"; }
        }

        @JavascriptInterface public String pick() {
            ui.post(new Runnable() {
                @Override public void run() {
                    try {
                        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        i.addCategory(Intent.CATEGORY_OPENABLE);
                        i.setType("*/*");
                        startActivityForResult(i, REQ_PICK);
                    } catch (Throwable t) {
                        try {
                            Intent i2 = new Intent(Intent.ACTION_GET_CONTENT);
                            i2.setType("*/*");
                            startActivityForResult(i2, REQ_PICK);
                        } catch (Throwable t2) {
                            js("roomPick(" + JSONObject.quote("{\"ok\":0,\"msg\":\"这台手机没有文件选择器\"}") + ")");
                        }
                    }
                }
            });
            return "{\"ok\":1,\"wait\":1}";
        }

        @JavascriptInterface public String remove(String idx) {
            try { farm.remove(Integer.parseInt(idx.trim())); return "{\"ok\":1}"; }
            catch (Throwable t) { return "{\"ok\":0,\"msg\":\"删不掉\"}"; }
        }

        @JavascriptInterface public String clearAll() {
            try { farm.clear(); return "{\"ok\":1}"; } catch (Throwable t) { return "{\"ok\":0}"; }
        }

        @JavascriptInterface public String openUrl(String u) {
            try {
                String v = u == null ? "" : u.trim();
                if (!v.startsWith("http")) v = "http://" + v;
                WebViewActivity.open(RoomActivity.this, "机房 · 打开网址", v);
                return "{\"ok\":1}";
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"打不开\"}"; }
        }

        @JavascriptInterface public String share(String t) {
            try {
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("text/plain");
                i.putExtra(Intent.EXTRA_TEXT, t);
                startActivity(Intent.createChooser(i, "分享机房地址"));
                return "{\"ok\":1}";
            } catch (Throwable t2) { return "{\"ok\":0,\"msg\":\"没有能分享的应用\"}"; }
        }

        @JavascriptInterface public String orient(String m) {
            int v = 1;
            try { v = Integer.parseInt(m.trim()); } catch (Throwable ignored) { }
            sp().edit().putInt("room_orient", v).apply();
            final int f = v;
            ui.post(new Runnable() { @Override public void run() { applyOrient(f); } });
            return "{\"ok\":1}";
        }

        @JavascriptInterface public String closePage() {
            ui.post(new Runnable() { @Override public void run() { finish(); } });
            return "{\"ok\":1}";
        }

        @JavascriptInterface public String pref() {
            try {
                JSONObject o = new JSONObject();
                o.put("ok", 1);
                o.put("count", sp().getInt("room_count", 64));
                o.put("base", sp().getInt("room_base", 8100));
                o.put("orient", sp().getInt("room_orient", 1));
                return o.toString();
            } catch (Throwable t) { return "{\"ok\":0}"; }
        }
    }
}
