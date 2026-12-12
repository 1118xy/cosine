package top.cosine.editor;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Environment;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 浏览器自己的下载器。
 *
 * 为什么不用系统的 DownloadManager：
 * 1. 它把文件丢进「下载」公共目录，安卓 10 起按路径读不到，装 APK 时拿不出文件描述符；
 * 2. 它不给实时速度，只能给「已下载字节」；
 * 3. 它没法暂停 —— 想暂停只能 remove，再排队时不一定续传。
 *
 * 所以这里自己写：HttpURLConnection + Range 断点续传，文件落在应用自己的
 * getExternalFilesDir("downloads") 里，安装时由 ApkProvider 以 content:// 交出去。
 * 记录写成 JSON 存 SharedPreferences，杀进程再进来还在（正在下的会记成「已暂停」）。
 */
public class Dl {

    public static final int WAIT = 0;
    public static final int RUN = 1;
    public static final int PAUSE = 2;
    public static final int DONE = 3;
    public static final int FAIL = 4;

    private static final String PREF = "browser_dl";
    private static final String KEY = "list";

    private static final List<Task> ALL = new ArrayList<Task>();
    private static int seq = 0;
    private static boolean loaded = false;

    public static class Task {
        public int id;
        public String url = "";
        public String name = "";
        public String path = "";
        public long total = 0;
        public long done = 0;
        public int state = WAIT;
        public String err = "";
        public long speed = 0;
        public String pkg = "";
        public String ver = "";
        public long created = 0;
        public volatile boolean stop = false;

        public boolean isApk() {
            String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
            return n.endsWith(".apk") || n.endsWith(".apks") || n.endsWith(".xapk");
        }

        public int percent() {
            if (total <= 0) return -1;
            long p = done * 100 / total;
            if (p < 0) p = 0;
            if (p > 100) p = 100;
            return (int) p;
        }
    }

    // ---------------- 目录 ----------------

    public static File dir(Context c) {
        File d = null;
        try {
            d = c.getExternalFilesDir("downloads");
        } catch (Throwable ignored) { }
        if (d == null) {
            try {
                d = new File(Environment.getExternalStorageDirectory(), "Android/data/"
                        + c.getPackageName() + "/files/downloads");
            } catch (Throwable ignored) { }
        }
        if (d == null) d = new File(c.getFilesDir(), "downloads");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    // ---------------- 记录读写 ----------------

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static synchronized List<Task> list(Context c) {
        load(c);
        return new ArrayList<Task>(ALL);
    }

    private static synchronized void load(Context c) {
        if (loaded) return;
        loaded = true;
        try {
            String s = sp(c).getString(KEY, "");
            if (s == null || s.length() == 0) return;
            JSONArray a = new JSONArray(s);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Task t = new Task();
                t.id = o.optInt("id");
                t.url = o.optString("url");
                t.name = o.optString("name");
                t.path = o.optString("path");
                t.total = o.optLong("total");
                t.done = o.optLong("done");
                t.state = o.optInt("state");
                t.err = o.optString("err");
                t.pkg = o.optString("pkg");
                t.ver = o.optString("ver");
                t.created = o.optLong("created");
                // 上次没下完的，进来先算「已暂停」，别假装还在跑
                if (t.state == RUN || t.state == WAIT) t.state = PAUSE;
                if (t.id >= seq) seq = t.id + 1;
                File f = new File(t.path);
                if (t.state == DONE && !f.exists()) t.state = FAIL;
                ALL.add(t);
            }
        } catch (Throwable ignored) { }
    }

    private static synchronized void save(Context c) {
        try {
            JSONArray a = new JSONArray();
            for (Task t : ALL) {
                JSONObject o = new JSONObject();
                o.put("id", t.id);
                o.put("url", t.url);
                o.put("name", t.name);
                o.put("path", t.path);
                o.put("total", t.total);
                o.put("done", t.done);
                o.put("state", t.state);
                o.put("err", t.err);
                o.put("pkg", t.pkg);
                o.put("ver", t.ver);
                o.put("created", t.created);
                a.put(o);
            }
            sp(c).edit().putString(KEY, a.toString()).apply();
        } catch (Throwable ignored) { }
    }

    // ---------------- 对外操作 ----------------

    public static synchronized Task add(Context c, String url, String name) {
        load(c);
        Task t = new Task();
        t.id = seq++;
        t.url = url;
        t.name = name == null || name.length() == 0 ? "download" : name;
        t.name = safeName(t.name);
        t.path = uniquePath(c, t.name);
        t.created = System.currentTimeMillis();
        t.state = WAIT;
        ALL.add(t);
        save(c);
        start(c, t);
        return t;
    }

    public static void pause(Context c, Task t) {
        if (t == null) return;
        t.stop = true;
        if (t.state == WAIT) {
            t.state = PAUSE;
            save(c);
        }
    }

    public static void resume(Context c, Task t) {
        if (t == null) return;
        if (t.state == DONE) return;
        t.stop = false;
        t.err = "";
        start(c, t);
    }

    public static void remove(Context c, Task t) {
        if (t == null) return;
        t.stop = true;
        synchronized (Dl.class) {
            ALL.remove(t);
            save(c);
        }
        try {
            File f = new File(t.path);
            if (f.exists()) f.delete();
        } catch (Throwable ignored) { }
    }

    public static void pauseAll(Context c) {
        for (Task t : list(c)) {
            if (t.state == RUN || t.state == WAIT) pause(c, t);
        }
    }

    public static void clearDone(Context c) {
        for (Task t : list(c)) {
            if (t.state == DONE) remove(c, t);
        }
    }

    // ---------------- 真正下载 ----------------

    private static void start(final Context ctx, final Task t) {
        final Context c = ctx.getApplicationContext();
        if (t.state == RUN) return;
        t.state = RUN;
        t.stop = false;
        save(c);
        Thread th = new Thread() {
            @Override public void run() {
                HttpURLConnection conn = null;
                InputStream in = null;
                FileOutputStream out = null;
                String fail = null;
                try {
                    File f = new File(t.path);
                    File d = f.getParentFile();
                    if (d != null && !d.exists()) d.mkdirs();
                    long have = f.exists() ? f.length() : 0;
                    if (have > 0 && t.total > 0 && have >= t.total) {
                        // 上次其实已经下完，只是没来得及标
                        t.done = t.total;
                        t.state = DONE;
                        probe(t);
                        return;
                    }
                    conn = (HttpURLConnection) new URL(t.url).openConnection();
                    conn.setConnectTimeout(20000);
                    conn.setReadTimeout(30000);
                    conn.setInstanceFollowRedirects(true);
                    conn.setRequestProperty("User-Agent",
                            "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 cosine-browser");
                    if (have > 0) conn.setRequestProperty("Range", "bytes=" + have + "-");
                    int code = conn.getResponseCode();
                    long start = 0;
                    if (code == 206) {
                        start = have;
                        t.done = have;
                    } else if (code >= 200 && code < 300) {
                        if (have > 0) {
                            f.delete();
                            have = 0;
                        }
                        start = 0;
                        t.done = 0;
                    } else {
                        fail = "服务器返回 HTTP " + code;
                        throw new Exception(fail);
                    }
                    long len = conn.getContentLength();
                    if (len > 0) t.total = start + len;
                    else if (t.total < 0) t.total = -1;

                    in = conn.getInputStream();
                    out = new FileOutputStream(f, start > 0);
                    byte[] buf = new byte[16384];
                    int n;
                    long last = t.done;
                    long lastT = System.currentTimeMillis();
                    while ((n = in.read(buf)) > 0) {
                        if (t.stop) throw new Exception("__pause");
                        out.write(buf, 0, n);
                        t.done += n;
                        long now = System.currentTimeMillis();
                        if (now - lastT >= 500) {
                            t.speed = (long) ((t.done - last) * 1000.0 / (now - lastT));
                            last = t.done;
                            lastT = now;
                        }
                    }
                    out.flush();
                    if (t.total > 0 && t.done < t.total) {
                        fail = "连接中途断了，只拿到 " + t.done + "/" + t.total + " 字节";
                        throw new Exception(fail);
                    }
                    if (t.total <= 0) t.total = t.done;
                    t.state = DONE;
                    t.speed = 0;
                    probe(t);
                } catch (Throwable e) {
                    String m = e.getMessage() == null ? e.toString() : e.getMessage();
                    if ("__pause".equals(m)) {
                        t.state = PAUSE;
                    } else {
                        t.state = FAIL;
                        t.err = fail != null ? fail : m;
                    }
                    t.speed = 0;
                } finally {
                    try { if (out != null) out.close(); } catch (Throwable ignored) { }
                    try { if (in != null) in.close(); } catch (Throwable ignored) { }
                    try { if (conn != null) conn.disconnect(); } catch (Throwable ignored) { }
                    save(c);
                }
            }
        };
        th.setDaemon(true);
        th.setName("cosine-dl-" + t.id);
        th.start();
    }

    /** 下完的 APK 读一下包名和版本，给下载记录列表显示用 */
    private static void probe(Task t) {
        if (!t.isApk()) return;
        try {
            File f = new File(t.path);
            if (!f.exists()) return;
            android.content.Context ctx = App.ctx();
            if (ctx == null) return;
            PackageManager pm = ctx.getPackageManager();
            PackageInfo pi = pm.getPackageArchiveInfo(t.path, PackageManager.GET_META_DATA);
            if (pi != null) {
                t.pkg = pi.packageName == null ? "" : pi.packageName;
                t.ver = pi.versionName == null ? "" : pi.versionName;
            }
        } catch (Throwable ignored) { }
    }

    // ---------------- 小工具 ----------------

    private static String safeName(String n) {
        n = n.replace('/', '_').replace('\\', '_').replace("\"", "")
                .replace(":", "_").replace("*", "_").replace("?", "_")
                .replace("<", "_").replace(">", "_").replace("|", "_");
        if (n.length() > 120) {
            int dot = n.lastIndexOf('.');
            String tail = dot > 0 && n.length() - dot <= 10 ? n.substring(dot) : "";
            n = n.substring(0, 120 - tail.length()) + tail;
        }
        return n;
    }

    private static String uniquePath(Context c, String name) {
        File d = dir(c);
        File f = new File(d, name);
        if (!f.exists()) return f.getAbsolutePath();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String tail = dot > 0 ? name.substring(dot) : "";
        for (int i = 1; i < 500; i++) {
            f = new File(d, base + "(" + i + ")" + tail);
            if (!f.exists()) return f.getAbsolutePath();
        }
        return new File(d, System.currentTimeMillis() + "_" + name).getAbsolutePath();
    }

    public static String size(long b) {
        if (b < 0) return "未知";
        if (b < 1024) return b + " B";
        if (b < 1048576) return String.format(Locale.CHINA, "%.1f KB", b / 1024.0);
        if (b < 1073741824L) return String.format(Locale.CHINA, "%.1f MB", b / 1048576.0);
        return String.format(Locale.CHINA, "%.2f GB", b / 1073741824.0);
    }

    public static String speedText(long bps) {
        if (bps <= 0) return "—";
        return size(bps) + "/s";
    }

    public static String stateText(Task t) {
        switch (t.state) {
            case RUN: return "下载中";
            case PAUSE: return "已暂停";
            case DONE: return "已完成";
            case FAIL: return "失败";
            default: return "排队中";
        }
    }
}