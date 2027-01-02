package top.cosine.editor;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 手机局域网服务器（真的能开，别的手机会连上来）。
 *
 * 只做一件事：把一段可编辑的 HTML 挂到 0.0.0.0:端口 上，同 WiFi 的手机/电脑用
 * http://手机IP:端口/ 就能打开。带密码、拉黑、限速、踢人、访问记录。
 *
 * 注意：这里开的只是「局域网」。公网访问要 ISP 给公网 IP 或者用别人家的隧道服务，
 * App 自己变不出公网地址，所以对外网只在页面上说明，不假装打通。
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

    private ServerSocket server;
    private volatile boolean running;
    private int port = 8080;
    private String html = "";
    private String pwd = "";
    private volatile boolean blockAll = false;
    private volatile int rateKB = 0;              // 0 = 不限速
    private volatile long lastHit = 0;
    private volatile long totalBytes = 0;
    private volatile int totalHits = 0;
    private String lastError = "";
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
    public boolean isRunning() { return running; }
    public String getLastError() { return lastError; }
    public int getTotalHits() { return totalHits; }
    public long getTotalBytes() { return totalBytes; }

    public List<Client> clients() { return clients; }

    public void kick(int id) {
        synchronized (clients) {
            for (Client c : clients) {
                if (c.id == id && c.sock != null) {
                    try { c.sock.close(); } catch (Throwable ignored) { }
                }
            }
            // 踢掉的就从列表里拿掉
            for (int i = clients.size() - 1; i >= 0; i--) if (clients.get(i).id == id) clients.remove(i);
        }
    }

    public void clearClients() {
        synchronized (clients) {
            for (Client c : clients) { try { if (c.sock != null) c.sock.close(); } catch (Throwable ignored) { } }
            clients.clear();
        }
    }

    /** 开在 0.0.0.0:port，返回真实端口。 */
    public int start(int want) throws Exception {
        stop();
        lastError = "";
        ServerSocket ss = new ServerSocket();
        ss.setReuseAddress(true);
        ss.bind(new InetSocketAddress(InetAddress.getByName("0.0.0.0"), want), 50);
        server = ss;
        port = ss.getLocalPort();
        running = true;
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                while (running) {
                    try {
                        final Socket s = server.accept();
                        Thread th = new Thread(new Runnable() {
                            @Override public void run() { handle(s); }
                        });
                        th.setDaemon(true);
                        th.start();
                    } catch (Throwable e) {
                        if (running) lastError = String.valueOf(e.getMessage());
                        break;
                    }
                }
            }
        });
        t.setDaemon(true);
        t.start();
        return port;
    }

    public void stop() {
        running = false;
        try { if (server != null) server.close(); } catch (Throwable ignored) { }
        server = null;
        clearClients();
    }

    /** 本机在局域网里的地址，取不到就给 null。 */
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

    /* ---------------- 一个请求的处理 ---------------- */

    private void handle(Socket s) {
        Client c = null;
        OutputStream out = null;
        try {
            s.setSoTimeout(8000);
            InputStream in = s.getInputStream();
            out = s.getOutputStream();
            ByteArrayOutputStream head = new ByteArrayOutputStream();
            int b, guard = 0;
            while ((b = in.read()) != -1) {
                head.write(b);
                guard++;
                if (guard > 16384) break;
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
            String ua = "";
            String cookie = "";
            for (String l : lines) {
                String low = l.toLowerCase();
                if (low.startsWith("user-agent:")) ua = l.substring(11).trim();
                else if (low.startsWith("cookie:")) cookie = l.substring(7).trim();
            }
            String ip = s.getInetAddress() == null ? "?" : s.getInetAddress().getHostAddress();
            c = new Client(seq.getAndIncrement(), ip, ua, path);
            c.sock = s;
            clients.add(c);
            lastHit = System.currentTimeMillis();
            totalHits++;

            if (blockAll) {
                send(out, c, 403, "text/html; charset=utf-8", page("403",
                        "这个页面被机主暂时关掉了", "访问已经关闭，等机主重新打开再试。"), method);
                return;
            }

            // 密码：?p=xxx 或 cookie svpwd=xxx
            if (pwd.length() > 0) {
                boolean ok = false;
                String got = "";
                for (String kv : query.split("&")) {
                    if (kv.startsWith("p=")) got = URLDecoder.decode(kv.substring(2), "UTF-8");
                }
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

            if (path.equals("/health") || path.equals("/ping")) {
                send(out, c, 200, "text/plain; charset=utf-8", "ok", method);
                return;
            }
            if (path.equals("/") || path.isEmpty() || path.equals("/index.html")) {
                String h = html;
                if (h == null || h.trim().length() == 0) h = page("空页面", "机主还没写内容", "去服务器的「修改」里编辑这个页面。");
                send(out, c, 200, "text/html; charset=utf-8", h, method);
                return;
            }
            send(out, c, 404, "text/html; charset=utf-8", page("404",
                    "这里没有这个页面", "这个服务器只有一个主页，地址后面别加别的路径。"), method);
        } catch (Throwable e) {
            lastError = String.valueOf(e.getMessage());
            try { if (s != null) s.close(); } catch (Throwable ignored) { }
        } finally {
            if (c != null) {
                // 请求处理完就把连接放掉（Connection: close），记录留在列表里给人看
                try { if (s != null) s.close(); } catch (Throwable ignored) { }
                c.sock = null;
            }
        }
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
        if (code == 401) {
            h.append("WWW-Authenticate: Basic realm=\"cosine\"\r\n");
        }
        h.append("Connection: close\r\n\r\n");
        out.write(h.toString().getBytes("UTF-8"));
        if ("HEAD".equalsIgnoreCase(method)) { out.flush(); return; }

        int kb = rateKB;
        if (kb <= 0) {
            out.write(data);
            out.flush();
            if (c != null) { c.bytes += data.length; totalBytes += data.length; }
            return;
        }
        int chunk = Math.max(1024, kb * 1024);
        int off = 0;
        while (off < data.length) {
            int n = Math.min(chunk, data.length - off);
            out.write(data, off, n);
            out.flush();
            off += n;
            if (c != null) c.bytes += n;
            totalBytes += n;
            try { Thread.sleep(1000); } catch (InterruptedException ignored) { }
        }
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

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
