package top.cosine.editor;

import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.HashMap;

/**
 * 极简本地 Web 服务器：把一个目录当网站挂到 127.0.0.1 的随机端口上。
 *
 * 为什么不用 file:// 直接打开：file:// 下的页面在安全策略里算「本地文件」，
 * 联网接口、跨域、localStorage 都可能被拦，解出来的站点经常白屏。
 * 挂成 http://127.0.0.1:端口/ 之后，它就是一个正常的网站，脚本、样式、
 * fetch 全都按普通页面走，和编辑器里看到的一致。
 */
public class WebServer {

    private ServerSocket server;
    private volatile boolean running;
    private File root;
    private int port = -1;
    private final HashMap<String, String> extraTypes = new HashMap<>();

    public int start(File dir) throws Exception {
        stop();
        root = dir;
        server = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
        port = server.getLocalPort();
        running = true;
        extraTypes.put("js", "application/javascript");
        extraTypes.put("mjs", "application/javascript");
        extraTypes.put("css", "text/css");
        extraTypes.put("html", "text/html");
        extraTypes.put("htm", "text/html");
        extraTypes.put("json", "application/json");
        extraTypes.put("png", "image/png");
        extraTypes.put("jpg", "image/jpeg");
        extraTypes.put("jpeg", "image/jpeg");
        extraTypes.put("gif", "image/gif");
        extraTypes.put("svg", "image/svg+xml");
        extraTypes.put("webp", "image/webp");
        extraTypes.put("ico", "image/x-icon");
        extraTypes.put("woff", "font/woff");
        extraTypes.put("woff2", "font/woff2");
        extraTypes.put("ttf", "font/ttf");
        extraTypes.put("otf", "font/otf");
        extraTypes.put("mp3", "audio/mpeg");
        extraTypes.put("m4a", "audio/mp4");
        extraTypes.put("wav", "audio/wav");
        extraTypes.put("mp4", "video/mp4");
        extraTypes.put("apk", "application/vnd.android.package-archive");
        extraTypes.put("txt", "text/plain; charset=utf-8");
        extraTypes.put("md", "text/plain; charset=utf-8");
        extraTypes.put("toml", "text/plain; charset=utf-8");
        extraTypes.put("xlt", "text/plain; charset=utf-8");
        // 以前是一个请求开一个线程：首页一进来就是十几个文件同时要，线程来回建，
        // 首屏就拖出明显的等待。改成固定小线程池，连接排队处理，起页面快一截。
        final java.util.concurrent.ExecutorService pool =
                java.util.concurrent.Executors.newFixedThreadPool(6);
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                while (running) {
                    try {
                        final Socket s = server.accept();
                        try {
                            pool.execute(new Runnable() {
                                @Override public void run() { handle(s); }
                            });
                        } catch (Throwable full) {
                            try { s.close(); } catch (Throwable ignored) { }
                        }
                    } catch (Throwable ignored) {
                        if (!running) break;
                    }
                }
                pool.shutdownNow();
            }
        });
        t.setDaemon(true);
        t.start();
        return port;
    }

    public String url(String path) {
        String p = path == null ? "" : path;
        if (!p.startsWith("/")) p = "/" + p;
        return "http://127.0.0.1:" + port + p;
    }

    public void stop() {
        running = false;
        try { if (server != null) server.close(); } catch (Throwable ignored) { }
        server = null;
        port = -1;
    }

    private void handle(Socket s) {
        try {
            s.setSoTimeout(6000);
            java.io.InputStream in = s.getInputStream();
            OutputStream out = s.getOutputStream();
            StringBuilder head = new StringBuilder();
            int c;
            while ((c = in.read()) != -1) {
                head.append((char) c);
                if (head.length() >= 4 && head.substring(head.length() - 4).equals("\r\n\r\n")) break;
                if (head.length() > 8192) break;
            }
            String[] lines = head.toString().split("\r\n");
            if (lines.length == 0) { s.close(); return; }
            String first = lines[0];
            String[] parts = first.split(" ");
            if (parts.length < 2) { s.close(); return; }
            String rawPath = parts[1];
            int q = rawPath.indexOf('?');
            if (q >= 0) rawPath = rawPath.substring(0, q);
            String path = java.net.URLDecoder.decode(rawPath, "UTF-8");
            if (path.equals("/") || path.isEmpty()) path = "/index.html";
            File f = new File(root, path.replaceFirst("^/", ""));
            if (!f.exists() && !path.endsWith(".html")) {
                // 目录站常见的 favicon 之类，别报 404 刷日志，给个空的
                f = null;
            }
            if (f == null || !f.isFile()) {
                out.write(("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\n"
                        + "Connection: close\r\n\r\n").getBytes("UTF-8"));
                out.flush();
                s.close();
                return;
            }
            long total = f.length();
            long start = 0, end = total - 1;
            int code = 200;
            String rng = null;
            for (String line : lines) {
                if (line.toLowerCase().startsWith("range:")) rng = line.substring(6).trim();
            }
            if (rng != null) {
                try {
                    String[] pr = rng.replace("bytes=", "").split("-");
                    start = Long.parseLong(pr[0].trim());
                    if (pr.length > 1 && !pr[1].trim().isEmpty()) end = Long.parseLong(pr[1].trim());
                    if (end >= total) end = total - 1;
                    code = 206;
                } catch (Throwable ignored) { }
            }
            String ext = MediaCore.extOf(f.getName());
            String ct = extraTypes.get(ext);
            if (ct == null) ct = "application/octet-stream";
            StringBuilder h = new StringBuilder();
            h.append("HTTP/1.1 ").append(code == 206 ? "206 Partial Content" : "200 OK").append("\r\n");
            h.append("Content-Type: ").append(ct).append("\r\n");
            h.append("Accept-Ranges: bytes\r\n");
            h.append("Content-Length: ").append(end - start + 1).append("\r\n");
            h.append("Cache-Control: no-cache\r\n");
            if (code == 206) {
                h.append("Content-Range: bytes ").append(start).append("-").append(end)
                        .append("/").append(total).append("\r\n");
            }
            h.append("Access-Control-Allow-Origin: *\r\n");
            h.append("Connection: close\r\n\r\n");
            out.write(h.toString().getBytes("UTF-8"));
            if (!first.startsWith("HEAD")) {
                FileInputStream fi = new FileInputStream(f);
                fi.skip(start);
                byte[] buf = new byte[64 * 1024];
                long left = end - start + 1;
                while (left > 0) {
                    int n = fi.read(buf, 0, (int) Math.min(buf.length, left));
                    if (n <= 0) break;
                    out.write(buf, 0, n);
                    left -= n;
                }
                fi.close();
            }
            out.flush();
            s.close();
        } catch (Throwable ignored) {
            try { s.close(); } catch (Throwable ignored2) { }
        }
    }
}
