package top.cosine.editor;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.speech.RecognizerIntent;
import android.text.ClipboardManager;
import android.view.KeyEvent;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Cosine 工具箱（1.51.0 起）：老的「七个工具」升级成一个真正的启动器。
 *
 * 界面照手写稿的展示图 1：顶栏（图标 / 工具箱 / 模板 / AI / 评 / 设置 / 更多）、
 * 搜索（名称 / 时间 / 包名）、空态、创建工程、工程行（新建 改 备份 进入 删除）、
 * 底部（多选加/删 · 没有更多了 · ＋ · ≡）。
 *
 * 数据都在这台手机上：工程用 Store 那套目录，背景/悬浮窗/AI 配置写在 SharedPreferences，
 * 备份、历史版本 zip、产物都落到 Cosine 目录里。
 */
public class ToolboxActivity extends Activity {

    private WebView web;
    private String pendingInstallKey = "";
    private BroadcastReceiver dlDone;
    private static final int REQ_MIC = 7101;
    private static final int REQ_IMPORT = 7302;
    private static final int REQ_ICONIMG = 7303;
    private static final int REQ_BGMEDIA = 7304;
    private static final int REQ_MUSIC = 7305;
    private static volatile int lastNetMs = 0;
    private String iconTarget = "";

    /** 十四个编辑器的真实下载地址（1.51.0，双架构）。 */
    private static final String[][] VERSIONS = {
            // key, 名称, 包名, 版本, 日期, 说明, 链接后缀
            {"normal", "安卓版（原始版）", "top.cosine.editor", "1.52.3", "2026-12-31", "功能全开，默认推荐", "s8Ch2NP8kH"},
            {"opt", "优化版", "top.cosine.editor.opt", "1.52.3", "2026-12-31", "只留编辑/预览/保存/打包，启动最快", "gIU82WsfSF"},
            {"hard", "高难版", "top.cosine.editor.hard", "1.52.3", "2026-12-31", "语音圆钮/ADB/无障碍/代码助手", "OXejLWZpwc"},
            {"wifi", "WIFI 版", "top.cosine.editor.wifi", "1.52.3", "2026-12-31", "编程全在 + 网络抓包/蓝牙/局域网", "ERAA6vtT0m"},
            {"full", "全面版", "top.cosine.editor.full", "1.52.3", "2026-12-31", "一个包装七版，启动时选", "Hy6aSddnkp"},
            {"pro", "专业版", "top.cosine.editor.pro", "1.52.3", "2026-12-31", "密码箱/人脸锁/引擎/终端/虚拟机", "clc0rk1M5i"},
            {"store", "商店精简版", "top.cosine.editor.store", "1.52.3", "2026-12-31", "去提权/自动化/拦截，低风险", "fV7wghS3vC"},
            {"enh", "增强版", "top.cosine.editor.plus", "1.52.3", "2026-12-31", "原七版能力 + 四个中心 + 电脑桌面", "hNUbILpxf7"},
            {"sec", "安全中心版", "top.cosine.editor.sec", "1.52.3", "2026-12-31", "开屏排错台，12 类问题 + AI 离线包", "fCUTcCfaBt"},
            {"team", "团队版", "top.cosine.editor.team", "1.52.3", "2026-12-31", "开屏团队中心，连 GitHub 仓库", "VbOuVDAxby"},
            {"style", "多样式版", "top.cosine.editor.style", "1.52.3", "2026-12-31", "六形态：电脑/平板/手机/电视/手表/三折屏", "pEf3chDUSy"},
            {"laptop", "64 位笔记本电脑", "top.cosine.editor.laptop", "1.52.3", "2026-12-31", "开屏进桌面，笔记本紧凑排版", "AXUbUaeggH"},
            {"smart", "32 位智能电脑", "top.cosine.editor.smart", "1.52.3", "2026-12-31", "一体机大图标单栏，省资源", "wYOepPN4Yo"},
            {"model", "建模工具版", "top.cosine.editor.model", "1.52.3", "2026-12-31", "图元/材质/导出场景 JSON", "381bXN2PWJ"},
    };

    /** 独立工具箱 APK 的最新下载地址（长按「Cosine 工具箱」入口就下这个）。 */
    static final String TOOLBOX_APK = "https://aka.doubaocdn.com/s/FIsUnU9Cqa";

    /**
     * 1.52.2：不用问「工程放哪儿」、不用问系统版本——权限一给，就把该有的文件自动铺好。
     * 只做一次（记在 prefs 里），失败也不打扰用户。
     */
    static void autoImport(Context c) {
        try {
            SharedPreferences sp = c.getSharedPreferences("toolbox", Context.MODE_PRIVATE);
            if (("73").equals(sp.getString("autoimport", ""))) return;
            File root = Store.activeProjectsDir(c).getParentFile();
            if (root == null) root = new File(c.getFilesDir(), "Cosine");
            File docDir = new File(root, "工具箱/文档");
            File hisDir = new File(root, "工具箱/历史版本网页");
            File bakDir = new File(root, "工具箱/备份");
            Store.ensure(docDir); Store.ensure(hisDir); Store.ensure(bakDir);
            String[] assets = c.getAssets().list("docs");
            if (assets != null) for (String n : assets) copyAsset(c, "docs/" + n, new File(docDir, n));
            copyAsset(c, "history.html", new File(hisDir, "历史版本.html"));
            copyAsset(c, "versions.json", new File(hisDir, "versions.json"));
            copyAsset(c, "appicon.png", new File(root, "工具箱/appicon.png"));
            sp.edit().putString("autoimport", "73").apply();
        } catch (Throwable ignored) { }
    }

    private static void copyAsset(Context c, String from, File to) {
        InputStream in = null; OutputStream out = null;
        try {
            in = c.getAssets().open(from);
            out = new FileOutputStream(to);
            byte[] b = new byte[8192]; int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
        } catch (Throwable ignored) {
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ignored) { }
            try { if (out != null) out.close(); } catch (Throwable ignored) { }
        }
    }

    /** 下载独立的工具箱 APK（长按入口 / 设置里点「下载工具箱」都走这里）。 */
    static void downloadToolboxApk(Context c, boolean toastOnStart) {
        try {
            DownloadManager dm = (DownloadManager) c.getSystemService(Context.DOWNLOAD_SERVICE);
            DownloadManager.Request r = new DownloadManager.Request(Uri.parse(TOOLBOX_APK));
            r.setTitle("Cosine 工具箱 1.52.2.apk");
            r.setDescription("下载完点一下就能装");
            r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            if (Build.VERSION.SDK_INT >= 29) r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Cosine工具箱-1.52.2.apk");
            else r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Cosine工具箱-1.52.2.apk");
            r.setMimeType("application/vnd.android.package-archive");
            dm.enqueue(r);
        } catch (Throwable t) {
            try {
                c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(TOOLBOX_APK)));
            } catch (Throwable ignored) { }
        }
    }

    /** 设置里那 7 个「插件」。 */
    private static final String[] PLUGIN = {"normal", "opt", "hard", "wifi", "full", "pro", "enh"};

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
                public void uncaughtException(Thread t, Throwable e) {
                    try {
                        java.io.StringWriter sw = new java.io.StringWriter();
                        e.printStackTrace(new java.io.PrintWriter(sw));
                        String txt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()) + "\n" + sw.toString();
                        FileOutputStream fo = new FileOutputStream(new File(getFilesDir(), "crash.log"));
                        fo.write(txt.getBytes("UTF-8"));
                        fo.close();
                        sp().edit().putString("last_crash", txt.length() > 1500 ? txt.substring(0, 1500) : txt).apply();
                    } catch (Throwable ignored) { }
                    if (prev != null) prev.uncaughtException(t, e);
                }
            });
        } catch (Throwable ignored) { }
        try {
            Ui.loadAccent(this);
            Ui.fullScreen(this);
            FrameLayout root = new FrameLayout(this);
            root.setBackgroundColor(0xFFF3F0FF);
            web = new WebView(this);
            WebSettings s = web.getSettings();
            s.setJavaScriptEnabled(true);
            s.setDomStorageEnabled(true);
            s.setAllowFileAccess(true);
            s.setAllowContentAccess(true);
            s.setMediaPlaybackRequiresUserGesture(false);
            if (Build.VERSION.SDK_INT >= 21) s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
            if (Build.VERSION.SDK_INT >= 19) WebView.setWebContentsDebuggingEnabled(false);
            web.setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null);
            web.setWebViewClient(new WebViewClient());
            web.addJavascriptInterface(new Bridge(), "CS");
            web.loadUrl("file:///android_asset/toolbox.html");
            root.addView(web, new FrameLayout.LayoutParams(-1, -1));
            setContentView(root);
            registerDl();
            // 一进来就把该有的文件铺好（不弹任何选择框）
            new Thread(new Runnable() { @Override public void run() { autoImport(ToolboxActivity.this); } }).start();
        } catch (Throwable t) {
            Ui.toast(this, "工具箱打不开：" + t);
            finish();
        }
    }

    @Override protected void onDestroy() {
        try { if (dlDone != null) unregisterReceiver(dlDone); } catch (Throwable ignored) { }
        super.onDestroy();
    }

    private void toWeb(String js) {
        try { if (web != null) web.evaluateJavascript(js, null); } catch (Throwable ignored) { }
    }

    /** zip 里的 txt 或纯文本都能读出来。 */
    private static String readAny(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) > 0) bo.write(b, 0, n);
        in.close();
        byte[] all = bo.toByteArray();
        if (all.length > 4 && all[0] == 'P' && all[1] == 'K') {
            java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(all));
            java.util.zip.ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                java.io.ByteArrayOutputStream t = new java.io.ByteArrayOutputStream();
                byte[] bb = new byte[8192];
                int m;
                while ((m = z.read(bb)) > 0) t.write(bb, 0, m);
                String s = new String(t.toByteArray(), "UTF-8");
                if (s.contains("aka.doubaocdn.com")) return s;
            }
            return "";
        }
        return new String(all, "UTF-8");
    }

    /** 从清单里挑出「名称 / 版本 / 下载地址」三件套。 */
    private static JSONArray parseImport(String text) {
        JSONArray arr = new JSONArray();
        String[] lines = text.split("\n");
        String name = "", ver = "";
        for (String raw : lines) {
            String l = raw.trim();
            if (l.isEmpty()) continue;
            int k = l.indexOf("https://aka.doubaocdn.com/s/");
            if (k >= 0) {
                String url = l.substring(k).trim().split("\\s+")[0];
                JSONObject o = new JSONObject();
                try {
                    o.put("n", name.isEmpty() ? "历史版本" : name);
                    o.put("v", ver);
                    o.put("url", url);
                } catch (Exception ignored) { }
                arr.put(o);
                name = ""; ver = "";
                continue;
            }
            String[] parts = l.split("\\s{2,}|\\t| ");
            if (parts.length >= 2 && parts[1].matches("^\\d+(\\.\\d+)+.*$")) {
                name = parts[0];
                ver = parts[1];
            }
        }
        return arr;
    }

    @JavascriptInterface public String dlUrl(String url) {
        try {
            DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
            r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,
                    "cosine-" + System.currentTimeMillis() + ".apk");
            dm.enqueue(r);
            return "{\"ok\":1}";
        } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"下载失败\"}"; }
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_BACK && web != null) {
            web.evaluateJavascript("back()", null);
            return true;
        }
        return super.onKeyDown(code, e);
    }

    /* ================= 下载完就装 ================= */
    private void registerDl() {
        dlDone = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                try {
                    long id = i.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
                    DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                    DownloadManager.Query q = new DownloadManager.Query().setFilterById(id);
                    android.database.Cursor cur = dm.query(q);
                    if (cur == null || !cur.moveToFirst()) return;
                    String uri = cur.getString(cur.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI));
                    cur.close();
                    if (uri == null) return;
                    File f = new File(Uri.parse(uri).getPath());
                    if (f.isFile() && f.getName().endsWith(".apk")) Opener.askApk(ToolboxActivity.this, f);
                } catch (Throwable ignored) { }
            }
        };
        IntentFilter fi = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(dlDone, fi, Context.RECEIVER_EXPORTED);
        else registerReceiver(dlDone, fi);
    }

    /* ================= 小工具 ================= */
    private SharedPreferences sp() { return getSharedPreferences("toolbox", MODE_PRIVATE); }

    private static String now() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(new Date());
    }

    private File tbDir() {
        File root = Store.activeProjectsDir(this).getParentFile();
        File d = new File(root == null ? new File(getFilesDir(), "Cosine") : root, "工具箱");
        Store.ensure(d);
        return d;
    }

    private void rec(String act) {
        try {
            File f = new File(tbDir(), "工具箱记录.txt");
            FileOutputStream o = new FileOutputStream(f, true);
            o.write((now() + "  " + act + "\n").getBytes("UTF-8"));
            o.close();
        } catch (Throwable ignored) { }
    }

    /** 工程的自选图标：工程目录里的 icon.png，压到 96px、jpeg 80，转 data URL 给网页用。 */
    private String iconData(String name) {
        try {
            File dir = new File(Store.activeProjectsDir(this), name);
            File f = new File(dir, "icon.png");
            if (!f.exists()) return null;
            android.graphics.Bitmap bm = android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath());
            if (bm == null) return null;
            int w = bm.getWidth(), h = bm.getHeight(), side = Math.min(w, h);
            android.graphics.Bitmap crop = android.graphics.Bitmap.createBitmap(bm,
                    (w - side) / 2, (h - side) / 2, side, side);
            android.graphics.Bitmap small = android.graphics.Bitmap.createScaledBitmap(crop, 96, 96, true);
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, bo);
            String b64 = android.util.Base64.encodeToString(bo.toByteArray(), android.util.Base64.NO_WRAP);
            return "data:image/jpeg;base64," + b64;
        } catch (Throwable t) { return null; }
    }

    /** 相册选一张，裁成正方形写进工程目录当图标。 */
    private void setIconFromUri(String name, Uri uri) {
        try {
            InputStream in = getContentResolver().openInputStream(uri);
            android.graphics.Bitmap bm = android.graphics.BitmapFactory.decodeStream(in);
            if (in != null) in.close();
            if (bm == null) { toWeb("toast('这张图读不了')"); return; }
            int w = bm.getWidth(), h = bm.getHeight(), side = Math.min(w, h);
            android.graphics.Bitmap crop = android.graphics.Bitmap.createBitmap(bm, (w - side) / 2, (h - side) / 2, side, side);
            android.graphics.Bitmap out = android.graphics.Bitmap.createScaledBitmap(crop, 192, 192, true);
            File dir = new File(Store.activeProjectsDir(this), name);
            Store.ensure(dir);
            FileOutputStream fo = new FileOutputStream(new File(dir, "icon.png"));
            out.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, fo);
            fo.close();
            setProjIcon(name, "img");
            rec("换工程图标（相册）：" + name);
            toWeb("iconPicked()");
        } catch (Throwable t) { toWeb("toast('换图标失败')"); }
    }

    private static long dirSize(File d) {
        long n = 0;
        File[] fs = d.listFiles();
        if (fs == null) return 0;
        for (File f : fs) n += f.isDirectory() ? dirSize(f) : f.length();
        return n;
    }

    private static void deleteTree(File f) {
        try {
            if (f == null || !f.exists()) return;
            File[] fs = f.listFiles();
            if (fs != null) for (File x : fs) { if (x.isDirectory()) deleteTree(x); else x.delete(); }
            f.delete();
        } catch (Throwable ignored) { }
    }

    private static int fileCount(File d) {
        int n = 0;
        File[] fs = d.listFiles();
        if (fs == null) return 0;
        for (File f : fs) n += f.isDirectory() ? fileCount(f) : 1;
        return n;
    }

    private String projIcon(String name) {
        try {
            return new JSONObject(sp().getString("icons", "{}")).optString(name, "app");
        } catch (Exception e) { return "C"; }
    }

    private void setProjIcon(String name, String ico) {
        try {
            JSONObject o = new JSONObject(sp().getString("icons", "{}"));
            o.put(name, ico == null || ico.isEmpty() ? "app" : ico);
            sp().edit().putString("icons", o.toString()).apply();
        } catch (Throwable ignored) { }
    }

    /* ================= 桥 ================= */
    class Bridge {

        @JavascriptInterface public String init() {
            JSONObject o = new JSONObject();
            try {
                JSONArray arr = new JSONArray();
                for (Store.Project p : Store.list(ToolboxActivity.this)) {
                    JSONObject j = new JSONObject();
                    j.put("n", p.name);
                    j.put("pkg", p.pkg);
                    j.put("tpl", p.framework == null ? "html" : p.framework);
                    j.put("ts", p.created);
                    j.put("icon", projIcon(p.name));
                    String img = iconData(p.name);
                    if (img != null) j.put("iconImg", img);
                    j.put("files", fileCount(p.dir));
                    j.put("size", dirSize(p.dir) / 1024);
                    arr.put(j);
                }
                o.put("ok", 1);
                o.put("projects", arr);
                o.put("root", Store.activeProjectsDir(ToolboxActivity.this).getAbsolutePath());
                o.put("icon", sp().getString("logo", "app"));
                JSONObject ai = new JSONObject();
                ai.put("url", sp().getString("ai_url", ""));
                ai.put("key", sp().getString("ai_key", ""));
                ai.put("model", sp().getString("ai_model", ""));
                o.put("ai", ai);
                o.put("bg", bgJson());
                o.put("float", floatJson());
                o.put("chat", chatJson());
                o.put("versions", versionsJson());
                o.put("fav", arrPref("fav"));
                o.put("recent", arrPref("recent"));
                o.put("histUrl", sp().getString("hist_url", ""));
                o.put("bgMedia", sp().getString("bg_media", ""));
            } catch (Throwable t) {
                try { o.put("ok", 0); } catch (Exception ignored) { }
            }
            return o.toString();
        }

        /** 切换到这个版本：已装就直接启动它，没装返回 ok:0 让页面去下载 */
        @JavascriptInterface public String switchTo(String pkg) {
            JSONObject o = new JSONObject();
            try {
                if (!isPkg(pkg)) { o.put("ok", 0); o.put("msg", "还没装这个版本，先下载"); return o.toString(); }
                android.content.Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
                if (i == null) { o.put("ok", 0); o.put("msg", "这个版本没有启动入口"); return o.toString(); }
                i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                o.put("ok", 1); o.put("pkg", pkg);
            } catch (Throwable t) { try { o.put("ok", 0); o.put("msg", t.getMessage()); } catch (Exception ignored) { } }
            return o.toString();
        }

        @JavascriptInterface public String versionsJson() {
            JSONArray a = new JSONArray();
            for (String[] v : VERSIONS) {
                JSONObject o = new JSONObject();
                try {
                    o.put("key", v[0]);
                    o.put("name", v[1]);
                    o.put("pkg", v[2]);
                    o.put("ver", v[3]);
                    o.put("date", v[4]);
                    o.put("note", v[5]);
                    o.put("installed", isPkg(v[2]));
                } catch (Exception ignored) { }
                a.put(o);
            }
            return a.toString();
        }

        private boolean isPkg(String pkg) {
            try { getPackageManager().getPackageInfo(pkg, 0); return true; } catch (Throwable t) { return false; }
        }

        @JavascriptInterface public String create(String name, String tpl) {
            JSONObject o = new JSONObject();
            try {
                if (Store.nameExists(ToolboxActivity.this, name, null)) {
                    o.put("ok", 0); o.put("msg", "这个名字已经有了"); return o.toString();
                }
                Store.Project p = "ai".equals(tpl)
                        ? Store.createFromCode(ToolboxActivity.this, name, Store.nextPackage(ToolboxActivity.this), "html", aiShell(name))
                        : Store.create(ToolboxActivity.this, name, Store.nextPackage(ToolboxActivity.this), "html");
                if ("empty".equals(tpl)) {
                    Store.writeText(p.mainFile(), "<!DOCTYPE html><html><head><meta charset=\"utf-8\">"
                            + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                            + "<title>" + name + "</title></head><body></body></html>");
                }
                o.put("ok", 1); o.put("name", p.name);
                rec("创建工程 " + p.name + "（" + tpl + "）");
            } catch (Throwable t) {
                try { o.put("ok", 0); o.put("msg", t.toString()); } catch (Exception ignored) { }
            }
            return o.toString();
        }

        @JavascriptInterface public String createMany(String count, String base, String tpl) {
            JSONObject o = new JSONObject();
            try {
                int n = Math.max(1, Math.min(50, Integer.parseInt(count)));
                String pkg = Store.nextPackage(ToolboxActivity.this);
                for (int i = 1; i <= n; i++) {
                    String name = n == 1 ? base : base + i;
                    if (Store.nameExists(ToolboxActivity.this, name, null)) continue;
                    Store.Project p = "ai".equals(tpl)
                            ? Store.createFromCode(ToolboxActivity.this, name, pkg, "html", aiShell(name))
                            : Store.create(ToolboxActivity.this, name, pkg, "html");
                    if ("empty".equals(tpl)) Store.writeText(p.mainFile(),
                            "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>" + name + "</title></head><body></body></html>");
                }
                o.put("ok", 1); o.put("n", n);
                rec("批量创建 " + n + " 个工程（" + base + "）");
            } catch (Throwable t) {
                try { o.put("ok", 0); o.put("msg", t.toString()); } catch (Exception ignored) { }
            }
            return o.toString();
        }

        @JavascriptInterface public String createTpl(String name, String tpl) {
            JSONObject o = new JSONObject();
            try {
                String file = "clock";
                if (tpl.contains("记账")) file = "ledger";
                else if (tpl.contains("待办")) file = "todo";
                else if (tpl.equals("ai")) file = "ai";
                else if (tpl.contains("主页")) file = "profile";
                else if (tpl.contains("砖")) file = "brick";
                String html = readAsset("tpl/" + file + ".html");
                if (Store.nameExists(ToolboxActivity.this, name, null)) {
                    o.put("ok", 0); o.put("msg", "这个名字已经有了"); return o.toString();
                }
                Store.Project p = Store.createFromCode(ToolboxActivity.this, name,
                        Store.nextPackage(ToolboxActivity.this), "html", html);
                o.put("ok", 1); o.put("name", p.name);
                rec("用模板建工程 " + p.name + "（" + tpl + "）");
            } catch (Throwable t) {
                try { o.put("ok", 0); o.put("msg", t.toString()); } catch (Exception ignored) { }
            }
            return o.toString();
        }

        private String readAsset(String path) throws Exception {
            InputStream in = getAssets().open(path);
            BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
            br.close();
            return sb.toString();
        }

        @JavascriptInterface public String edit(String old, String name, String tpl, String icon) {
            JSONObject o = new JSONObject();
            try {
                Store.Project p = Store.find(ToolboxActivity.this, old);
                if (p == null) { o.put("ok", 0); o.put("msg", "找不到这个工程"); return o.toString(); }
                String target = name == null ? "" : name.trim();
                if (!target.isEmpty() && !target.equals(old)) {
                    if (Store.nameExists(ToolboxActivity.this, target, old)) {
                        o.put("ok", 0); o.put("msg", "新名字已经被占了"); return o.toString();
                    }
                    Store.rename(ToolboxActivity.this, p, target);
                }
                Store.Project p2 = Store.find(ToolboxActivity.this, target.isEmpty() ? old : target);
                if (p2 != null && tpl != null && !tpl.isEmpty()) {
                    p2.framework = tpl;
                    p2.save();
                }
                setProjIcon(p2 == null ? (target.isEmpty() ? old : target) : p2.name, icon);
                o.put("ok", 1);
                rec("改工程 " + old + " → " + (target.isEmpty() ? old : target));
            } catch (Throwable t) {
                try { o.put("ok", 0); o.put("msg", t.toString()); } catch (Exception ignored) { }
            }
            return o.toString();
        }

        @JavascriptInterface public String setLogo(String ico) {
            sp().edit().putString("logo", ico).apply();
            return "{\"ok\":1}";
        }

        @JavascriptInterface public String icon(String name, String ico) {
            setProjIcon(name, ico);
            return "{\"ok\":1}";
        }

        @JavascriptInterface public String remove(String name) {
            JSONObject o = new JSONObject();
            try {
                Store.Project p = Store.find(ToolboxActivity.this, name);
                if (p == null) { o.put("ok", 0); o.put("msg", "找不到"); return o.toString(); }
                File trash = new File(tbDir(), "回收站");
                Store.ensure(trash);
                Store.copyRec(p.dir, new File(trash, name + "@" + System.currentTimeMillis()));
                Store.delete(p);
                o.put("ok", 1);
                rec("删除工程 " + name + "（进回收站）");
            } catch (Throwable t) {
                try { o.put("ok", 0); o.put("msg", t.toString()); } catch (Exception ignored) { }
            }
            return o.toString();
        }

        @JavascriptInterface public String removeMany(String names) {
            int n = 0;
            for (String s : names.split("\\|")) {
                if (s.isEmpty()) continue;
                try { if (new JSONObject(remove(s)).optInt("ok") == 1) n++; } catch (Throwable ignored) { }
            }
            return "{\"ok\":1,\"n\":" + n + "}";
        }

        @JavascriptInterface public String trash() {
            JSONArray a = new JSONArray();
            try {
                File[] fs = new File(tbDir(), "回收站").listFiles();
                if (fs != null) for (File f : fs) {
                    JSONObject o = new JSONObject();
                    String n = f.getName();
                    int at = n.lastIndexOf('@');
                    o.put("n", at > 0 ? n.substring(0, at) : n);
                    o.put("t", at > 0 ? new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
                            .format(new Date(Long.parseLong(n.substring(at + 1)))) : "");
                    a.put(o);
                }
            } catch (Throwable ignored) { }
            return "{\"ok\":1,\"list\":" + a + "}";
        }

        @JavascriptInterface public String restore(String name) {
            JSONObject o = new JSONObject();
            try {
                File hit = null;
                File[] fs = new File(tbDir(), "回收站").listFiles();
                if (fs != null) for (File f : fs) {
                    String n = f.getName();
                    int at = n.lastIndexOf('@');
                    if (n.substring(0, at > 0 ? at : n.length()).equals(name)) { hit = f; break; }
                }
                if (hit == null) { o.put("ok", 0); o.put("msg", "回收站里没有"); return o.toString(); }
                File dst = new File(Store.activeProjectsDir(ToolboxActivity.this), name);
                if (dst.exists()) { o.put("ok", 0); o.put("msg", "同名工程又出现了，先改名"); return o.toString(); }
                Store.copyRec(hit, dst);
                delRec(hit);
                o.put("ok", 1);
                rec("还原工程 " + name);
            } catch (Throwable t) {
                try { o.put("ok", 0); o.put("msg", t.toString()); } catch (Exception ignored) { }
            }
            return o.toString();
        }

        private void delRec(File f) {
            File[] fs = f.listFiles();
            if (fs != null) for (File c : fs) delRec(c);
            f.delete();
        }

        @JavascriptInterface public String open(String name) {
            JSONObject o = new JSONObject();
            try {
                bumpRecent(name);
                startActivity(new Intent(ToolboxActivity.this, ProjectActivity.class).putExtra("project", name));
                o.put("ok", 1);
                rec("打开工程 " + name);
            } catch (Throwable t) {
                try { o.put("ok", 0); o.put("msg", t.toString()); } catch (Exception ignored) { }
            }
            return o.toString();
        }

        /* ---------- 评 ---------- */
        @JavascriptInterface public String score(String name) {
            JSONObject o = new JSONObject();
            try {
                Store.Project p = Store.find(ToolboxActivity.this, name);
                if (p == null) { o.put("ok", 0); o.put("msg", "找不到工程"); return o.toString(); }
                File entry = p.entryFile();
                String html = entry != null && entry.isFile() ? Store.readText(entry) : "";
                int lines = html.split("\n", -1).length;
                int files = fileCount(p.dir);
                int s = 40;
                ArrayList<String> issues = new ArrayList<>();
                ArrayList<String> tips = new ArrayList<>();
                if (html.contains("<meta") && html.contains("viewport")) s += 12;
                else { issues.add("没有 viewport，手机上看会很小"); tips.add("在 head 里加 meta viewport"); }
                if (html.contains("<title>")) s += 8; else { issues.add("没有标题"); tips.add("写一个 title，装到手机上才像样"); }
                if (html.contains("<script")) s += 10; else { issues.add("没有脚本，基本是静态的"); tips.add("加一点脚本，按钮才有反应"); }
                if (html.contains("addEventListener") || html.contains("onclick")) s += 8; else tips.add("给它加几个能点的按钮");
                if (lines > 40) s += 8; else { issues.add("代码只有 " + lines + " 行，太短"); tips.add("把功能拆细一点，多写几段"); }
                if (files > 3) s += 6; else tips.add("可以加 css / js 单独文件，好维护");
                if (html.toLowerCase(Locale.ROOT).contains("lorem") || html.contains("占位")) { issues.add("还有占位文字"); tips.add("把占位换成真的内容"); }
                if (s > 100) s = 100;
                String verdict = s >= 85 ? "能拿出去给人看了"
                        : s >= 70 ? "差不多能用，再补两处"
                        : s >= 55 ? "骨架有了，细节还空" : "刚起步，先把页面撑起来";
                o.put("ok", 1);
                o.put("score", s);
                o.put("files", files);
                o.put("lines", lines);
                o.put("verdict", verdict);
                o.put("issues", new JSONArray(issues));
                o.put("tips", new JSONArray(tips));
                String ai = aiScore(name, html, s);
                if (ai != null) o.put("ai", ai);
                rec("评析工程 " + name + " → " + s + " 分");
            } catch (Throwable t) {
                try { o.put("ok", 0); o.put("msg", t.toString()); } catch (Exception ignored) { }
            }
            return o.toString();
        }

        private String aiScore(String name, String html, int s) {
            if (sp().getString("ai_url", "").isEmpty()) return null;
            String sys = "你是代码评审。用中文，四句话内，先说好在哪，再指出两个最该改的地方。别客套。";
            String user = "工程：" + name + "，本地规则给了 " + s + " 分。代码：\n"
                    + (html.length() > 2000 ? html.substring(0, 2000) : html);
            return http(sys, user);
        }

        /* ---------- AI ---------- */
        @JavascriptInterface public String aiSave(String url, String key, String model) {
            sp().edit().putString("ai_url", url == null ? "" : url.trim())
                    .putString("ai_key", key == null ? "" : key.trim())
                    .putString("ai_model", model == null ? "" : model.trim()).apply();
            JSONObject o = new JSONObject();
            try {
                JSONObject ai = new JSONObject();
                ai.put("url", sp().getString("ai_url", ""));
                ai.put("key", sp().getString("ai_key", ""));
                ai.put("model", sp().getString("ai_model", ""));
                o.put("ok", 1); o.put("ai", ai);
                rec("保存 AI 接口");
            } catch (Exception ignored) { }
            return o.toString();
        }

        @JavascriptInterface public String chat(String text) {
            JSONObject o = new JSONObject();
            String sys = "你在 cosine 工具箱里帮一个学生写网页代码。回答用中文，先给能直接用的代码块，再说怎么用。别啰嗦。";
            String r = http(sys, text);
            try {
                if (r == null) {
                    o.put("ok", 0);
                    o.put("msg", sp().getString("ai_url", "").isEmpty() ? "先在设置里填 AI 接口" : "接口没回话，检查地址或网络");
                    return o.toString();
                }
                o.put("ok", 1); o.put("text", r);
                String code = pickCode(r);
                if (code != null) o.put("code", code);
                saveChat("me", text);
                saveChat("ai", r);
            } catch (Exception ignored) { }
            return o.toString();
        }

        private String pickCode(String t) {
            int a = t.indexOf("```");
            if (a < 0) return null;
            int b = t.indexOf("```", a + 3);
            if (b < 0) return null;
            String body = t.substring(a + 3, b);
            int nl = body.indexOf('\n');
            if (nl > 0 && !body.substring(0, nl).contains("<")) body = body.substring(nl + 1);
            return body.trim();
        }

        @JavascriptInterface public String clearChat() {
            sp().edit().putString("chat", "[]").apply();
            return "{\"ok\":1}";
        }

        private void saveChat(String role, String t) {
            try {
                JSONArray a = new JSONArray(sp().getString("chat", "[]"));
                JSONObject m = new JSONObject();
                m.put("r", role); m.put("t", t);
                a.put(m);
                while (a.length() > 40) a.remove(0);
                sp().edit().putString("chat", a.toString()).apply();
            } catch (Throwable ignored) { }
        }

        @JavascriptInterface public String copy(String t) {
            try {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setText(t);
                return "{\"ok\":1}";
            } catch (Throwable e) { return "{\"ok\":0}"; }
        }

        @JavascriptInterface public String mic() {
            try {
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN");
                i.putExtra(RecognizerIntent.EXTRA_PROMPT, "说一句");
                startActivityForResult(i, REQ_MIC);
                return "{\"ok\":1}";
            } catch (Throwable t) { return "{\"ok\":0}"; }
        }

        /* ---------- 备份 ---------- */
        @JavascriptInterface public String backup(String names) {
            JSONObject o = new JSONObject();
            try {
                File dir = new File(tbDir(), "备份");
                Store.ensure(dir);
                String stamp = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.CHINA).format(new Date());
                File zip = new File(dir, "工程备份-" + stamp + ".zip");
                ZipOutputStream z = new ZipOutputStream(new FileOutputStream(zip));
                for (String n : names.split("\\|")) {
                    Store.Project p = Store.find(ToolboxActivity.this, n);
                    if (p == null) continue;
                    zipDir(z, p.dir, p.name + "/");
                }
                z.putNextEntry(new ZipEntry("备份说明.txt"));
                z.write(("cosine 工具箱 · 工程备份\n时间：" + now() + "\n工程：" + names.replace("|", "、")
                        + "\n版本：1.51.0\n").getBytes("UTF-8"));
                z.closeEntry();
                z.close();
                copyToDownload(zip);
                o.put("ok", 1); o.put("name", zip.getName()); o.put("path", zip.getAbsolutePath());
                rec("备份工程 " + names.replace("|", "、"));
            } catch (Throwable t) {
                try { o.put("ok", 0); o.put("msg", t.toString()); } catch (Exception ignored) { }
            }
            return o.toString();
        }

        @JavascriptInterface public String backupAll() {
            JSONObject o = new JSONObject();
            try {
                File dir = new File(tbDir(), "备份");
                Store.ensure(dir);
                String stamp = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.CHINA).format(new Date());
                File zip = new File(dir, "整个应用备份-" + stamp + ".zip");
                ZipOutputStream z = new ZipOutputStream(new FileOutputStream(zip));
                for (Store.Project p : Store.list(ToolboxActivity.this)) zipDir(z, p.dir, "工程/" + p.name + "/");
                File logf = new File(tbDir(), "工具箱记录.txt");
                if (logf.isFile()) {
                    z.putNextEntry(new ZipEntry("工具箱记录.txt"));
                    z.write(Store.readText(logf).getBytes("UTF-8"));
                    z.closeEntry();
                }
                z.putNextEntry(new ZipEntry("备份说明.txt"));
                z.write(("整个应用备份\n时间：" + now() + "\n包含：全部工程 + 工具箱记录\n").getBytes("UTF-8"));
                z.closeEntry();
                z.close();
                copyToDownload(zip);
                o.put("ok", 1); o.put("name", zip.getName()); o.put("path", zip.getAbsolutePath());
                rec("备份整个应用");
            } catch (Throwable t) {
                try { o.put("ok", 0); o.put("msg", t.toString()); } catch (Exception ignored) { }
            }
            return o.toString();
        }

        private void zipDir(ZipOutputStream z, File base, String prefix) throws Exception {
            File[] fs = base.listFiles();
            if (fs == null) return;
            for (File f : fs) {
                if (f.isDirectory()) { zipDir(z, f, prefix + f.getName() + "/"); continue; }
                z.putNextEntry(new ZipEntry(prefix + f.getName()));
                FileInputStream in = new FileInputStream(f);
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) z.write(buf, 0, n);
                in.close();
                z.closeEntry();
            }
        }

        private void copyToDownload(File f) {
            try {
                File dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                Store.ensure(dl);
                File dst = new File(dl, f.getName());
                FileInputStream in = new FileInputStream(f);
                FileOutputStream out = new FileOutputStream(dst);
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                out.close(); in.close();
            } catch (Throwable ignored) { }
        }

        /* ---------- 历史版本 ---------- */
        @JavascriptInterface public String history() {
            return "{\"ok\":1,\"list\":" + versionsJson() + "}";
        }

        @JavascriptInterface public String histZip(String keys) {
            JSONObject o = new JSONObject();
            try {
                File dir = new File(tbDir(), "历史版本");
                Store.ensure(dir);
                StringBuilder sb = new StringBuilder("cosine 工具箱 · 历史版本下载清单\n时间：" + now() + "\n\n");
                int n = 0;
                for (String k : keys.split("\\|")) {
                    for (String[] v : VERSIONS) {
                        if (!v[0].equals(k)) continue;
                        n++;
                        sb.append(v[1]).append("  ").append(v[3]).append("  ").append(v[4])
                                .append("\n  ").append(v[2]).append("\n  https://aka.doubaocdn.com/s/")
                                .append(v[6]).append("\n\n");
                    }
                }
                File txt = new File(dir, "下载清单.txt");
                Store.writeText(txt, sb.toString());
                File zip = new File(dir, "历史版本清单.zip");
                ZipOutputStream z = new ZipOutputStream(new FileOutputStream(zip));
                z.putNextEntry(new ZipEntry("下载清单.txt"));
                z.write(sb.toString().getBytes("UTF-8"));
                z.closeEntry();
                z.close();
                copyToDownload(txt);
                copyToDownload(zip);
                o.put("ok", 1); o.put("name", zip.getName()); o.put("n", n);
                rec("导出历史版本清单（" + n + " 个）");
            } catch (Throwable t) {
                try { o.put("ok", 0); o.put("msg", t.toString()); } catch (Exception ignored) { }
            }
            return o.toString();
        }

        /* ---------- 产物 ---------- */
        @JavascriptInterface public String products() {
            JSONArray a = new JSONArray();
            try {
                File root = Store.activeProjectsDir(ToolboxActivity.this).getParentFile();
                walk(root == null ? getFilesDir() : root, a, 0);
            } catch (Throwable ignored) { }
            return "{\"ok\":1,\"list\":" + a + "}";
        }

        private void walk(File d, JSONArray a, int depth) {
            if (d == null || depth > 3 || a.length() > 180) return;
            File[] fs = d.listFiles();
            if (fs == null) return;
            for (File f : fs) {
                if (f.isDirectory()) { walk(f, a, depth + 1); continue; }
                String n = f.getName().toLowerCase(Locale.ROOT);
                String k = n.endsWith(".apk") ? "安装包" : n.endsWith(".zip") ? "压缩包"
                        : (n.endsWith(".md") || n.endsWith(".txt")) ? "文档"
                        : n.endsWith(".pdf") ? "PDF" : n.endsWith(".mp4") ? "视频" : "";
                if (k.isEmpty()) continue;
                try {
                    JSONObject o = new JSONObject();
                    o.put("n", f.getName());
                    o.put("p", f.getAbsolutePath());
                    o.put("k", k);
                    o.put("size", f.length() / 1024);
                    o.put("t", new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(new Date(f.lastModified())));
                    a.put(o);
                } catch (Exception ignored) { }
            }
        }

        @JavascriptInterface public String openProd(String path) {
            try {
                File f = new File(path);
                if (!f.isFile()) return "{\"ok\":0,\"msg\":\"文件没了\"}";
                if (Opener.isApk(f.getName())) Opener.askApk(ToolboxActivity.this, f);
                else Opener.openWith(ToolboxActivity.this, f);
                rec("打开产物 " + f.getName());
                return "{\"ok\":1}";
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"打不开\"}"; }
        }

        /* ---------- 装版本 ---------- */
        @JavascriptInterface public String install(String key) {
            JSONObject o = new JSONObject();
            try {
                String url = null, name = key;
                for (String[] v : VERSIONS) if (v[0].equals(key)) {
                    url = "https://aka.doubaocdn.com/s/" + v[6];
                    name = v[1];
                }
                if (url == null) { o.put("ok", 0); o.put("msg", "没有这个版本"); return o.toString(); }
                DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
                r.setTitle("Cosine " + name);
                r.setDescription("下载完会自动让你安装");
                r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "cosine-" + key + "-1.51.0.apk");
                dm.enqueue(r);
                pendingInstallKey = key;
                o.put("ok", 1);
                rec("安装插件 " + name);
            } catch (Throwable t) {
                try { o.put("ok", 0); o.put("msg", t.toString()); } catch (Exception ignored) { }
            }
            return o.toString();
        }

        /* ---------- 七个工具 ---------- */
        @JavascriptInterface public String tool(String key) {
            try {
                Class<?> cls = null;
                if ("sec".equals(key)) cls = SecurityCenterActivity.class;
                else if ("team".equals(key)) cls = TeamCenterActivity.class;
                else if ("style".equals(key) || "smart".equals(key)) cls = StyleCenterActivity.class;
                else if ("model".equals(key)) cls = ModelToolsActivity.class;
                else if ("laptop".equals(key)) cls = Win10Activity.class;
                else if ("thermal".equals(key)) cls = ThermalActivity.class;
                else if ("win9".equals(key)) {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            try {
                                WebViewActivity.open(ToolboxActivity.this, "Windows 9", "file:///android_asset/win9.html");
                            } catch (Throwable t) {
                                Ui.toast(ToolboxActivity.this, "打不开 Windows 9：" + t.getClass().getSimpleName());
                            }
                        }
                    });
                    return "{\"ok\":1}";
                }
                else if ("editor".equals(key) || "plus".equals(key)) cls = MainActivity.class;
                if (cls == null) {
                    // 别的版本：按包名直接叫起来，装了才叫得动
                    for (String[] v : VERSIONS) {
                        if (!v[0].equals(key)) continue;
                        Intent i = getPackageManager().getLaunchIntentForPackage(v[2]);
                        if (i == null) return "{\"ok\":0,\"msg\":\"这个版本还没装\"}";
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(i);
                        return "{\"ok\":1}";
                    }
                    return "{\"ok\":0,\"msg\":\"没有这个工具\"}";
                }
                final Class<?> go = cls;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try {
                            startActivity(new Intent(ToolboxActivity.this, go));
                        } catch (Throwable t) {
                            Ui.toast(ToolboxActivity.this, "打不开：" + t.getClass().getSimpleName());
                        }
                    }
                });
                return "{\"ok\":1}";
            } catch (Throwable t) {
                return "{\"ok\":0,\"msg\":" + JSONObject.quote(
                        t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage()) + "}";
            }
        }

        /* ---------- 说明 / 记录 ---------- */
        /** 可以随时下载的四个文件（文档 / 使用说明 / 更新说明 / 历史版本网页）。 */
        @JavascriptInterface public String files() {
            JSONArray a = new JSONArray();
            String[][] F = {
                    {"doc", "文档（工具箱玩法 18 节）", "docs/20-工具箱玩法.md", "工具箱玩法.md"},
                    {"usage", "使用说明（一页看完）", "docs/24-使用说明-1.52.3.md", "使用说明-1.52.3.md"},
                    {"update", "更新说明（1.52.3 改了什么）", "docs/25-1.52.3更新说明.md", "1.52.3更新说明.md"},
                    {"hist", "历史版本网页（1.0 → 1.52.3）", "history.html", "历史版本.html"},
                    {"json", "历史版本数据（换它就能更新）", "versions.json", "versions.json"},
                    {"apk", "工具箱独立安装包（APK）", "__apk__", "Cosine工具箱-1.52.2.apk"}
            };
            for (String[] f : F) {
                JSONObject o = new JSONObject();
                try { o.put("k", f[0]); o.put("n", f[1]); o.put("f", f[3]); } catch (Exception ignored) { }
                a.put(o);
            }
            return "{\"ok\":1,\"list\":" + a + "}";
        }

        @JavascriptInterface public String fileSave(String key) {
            JSONObject o = new JSONObject();
            try {
                String a = null, name = null;
                if ("doc".equals(key)) { a = "docs/20-工具箱玩法.md"; name = "工具箱玩法.md"; }
                else if ("usage".equals(key)) { a = "docs/24-使用说明-1.52.3.md"; name = "使用说明-1.52.3.md"; }
                else if ("update".equals(key)) { a = "docs/25-1.52.3更新说明.md"; name = "1.52.3更新说明.md"; }
                else if ("hist".equals(key)) { a = "history.html"; name = "历史版本.html"; }
                else if ("json".equals(key)) { a = "versions.json"; name = "versions.json"; }
                if ("apk".equals(key)) {
                    downloadToolboxApk(ToolboxActivity.this, true);
                    o.put("ok", 1); o.put("msg", "APK 正在下载，下完点一下就装");
                    return o.toString();
                }
                if (a == null) { o.put("ok", 0); o.put("msg", "没有这个文件"); return o.toString(); }
                File tmp = new File(tbDir(), name);
                copyAsset(ToolboxActivity.this, a, tmp);
                copyToDownload(tmp);
                rec("下载文件 " + name);
                o.put("ok", 1);
                o.put("name", name);
                o.put("path", new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), name).getAbsolutePath());
            } catch (Throwable t) { try { o.put("ok", 0); o.put("msg", "存不进去：" + t); } catch (Exception ignored) { } }
            return o.toString();
        }

        /** 导入：挑一个文件（历史版本清单 zip / txt / html），把里面的版本和地址读出来。 */
        @JavascriptInterface public String pickImport() {
            try {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                startActivityForResult(i, REQ_IMPORT);
                return "{\"ok\":1}";
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"这台手机打不开文件选择\"}"; }
        }

        /** 长按图标 → 从相册挑一张。 */
        /** 换背景：从相册/文件里挑图片或视频，复制到应用私有目录，返回路径 */
        @JavascriptInterface public String pickBgMedia(String type) {
            try {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("video".equals(type) ? "video/*" : "image/*");
                startActivityForResult(i, REQ_BGMEDIA);
                return "{\"ok\":1}";
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"打不开相册\"}"; }
        }

        @JavascriptInterface public String bgMedia() {
            JSONObject o = new JSONObject();
            try {
                String p = sp().getString("bg_media", "");
                o.put("ok", 1);
                o.put("path", p);
                o.put("type", p.endsWith(".mp4") ? "video" : (p.isEmpty() ? "" : "image"));
            } catch (Throwable t) { }
            return o.toString();
        }

        @JavascriptInterface public String clearBgMedia() {
            try {
                String p = sp().getString("bg_media", "");
                if (!p.isEmpty()) { File f = new File(p); if (f.exists()) f.delete(); }
                sp().edit().putString("bg_media", "").apply();
                return "{\"ok\":1}";
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"清不掉\"}"; }
        }

        @JavascriptInterface public String pickIconImg(String name) {
            try {
                iconTarget = name == null ? "" : name;
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("image/*");
                startActivityForResult(i, REQ_ICONIMG);
                return "{\"ok\":1}";
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"打不开相册\"}"; }
        }

        /** 永久删除：连目录一起删，不进回收站。 */
        @JavascriptInterface public String purge(String name) {
            try {
                File dir = new File(Store.activeProjectsDir(ToolboxActivity.this), name);
                deleteTree(dir);
                JSONObject ic = new JSONObject(sp().getString("icons", "{}"));
                ic.remove(name);
                sp().edit().putString("icons", ic.toString()).apply();
                rec("永久删除：" + name);
                return "{\"ok\":1}";
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"删不掉\"}"; }
        }

        @JavascriptInterface public String dl(String url) { return dlUrl(url); }

        @JavascriptInterface public String importedList() {
            return "{\"ok\":1,\"list\":" + sp().getString("imported", "[]") + "}";
        }

        @JavascriptInterface public String doc() {
            try {
                InputStream in = getAssets().open("docs/20-工具箱玩法.md");
                BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line).append('\n');
                br.close();
                return "{\"ok\":1,\"html\":" + JSONObject.quote(mdToHtml(sb.toString())) + "}";
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"读不到说明\"}"; }
        }

        private String mdToHtml(String md) {
            StringBuilder h = new StringBuilder();
            for (String line : md.split("\n", -1)) {
                String l = line.trim();
                if (l.isEmpty()) { h.append("<div style=\"height:6px\"></div>"); continue; }
                if (l.startsWith("### ")) h.append("<div style=\"font-weight:900;margin:8px 0 2px\">").append(esc(l.substring(4))).append("</div>");
                else if (l.startsWith("## ")) h.append("<div style=\"font-weight:900;font-size:14px;margin:12px 0 4px;color:#4B2FD0\">").append(esc(l.substring(3))).append("</div>");
                else if (l.startsWith("# ")) h.append("<div style=\"font-weight:900;font-size:16px;margin:6px 0 6px\">").append(esc(l.substring(2))).append("</div>");
                else if (l.startsWith("- ") || l.startsWith("* ")) h.append("<div style=\"padding-left:12px\">· ").append(esc(l.substring(2))).append("</div>");
                else h.append("<div>").append(esc(l)).append("</div>");
            }
            return h.toString();
        }

        private String esc(String s) {
            return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        }

        @JavascriptInterface public String log() {
            JSONArray a = new JSONArray();
            try {
                File f = new File(tbDir(), "工具箱记录.txt");
                if (f.isFile()) {
                    String[] lines = Store.readText(f).split("\n");
                    for (int i = lines.length - 1; i >= 0 && a.length() < 120; i--) {
                        String l = lines[i].trim();
                        if (l.isEmpty()) continue;
                        JSONObject o = new JSONObject();
                        int p1 = l.indexOf("  ");
                        o.put("t", p1 > 0 ? l.substring(0, p1) : "");
                        o.put("a", p1 > 0 ? l.substring(p1 + 2) : l);
                        a.put(o);
                    }
                }
            } catch (Throwable ignored) { }
            return "{\"ok\":1,\"list\":" + a + "}";
        }

        /* ---------- 收藏 / 最近 / 统计 / 批量改 / 清理 ---------- */
        @JavascriptInterface public String fav(String names) {
            sp().edit().putString("fav", names == null ? "[]" : names).apply();
            return "{\"ok\":1}";
        }

        private void bumpRecent(String name) {
            try {
                JSONArray a = new JSONArray(sp().getString("recent", "[]"));
                JSONArray b = new JSONArray();
                b.put(name);
                for (int i = 0; i < a.length() && b.length() < 12; i++) {
                    String n = a.optString(i);
                    if (!n.equals(name)) b.put(n);
                }
                sp().edit().putString("recent", b.toString()).apply();
            } catch (Throwable ignored) { }
        }

        @JavascriptInterface public String stats() {
            JSONObject o = new JSONObject();
            try {
                int n = 0, files = 0;
                long size = 0;
                for (Store.Project p : Store.list(ToolboxActivity.this)) {
                    n++;
                    files += fileCount(p.dir);
                    size += dirSize(p.dir);
                }
                o.put("ok", 1);
                o.put("projects", n);
                o.put("files", files);
                o.put("mb", size / 1024 / 1024);
                o.put("fav", new JSONArray(sp().getString("fav", "[]")).length());
                File logf = new File(tbDir(), "工具箱记录.txt");
                o.put("acts", logf.isFile() ? Store.readText(logf).split("\n").length : 0);
                o.put("root", Store.activeProjectsDir(ToolboxActivity.this).getAbsolutePath());
                File tb = tbDir();
                o.put("toolboxMB", dirSize(tb) / 1024 / 1024);
            } catch (Throwable t) {
                try { o.put("ok", 0); } catch (Exception ignored) { }
            }
            return o.toString();
        }

        @JavascriptInterface public String renameMany(String names, String base) {
            JSONObject o = new JSONObject();
            int i = 0, done = 0;
            try {
                for (String n : names.split("\\|")) {
                    if (n.isEmpty()) continue;
                    i++;
                    Store.Project p = Store.find(ToolboxActivity.this, n);
                    if (p == null) continue;
                    String target = base + i;
                    if (Store.nameExists(ToolboxActivity.this, target, n)) continue;
                    Store.rename(ToolboxActivity.this, p, target);
                    done++;
                }
                o.put("ok", 1); o.put("n", done);
                rec("批量重命名 " + done + " 个（" + base + "）");
            } catch (Throwable t) {
                try { o.put("ok", 0); o.put("msg", t.toString()); } catch (Exception ignored) { }
            }
            return o.toString();
        }

        @JavascriptInterface public String clean() {
            JSONObject o = new JSONObject();
            try {
                File tb = tbDir();
                long before = dirSize(tb);
                File hist = new File(tb, "历史版本");
                File[] fs = hist.listFiles();
                if (fs != null) for (File f : fs) f.delete();
                File bk = new File(tb, "备份");
                File[] f2 = bk.listFiles();
                if (f2 != null) for (File f : f2) if (f.length() > 40L * 1024 * 1024) f.delete();
                long freed = before - dirSize(tb);
                o.put("ok", 1); o.put("kb", freed / 1024);
                rec("清理缓存 " + (freed / 1024) + " KB");
            } catch (Throwable t) {
                try { o.put("ok", 0); } catch (Exception ignored) { }
            }
            return o.toString();
        }

        @JavascriptInterface public String exportList() {
            JSONObject o = new JSONObject();
            try {
                StringBuilder sb = new StringBuilder("cosine 工具箱 · 工程清单\n导出时间：" + now() + "\n\n");
                int i = 0;
                for (Store.Project p : Store.list(ToolboxActivity.this)) {
                    i++;
                    sb.append(i).append(". ").append(p.name).append("\n   ").append(p.pkg)
                            .append("\n   ").append(fileCount(p.dir)).append(" 个文件 · ")
                            .append(dirSize(p.dir) / 1024).append(" KB\n   ")
                            .append(p.dir.getAbsolutePath()).append("\n\n");
                }
                File dir = new File(tbDir(), "清单");
                Store.ensure(dir);
                File txt = new File(dir, "工程清单.txt");
                Store.writeText(txt, sb.toString());
                copyToDownload(txt);
                o.put("ok", 1); o.put("n", i);
                rec("导出工程清单（" + i + " 个）");
            } catch (Throwable t) {
                try { o.put("ok", 0); o.put("msg", t.toString()); } catch (Exception ignored) { }
            }
            return o.toString();
        }

        @JavascriptInterface public String histSave(String url) {
            sp().edit().putString("hist_url", url == null ? "" : url.trim()).apply();
            return "{\"ok\":1,\"url\":" + JSONObject.quote(sp().getString("hist_url", "")) + "}";
        }

        /* ---------- 背景 / 悬浮窗 ---------- */
        @JavascriptInterface public String bgSave(String img, String mode, String color) {
            sp().edit().putString("bg_img", img == null ? "" : img.trim())
                    .putString("bg_mode", mode == null ? "static" : mode)
                    .putString("bg_color", color == null ? "#FFFFFF" : color).apply();
            return "{\"ok\":1,\"bg\":" + bgJson() + "}";
        }

        @JavascriptInterface public String floatSet(String cfg, String on) {
            sp().edit().putString("float", cfg == null ? "{}" : cfg).apply();
            try {
                if ("1".equals(on)) {
                    if (Build.VERSION.SDK_INT >= 23 && !android.provider.Settings.canDrawOverlays(ToolboxActivity.this)) {
                        Ui.toast(ToolboxActivity.this, "还要给『显示在其他应用上层』权限");
                        try {
                            startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Throwable ignored) { }
                    }
                    Intent i = new Intent(ToolboxActivity.this, FloatBall.class);
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
                    rec("开启悬浮窗");
                } else {
                    stopService(new Intent(ToolboxActivity.this, FloatBall.class));
                    rec("关闭悬浮窗");
                }
                return "{\"ok\":1}";
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"悬浮窗起不来\"}"; }
        } // end floatSet

        /* ---------- 1.57.0 灵动岛：常驻 + 听歌 + 激光线条 ---------- */
        @JavascriptInterface public String island(String action, String arg) {
            String a = action == null ? "" : action.trim();
            try {
                if ("on".equals(a)) {
                    JSONObject cur = floatJson();
                    try {
                        JSONObject add = new JSONObject(arg == null || arg.length() == 0 ? "{}" : arg);
                        java.util.Iterator<String> it = add.keys();
                        while (it.hasNext()) { String k = it.next(); cur.put(k, add.opt(k)); }
                    } catch (Throwable ignored) { }
                    cur.put("mode", "island");
                    sp().edit().putString("float", cur.toString()).apply();
                    if (Build.VERSION.SDK_INT >= 23 && !android.provider.Settings.canDrawOverlays(ToolboxActivity.this)) {
                        Ui.toast(ToolboxActivity.this, "还要给『显示在其他应用上层』权限，开了岛才会一直挂在顶上");
                        try {
                            startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Throwable ignored) { }
                    }
                    Intent i = new Intent(ToolboxActivity.this, FloatBall.class);
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
                    rec("开启灵动岛");
                    return "{\"ok\":1,\"on\":1}";
                }
                if ("off".equals(a)) {
                    stopService(new Intent(ToolboxActivity.this, FloatBall.class));
                    rec("关闭灵动岛");
                    return "{\"ok\":1,\"on\":0}";
                }
                if ("cfg".equals(a)) {
                    JSONObject cur = floatJson();
                    try {
                        JSONObject add = new JSONObject(arg == null ? "{}" : arg);
                        java.util.Iterator<String> it = add.keys();
                        while (it.hasNext()) { String k = it.next(); cur.put(k, add.opt(k)); }
                    } catch (Throwable ignored) { }
                    sp().edit().putString("float", cur.toString()).apply();
                    FloatBall.send(ToolboxActivity.this, "cfg", cur.optInt("sens", 60), cur.optString("style", "laser"));
                    return "{\"ok\":1}";
                }
                if ("pick".equals(a)) {
                    openAudioPicker();
                    return "{\"ok\":1,\"msg\":\"选歌中\"}";
                }
                if ("status".equals(a)) {
                    if (FloatBall.inst != null) return FloatBall.inst.statusJson();
                    JSONObject o = new JSONObject();
                    o.put("ok", 1); o.put("on", 0); o.put("playing", 0); o.put("n", musicList().size());
                    return o.toString();
                }
                FloatBall f = FloatBall.inst;
                if (f == null) {
                    Intent i = new Intent(ToolboxActivity.this, FloatBall.class);
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
                    return "{\"ok\":0,\"msg\":\"岛还没开，先点开启\"}";
                }
                if ("toggle".equals(a)) { f.toggle(); return f.statusJson(); }
                if ("next".equals(a)) { f.next(); return f.statusJson(); }
                if ("prev".equals(a)) { f.prev(); return f.statusJson(); }
                if ("stop".equals(a)) { f.stopAll(); return f.statusJson(); }
                if ("play".equals(a)) { f.playIdx(arg == null ? 0 : Integer.parseInt(arg.trim())); return f.statusJson(); }
                return "{\"ok\":0,\"msg\":\"不认识的动作\"}";
            } catch (Throwable t) {
                return "{\"ok\":0,\"msg\":" + JSONObject.quote(String.valueOf(t.getMessage())) + "}";
            }
        }


        /** 弹系统选歌器：一定在主线程弹，OPEN_DOCUMENT 不行就退 GET_CONTENT，再不行退音频选择。 */
        private void openAudioPicker() {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("audio/*");
                    i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                    if (i.resolveActivity(getPackageManager()) == null) {
                        i = new Intent(Intent.ACTION_GET_CONTENT);
                        i.addCategory(Intent.CATEGORY_OPENABLE);
                        i.setType("audio/*");
                        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    }
                    try {
                        startActivityForResult(i, REQ_MUSIC);
                    } catch (Throwable t1) {
                        try {
                            Intent p = new Intent(Intent.ACTION_PICK,
                                    android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI);
                            startActivityForResult(p, REQ_MUSIC);
                        } catch (Throwable t2) {
                            Ui.toast(ToolboxActivity.this, "这台手机没有能选歌的应用，用『扫本机音乐』吧");
                        }
                    }
                }
            });
        }

        /** 扫本机音乐库（MediaStore），最多 300 首。 */
        @JavascriptInterface public String musicScan() {
            JSONArray out = new JSONArray();
            try {
                if (Build.VERSION.SDK_INT >= 33) {
                    if (checkSelfPermission("android.permission.READ_MEDIA_AUDIO") != 0) {
                        requestPermissions(new String[]{"android.permission.READ_MEDIA_AUDIO"}, 7401);
                    }
                }
                android.net.Uri uri = android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
                String[] proj = {android.provider.MediaStore.Audio.Media.TITLE,
                        android.provider.MediaStore.Audio.Media.ARTIST,
                        android.provider.MediaStore.Audio.Media.DURATION,
                        android.provider.MediaStore.Audio.Media._ID};
                android.database.Cursor c = getContentResolver().query(uri, proj,
                        android.provider.MediaStore.Audio.Media.IS_MUSIC + "!=0", null,
                        android.provider.MediaStore.Audio.Media.TITLE + " ASC");
                while (c != null && c.moveToNext() && out.length() < 300) {
                    JSONObject o = new JSONObject();
                    String t = c.getString(0);
                    o.put("t", t == null || t.length() == 0 ? "未命名" : t);
                    o.put("a", c.getString(1) == null ? "" : c.getString(1));
                    o.put("d", c.getLong(2) / 1000);
                    o.put("u", android.content.ContentUris.withAppendedId(uri, c.getLong(3)).toString());
                    out.put(o);
                }
                if (c != null) c.close();
            } catch (Throwable t) {
                return "{\"ok\":0,\"msg\":" + JSONObject.quote(String.valueOf(t.getMessage())) + ",\"list\":[]}";
            }
            return "{\"ok\":1,\"list\":" + out.toString() + "}";
        }

        /** 把扫到 / 选到的歌交给灵动岛，start 是第几首（0 开始）。 */
        @JavascriptInterface public String islandSetList(String listJson, String titlesJson, String start) {
            try {
                JSONArray a = new JSONArray(listJson == null ? "[]" : listJson);
                JSONArray t = new JSONArray(titlesJson == null ? "[]" : titlesJson);
                ArrayList<String> uris = new ArrayList<>();
                for (int k = 0; k < a.length(); k++) {
                    String u = a.optString(k, "");
                    if (u.length() > 0) uris.add(u);
                }
                if (uris.isEmpty()) return "{\"ok\":0,\"msg\":\"没有歌\"}";
                JSONArray keep = new JSONArray();
                for (int k = 0; k < a.length(); k++) keep.put(a.optString(k, ""));
                JSONArray keepT = new JSONArray();
                for (int k = 0; k < a.length(); k++) keepT.put(t.optString(k, ""));
                sp().edit().putString("island_music", keep.toString())
                        .putString("island_titles", keepT.toString()).apply();
                int at = 0;
                try { at = Integer.parseInt(start == null ? "0" : start.trim()); } catch (Throwable ignored) { }
                if (FloatBall.inst == null) {
                    Intent si = new Intent(ToolboxActivity.this, FloatBall.class);
                    si.putExtra("a", "on");
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(si); else startService(si);
                }
                final int seek = at;
                new android.os.Handler(getMainLooper()).postDelayed(new Runnable() {
                    @Override public void run() {
                        if (FloatBall.inst != null) {
                            FloatBall.inst.setPlaylist(uris);
                            FloatBall.inst.playIdx(seek);
                            toWeb("islandPlaying(" + seek + ")");
                        }
                    }
                }, 800);
                return "{\"ok\":1,\"n\":" + uris.size() + "}";
            } catch (Throwable th) {
                return "{\"ok\":0,\"msg\":" + JSONObject.quote(String.valueOf(th.getMessage())) + "}";
            }
        }

        private ArrayList<String> musicList() {
            ArrayList<String> out = new ArrayList<>();
            try {
                JSONArray a = new JSONArray(sp().getString("island_music", "[]"));
                for (int k = 0; k < a.length(); k++) out.add(a.optString(k, ""));
            } catch (Throwable ignored) { }
            return out;
        }

        /* ---------- 权限 / 设备 / 网络 / 截图 / 崩溃（1.55.0 新增，HTML 里每个都点了有反应） ---------- */
        @JavascriptInterface public String perm(String key) {
            try {
                String k = key == null ? "" : key.trim();
                if ("float".equals(k)) {
                    if (Build.VERSION.SDK_INT >= 23 && !android.provider.Settings.canDrawOverlays(ToolboxActivity.this)) {
                        startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + getPackageName())));
                        return "{\"ok\":1,\"msg\":\"去打开『显示在其他应用上层』\"}";
                    }
                    return "{\"ok\":1}";
                }
                if (Build.VERSION.SDK_INT >= 23) {
                    List<String> need = new ArrayList<>();
                    if ("storage".equals(k)) {
                        if (Build.VERSION.SDK_INT >= 33) {
                            if (checkSelfPermission("android.permission.READ_MEDIA_IMAGES") != 0)
                                need.add("android.permission.READ_MEDIA_IMAGES");
                        } else if (checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != 0) {
                            need.add(android.Manifest.permission.WRITE_EXTERNAL_STORAGE);
                        }
                    } else if ("notify".equals(k)) {
                        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0)
                            need.add("android.permission.POST_NOTIFICATIONS");
                    }
                    if (need.isEmpty()) return "{\"ok\":1}";
                    requestPermissions(need.toArray(new String[0]), 7401);
                }
                return "{\"ok\":1,\"req\":1}";
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"申请不了：" + t.getClass().getSimpleName() + "\"}"; }
        }

        @JavascriptInterface public String device() {
            try {
                JSONObject o = new JSONObject();
                o.put("ok", 1);
                JSONObject i = new JSONObject();
                i.put("品牌", Build.MANUFACTURER == null ? "" : Build.MANUFACTURER);
                i.put("机型", Build.MODEL == null ? "" : Build.MODEL);
                i.put("系统", "Android " + Build.VERSION.RELEASE + "（SDK " + Build.VERSION.SDK_INT + "）");
                i.put("ABI", Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "");
                android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
                i.put("屏幕", dm.widthPixels + "×" + dm.heightPixels + " @" + dm.density + "x");
                try {
                    android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
                    i.put("应用版本", pi.versionName + "（" + pi.versionCode + "）");
                } catch (Throwable ignored) { }
                File rd = Store.activeProjectsDir(ToolboxActivity.this);
                i.put("工程目录", rd.getAbsolutePath());
                i.put("剩余空间", (rd.getUsableSpace() / 1048576L) + " MB");
                o.put("info", i);
                return o.toString();
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"读不到设备信息\"}"; }
        }

        @JavascriptInterface public String net() {
            try {
                String type = "离线";
                android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
                if (cm != null) {
                    android.net.NetworkInfo ni = cm.getActiveNetworkInfo();
                    if (ni != null && ni.isConnected()) {
                        int t = ni.getType();
                        type = t == android.net.ConnectivityManager.TYPE_WIFI ? "WIFI" : (t == android.net.ConnectivityManager.TYPE_MOBILE ? "流量" : "已连接");
                    }
                }
                if (lastNetMs == 0) new Thread(new Runnable() { public void run() {
                    long t0 = System.currentTimeMillis();
                    try { java.net.InetAddress.getByName("aka.doubaocdn.com"); lastNetMs = (int) (System.currentTimeMillis() - t0); }
                    catch (Throwable e) { lastNetMs = -1; }
                } }).start();
                return "{\"ok\":1,\"type\":\"" + type + "\",\"ms\":" + (lastNetMs < 0 ? 0 : lastNetMs) + "}";
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"网络状态读不到\"}"; }
        }

        @JavascriptInterface public String shot() {
            try {
                android.view.View v = getWindow().getDecorView();
                if (v.getWidth() <= 0 || v.getHeight() <= 0) return "{\"ok\":0,\"msg\":\"页面还没画好\"}";
                android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(v.getWidth(), v.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
                android.graphics.Canvas c = new android.graphics.Canvas(bm);
                v.draw(c);
                String name = "cosine-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".png";
                if (Build.VERSION.SDK_INT >= 29) {
                    android.content.ContentValues cv = new android.content.ContentValues();
                    cv.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name);
                    cv.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png");
                    cv.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Cosine");
                    Uri u = getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
                    if (u == null) return "{\"ok\":0,\"msg\":\"相册写不进去\"}";
                    OutputStream os = getContentResolver().openOutputStream(u);
                    bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, os);
                    os.close();
                } else {
                    File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Cosine");
                    if (!dir.exists()) dir.mkdirs();
                    File f = new File(dir, name);
                    FileOutputStream fo = new FileOutputStream(f);
                    bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, fo);
                    fo.close();
                    sendBroadcast(new Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE, Uri.fromFile(f)));
                }
                bm.recycle();
                rec("截图 " + name);
                return "{\"ok\":1,\"name\":\"" + name + "\"}";
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"截图失败：" + t.getClass().getSimpleName() + "\"}"; }
        }

        @JavascriptInterface public String crashLog() {
            try {
                String s = sp().getString("last_crash", "");
                if (s != null && !s.trim().isEmpty()) return "{\"ok\":1,\"text\":" + JSONObject.quote(s) + "}";
                File f = new File(getFilesDir(), "crash.log");
                if (!f.exists()) return "{\"ok\":1,\"text\":\"没有崩溃记录\"}";
                byte[] b = new byte[(int) Math.min(f.length(), 4096)];
                FileInputStream in = new FileInputStream(f);
                int n = in.read(b);
                in.close();
                return "{\"ok\":1,\"text\":" + JSONObject.quote(new String(b, 0, Math.max(0, n), "UTF-8")) + "}";
            } catch (Throwable t) { return "{\"ok\":0,\"msg\":\"读不到崩溃记录\"}"; }
        }

    }

    /** 宽松读数组：旧版本可能把 fav 存成 a|b 这种，一律兜住，别让 init 整体返回 ok:0 */
    private JSONArray arrPref(String key) {
        JSONArray a = new JSONArray();
        try {
            String raw = sp().getString(key, "[]");
            if (raw == null || raw.trim().isEmpty()) return a;
            try { return new JSONArray(raw); } catch (Throwable ignored) { }
            for (String x : raw.split("[|,;\\s]+")) {
                String t = x.trim();
                if (!t.isEmpty()) a.put(t);
            }
        } catch (Throwable ignored) { }
        return a;
    }

    private JSONObject bgJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("img", sp().getString("bg_img", ""));
            o.put("mode", sp().getString("bg_mode", "static"));
            o.put("color", sp().getString("bg_color", "#FFFFFF"));
        } catch (Exception ignored) { }
        return o;
    }

    private JSONObject floatJson() {
        try { return new JSONObject(sp().getString("float", "{}")); } catch (Throwable t) { return new JSONObject(); }
    }

    private JSONArray chatJson() {
        try { return new JSONArray(sp().getString("chat", "[]")); } catch (Throwable t) { return new JSONArray(); }
    }

    /* ================= HTTP（AI 接口） ================= */
    private String http(String sys, String user) {
        String url = sp().getString("ai_url", "");
        if (url.isEmpty()) return null;
        HttpURLConnection c = null;
        try {
            JSONArray msgs = new JSONArray();
            JSONObject m1 = new JSONObject(); m1.put("role", "system"); m1.put("content", sys);
            JSONObject m2 = new JSONObject(); m2.put("role", "user"); m2.put("content", user);
            msgs.put(m1); msgs.put(m2);
            JSONObject body = new JSONObject();
            body.put("model", sp().getString("ai_model", ""));
            body.put("messages", msgs);
            body.put("temperature", 0.6);

            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(12000);
            c.setReadTimeout(45000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            String key = sp().getString("ai_key", "");
            if (!key.isEmpty()) c.setRequestProperty("Authorization", "Bearer " + key);
            OutputStream out = c.getOutputStream();
            out.write(body.toString().getBytes("UTF-8"));
            out.close();
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            if (in == null) return null;
            BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            String raw = sb.toString();
            try {
                JSONObject o = new JSONObject(raw);
                JSONArray ch = o.optJSONArray("choices");
                if (ch != null && ch.length() > 0) {
                    JSONObject c0 = ch.getJSONObject(0);
                    JSONObject msg = c0.optJSONObject("message");
                    if (msg != null) return msg.optString("content", raw);
                    return c0.optString("text", raw);
                }
                if (o.has("error")) return "接口报错：" + o.optJSONObject("error").optString("message");
            } catch (Throwable ignored) { }
            return raw.length() > 4000 ? raw.substring(0, 4000) : raw;
        } catch (Throwable t) {
            return null;
        } finally {
            if (c != null) try { c.disconnect(); } catch (Throwable ignored) { }
        }
    }

    /** 从 uri 里取歌名（MediaStore 查，查不到用文件名）。 */
private String titleOf(Uri u) {
        try {
            String[] proj = {android.provider.MediaStore.Audio.Media.TITLE};
            android.database.Cursor c = getContentResolver().query(u, proj, null, null, null);
            if (c != null) {
                String t = c.moveToFirst() ? c.getString(0) : null;
                c.close();
                if (t != null && t.length() > 0) return t;
            }
        } catch (Throwable ignored) { }
        try {
            String s = u.getLastPathSegment();
            if (s == null) return "未命名";
            int d = s.lastIndexOf('.');
            return d > 0 ? s.substring(0, d) : s;
        } catch (Throwable t) { return "未命名"; }
    }


    /* ================= 语音回来 ================= */
    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_BGMEDIA) {
            if (res != RESULT_OK || data == null || data.getData() == null) { toWeb("toast('没有选文件')"); return; }
            try {
                Uri u = data.getData();
                String mime = getContentResolver().getType(u);
                boolean vid = mime != null && mime.startsWith("video");
                File dir = new File(getFilesDir(), "bgmedia");
                if (!dir.exists()) dir.mkdirs();
                String name = vid ? ("bg_" + System.currentTimeMillis() + ".mp4") : ("bg_" + System.currentTimeMillis() + ".jpg");
                File out = new File(dir, name);
                InputStream in = getContentResolver().openInputStream(u);
                FileOutputStream fo = new FileOutputStream(out);
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) fo.write(buf, 0, n);
                fo.close();
                if (in != null) in.close();
                sp().edit().putString("bg_media", out.getAbsolutePath()).apply();
                rec("更换背景：" + (vid ? "视频" : "图片"));
                toWeb("bgPicked(" + JSONObject.quote(out.getAbsolutePath()) + "," + JSONObject.quote(vid ? "video" : "image") + ")");
            } catch (Throwable t) { toWeb("toast('这个文件读不了，换一个')"); }
            return;
        }
        if (req == REQ_MUSIC) {
            if (res != RESULT_OK || data == null) { toWeb("toast('没选歌')"); return; }
            ArrayList<String> uris = new ArrayList<>();
            try {
                if (data.getClipData() != null) {
                    int n = data.getClipData().getItemCount();
                    for (int k = 0; k < n; k++) {
                        Uri u = data.getClipData().getItemAt(k).getUri();
                        try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Throwable ignored) { }
                        uris.add(u.toString());
                    }
                } else if (data.getData() != null) {
                    Uri u = data.getData();
                    try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Throwable ignored) { }
                    uris.add(u.toString());
                }
            } catch (Throwable ignored) { }
            if (uris.isEmpty()) { toWeb("toast('没选到歌')"); return; }
            JSONArray ua = new JSONArray(), ta = new JSONArray();
            for (String u : uris) {
                ua.put(u);
                ta.put(titleOf(Uri.parse(u)));
            }
            sp().edit().putString("island_music", ua.toString())
                    .putString("island_titles", ta.toString()).apply();
            if (FloatBall.inst == null) {
                Intent si = new Intent(ToolboxActivity.this, FloatBall.class);
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(si); else startService(si);
            }
            final ArrayList<String> keep = uris;
            new android.os.Handler(getMainLooper()).postDelayed(new Runnable() {
                @Override public void run() {
                    if (FloatBall.inst != null) {
                        FloatBall.inst.setPlaylist(keep);
                        FloatBall.inst.playIdx(0);
                        toWeb("islandPicked(" + keep.size() + ")");
                        toWeb("funRefresh()");
                    } else toWeb("toast('岛还没起来，先点开启灵动岛')");
                }
            }, 900);
            rec("灵动岛选歌：" + uris.size() + " 首");
            return;
        }
        if (req == REQ_ICONIMG) {
            if (res == RESULT_OK && data != null && data.getData() != null && !iconTarget.isEmpty()) {
                setIconFromUri(iconTarget, data.getData());
            } else toWeb("toast('没选图')");
            return;
        }
        if (req == REQ_IMPORT) {
            if (res != RESULT_OK || data == null || data.getData() == null) { toWeb("toast('没有选文件')"); return; }
            try {
                InputStream in = getContentResolver().openInputStream(data.getData());
                JSONArray arr = parseImport(readAny(in));
                sp().edit().putString("imported", arr.toString()).apply();
                rec("导入历史版本清单：" + arr.length() + " 条");
                toWeb("importedDone(" + arr.length() + ")");
            } catch (Throwable t) {
                toWeb("toast('这个文件读不了，换一个 zip 试试')");
            }
            return;
        }
        if (req == REQ_MIC && res == RESULT_OK && data != null) {
            try {
                ArrayList<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (r != null && !r.isEmpty() && web != null) {
                    web.evaluateJavascript("onVoice(" + JSONObject.quote(r.get(0)) + ")", null);
                }
            } catch (Throwable ignored) { }
        }
    }

    /* 内置的 AI 模板页（创建时的骨架） */
    private static String aiShell(String name) {
        return "<!DOCTYPE html><html><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>" + name + "</title><style>body{font-family:sans-serif;margin:0;padding:18px;background:#F6F4FF}"
                + "h1{font-size:20px}input{width:100%;padding:10px;border-radius:10px;border:1px solid #DDD;margin:8px 0}"
                + "button{width:100%;padding:12px;border:0;border-radius:10px;background:#6B4BFF;color:#fff;font-size:15px}"
                + "</style></head><body><h1>" + name + "</h1>"
                + "<input id=\"q\" placeholder=\"问一句\"><button onclick=\"ask()\">发送</button>"
                + "<pre id=\"out\" style=\"white-space:pre-wrap;font-size:13px\"></pre>"
                + "<script>function ask(){document.getElementById('out').textContent='（这里的 AI 接口在工具箱里配）'}<\\/script>"
                + "</body></html>";
    }
}
