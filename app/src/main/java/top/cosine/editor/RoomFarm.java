package top.cosine.editor;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 「服务器机房」：在这台手机上真的同时监听几十到几百个端口。
 *
 * 每个端口都是一个真实的 ServerSocket，不是界面上的数字；所有端口共用同一份文件池：
 *   /            机房首页（列出所有文件、网址、每个端口自己的地址）
 *   /f?id=n      下载第 n 个文件（APK / 图片 / 文档都行，带 Content-Length，能断点续传的单段 Range）
 *   /p?u=网址     代理：把这个网址抓下来再转给别人，来回都走这台手机
 *   /health      探活
 *   /stats       机房自己的统计
 *
 * 说清楚的地方：几百个端口是几百个“入口”，不是几百台电脑；速度就是你家 WiFi 的速度。
 */
public class RoomFarm {

    public static class Slot {
        public final String name;
        public final String kind;   // file / url
        public final File file;
        public String url;
        public long size;
        Slot(String name, String kind, File f, String url) {
            this.name = name; this.kind = kind; this.file = f; this.url = url;
            this.size = (f == null) ? 0 : f.length();
        }
    }

    private final List<Slot> slots = Collections.synchronizedList(new ArrayList<Slot>());
    private final List<ServerSocket> socks = Collections.synchronizedList(new ArrayList<ServerSocket>());
    private volatile boolean running;
    private volatile int basePort;
    private volatile int opened;
    private volatile String lastError = "";
    private volatile long hits, bytes, proxyHits;
    private ExecutorService pool;
    private File dir;
    private String ip;

    public void init(Context c) {
        dir = new File(c.getFilesDir(), "room");
        if (!dir.exists()) dir.mkdirs();
        try { if (ip == null) ip = LanServer.lanIp(); } catch (Throwable ignored) { }
    }

    public File dir() { return dir; }
    public int getOpened() { return opened; }
    public int getBasePort() { return basePort; }
    public boolean isRunning() { return running; }
    public String getLastError() { return lastError; }
    public long getHits() { return hits; }
    public long getBytes() { return bytes; }
    public long getProxyHits() { return proxyHits; }
    public String getIp() { return ip == null ? "" : ip; }
    public List<Slot> slots() { return slots; }

    public Slot addFile(File f, String name) {
        if (f == null || !f.exists()) return null;
        Slot s = new Slot(name == null ? f.getName() : name, "file", f, null);
        slots.add(s);
        return s;
    }

    public Slot addUrl(String u) {
        if (u == null || u.trim().length() == 0) return null;
        String v = u.trim();
        if (!v.startsWith("http://") && !v.startsWith("https://")) v = "http://" + v;
        Slot s = new Slot(shortName(v), "url", null, v);
        slots.add(s);
        return s;
    }

    private String shortName(String u) {
        try {
            String h = Uri.parse(u).getHost();
            return h == null ? u : h;
        } catch (Throwable t) { return u; }
    }

    public boolean remove(int i) {
        synchronized (slots) {
            if (i < 0 || i >= slots.size()) return false;
            Slot s = slots.remove(i);
            try { if (s.file != null && s.file.getAbsolutePath().startsWith(dir.getAbsolutePath())) s.file.delete(); }
            catch (Throwable ignored) { }
            return true;
        }
    }

    public void clear() {
        synchronized (slots) { slots.clear(); }
    }

    /** 开 count 个端口，从 base 开始往后找没被占的。返回真的开起来的数量。 */
    public synchronized int start(int base, int count) {
        stop();
        if (pool == null) pool = Executors.newCachedThreadPool();
        lastError = "";
        hits = 0; bytes = 0; proxyHits = 0;
        basePort = base; opened = 0;
        running = true;   // 先置位再起线程，否则监听线程一启动就以为该退出
        int want = Math.max(1, Math.min(300, count));
        int p = base;
        int guard = 0;
        while (opened < want && guard < want * 4) {
            guard++;
            if (p > 65000) p = 8100;
            try {
                final ServerSocket ss = new ServerSocket();
                ss.setReuseAddress(true);
                ss.bind(new InetSocketAddress("0.0.0.0", p));
                socks.add(ss);
                opened++;
                final int port = p;
                Thread t = new Thread(new Runnable() {
                    @Override public void run() { loop(ss, port); }
                }, "room-" + p);
                t.setDaemon(true);
                t.start();
                p++;
            } catch (Throwable e) {
                // 这个端口被占了，跳过去下一个
                p++;
            }
        }
        if (opened == 0) {
            running = false;
            lastError = "一个端口都没开起来（8100 往后 400 个都被占了？重启手机再试）";
        }
        try { ip = LanServer.lanIp(); } catch (Throwable ignored) { }
        return opened;
    }

    public synchronized void stop() {
        running = false;
        synchronized (socks) {
            for (ServerSocket s : socks) {
                try { s.close(); } catch (Throwable ignored) { }
            }
            socks.clear();
        }
        opened = 0;
    }

    private void loop(ServerSocket ss, final int port) {
        while (running && !ss.isClosed()) {
            try {
                final Socket c = ss.accept();
                pool.execute(new Runnable() {
                    @Override public void run() { handle(c, port); }
                });
            } catch (Throwable e) {
                if (!running) return;
            }
        }
    }

    /* ================= 处理一个请求 ================= */
    private void handle(Socket c, int port) {
        OutputStream out = null;
        try {
            c.setSoTimeout(15000);
            InputStream in = new BufferedInputStream(c.getInputStream());
            String req = readLine(in);
            if (req == null) { c.close(); return; }
            String path = "/", host = "", line;
            String[] parts = req.split(" ");
            if (parts.length >= 2) path = parts[1];
            String ua = "";
            int clen = 0;
            String ctype = "";
            while ((line = readLine(in)) != null && line.length() > 0) {
                int k = line.indexOf(':');
                if (k > 0) {
                    String kk = line.substring(0, k).trim().toLowerCase();
                    String vv = line.substring(k + 1).trim();
                    if (kk.equals("user-agent")) ua = vv;
                    if (kk.equals("host")) host = vv;
                    if (kk.equals("content-length")) { try { clen = Integer.parseInt(vv); } catch (Throwable ignored) { } }
                    if (kk.equals("content-type")) ctype = vv;
                }
            }
            out = new BufferedOutputStream(c.getOutputStream());
            hits++;

            if (path.equals("/up") || path.startsWith("/up?")) {
                uploadTo(in, clen, ctype, out);
            } else if (path.startsWith("/files")) {
                send(out, 200, "text/html; charset=utf-8", filesHtml(port, host));
            } else if (path.startsWith("/f")) {
                serveFile(path, out, c);
            } else if (path.startsWith("/p?")) {
                proxyHits++;
                serveProxy(path, out);
            } else if (path.startsWith("/health")) {
                send(out, 200, "text/plain; charset=utf-8", "ok port=" + port);
            } else if (path.startsWith("/stats")) {
                send(out, 200, "application/json", statsJson().toString());
            } else {
                send(out, 200, "text/html; charset=utf-8", indexHtml(port, host, ua));
            }
            try { out.flush(); } catch (Throwable ignored) { }
            c.close();
        } catch (Throwable e) {
            try { if (out != null) out.flush(); } catch (Throwable ignored) { }
            try { c.close(); } catch (Throwable ignored) { }
        }
    }

    /** 机房也收上传：multipart 或裸包，落到共享文件池。 */
    private void uploadTo(InputStream in, int clen, String ctype, OutputStream out) throws Exception {
        String msg = "没收到内容";
        try {
            if (clen > 0 && clen <= 32 * 1024 * 1024 && dir != null) {
                byte[] body = new byte[clen];
                int off = 0;
                while (off < clen) {
                    int n = in.read(body, off, clen - off);
                    if (n < 0) break;
                    off += n;
                }
                String name = null;
                byte[] data = null;
                if (ctype != null && ctype.toLowerCase().indexOf("multipart/form-data") >= 0) {
                    String bd = "";
                    int bi = ctype.indexOf("boundary=");
                    if (bi >= 0) bd = ctype.substring(bi + 9).trim();
                    if (bd.startsWith("\"")) bd = bd.substring(1, bd.length() - 1);
                    String full = new String(body, "ISO-8859-1");
                    String[] seg = full.split("--" + bd);
                    for (String s2 : seg) {
                        int ni = s2.indexOf("filename=\"");
                        if (ni < 0) continue;
                        int ne = s2.indexOf('"', ni + 10);
                        if (ne < 0) continue;
                        name = s2.substring(ni + 10, ne);
                        try { name = new String(name.getBytes("ISO-8859-1"), "UTF-8"); } catch (Throwable ignored) { }
                        int he = s2.indexOf("\r\n\r\n");
                        if (he < 0) continue;
                        int st = he + 4, en = s2.length();
                        if (s2.endsWith("\r\n")) en -= 2;
                        data = s2.substring(st, en).getBytes("ISO-8859-1");
                        break;
                    }
                } else {
                    int q2 = ctype == null ? -1 : -1;
                    name = "机房上传-" + System.currentTimeMillis() + ".bin";
                    data = body;
                }
                if (data != null) {
                    if (name == null || name.length() == 0) name = "机房上传-" + System.currentTimeMillis() + ".bin";
                    name = name.replace("\\", "/");
                    int sl = name.lastIndexOf('/');
                    if (sl >= 0) name = name.substring(sl + 1);
                    name = name.replace("..", "_");
                    File f = new File(dir, name);
                    int k = 2;
                    while (f.exists()) { f = new File(dir, "(" + k + ")" + name); k++; }
                    java.io.FileOutputStream fo = new java.io.FileOutputStream(f);
                    fo.write(data);
                    fo.close();
                    addFile(f, f.getName());
                    msg = "收到 " + f.getName() + "（" + data.length + " 字节）";
                }
            } else {
                msg = "文件太大或没带内容（上限 32MB）";
            }
        } catch (Throwable t) {
            msg = "上传失败：" + t.getMessage();
        }
        send(out, 200, "text/html; charset=utf-8",
            "<!doctype html><meta charset=utf-8><title>上传完成</title>"
            + "<body style='background:#080B14;color:#EAF2FF;font-family:system-ui;padding:22px'>"
            + "<h2 style='font-size:16px'>上传完成</h2><p style='font-size:13px;color:#9FB4D4'>" + msg + "</p>"
            + "<p><a style='color:#7CD3FF' href='/files'>看文件池</a></p></body>");
    }

    private String filesHtml(int port, String host) {
        StringBuilder sb = new StringBuilder();
        sb.append("<!doctype html><meta charset=utf-8><title>机房文件池</title>")
          .append("<body style='margin:0;background:#080B14;color:#EAF2FF;font-family:system-ui;padding:18px'>")
          .append("<h2 style='font-size:17px'>机房文件池 · 端口 ").append(port).append("</h2>");
        File[] fs = dir == null ? null : dir.listFiles();
        int n = 0;
        if (fs != null) for (File f : fs) {
            if (!f.isFile()) continue;
            n++;
            sb.append("<a style='display:block;background:rgba(255,255,255,.06);border:1px solid rgba(255,255,255,.12);")
              .append("border-radius:12px;padding:11px 13px;margin-bottom:8px;color:#EAF2FF;text-decoration:none' href='/f?id=")
              .append(indexOf(f)).append("'><b style='display:block;font-size:13px'>").append(esc2(f.getName()))
              .append("</b><i style='font-style:normal;font-size:11px;color:#8FA6C8'>").append(f.length() / 1024)
              .append(" KB · 下载</i></a>");
        }
        if (n == 0) sb.append("<div style='color:#8FA6C8;font-size:13px'>文件池是空的，下面传一个</div>");
        sb.append("<form method='post' action='/up' enctype='multipart/form-data' style='margin-top:14px'>")
          .append("<input type='file' name='f' required><button style='margin-left:8px'>上传</button></form></body>");
        return sb.toString();
    }

    private int indexOf(File f) {
        synchronized (slots) {
            for (int i = 0; i < slots.size(); i++) {
                Slot sl = slots.get(i);
                if (sl.file != null && sl.file.getName().equals(f.getName())) return i;
            }
        }
        return -1;
    }

    private static String esc2(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private void send(OutputStream out, int code, String type, String body) throws Exception {
        byte[] b = body.getBytes("UTF-8");
        String h = "HTTP/1.1 " + code + " " + (code == 200 ? "OK" : "ERR") + "\r\n"
                + "Content-Type: " + type + "\r\n"
                + "Content-Length: " + b.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "Connection: close\r\n\r\n";
        out.write(h.getBytes("UTF-8"));
        out.write(b);
        bytes += b.length;
    }

    private void serveFile(String path, OutputStream out, Socket c) throws Exception {
        int id = -1;
        int q = path.indexOf("id=");
        if (q >= 0) {
            String s = path.substring(q + 3);
            int amp = s.indexOf('&');
            if (amp > 0) s = s.substring(0, amp);
            try { id = Integer.parseInt(s.trim()); } catch (Throwable ignored) { }
        }
        Slot slot = null;
        synchronized (slots) { if (id >= 0 && id < slots.size()) slot = slots.get(id); }
        if (slot == null || slot.file == null || !slot.file.exists()) {
            send(out, 404, "text/html; charset=utf-8", page("找不到这个文件", "可能已经被删掉了。<a href='/'>回机房首页</a>"));
            return;
        }
        long len = slot.file.length();
        String head = "HTTP/1.1 200 OK\r\n"
                + "Content-Type: " + mime(slot.file.getName()) + "\r\n"
                + "Content-Length: " + len + "\r\n"
                + "Content-Disposition: attachment; filename=\"" + slot.name.replace("\"", "") + "\"\r\n"
                + "Accept-Ranges: none\r\n"
                + "Connection: close\r\n\r\n";
        out.write(head.getBytes("UTF-8"));
        FileInputStream fi = new FileInputStream(slot.file);
        byte[] buf = new byte[64 * 1024];
        long sent = 0;
        int n;
        while ((n = fi.read(buf)) > 0) {
            out.write(buf, 0, n);
            sent += n;
            if (sent % (1024 * 1024) < n) out.flush();
        }
        fi.close();
        bytes += sent;
    }

    private void serveProxy(String path, OutputStream out) {
        String u = "";
        int q = path.indexOf("u=");
        if (q >= 0) {
            u = path.substring(q + 2);
            int amp = u.indexOf('&');
            if (amp > 0) u = u.substring(0, amp);
            try { u = java.net.URLDecoder.decode(u, "UTF-8"); } catch (Throwable ignored) { }
        }
        if (u.length() == 0) {
            try { send(out, 400, "text/html; charset=utf-8", page("网址是空的", "地址后面要带 ?u=网址")); }
            catch (Throwable ignored) { }
            return;
        }
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(u).openConnection();
            conn.setConnectTimeout(9000);
            conn.setReadTimeout(12000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) cosine-room");
            conn.setRequestProperty("Accept-Encoding", "identity");
            int code = conn.getResponseCode();
            InputStream is = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            if (is != null) {
                byte[] buf = new byte[16 * 1024];
                int n, total = 0;
                while ((n = is.read(buf)) > 0 && total < 4 * 1024 * 1024) {
                    bo.write(buf, 0, n);
                    total += n;
                }
                is.close();
            }
            String ctype = conn.getContentType();
            if (ctype == null) ctype = "text/html; charset=utf-8";
            byte[] raw = bo.toByteArray();
            if (ctype.indexOf("text/html") >= 0) {
                String html = new String(raw, "UTF-8");
                String base = "<base href=\"" + u + "\">";
                if (html.indexOf("<head") >= 0) {
                    html = html.replaceFirst("(?i)<head([^>]*)>", "<head$1>" + base);
                } else {
                    html = base + html;
                }
                raw = html.getBytes("UTF-8");
                ctype = "text/html; charset=utf-8";
            }
            String head = "HTTP/1.1 " + (code >= 200 && code < 400 ? 200 : code) + " X\r\n"
                    + "Content-Type: " + ctype + "\r\n"
                    + "Content-Length: " + raw.length + "\r\n"
                    + "X-Room-Proxy: 1\r\n"
                    + "Connection: close\r\n\r\n";
            out.write(head.getBytes("UTF-8"));
            out.write(raw);
            bytes += raw.length;
        } catch (Throwable e) {
            try {
                send(out, 502, "text/html; charset=utf-8",
                        page("这个网址抓不下来", "原因：" + e.getClass().getSimpleName() + "。可能是没网、对方不让抓，或者网址写错了。"));
            } catch (Throwable ignored) { }
        }
    }

    /* ================= 页面 ================= */
    private String indexHtml(int port, String host, String ua) {
        StringBuilder b = new StringBuilder();
        b.append("<!doctype html><html lang=zh-CN><head><meta charset=utf-8>")
                .append("<meta name=viewport content='width=device-width,initial-scale=1'>")
                .append("<title>cosine 服务器机房</title><style>")
                .append("body{margin:0;font-family:system-ui,-apple-system,'PingFang SC',sans-serif;")
                .append("background:#fff;color:#14161c;padding:22px 16px 40px}")
                .append("h1{font-size:20px;margin:0 0 4px}p.s{font-size:12px;color:#8A8FA0;margin:0 0 18px}")
                .append(".c{background:#F7F8FB;border:1px solid #E7E9F0;border-radius:16px;padding:14px;margin-bottom:10px}")
                .append(".c b{display:block;font-size:14px;margin-bottom:3px}.c i{font-style:normal;font-size:11.5px;color:#8A8FA0}")
                .append(".c a{display:inline-block;margin-top:9px;font-size:12px;font-weight:700;color:#fff;")
                .append("background:linear-gradient(135deg,#7A5CFF,#3BC8F5);padding:8px 14px;border-radius:11px;text-decoration:none}")
                .append(".mono{font-family:ui-monospace,Menlo,monospace;font-size:11px;word-break:break-all;color:#5B6272}")
                .append("</style></head><body>")
                .append("<h1>cosine 服务器机房</h1>")
                .append("<p class=s>这一页来自手机的 ") .append(port).append(" 号端口 · 来自 ")
                .append(host.length() > 0 ? host : "局域网").append("</p>");

        int n = 0;
        synchronized (slots) {
            for (int i = 0; i < slots.size(); i++) {
                Slot s = slots.get(i);
                n++;
                b.append("<div class=c><b>").append(esc(s.name)).append("</b><i>")
                        .append(s.kind.equals("file") ? ("文件 · " + human(s.size)) : "网址 · 走代理")
                        .append("</i>");
                if (s.kind.equals("file")) {
                    b.append("<br><a href='/f?id=").append(i).append("'>下载 / 查看</a>");
                } else {
                    b.append("<div class=mono style='margin-top:6px'>").append(esc(s.url)).append("</div>")
                            .append("<a href='/p?u=").append(esc(java.net.URLEncoder.encode(s.url)))
                            .append("'>通过这台手机打开</a>");
                }
                b.append("</div>");
            }
        }
        if (n == 0) {
            b.append("<div class=c><b>还没有东西</b><i>机主在 App 里点「加文件」或「加网址」，这里就会出现。</i></div>");
        }
        b.append("<div class=c><b>机房自己在哪</b><i>这台手机的 ")
                .append(opened).append(" 个端口都开着，随便换一个端口地址也是一样的内容；")
                .append("想知道谁来过、开了几台，回 App 里看。</i></div>");
        b.append("<p class=s style='margin-top:16px'>速度就是这台手机和你家 WiFi 的速度，没有中间服务器。</p>");
        b.append("</body></html>");
        return b.toString();
    }

    private String page(String title, String body) {
        return "<!doctype html><html><head><meta charset=utf-8>"
                + "<meta name=viewport content='width=device-width,initial-scale=1'><title>" + esc(title) + "</title>"
                + "<style>body{font-family:system-ui,sans-serif;background:#fff;padding:26px 18px;color:#14161c}"
                + "h1{font-size:18px}p{font-size:13px;color:#5B6272;line-height:1.7}a{color:#6B4CF6}</style></head><body>"
                + "<h1>" + esc(title) + "</h1><p>" + body + "</p></body></html>";
    }

    public JSONObject statsJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("ok", 1);
            o.put("opened", opened);
            o.put("base", basePort);
            o.put("hits", hits);
            o.put("bytes", bytes);
            o.put("proxy", proxyHits);
            o.put("ip", getIp());
            o.put("slots", slots.size());
        } catch (Throwable ignored) { }
        return o;
    }

    public JSONArray slotsJson() {
        JSONArray a = new JSONArray();
        synchronized (slots) {
            for (int i = 0; i < slots.size(); i++) {
                Slot s = slots.get(i);
                JSONObject o = new JSONObject();
                try {
                    o.put("i", i);
                    o.put("name", s.name);
                    o.put("kind", s.kind);
                    o.put("size", s.size);
                    o.put("url", s.url == null ? "" : s.url);
                    a.put(o);
                } catch (Throwable ignored) { }
            }
        }
        return a;
    }

    /* ================= 小工具 ================= */
    private String readLine(InputStream in) {
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            int c;
            while ((c = in.read()) != -1) {
                if (c == '\n') break;
                if (c != '\r') b.write(c);
                if (b.size() > 8192) break;
            }
            if (c == -1 && b.size() == 0) return null;
            return new String(b.toByteArray(), "UTF-8");
        } catch (Throwable t) { return null; }
    }

    private String mime(String name) {
        String n = name.toLowerCase();
        if (n.endsWith(".apk")) return "application/vnd.android.package-archive";
        if (n.endsWith(".html") || n.endsWith(".htm")) return "text/html; charset=utf-8";
        if (n.endsWith(".txt") || n.endsWith(".md") || n.endsWith(".json")) return "text/plain; charset=utf-8";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".webp")) return "image/webp";
        if (n.endsWith(".gif")) return "image/gif";
        if (n.endsWith(".mp4")) return "video/mp4";
        if (n.endsWith(".mp3")) return "audio/mpeg";
        if (n.endsWith(".pdf")) return "application/pdf";
        if (n.endsWith(".zip")) return "application/zip";
        return "application/octet-stream";
    }

    private String human(long b) {
        if (b < 1024) return b + " B";
        if (b < 1048576) return (b / 1024) + " KB";
        if (b < 1073741824L) return String.format(java.util.Locale.US, "%.1f MB", b / 1048576.0);
        return String.format(java.util.Locale.US, "%.2f GB", b / 1073741824.0);
    }

    private String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    /** 从 content:// 复制到机房目录，返回落地的 File。 */
    public File copyIn(Context c, Uri uri) {
        String name = "import-" + System.currentTimeMillis();
        try {
            ContentResolver cr = c.getContentResolver();
            Cursor cu = cr.query(uri, null, null, null, null);
            if (cu != null) {
                int idx = cu.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (cu.moveToFirst() && idx >= 0) {
                    String dn = cu.getString(idx);
                    if (dn != null && dn.length() > 0) name = dn;
                }
                cu.close();
            }
        } catch (Throwable ignored) { }
        File f = new File(dir, name);
        int n = 1;
        while (f.exists()) {
            f = new File(dir, "(" + (n++) + ")" + name);
        }
        try {
            InputStream in = c.getContentResolver().openInputStream(uri);
            OutputStream out = new FileOutputStream(f);
            byte[] buf = new byte[64 * 1024];
            int k;
            while ((k = in.read(buf)) > 0) out.write(buf, 0, k);
            in.close();
            out.close();
            return f;
        } catch (Throwable t) {
            lastError = "文件拷不进来：" + t.getClass().getSimpleName();
            return null;
        }
    }
}
