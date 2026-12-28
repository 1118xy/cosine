package top.cosine.editor;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Environment;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Christian：cosine 里的 3D 模块底座。
 *
 * 它做四件事，全部在本机完成，不依赖服务器：
 * 1. 引擎资源：把 three.js 运行时、编辑器、播放器模板从安装包解到 Cosine/christian/engine。
 * 2. 场景文件：Cosine/christian/scenes/*.json，一个场景一个文件。
 * 3. 多平台导出：单文件 HTML / 安卓 APK（走 cosine 原来的壳打包）/ Windows / Linux·macOS。
 * 4. 电脑配对登录：手机起一个只在局域网内可见的小服务，电脑用一条命令带配对码确认。
 *
 * 说清楚两件事，免得被当成营销话术：
 * - iOS 不能在这里出包。签名要 Mac + Xcode，手机上没有这两个东西，只能把场景导出成 HTML 再自己上 Xcode。
 * - 「大型 3D 游戏」在这个模块里指的是在手机上搭场景、导出一个能跑起来的 3D 场景工程；
 *   它不是一个能编译 Unity 工程的编译器，也不会把 Unity 工程转进来。
 */
public final class ChristianCore {

    /** 引擎包版本：包里的 engine.zip 与这个号对上才算装好。 */
    public static final String ENGINE_VER = "16";
    /** 引擎资源不从安装包带，改成单独下载（安装包因此小一截）。 */
    public static final String ENGINE_URL =
            "https://1118xy.github.io/cosine/christian-engine/engine-16.zip";
    public static final String ENGINE_MIRROR =
            "https://raw.githubusercontent.com/1118xy/cosine/master/christian-engine/engine-16.zip";
    public static final long ENGINE_SIZE = 243903L;

    private ChristianCore() {}

    // ---------------- 目录 ----------------

    public static File baseDir(Context c) {
        File base = Store.hasAllFiles() ? Store.root() : c.getExternalFilesDir(null);
        File d = new File(base, "christian");
        Store.ensure(d);
        return d;
    }

    public static File engineDir(Context c) {
        File d = new File(baseDir(c), "engine");
        Store.ensure(d);
        return d;
    }

    public static File scenesDir(Context c) {
        File d = new File(baseDir(c), "scenes");
        Store.ensure(d);
        return d;
    }

    public static File buildDir(Context c) {
        File d = new File(baseDir(c), "build");
        Store.ensure(d);
        return d;
    }

    public static File exportDir(Context c) {
        File d = new File(Store.activeOutputDir(c), "christian");
        Store.ensure(d);
        return d;
    }

    // ---------------- 引擎资源 ----------------

    public static boolean engineReady(Context c) {
        File e = engineDir(c);
        return new File(e, "three.min.js").length() > 1000
                && new File(e, "cannon.min.js").length() > 1000
                && new File(e, "editor.html").length() > 1000
                && new File(e, "player.html").length() > 1000;
    }

    public interface Step {
        void onStep(int pct, String text);
    }

    /**
     * 下载引擎资源包并解出到 Cosine/christian/engine。
     * 和以前最大的不同：three.js、编辑器、播放器模板不再塞在 APK 里，
     * 而是从这里下载一个约 200KB 的 zip（三件文件 + 版本号），所以安装包小了一截。
     * 装过一次就一直在本机，之后断网也能用；重复执行只覆盖同名文件。
     */
    public static String installEngine(Context c, Step cb) throws Exception {
        File e = engineDir(c);
        if (engineReady(c) && ENGINE_VER.equals(engineMetaVer(c))) {
            if (cb != null) cb.onStep(100, "引擎已是这个版本，直接可用");
            return e.getAbsolutePath();
        }
        File zip = new File(c.getCacheDir(), "christian-engine-" + ENGINE_VER + ".zip");
        if (!zip.isFile() || zip.length() < ENGINE_SIZE * 0.9) {
            if (cb != null) cb.onStep(3, "开始下载引擎资源（约 200KB）…");
            try {
                download(ENGINE_URL, zip, cb);
            } catch (Exception first) {
                if (cb != null) cb.onStep(3, "主站没连上，换备用地址重试…");
                download(ENGINE_MIRROR, zip, cb);
            }
        } else if (cb != null) {
            cb.onStep(60, "用上次下好的引擎包");
        }
        if (cb != null) cb.onStep(78, "解出四件资源文件");
        unzip(zip, e);
        if (!engineReady(c)) throw new Exception("解出来的文件不完整，可能下载被截断了，请重试");
        JSONObject meta = new JSONObject();
        meta.put("engine", ENGINE_VER);
        meta.put("installed", System.currentTimeMillis());
        meta.put("sdk", Build.VERSION.SDK_INT);
        meta.put("abi", abi());
        meta.put("from", ENGINE_URL);
        Store.writeText(new File(e, "engine.json"), meta.toString(2));
        if (cb != null) cb.onStep(100, "引擎就绪（已存本机，之后离线可用）");
        return e.getAbsolutePath();
    }

    /** 手动导入：把 engine-16.zip 放进手机任意目录，用这个装上（没网也能装）。 */
    public static String installEngineFromZip(Context c, File zip, Step cb) throws Exception {
        File e = engineDir(c);
        if (cb != null) cb.onStep(20, "读取 " + zip.getName());
        unzip(zip, e);
        if (!engineReady(c)) throw new Exception("这个 zip 里缺文件，要包含 three.min.js、cannon.min.js、editor.html、player.html");
        JSONObject meta = new JSONObject();
        meta.put("engine", ENGINE_VER);
        meta.put("installed", System.currentTimeMillis());
        meta.put("from", zip.getAbsolutePath());
        Store.writeText(new File(e, "engine.json"), meta.toString(2));
        if (cb != null) cb.onStep(100, "引擎就绪");
        return e.getAbsolutePath();
    }

    private static String engineMetaVer(Context c) {
        try {
            File f = new File(engineDir(c), "engine.json");
            if (!f.exists()) return "";
            return new JSONObject(Store.readText(f)).optString("engine", "");
        } catch (Throwable t) {
            return "";
        }
    }

    private static void download(String url, File out, Step cb) throws Exception {
        Store.ensure(out.getParentFile());
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent", "cosine/" + BuildConfig.VERSION_NAME);
        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) throw new Exception("服务器返回 " + code);
        long total = conn.getContentLength();
        InputStream in = conn.getInputStream();
        FileOutputStream os = new FileOutputStream(out);
        long got = 0;
        long lastPct = -1;
        try {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) {
                os.write(buf, 0, n);
                got += n;
                if (cb != null && total > 0) {
                    long pct = 5 + got * 65 / total;
                    if (pct != lastPct) {
                        lastPct = pct;
                        cb.onStep((int) pct, "下载中 " + (got / 1024) + "KB / " + (total / 1024) + "KB");
                    }
                }
            }
        } finally {
            in.close();
            os.close();
            conn.disconnect();
        }
        if (total > 0 && got != total) throw new Exception("下载不完整（" + got + "/" + total + "），请重试");
    }

    private static void unzip(File zip, File dir) throws Exception {
        Store.ensure(dir);
        java.util.zip.ZipInputStream zin =
                new java.util.zip.ZipInputStream(new java.io.BufferedInputStream(new FileInputStream(zip)));
        try {
            java.util.zip.ZipEntry en;
            byte[] buf = new byte[65536];
            while ((en = zin.getNextEntry()) != null) {
                String name = en.getName();
                if (name.contains("..")) continue;
                File out = new File(dir, name);
                if (en.isDirectory()) {
                    Store.ensure(out);
                    continue;
                }
                Store.ensure(out.getParentFile());
                FileOutputStream os = new FileOutputStream(out);
                try {
                    int n;
                    while ((n = zin.read(buf)) > 0) os.write(buf, 0, n);
                } finally {
                    os.close();
                }
            }
        } finally {
            zin.close();
        }
    }

    public static String engineInstalledAt(Context c) {
        try {
            File f = new File(engineDir(c), "engine.json");
            if (!f.exists()) return "";
            JSONObject o = new JSONObject(Store.readText(f));
            long t = o.optLong("installed", 0);
            if (t <= 0) return "";
            return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA)
                    .format(new java.util.Date(t));
        } catch (Throwable t) {
            return "";
        }
    }

    // ---------------- 系统探测与插件匹配 ----------------

    public static String abi() {
        try {
            if (Build.VERSION.SDK_INT >= 21) {
                String[] a = Build.SUPPORTED_ABIS;
                if (a != null && a.length > 0) return a[0];
            }
        } catch (Throwable ignored) { }
        return Build.CPU_ABI == null ? "未知" : Build.CPU_ABI;
    }

    public static String androidName() {
        int s = Build.VERSION.SDK_INT;
        String n;
        if (s >= 35) n = "15";
        else if (s == 34) n = "14";
        else if (s == 33) n = "13";
        else if (s == 32) n = "12L";
        else if (s == 31) n = "12";
        else if (s == 30) n = "11";
        else if (s == 29) n = "10";
        else if (s == 28) n = "9";
        else if (s == 27) n = "8.1";
        else if (s == 26) n = "8.0";
        else if (s == 25) n = "7.1";
        else if (s == 24) n = "7.0";
        else if (s == 23) n = "6.0";
        else if (s == 22) n = "5.1";
        else n = "5.0";
        return "安卓 " + n;
    }

    /**
     * 画质档：老系统的 WebView 跑 WebGL 容易掉帧，所以按 SDK 分两档。
     * 这不是「安装不同安装包」，是真的把渲染参数降下来，能跑起来。
     */
    public static String quality() {
        return Build.VERSION.SDK_INT <= 22 ? "compat" : "full";
    }

    public static String qualityText() {
        return "compat".equals(quality())
                ? "兼容档：关阴影、像素比压到 1，老机型不掉帧"
                : "完整档：开阴影、像素比最高 2";
    }

    /** 插件清单：每条都是真能在本机解出来的东西，不是画在界面上的空条目。 */
    public static List<String[]> plugins(Context c) {
        List<String[]> list = new ArrayList<>();
        File e = engineDir(c);
        list.add(new String[]{"引擎核心（three.js r150）", "three.min.js",
                sizeText(new File(e, "three.min.js").length()), "3D 渲染运行时，必装"});
        list.add(new String[]{"场景编辑器", "editor.html",
                sizeText(new File(e, "editor.html").length()), "手机上的场景搭建界面"});
        list.add(new String[]{"播放器模板", "player.html",
                sizeText(new File(e, "player.html").length()), "导出 HTML / APK 用的运行外壳"});
        return list;
    }

    public static String sizeText(long b) {
        if (b <= 0) return "未安装";
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return (b / 1024) + " KB";
        return String.format(java.util.Locale.CHINA, "%.1f MB", b / 1048576f);
    }

    // ---------------- 账号（本机） ----------------

    public static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("christian", Context.MODE_PRIVATE);
    }

    public static boolean loggedIn(Context c) {
        return sp(c).getString("user", "").length() > 0;
    }

    public static String user(Context c) {
        return sp(c).getString("user", "");
    }

    public static void register(Context c, String user, String email, String phone) {
        sp(c).edit()
                .putString("user", user)
                .putString("email", email)
                .putString("phone", phone)
                .putLong("since", System.currentTimeMillis())
                .apply();
    }

    public static void logout(Context c) {
        sp(c).edit().remove("user").apply();
    }

    /** 横屏 / 竖屏：存下来，编辑器与导出的播放器都按这个开。 */
    public static boolean landscape(Context c) {
        return "land".equals(sp(c).getString("orient", "port"));
    }

    public static void setOrient(Context c, boolean land) {
        sp(c).edit().putString("orient", land ? "land" : "port").apply();
    }

    // ---------------- 电脑配对登录 ----------------

    public interface PairCb {
        /** code 非空表示电脑带着配对码来过；error 非空表示失败。 */
        void onResult(boolean ok, String msg);
    }

    public static class PairSession {
        public String code;
        public String ip;
        public int port;
        public String cmd;
        private ServerSocket server;
        private volatile boolean alive = true;

        public void close() {
            alive = false;
            try { if (server != null) server.close(); } catch (Throwable ignored) { }
        }
    }

    public static String localIp() {
        try {
            Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            while (nis.hasMoreElements()) {
                NetworkInterface ni = nis.nextElement();
                if (ni.isLoopback() || !ni.isUp()) continue;
                Enumeration<InetAddress> as = ni.getInetAddresses();
                while (as.hasMoreElements()) {
                    InetAddress a = as.nextElement();
                    if (a.isLoopbackAddress()) continue;
                    String s = a.getHostAddress();
                    if (s != null && s.indexOf(':') < 0 && s.startsWith("192.")) return s;
                }
            }
            nis = NetworkInterface.getNetworkInterfaces();
            while (nis.hasMoreElements()) {
                NetworkInterface ni = nis.nextElement();
                if (ni.isLoopback() || !ni.isUp()) continue;
                Enumeration<InetAddress> as = ni.getInetAddresses();
                while (as.hasMoreElements()) {
                    InetAddress a = as.nextElement();
                    if (a.isLoopbackAddress()) continue;
                    String s = a.getHostAddress();
                    if (s != null && s.indexOf(':') < 0) return s;
                }
            }
        } catch (Throwable ignored) { }
        return "";
    }

    /**
     * 起配对服务：手机在局域网上挂一个小页面，电脑用一行命令把配对码送过来。
     * 传过来的配对码对得上，才认这次登录。全程不出局域网。
     */
    public static PairSession startPair(final PairCb cb) throws Exception {
        PairSession s = new PairSession();
        s.code = String.format(java.util.Locale.CHINA, "%06d", (int) (Math.random() * 900000) + 100000);
        s.server = new ServerSocket(0);
        s.port = s.server.getLocalPort();
        s.ip = localIp();
        if (s.ip == null || s.ip.isEmpty()) s.ip = "（电脑和手机连同一个 WiFi 后再试）";
        s.cmd = "curl \"http://" + s.ip + ":" + s.port + "/pair?code=" + s.code + "\"";

        final PairSession sess = s;
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                while (sess.alive) {
                    Socket sock = null;
                    try {
                        sock = sess.server.accept();
                        sock.setSoTimeout(4000);
                        InputStream in = sock.getInputStream();
                        StringBuilder head = new StringBuilder();
                        int ch;
                        while ((ch = in.read()) != -1) {
                            head.append((char) ch);
                            if (head.length() > 2048) break;
                            if (head.length() >= 4 && head.substring(head.length() - 4).equals("\r\n\r\n")) break;
                        }
                        String line = head.toString().split("\r\n")[0];
                        String path = "";
                        String[] parts = line.split(" ");
                        if (parts.length > 1) path = parts[1];
                        String got = "";
                        int q = path.indexOf("code=");
                        if (q >= 0) {
                            got = path.substring(q + 5);
                            int amp = got.indexOf('&');
                            if (amp >= 0) got = got.substring(0, amp);
                        }
                        boolean ok = got.trim().equals(sess.code);
                        String body = ok
                                ? "<html><meta charset=utf-8><body style='font-family:sans-serif;padding:30px'>"
                                + "<h2>配对成功</h2><p>回到手机上点「已确认」，这台电脑就登录进去了。</p></body></html>"
                                : "<html><meta charset=utf-8><body style='font-family:sans-serif;padding:30px'>"
                                + "<h2>配对码不对</h2><p>核对手机屏幕上显示的 6 位数字。</p></body></html>";
                        byte[] b = body.getBytes("UTF-8");
                        OutputStream out = sock.getOutputStream();
                        out.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\n"
                                + "Content-Length: " + b.length + "\r\nConnection: close\r\n\r\n").getBytes("UTF-8"));
                        out.write(b);
                        out.flush();
                        sock.close();
                        if (ok && cb != null) cb.onResult(true, "电脑已带配对码确认");
                        if (ok) { sess.close(); return; }
                    } catch (Throwable e) {
                        if (sock != null) { try { sock.close(); } catch (Throwable ignored) { } }
                        if (!sess.alive) return;
                    }
                }
            }
        });
        t.setDaemon(true);
        t.start();
        return s;
    }

    // ---------------- 场景文件 ----------------

    public static List<String> listScenes(Context c) {
        List<String> out = new ArrayList<>();
        File[] fs = scenesDir(c).listFiles();
        if (fs == null) return out;
        for (File f : fs) {
            if (!f.isFile()) continue;
            String n = f.getName();
            if (!n.toLowerCase(java.util.Locale.ROOT).endsWith(".json")) continue;
            out.add(n.substring(0, n.length() - 5));
        }
        Collections.sort(out, new java.util.Comparator<String>() {
            @Override public int compare(String a, String b) { return a.compareToIgnoreCase(b); }
        });
        return out;
    }

    public static String readScene(Context c, String name) {
        try {
            File f = new File(scenesDir(c), Store.safeName(name) + ".json");
            if (!f.exists()) return "";
            return Store.readText(f);
        } catch (Throwable t) {
            return "";
        }
    }

    public static File writeScene(Context c, String name, String json) throws Exception {
        File f = new File(scenesDir(c), Store.safeName(name) + ".json");
        Store.writeText(f, json);
        return f;
    }

    public static void deleteScene(Context c, String name) {
        File f = new File(scenesDir(c), Store.safeName(name) + ".json");
        if (f.exists()) f.delete();
    }

    /** 一个空白场景：只有天空参数，物件全空，编辑器打开后自己往里放。 */
    public static String blankScene() {
        return "{\"v\":4,\"sky\":987672,\"name\":\"新场景\","
                + "\"env\":{\"time\":\"day\",\"sun\":1.1,\"shadow\":true,\"fog\":0.0018,\"bg\":9418751},"
                + "\"assets\":{},\"items\":[],\"events\":[]}";
    }

    public static int countItems(String json) {
        try {
            JSONObject o = new JSONObject(json);
            JSONArray a = o.optJSONArray("items");
            return a == null ? 0 : a.length();
        } catch (Throwable t) {
            return 0;
        }
    }

    // ---------------- 导出：单文件 HTML ----------------

    /** 把 three.js 和场景一起塞进一个 html，双击就能跑，拷到哪儿都不缺东西。 */
    public static File exportHtml(Context c, String title, String sceneJson) throws Exception {
        String three = Store.readText(new File(engineDir(c), "three.min.js"));
        File cannonFile = new File(engineDir(c), "cannon.min.js");
        String cannon = cannonFile.isFile() ? Store.readText(cannonFile) : "";
        String tpl = Store.readText(new File(engineDir(c), "player.html"));
        String safeTitle = title == null || title.trim().isEmpty() ? "3D 场景" : title.trim();
        String html = tpl.replace("__THREE__", three)
                .replace("__CANNON__", cannon)
                .replace("__TITLE__", escapeHtml(safeTitle))
                .replace("__SCENE__", sceneJson);
        File out = Store.uniqueName(exportDir(c), Store.safeName(safeTitle) + ".html");
        Store.writeText(out, html);
        return out;
    }

    /** 生成一个能直接当工程用的目录（给 APK 打包和桌面版共用）。 */
    public static File buildFolder(Context c, String title, String sceneJson) throws Exception {
        File dir = new File(buildDir(c), Store.safeName(title));
        Store.deleteRec(dir);
        Store.ensure(dir);
        File html = exportHtml(c, title, sceneJson);
        Store.copy(html, new File(dir, "index.html"));
        Store.copy(html, new File(dir, Store.safeName(title) + ".html"));
        return dir;
    }

    // ---------------- 导出：安卓 APK ----------------

    /**
     * 借 cosine 原来的壳打包链路出一个 APK：壳里 assets/www/index.html 换成这个场景页，
     * 其它（包名纠正、图标、权限、v1+v2 签名）全沿用老代码，不重复造一遍。
     */
    public static File exportApk(Context c, String title, String sceneJson, String versionName,
                                 int versionCode, Pack.Progress cb) throws Exception {
        File dir = buildFolder(c, title, sceneJson);
        Store.Project p = new Store.Project();
        p.name = title;
        p.dir = dir;
        p.framework = "Three.js";
        p.pkg = Store.normalizePackage("top.cosine.christian." + pinyin(p.name));
        p.versionName = versionName == null ? "1.0.0" : versionName;
        p.versionCode = versionCode <= 0 ? 1 : versionCode;
        p.created = System.currentTimeMillis();
        p.landscape = landscape(c);
        File icon = new File(dir, "icon.png");
        Store.generateIcon(icon, p.name);
        File key = Keys.defaultKey(c);
        if (key == null) throw new Exception("本机签名证书生成失败，先在打包页打一次包再试");
        return Pack.apk(c, p, p.name, icon, key, p.versionName, p.versionCode, cb);
    }

    // ---------------- 导出：Windows / Linux·macOS ----------------

    public static File exportWindows(Context c, String title, String sceneJson) throws Exception {
        File dir = buildFolder(c, title, sceneJson);
        String name = Store.safeName(title);

        String bat = "@echo off\r\n"
                + "chcp 65001 >nul\r\n"
                + "start \"\" \"%~dp0index.html\"\r\n";
        Store.writeText(new File(dir, "启动.bat"), bat);

        String cmd = "@echo off\r\n"
                + "chcp 65001 >nul\r\n"
                + "set \"APP=" + name + "\"\r\n"
                + "set \"DEST=%LOCALAPPDATA%\\" + name + "\"\r\n"
                + "echo 正在安装到 \"%DEST%\" ...\r\n"
                + "if not exist \"%DEST%\" mkdir \"%DEST%\"\r\n"
                + "xcopy \"%~dp0*.*\" \"%DEST%\\\" /E /I /Y >nul\r\n"
                + "powershell -NoProfile -ExecutionPolicy Bypass -Command \"$ws=New-Object -ComObject WScript.Shell;"
                + "$lnk=$ws.CreateShortcut([Environment]::GetFolderPath('Desktop')+'\\'+'" + name + "'+'.lnk');"
                + "$lnk.TargetPath='%DEST%\\index.html';$lnk.Save()\"\r\n"
                + "echo.\r\necho 装好了：桌面上已有「" + name + "」快捷方式。\r\n"
                + "echo 卸载：删掉 \"%DEST%\" 文件夹和桌面快捷方式。\r\n"
                + "pause\r\n";
        writeGbk(new File(dir, "安装.cmd"), cmd);

        Store.writeText(new File(dir, "说明.txt"), "\ufeff" + windowsReadme(title));
        File zip = Store.uniqueName(exportDir(c), name + "-Windows.zip");
        zipDir(dir, zip);
        return zip;
    }

    private static String windowsReadme(String title) {
        return title + " · Windows 版\r\n"
                + "================================\r\n\r\n"
                + "1. 双击「启动.bat」：用电脑浏览器打开这个 3D 场景，不用装任何东西。\r\n"
                + "2. 双击「安装.cmd」：装到本机（%LOCALAPPDATA%），桌面自动生成快捷方式。\r\n"
                + "3. index.html 是入口，双击它也能直接开。\r\n\r\n"
                + "说明：这是「网页 + 启动脚本」形式，不是原生 exe。\r\n"
                + "为什么不做 exe：出一个真 exe 需要 Windows 编译器和打包器，手机上没有；\r\n"
                + "硬塞一个不知道能不能跑的 exe 更坑。这个形式 Win7 / Win10 / Win11 双击都能用。\r\n"
                + "键鼠：拖动转视角，滚轮不算缩放，WASD 走动，Q/E 绕场景转。\r\n";
    }

    public static File exportUnix(Context c, String title, String sceneJson) throws Exception {
        File dir = buildFolder(c, title, sceneJson);
        String name = Store.safeName(title);
        String sh = "#!/bin/sh\n"
                + "# " + name + "：Linux / macOS 启动脚本\n"
                + "cd \"$(dirname \"$0\")\" || exit 1\n"
                + "if command -v xdg-open >/dev/null 2>&1; then xdg-open index.html\n"
                + "elif command -v open >/dev/null 2>&1; then open index.html\n"
                + "else echo \"没找到浏览器启动器，手动打开 index.html\"; fi\n";
        File shFile = new File(dir, "启动.sh");
        Store.writeText(shFile, sh);
        Store.writeText(new File(dir, "说明.txt"),
                title + " · Linux / macOS 版\n"
                        + "================================\n\n"
                        + "1. chmod +x 启动.sh\n"
                        + "2. ./启动.sh\n\n"
                        + "直接双击 index.html 也能开。不需要联网，不需要装任何运行时。\n");
        File zip = Store.uniqueName(exportDir(c), name + "-Linux-macOS.zip");
        zipDir(dir, zip);
        return zip;
    }

    /** iOS 只给说明，不出假工程：没有 Mac 和 Xcode，出了也签不了名。 */
    public static File exportIosNote(Context c, String title) throws Exception {
        File out = Store.uniqueName(exportDir(c), Store.safeName(title) + "-iOS-说明.txt");
        Store.writeText(out, "\ufeff"
                + title + " · iOS 打包说明\n"
                + "================================\n\n"
                + "这一版不在手机上出 iOS 包，原因是硬的：iOS 应用必须用 Apple 的证书签名，\n"
                + "签名工具 Xcode 只在 Mac 上跑。手机和 Windows 上都做不了，做了也装不上。\n\n"
                + "可行的路（按省事程度排）：\n"
                + "1. 先把场景导出成 HTML，用 Mac 上的 Xcode 建一个 WKWebView 壳工程，\n"
                + "   把 HTML 放进 Resources，Bundle 里加载。个人开发者的免费证书能装到自己手机上。\n"
                + "2. 用 Capacitor / Cordova 这类工具，把同一个 HTML 转成 iOS 工程再签。\n"
                + "3. 只想给人看效果：把 HTML 挂到任意静态托管，Safari 打开，加到主屏幕。\n\n"
                + "需要我做的部分：HTML 已经在导出目录里，Mac 上的那一步只能你或别人在 Mac 上完成。\n");
        return out;
    }

    // ---------------- GitHub ----------------

    public interface GHCb {
        void onDone(boolean ok, String msg);
    }

    /**
     * 用 GitHub 的 Contents API 把单个文件传上去。
     * 需要个人令牌（repo 权限）。同名文件已存在时会先取 sha 再更新，不会报 422。
     */
    public static void githubUpload(final String token, final String repo, final String path,
                                    final File file, final String message, final GHCb cb) {
        new Thread(new Runnable() {
            @Override public void run() {
                String err = null;
                try {
                    String url = "https://api.github.com/repos/" + repo + "/contents/" + encodePath(path);
                    String sha = null;
                    // 先查有没有同名文件
                    HttpURLConnection g = (HttpURLConnection) new URL(url).openConnection();
                    g.setRequestMethod("GET");
                    g.setRequestProperty("Authorization", "Bearer " + token);
                    g.setRequestProperty("Accept", "application/vnd.github+json");
                    g.setConnectTimeout(12000);
                    g.setReadTimeout(15000);
                    if (g.getResponseCode() == 200) {
                        String body = readText(g.getInputStream());
                        JSONObject o = new JSONObject(body);
                        sha = o.optString("sha", null);
                    }
                    g.disconnect();

                    byte[] raw = readBytes(file);
                    String b64 = android.util.Base64.encodeToString(raw, android.util.Base64.NO_WRAP);
                    JSONObject body = new JSONObject();
                    body.put("message", message == null ? "cosine christian: " + file.getName() : message);
                    body.put("content", b64);
                    if (sha != null && !sha.isEmpty()) body.put("sha", sha);

                    HttpURLConnection p = (HttpURLConnection) new URL(url).openConnection();
                    p.setRequestMethod("PUT");
                    p.setDoOutput(true);
                    p.setRequestProperty("Authorization", "Bearer " + token);
                    p.setRequestProperty("Accept", "application/vnd.github+json");
                    p.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                    p.setConnectTimeout(15000);
                    p.setReadTimeout(30000);
                    OutputStream os = p.getOutputStream();
                    os.write(body.toString().getBytes("UTF-8"));
                    os.close();
                    int code = p.getResponseCode();
                    if (code == 200 || code == 201) {
                        cb.onDone(true, "已上传 " + path + "（" + (sha == null ? "新建" : "更新") + "）");
                    } else {
                        String e = "";
                        try { e = readText(p.getErrorStream()); } catch (Throwable ignored) { }
                        if (code == 401) err = "令牌无效或没有 repo 权限（401）";
                        else if (code == 404) err = "仓库不存在或令牌看不到它（404）";
                        else err = "上传失败 HTTP " + code + "：" + cut(e, 160);
                    }
                    p.disconnect();
                } catch (Throwable t) {
                    err = "上传异常：" + t.getClass().getSimpleName()
                            + (t.getMessage() == null ? "" : " " + cut(t.getMessage(), 120));
                }
                if (err != null) cb.onDone(false, err);
            }
        }).start();
    }

    public static void githubUploadMany(final String token, final String repo, final String prefix,
                                       final List<File> files, final GHCb cb) {
        new Thread(new Runnable() {
            @Override public void run() {
                int ok = 0;
                StringBuilder bad = new StringBuilder();
                for (File f : files) {
                    final Object lock = new Object();
                    final boolean[] done = {false};
                    final boolean[] good = {false};
                    final String[] msg = {""};
                    githubUpload(token, repo, prefix + f.getName(), f, null, new GHCb() {
                        @Override public void onDone(boolean o, String m) {
                            done[0] = true; good[0] = o; msg[0] = m;
                            synchronized (lock) { lock.notifyAll(); }
                        }
                    });
                    synchronized (lock) {
                        long until = System.currentTimeMillis() + 40000;
                        while (!done[0] && System.currentTimeMillis() < until) {
                            try { lock.wait(500); } catch (InterruptedException ignored) { }
                        }
                    }
                    if (good[0]) ok++;
                    else bad.append(f.getName()).append("：").append(msg[0]).append("\n");
                }
                if (bad.length() == 0) cb.onDone(true, "全部上传完成，共 " + ok + " 个文件");
                else cb.onDone(ok > 0, "成功 " + ok + " 个，失败的：\n" + bad.toString().trim());
            }
        }).start();
    }

    // ---------------- 小工具 ----------------

    public static String pinyin(String s) {
        if (s == null) return "scene";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9')) b.append(ch);
            else if (ch >= 'A' && ch <= 'Z') b.append((char) (ch + 32));
            else if (ch == ' ' || ch == '_' || ch == '-') b.append('_');
        }
        String r = b.toString().replaceAll("_+", "_");
        if (r.isEmpty()) r = "scene" + (Math.abs(s.hashCode()) % 1000);
        if (r.charAt(0) == '_') r = "s" + r;
        return r.length() > 20 ? r.substring(0, 20) : r;
    }

    public static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private static String encodePath(String p) {
        try {
            String[] parts = p.split("/");
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < parts.length; i++) {
                if (i > 0) b.append('/');
                b.append(java.net.URLEncoder.encode(parts[i], "UTF-8").replace("+", "%20"));
            }
            return b.toString();
        } catch (Throwable t) {
            return p;
        }
    }

    private static String cut(String s, int n) {
        if (s == null) return "";
        s = s.replace('\n', ' ').trim();
        return s.length() <= n ? s : s.substring(0, n) + "…";
    }

    private static String readText(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return new String(bo.toByteArray(), "UTF-8");
    }

    private static byte[] readBytes(File f) throws Exception {
        FileInputStream in = new FileInputStream(f);
        try {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toByteArray();
        } finally {
            in.close();
        }
    }

    private static void copyAsset(Context c, String asset, File out) throws Exception {
        Store.ensure(out.getParentFile());
        InputStream in = c.getAssets().open(asset);
        FileOutputStream os = new FileOutputStream(out);
        try {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
        } finally {
            in.close();
            os.close();
        }
    }

    private static void writeGbk(File f, String text) throws Exception {
        try {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            OutputStreamWriter w = new OutputStreamWriter(bo, "GBK");
            w.write(text);
            w.close();
            FileOutputStream os = new FileOutputStream(f);
            os.write(bo.toByteArray());
            os.close();
        } catch (Throwable t) {
            Store.writeText(f, text);
        }
    }

    public static void zipDir(File dir, File zip) throws Exception {
        ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zip));
        try {
            zipInto(zos, dir, "");
        } finally {
            zos.close();
        }
    }

    private static void zipInto(ZipOutputStream zos, File dir, String prefix) throws Exception {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            String rel = prefix.isEmpty() ? f.getName() : prefix + "/" + f.getName();
            if (f.isDirectory()) {
                zipInto(zos, f, rel);
            } else {
                zos.putNextEntry(new ZipEntry(rel));
                FileInputStream in = new FileInputStream(f);
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) zos.write(buf, 0, n);
                in.close();
                zos.closeEntry();
            }
        }
    }
}
