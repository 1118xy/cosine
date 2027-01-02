package top.cosine.editor;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 手机局域网服务器（真的监听端口，别的设备真的能连上）。
 *
 * 1.61.4 加的东西：
 *  - 踢人之后对方刷新会看到「你被房主踢了」，不是假装踢
 *  - 黑名单：拉黑某个 IP，他永远进不来（由 Activity 存到 SharedPreferences）
 *  - 限速按字节真限：全局 + 单个访客各自的 KB/s，下载速度真的被压住
 *  - 多开：一次监听多个端口（主端口 + 附加端口）
 *  - 上传：访客 POST /up 传文件，手机自己也能往文件池里放，页面列出文件、能下载
 *  - 自定义访问页 html（改完刷新就变）
 *
 * 仍然只做局域网：公网要 ISP 给公网 IP 或用隧道，App 变不出公网地址，页面上说实话。
 */
public class LanServer {

    public static class Client {
        public final int id;
        public final String ip;
        public final String ua;
        public final String path;
        public final long since = System.currentTimeMillis();
        public long bytes;
        public Socket sock;
        Client(int id, String ip, String ua, String path) {
            this.id = id; this.ip = ip; this.ua = ua; this.path = path;
        }
    }

    private final List<ServerSocket> sockets = Collections.synchronizedList(new ArrayList<ServerSocket>());
    private volatile boolean running;
    private int port = 8080;
    private final List<Integer> extraPorts = Collections.synchronizedList(new ArrayList<Integer>());
    private String html = "";
    private String pwd = "";
    private volatile boolean blockAll = false;
    private volatile int rateKB = 0;                       // 全局，0 = 不限
    private final Map<String, Integer> rateByIp = new HashMap<String, Integer>();
    private final Set<String> banned = Collections.synchronizedSet(new HashSet<String>());
    private final Set<String> kicked = Collections.synchronizedSet(new HashSet<String>());
    private volatile long lastHit = 0;
    private volatile long totalBytes = 0;
    private volatile int totalHits = 0;
    private volatile int totalBlocked = 0;
    private String lastError = "";
    private File dir;                                       // 文件池目录
    private final AtomicInteger seq = new AtomicInteger(1);
    private final List<Client> clients = Collections.synchronizedList(new ArrayList<Client>());

    public void setHtml(String h) { html = h == null ? "" : h; }
    public String getHtml() { return html; }
    public void setPwd(String p) { pwd = p == null ? "" : p.trim(); }
    public String getPwd() { return pwd; }
    public void setBlockAll(boolean b) { blockAll = b; }
    public boolean isBlockAll() { return blockAll; }
    public void setRateKB(int kb) { rateKB = Math.max(0, kb); }
    public int getRateKB() { return rateKB; }
    public int getPort() { return port; }
    public List<Integer> getExtraPorts() { synchronized (extraPorts) { return new ArrayList<Integer>(extraPorts); } }
    public boolean isRunning() { return running; }
    public String getLastError() { return lastError; }
    public int getTotalHits() { return totalHits; }
    public int getTotalBlocked() { return totalBlocked; }
    public long getTotalBytes() { return totalBytes; }
    public void setDir(File d) { dir = d; if (d != null && !d.exists()) d.mkdirs(); }
    public File getDir() { return dir; }

    public List<Client> clients() { return clients; }
    public int getClientCount() { return clients.size(); }

    /* ---------------- 黑名单 / 踢人 ---------------- */

    public void setBanList(List<String> ips) {
        banned.clear();
        if (ips != null) for (String s : ips) if (s != null && s.trim().length() > 0) banned.add(s.trim());
    }
    public List<String> getBanList() { synchronized (banned) { return new ArrayList<String>(banned); } }
    public boolean ban(String ip) {
        if (ip == null || ip.length() == 0) return false;
        banned.add(ip);
        kicked.add(ip);
        dropByIp(ip);
        return true;
    }
    public boolean unban(String ip) {
        if (ip == null) return false;
        boolean a = banned.remove(ip);
        kicked.remove(ip);
        return a;
    }
    public boolean isBanned(String ip) { return ip != null && banned.contains(ip); }
    /** 解除「被踢」标记（拉黑的要一起解除）。 */
    public void forgive(String ip) {
        if (ip != null) { kicked.remove(ip); banned.remove(ip); }
    }

    public void kick(int id) {
        synchronized (clients) {
            for (Client c : clients) {
                if (c.id == id) {
                    if (c.ip != null) kicked.add(c.ip);
                    try { if (c.sock != null) c.sock.close(); } catch (Throwable ignored) { }
                }
            }
            for (int i = clients.size() - 1; i >= 0; i--) if (clients.get(i).id == id) clients.remove(i);
        }
    }
    /** 踢这个人 + 把他的 IP 拉黑（永久）。 */
    public void kickAndBan(int id) {
        String ip = null;
        synchronized (clients) { for (Client c : clients) if (c.id == id) ip = c.ip; }
        kick(id);
        if (ip != null) ban(ip);
    }
    private void dropByIp(String ip) {
        synchronized (clients) {
            for (Client c : clients) {
                if (ip.equals(c.ip)) { try { if (c.sock != null) c.sock.close(); } catch (Throwable ignored) { } }
            }
            for (int i = clients.size() - 1; i >= 0; i--) if (ip.equals(clients.get(i).ip)) clients.remove(i);
        }
    }
    public void clearClients() {
        synchronized (clients) {
            for (Client c : clients) { try { if (c.sock != null) c.sock.close(); } catch (Throwable ignored) { } }
            clients.clear();
        }
    }
    public void setRateForIp(String ip, int kb) {
        if (ip == null) return;
        if (kb <= 0) rateByIp.remove(ip); else rateByIp.put(ip, kb);
    }
    public int rateForIp(String ip) {
        Integer v = ip == null ? null : rateByIp.get(ip);
        return v == null ? rateKB : v;
    }

    /* ---------------- 起停 ---------------- */

    public int start(int want) throws Exception { return start(want, 0); }

    /** 主端口 + extra 个附加端口一起开（多开），返回主端口。 */
    public int start(int want, int extra) throws Exception {
        stop();
        lastError = "";
        ServerSocket ss = bind(want);
        port = ss.getLocalPort();
        sockets.add(ss);
        running = true;
        acceptLoop(ss);
        for (int i = 0; i < Math.max(0, Math.min(extra, 8)); i++) {
            try {
                ServerSocket s2 = bind(port + i + 1);
                extraPorts.add(s2.getLocalPort());
                sockets.add(s2);
                acceptLoop(s2);
            } catch (Throwable ignored) { }
        }
        return port;
    }

    private ServerSocket bind(int want) throws Exception {
        ServerSocket ss = new ServerSocket();
        ss.setReuseAddress(true);
        ss.bind(new InetSocketAddress(InetAddress.getByName("0.0.0.0"), want), 50);
        return ss;
    }

    private void acceptLoop(final ServerSocket ss) {
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                while (running) {
                    try {
                        final Socket s = ss.accept();
                        Thread th = new Thread(new Runnable() {
                            @Override public void run() { handle(s); }
                        });
                        th.setDaemon(true);
                        th.start();
                    } catch (Throwable e) {
                        if (running) {
                            synchronized (sockets) { if (sockets.size() == 1) lastError = String.valueOf(e.getMessage()); }
                        }
                        break;
                    }
                }
            }
        });
        t.setDaemon(true);
        t.start();
    }

    public void stop() {
        running = false;
        synchronized (sockets) {
            for (ServerSocket s : sockets) { try { s.close(); } catch (Throwable ignored) { } }
            sockets.clear();
        }
        extraPorts.clear();
        clearClients();
    }

    public static String lanIp() {
        try {
            Enumeration<NetworkInterface> es = NetworkInterface.getNetworkInterfaces();
            while (es != null && es.hasMoreElements()) {
                NetworkInterface ni = es.nextElement();
                if (ni.isLoopback() || !ni.isUp()) continue;
                String nm = ni.getName() == null ? "" : ni.getName().toLowerCase();
                if (nm.startsWith("rmnet") || nm.startsWith("tun") || nm.startsWith("ppp")) continue;
                Enumeration<InetAddress> as = ni.getInetAddresses();
                while (as.hasMoreElements()) {
                    InetAddress a = as.nextElement();
                    if (a.isLoopbackAddress()) continue;
                    String h = a.getHostAddress();
                    if (h != null && h.indexOf(':') < 0
                            && (h.startsWith("192.") || h.startsWith("10.")
                            || h.startsWith("172."))) return h;
                }
            }
            es = NetworkInterface.getNetworkInterfaces();
            while (es != null && es.hasMoreElements()) {
                NetworkInterface ni = es.nextElement();
                if (ni.isLoopback() || !ni.isUp()) continue;
                Enumeration<InetAddress> as = ni.getInetAddresses();
                while (as.hasMoreElements()) {
                    InetAddress a = as.nextElement();
                    if (a.isLoopbackAddress()) continue;
                    String h = a.getHostAddress();
                    if (h != null && h.indexOf(':') < 0 && !h.startsWith("127.")
                            && !h.startsWith("169.254.")) return h;
                }
            }
        } catch (Throwable ignored) { }
        return null;
    }

    /* ---------------- 一个请求 ---------------- */

    private void handle(Socket s) {
        Client c = null;
        OutputStream out = null;
        try {
            s.setSoTimeout(10000);
            InputStream in = s.getInputStream();
            out = s.getOutputStream();
            ByteArrayOutputStream head = new ByteArrayOutputStream();
            int b, guard = 0;
            while ((b = in.read()) != -1) {
                head.write(b);
                guard++;
                if (guard > 32768) break;
                byte[] a = head.toByteArray();
                int n = a.length;
                if (n >= 4 && a[n - 4] == 13 && a[n - 3] == 10 && a[n - 2] == 13 && a[n - 1] == 10) break;
            }
            String req = new String(head.toByteArray(), "UTF-8");
            String[] lines = req.split("\r\n");
            if (lines.length == 0) { s.close(); return; }
            String[] parts = lines[0].split(" ");
            if (parts.length < 2) { s.close(); return; }
            String method = parts[0];
            String raw = parts[1];
            String query = "";
            int q = raw.indexOf('?');
            if (q >= 0) { query = raw.substring(q + 1); raw = raw.substring(0, q); }
            String path = URLDecoder.decode(raw, "UTF-8");
            String ua = "", cookie = "";
            int contentLen = 0;
            String ctype = "", xname = "";
            for (String l : lines) {
                String low = l.toLowerCase();
                if (low.startsWith("user-agent:")) ua = l.substring(11).trim();
                else if (low.startsWith("cookie:")) cookie = l.substring(7).trim();
                else if (low.startsWith("content-length:")) {
                    try { contentLen = Integer.parseInt(l.substring(15).trim()); } catch (Throwable ignored) { }
                } else if (low.startsWith("content-type:")) ctype = l.substring(13).trim();
                else if (low.startsWith("x-filename:")) xname = l.substring(11).trim();
            }
            String ip = s.getInetAddress() == null ? "?" : s.getInetAddress().getHostAddress();
            c = new Client(seq.getAndIncrement(), ip, ua, path);
            c.sock = s;
            clients.add(c);
            lastHit = System.currentTimeMillis();
            totalHits++;

            if (banned.contains(ip)) {
                totalBlocked++;
                send(out, c, 403, "text/html; charset=utf-8",
                        blockedPage("已被拉黑", "房主把这个地址拉进黑名单了，换个网络也进不来。",
                                "如果你觉得是误会，去联系房主。"), method);
                return;
            }
            if (kicked.contains(ip)) {
                totalBlocked++;
                send(out, c, 403, "text/html; charset=utf-8",
                        blockedPage("你被房主踢了", "房主刚才把你踢出了这个服务器。",
                                "等房主在「修改 → 谁在连」里解除，或者换个网络再来。"), method);
                return;
            }

            if (blockAll) {
                send(out, c, 403, "text/html; charset=utf-8", page("403",
                        "这个页面被机主暂时关掉了", "访问已经关闭，等机主重新打开再试。"), method);
                return;
            }

            if (pwd.length() > 0) {
                boolean ok = false;
                String got = "";
                for (String kv : query.split("&")) if (kv.startsWith("p=")) got = URLDecoder.decode(kv.substring(2), "UTF-8");
                if (got.equals(pwd)) ok = true;
                if (!ok) {
                    for (String kv : cookie.split(";")) {
                        String t = kv.trim();
                        if (t.startsWith("svpwd=")) {
                            String v = URLDecoder.decode(t.substring(6), "UTF-8");
                            if (v.equals(pwd)) ok = true;
                        }
                    }
                }
                if (!ok) {
                    send(out, c, 401, "text/html; charset=utf-8", loginPage(), method);
                    return;
                }
            }

            if (path.equals("/__probe")) {
                int n = 65536;
                String ns = param(query, "n");
                if (ns != null) { try { n = Integer.parseInt(ns); } catch (Throwable ignored) { } }
                n = Math.max(1, Math.min(n, 1024 * 1024));
                byte[] pad = new byte[n];
                for (int i = 0; i < n; i++) pad[i] = (byte) 'a';
                String hh = "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: " + n
                        + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n";
                out.write(hh.getBytes("UTF-8"));
                out.write(pad);
                out.flush();
                totalBytes += n;
                if (c != null) c.bytes += n;
                return;
            }
            if (path.equals("/health") || path.equals("/ping")) {
                send(out, c, 200, "text/plain; charset=utf-8", "ok", method);
                return;
            }

            if (path.equals("/up") && "POST".equalsIgnoreCase(method)) {
                String msg = doUpload(in, contentLen, ctype, xname, query);
                send(out, c, 200, "text/html; charset=utf-8", uploadDonePage(msg), method);
                return;
            }

            if (path.equals("/files") || path.equals("/f/")) {
                send(out, c, 200, "text/html; charset=utf-8", filesPage(), method);
                return;
            }
            if (path.equals("/f")) {
                String n = param(query, "n");
                File f = n == null ? null : safeFile(n);
                if (f == null || !f.isFile()) {
                    send(out, c, 404, "text/html; charset=utf-8", page("404", "这个文件没有了", "回 /files 看看还剩什么。"), method);
                    return;
                }
                sendFile(out, c, f, method);
                return;
            }

            if (path.equals("/") || path.isEmpty() || path.equals("/index.html")) {
                String h = html;
                if (h == null || h.trim().length() == 0)
                    h = page("空页面", "机主还没写内容", "去服务器的「修改」里编辑这个页面。");
                send(out, c, 200, "text/html; charset=utf-8", h, method);
                return;
            }
            send(out, c, 404, "text/html; charset=utf-8", page("404",
                    "这里没有这个页面", "这个服务器只有主页 /、文件池 /files、上传 /up。"), method);
        } catch (Throwable e) {
            lastError = String.valueOf(e.getMessage());
            try { if (s != null) s.close(); } catch (Throwable ignored) { }
        } finally {
            if (c != null) {
                try { if (s != null) s.close(); } catch (Throwable ignored) { }
                c.sock = null;
            }
        }
    }

    private String param(String query, String k) {
        if (query == null) return null;
        for (String kv : query.split("&")) {
            if (kv.startsWith(k + "=")) {
                try { return URLDecoder.decode(kv.substring(k.length() + 1), "UTF-8"); } catch (Throwable ignored) { return null; }
            }
        }
        return null;
    }

    private File safeFile(String n) {
        if (dir == null) return null;
        String base = n.replace("\\", "/");
        int i = base.lastIndexOf('/');
        if (i >= 0) base = base.substring(i + 1);
        if (base.contains("..") || base.length() == 0) return null;
        return new File(dir, base);
    }

    /* ---------------- 上传 ---------------- */

    private String doUpload(InputStream in, int len, String ctype, String xname, String query) {
        try {
            if (dir == null) return "文件池没准备好（没有给目录）";
            if (len <= 0 || len > 32 * 1024 * 1024) return "文件太大或没带内容（上限 32MB）";
            byte[] body = new byte[len];
            int off = 0;
            while (off < len) {
                int n = in.read(body, off, len - off);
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
                for (String s : seg) {
                    int ni = s.indexOf("filename=\"");
                    if (ni < 0) continue;
                    int ne = s.indexOf('"', ni + 10);
                    if (ne < 0) continue;
                    name = s.substring(ni + 10, ne);
                    try { name = new String(name.getBytes("ISO-8859-1"), "UTF-8"); } catch (Throwable ignored) { }
                    int he = s.indexOf("\r\n\r\n");
                    if (he < 0) continue;
                    int st = he + 4;
                    int en = s.length();
                    if (s.endsWith("\r\n")) en -= 2;
                    data = s.substring(st, en).getBytes("ISO-8859-1");
                    break;
                }
            } else {
                name = xname == null ? param(query, "n") : xname;
                data = body;
            }
            if (name == null || name.length() == 0) name = "上传-" + System.currentTimeMillis() + ".bin";
            name = name.replace("\\", "/");
            int sl = name.lastIndexOf('/');
            if (sl >= 0) name = name.substring(sl + 1);
            name = name.replace("..", "_");
            if (data == null) return "没读到文件内容";
            File f = new File(dir, name);
            int k = 2;
            while (f.exists()) { f = new File(dir, "(" + k + ")" + name); k++; }
            FileOutputStream fo = new FileOutputStream(f);
            fo.write(data);
            fo.close();
            return "收到 " + f.getName() + "（" + data.length + " 字节）";
        } catch (Throwable e) {
            return "上传失败：" + e.getMessage();
        }
    }

    private String uploadDonePage(String msg) {
        return "<!doctype html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>上传完成</title>"
                + "<style>body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;"
                + "background:#0E1020;color:#EAF2FF;font-family:system-ui,\"PingFang SC\",sans-serif;padding:20px}"
                + ".c{background:rgba(255,255,255,.07);border:1px solid rgba(255,255,255,.16);border-radius:18px;padding:20px;max-width:420px}"
                + "b{font-size:15px}p{font-size:12.5px;color:#9FB4D4;line-height:1.7}"
                + "a{color:#7CD3FF}</style></head><body><div class=\"c\"><b>上传完成</b><p>"
                + esc(msg) + "</p><p><a href=\"/files/\">去看文件池</a></p></div></body></html>";
    }

    private String filesPage() {
        StringBuilder sb = new StringBuilder();
        sb.append("<!doctype html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">")
          .append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>文件池</title>")
          .append("<style>body{margin:0;background:#0E1020;color:#EAF2FF;font-family:system-ui,\"PingFang SC\",sans-serif;padding:18px}")
          .append("h1{font-size:18px;margin:0 0 12px}.f{display:block;background:rgba(255,255,255,.06);border:1px solid rgba(255,255,255,.12);")
          .append("border-radius:14px;padding:12px 14px;margin-bottom:9px;color:#EAF2FF;text-decoration:none}")
          .append(".f b{font-size:13.5px;display:block}.f i{font-style:normal;font-size:11.5px;color:#8FA6C8}")
          .append("form{margin-top:14px;background:rgba(255,255,255,.05);border:1px dashed rgba(255,255,255,.2);")
          .append("border-radius:14px;padding:14px}input,button{font-size:13px}button{margin-top:10px;width:100%;padding:10px;")
          .append("border:0;border-radius:11px;background:linear-gradient(135deg,#37C6FF,#7A5CFF);color:#fff;font-weight:700}")
          .append("</style></head><body><h1>文件池</h1>");
        File[] list = dir == null ? null : dir.listFiles();
        int n = 0;
        if (list != null) {
            for (File f : list) {
                if (!f.isFile()) continue;
                n++;
                sb.append("<a class=\"f\" href=\"/f?n=").append(urlEnc(f.getName())).append("\"><b>")
                  .append(esc(f.getName())).append("</b><i>").append(f.length() / 1024).append(" KB · 点这里下载</i></a>");
            }
        }
        if (n == 0) sb.append("<div class=\"f\"><b>还没有文件</b><i>机主可以往这放，你也可以在下面传一个</i></div>");
        sb.append("<form method=\"post\" action=\"/up\" enctype=\"multipart/form-data\">")
          .append("<b style=\"font-size:13px\">传一个文件上来</b><br>")
          .append("<input type=\"file\" name=\"f\" required style=\"margin-top:8px\">")
          .append("<button>上传</button></form></body></html>");
        return sb.toString();
    }

    /* ---------------- 发东西 ---------------- */

    private void sendFile(OutputStream out, Client c, File f, String method) throws Exception {
        long len = f.length();
        StringBuilder h = new StringBuilder();
        h.append("HTTP/1.1 200 OK\r\n");
        h.append("Content-Type: application/octet-stream\r\n");
        h.append("Content-Disposition: attachment; filename=\"").append(urlEnc(f.getName())).append("\"\r\n");
        h.append("Content-Length: ").append(len).append("\r\n");
        h.append("Cache-Control: no-store\r\nConnection: close\r\n\r\n");
        out.write(h.toString().getBytes("UTF-8"));
        if ("HEAD".equalsIgnoreCase(method)) { out.flush(); return; }
        int kb = rateForIp(c == null ? null : c.ip);
        InputStream fi = new java.io.FileInputStream(f);
        byte[] buf = new byte[8192];
        long windowStart = System.currentTimeMillis();
        long windowSent = 0;
        int n;
        while ((n = fi.read(buf)) > 0) {
            out.write(buf, 0, n);
            windowSent += n;
            if (c != null) c.bytes += n;
            totalBytes += n;
            if (kb > 0) {
                // 每 tick 最多 kb*1024/10 字节，超出就睡到该发的时刻
                long due = windowStart + (windowSent * 1000L) / (kb * 1024L);
                long wait = due - System.currentTimeMillis();
                if (wait > 0) { try { Thread.sleep(Math.min(wait, 200)); } catch (InterruptedException ignored) { } }
                if (System.currentTimeMillis() - windowStart >= 1000) {
                    windowStart = System.currentTimeMillis();
                    windowSent = 0;
                }
            }
        }
        fi.close();
        out.flush();
    }

    private void send(OutputStream out, Client c, int code, String type, String body, String method) throws Exception {
        byte[] data = (body == null ? "" : body).getBytes("UTF-8");
        String reason = code == 200 ? "OK" : code == 401 ? "Unauthorized"
                : code == 403 ? "Forbidden" : code == 404 ? "Not Found" : "OK";
        StringBuilder h = new StringBuilder();
        h.append("HTTP/1.1 ").append(code).append(" ").append(reason).append("\r\n");
        h.append("Content-Type: ").append(type).append("\r\n");
        h.append("Content-Length: ").append(data.length).append("\r\n");
        h.append("Cache-Control: no-store\r\n");
        h.append("Access-Control-Allow-Origin: *\r\n");
        if (code == 401) h.append("WWW-Authenticate: Basic realm=\"cosine\"\r\n");
        h.append("Connection: close\r\n\r\n");
        out.write(h.toString().getBytes("UTF-8"));
        if ("HEAD".equalsIgnoreCase(method)) { out.flush(); return; }

        int kb = rateForIp(c == null ? null : c.ip);
        if (kb <= 0) {
            out.write(data);
            out.flush();
            if (c != null) c.bytes += data.length;
            totalBytes += data.length;
            return;
        }
        int perTick = Math.max(512, kb * 1024 / 10);
        int off = 0;
        while (off < data.length) {
            int n = Math.min(perTick, data.length - off);
            out.write(data, off, n);
            out.flush();
            off += n;
            if (c != null) c.bytes += n;
            totalBytes += n;
            if (off < data.length) { try { Thread.sleep(100); } catch (InterruptedException ignored) { } }
        }
    }

    private String blockedPage(String title, String why, String tip) {
        return "<!doctype html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>" + esc(title) + "</title>"
                + "<style>body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;"
                + "background:linear-gradient(150deg,#1B0B14,#2A0F1E 60%,#120711);color:#FFE6EC;"
                + "font-family:system-ui,\"PingFang SC\",sans-serif;text-align:center;padding:24px}"
                + ".c{max-width:360px}h1{font-size:22px;margin:0 0 10px;letter-spacing:.5px}"
                + "p{font-size:13px;line-height:1.9;opacity:.8;margin:6px 0}"
                + ".x{display:inline-block;margin-top:18px;font-size:11px;padding:6px 14px;border-radius:20px;"
                + "border:1px solid rgba(255,120,150,.4);color:#FF9BB0}</style></head><body><div class=\"c\">"
                + "<h1>" + esc(title) + "</h1><p>" + esc(why) + "</p><p>" + esc(tip) + "</p>"
                + "<div class=\"x\">cosine 服务器 · 房主说的算</div></div></body></html>";
    }

    private String loginPage() {
        return "<!doctype html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>需要密码</title><style>body{margin:0;height:100vh;display:flex;align-items:center;"
                + "justify-content:center;background:linear-gradient(135deg,#0F0C29,#302B63,#24243E);"
                + "font-family:system-ui,-apple-system,\"PingFang SC\",sans-serif;color:#fff}"
                + ".c{width:min(340px,86vw);background:rgba(255,255,255,.08);border:1px solid rgba(255,255,255,.18);"
                + "border-radius:18px;padding:22px;backdrop-filter:blur(14px)}h1{font-size:16px;margin:0 0 4px}"
                + "p{font-size:12px;opacity:.7;margin:0 0 16px}input{width:100%;padding:11px;border-radius:10px;"
                + "border:1px solid rgba(255,255,255,.25);background:rgba(0,0,0,.25);color:#fff;font-size:14px;box-sizing:border-box}"
                + "button{width:100%;margin-top:10px;padding:11px;border:0;border-radius:10px;font-size:14px;font-weight:700;"
                + "background:linear-gradient(135deg,#37C6FF,#7A5CFF);color:#fff}</style></head><body>"
                + "<form class=\"c\" onsubmit=\"go(event)\"><h1>这个页面要密码</h1>"
                + "<p>密码由机主设置，输入后就能看。</p>"
                + "<input id=\"p\" type=\"password\" placeholder=\"输入密码\" autofocus>"
                + "<button>进入</button></form>"
                + "<script>function go(e){e.preventDefault();var v=document.getElementById('p').value;"
                + "location.href='/?p='+encodeURIComponent(v)}</script></body></html>";
    }

    private String page(String title, String sub, String tip) {
        return "<!doctype html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>" + esc(title) + "</title><style>body{margin:0;height:100vh;display:flex;align-items:center;"
                + "justify-content:center;background:#0E1020;color:#fff;font-family:system-ui,\"PingFang SC\",sans-serif;text-align:center}"
                + ".c{padding:20px}h1{font-size:22px;margin:0 0 10px}p{font-size:13px;opacity:.65;line-height:1.8}</style></head><body>"
                + "<div class=\"c\"><h1>" + esc(title) + "</h1><p>" + esc(sub) + "<br>" + esc(tip) + "</p></div></body></html>";
    }

    static String urlEnc(String s) {
        try { return URLEncoder.encode(s == null ? "" : s, "UTF-8"); } catch (Throwable t) { return ""; }
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
