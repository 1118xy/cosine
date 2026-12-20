package top.cosine.editor;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 局域网传文件：手机开一个 http 服务，同一个 WiFi 下别人用浏览器打开地址就能上传、也能看到已传的文件。
 *
 * 只用 TCP + 手写 HTTP，不引库。8080 被占就往后找 8081、8082…
 * 上传的文件落在 Cosine/share 里，手机上也能直接看到。
 */
public final class FileShareServer {

    private ServerSocket server;
    private Thread worker;
    private volatile boolean running;
    private int port = 8080;
    private final File dir;
    private final List<String> log = new ArrayList<String>();

    public FileShareServer(File dir) {
        this.dir = dir;
        Store.ensure(dir);
    }

    public boolean isRunning() { return running; }

    public int port() { return port; }

    public synchronized List<String> log() {
        return new ArrayList<String>(log);
    }

    private void note(String s) {
        synchronized (log) {
            log.add(0, new SimpleDateFormat("HH:mm:ss", Locale.CHINA).format(new Date()) + "  " + s);
            while (log.size() > 60) log.remove(log.size() - 1);
        }
    }

    public void start() throws IOException {
        if (running) return;
        IOException last = null;
        for (int p = 8080; p < 8090; p++) {
            try {
                server = new ServerSocket();
                server.setReuseAddress(true);
                server.bind(new InetSocketAddress(p), 8);
                port = p;
                last = null;
                break;
            } catch (IOException e) {
                last = e;
            }
        }
        if (server == null) throw last == null ? new IOException("没有可用端口") : last;
        running = true;
        worker = new Thread(new Runnable() {
            @Override public void run() {
                while (running) {
                    try {
                        final Socket s = server.accept();
                        new Thread(new Runnable() {
                            @Override public void run() { handle(s); }
                        }).start();
                    } catch (Throwable t) {
                        if (running) note("接受连接出错：" + t.getMessage());
                    }
                }
            }
        });
        worker.start();
        note("服务已启动，端口 " + port);
    }

    public void stop() {
        running = false;
        try { if (server != null) server.close(); } catch (Throwable ignored) { }
        server = null;
        note("服务已停止");
    }

    // ---------------- 处理一个请求 ----------------

    private void handle(Socket s) {
        try {
            s.setSoTimeout(15000);
            InputStream in = new BufferedInputStream(s.getInputStream());
            String reqLine = readLine(in);
            if (reqLine == null) { s.close(); return; }
            String[] parts = reqLine.split(" ");
            String method = parts[0];
            String path = parts.length > 1 ? parts[1] : "/";

            int contentLen = 0;
            String boundary = null;
            String line;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                String low = line.toLowerCase();
                if (low.startsWith("content-length:")) {
                    contentLen = Integer.parseInt(low.substring(15).trim());
                } else if (low.startsWith("content-type:")) {
                    int i = low.indexOf("boundary=");
                    if (i >= 0) boundary = line.substring(line.indexOf("boundary=") + 9).trim();
                }
            }

            if ("POST".equals(method) && path.startsWith("/up")) {
                int saved = 0;
                if (boundary != null && contentLen > 0) {
                    saved = readMultipart(in, contentLen, boundary);
                } else if (contentLen > 0) {
                    saved = saveRaw(in, contentLen, "upload-" + System.currentTimeMillis());
                }
                note("收到上传 " + saved + " 个文件");
                respond(s, 302, "text/plain", ("已上传 " + saved + " 个文件").getBytes("UTF-8"),
                        "Location: /\r\n");
                s.close();
                return;
            }

            if (path.startsWith("/file/")) {
                String name = URLDecoder.decode(path.substring(6), "UTF-8");
                File f = new File(dir, new File(name).getName());
                if (f.isFile()) {
                    byte[] data = readFile(f);
                    String type = name.endsWith(".png") ? "image/png"
                            : name.endsWith(".jpg") || name.endsWith(".jpeg") ? "image/jpeg"
                            : name.endsWith(".mp4") ? "video/mp4"
                            : name.endsWith(".mp3") ? "audio/mpeg"
                            : name.endsWith(".html") ? "text/html; charset=utf-8"
                            : name.endsWith(".txt") ? "text/plain; charset=utf-8"
                            : "application/octet-stream";
                    respond(s, 200, type, data, "");
                    s.close();
                    return;
                }
                respond(s, 404, "text/plain", "没有这个文件".getBytes("UTF-8"), "");
                s.close();
                return;
            }

            String html = page();
            respond(s, 200, "text/html; charset=utf-8", html.getBytes("UTF-8"), "");
            s.close();
        } catch (Throwable t) {
            try { s.close(); } catch (Throwable ignored) { }
        }
    }

    private int readMultipart(InputStream in, int len, String boundary) throws IOException {
        byte[] body = new byte[len];
        int read = 0;
        while (read < len) {
            int n = in.read(body, read, len - read);
            if (n < 0) break;
            read += n;
        }
        String text = new String(body, 0, read, "ISO-8859-1");
        String sep = "--" + boundary;
        int count = 0;
        int pos = 0;
        while (true) {
            int b = text.indexOf(sep, pos);
            if (b < 0) break;
            int next = text.indexOf(sep, b + sep.length());
            if (next < 0) break;
            String part = text.substring(b + sep.length(), next);
            int hEnd = part.indexOf("\r\n\r\n");
            if (hEnd > 0) {
                String head = part.substring(0, hEnd);
                int dataStart = b + sep.length() + hEnd + 4;
                int dataLen = part.length() - hEnd - 4;
                String name = fileName(head);
                if (name != null && dataLen > 0) {
                    if (dataLen >= 2) dataLen -= 2;
                    File out = unique(name);
                    FileOutputStream fo = new FileOutputStream(out);
                    fo.write(body, dataStart, Math.min(dataLen, body.length - dataStart));
                    fo.close();
                    count++;
                }
            }
            pos = next;
        }
        return count;
    }

    private int saveRaw(InputStream in, int len, String name) throws IOException {
        File out = unique(name);
        FileOutputStream fo = new FileOutputStream(out);
        byte[] buf = new byte[8192];
        int left = len;
        while (left > 0) {
            int n = in.read(buf, 0, Math.min(buf.length, left));
            if (n < 0) break;
            fo.write(buf, 0, n);
            left -= n;
        }
        fo.close();
        return 1;
    }

    private String fileName(String head) {
        int i = head.indexOf("filename=\"");
        if (i < 0) return null;
        int st = i + 10;
        int en = head.indexOf('"', st);
        if (en < 0) return null;
        String n = head.substring(st, en);
        return n.isEmpty() ? null : new File(n).getName();
    }

    private File unique(String name) {
        String base = name;
        String ext = "";
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            base = name.substring(0, dot);
            ext = name.substring(dot);
        }
        File f = new File(dir, name);
        int n = 2;
        while (f.exists()) {
            f = new File(dir, base + "-" + n + ext);
            n++;
        }
        return f;
    }

    private byte[] readFile(File f) throws IOException {
        java.io.FileInputStream in = new java.io.FileInputStream(f);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        in.close();
        return bos.toByteArray();
    }

    private void respond(Socket s, int code, String type, byte[] body, String extra) throws IOException {
        OutputStream out = new BufferedOutputStream(s.getOutputStream());
        String head = "HTTP/1.1 " + code + " " + (code == 200 ? "OK" : code == 302 ? "Found" : "Error") + "\r\n"
                + "Content-Type: " + type + "\r\n"
                + "Content-Length: " + body.length + "\r\n"
                + "Connection: close\r\n"
                + extra
                + "\r\n";
        out.write(head.getBytes("UTF-8"));
        out.write(body);
        out.flush();
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) >= 0) {
            if (c == '\n') break;
            if (c != '\r') bos.write(c);
            if (bos.size() > 8192) break;
        }
        if (c < 0 && bos.size() == 0) return null;
        return new String(bos.toByteArray(), "UTF-8");
    }

    private String page() {
        StringBuilder sb = new StringBuilder();
        sb.append("<!DOCTYPE html><html><head><meta charset='utf-8'>")
                .append("<meta name='viewport' content='width=device-width,initial-scale=1'>")
                .append("<title>cosine 传文件</title><style>")
                .append("body{font-family:-apple-system,'Noto Sans SC',sans-serif;margin:0;padding:16px;background:#f5f6f8;color:#16181d}")
                .append("h1{font-size:18px;margin:0 0 4px}p{color:#8a90a0;font-size:12px;margin:0 0 16px}")
                .append(".c{background:#fff;border-radius:14px;padding:16px;margin-bottom:12px}")
                .append("button{background:#2f6bff;color:#fff;border:0;border-radius:10px;padding:12px 18px;font-size:15px}")
                .append("li{list-style:none;padding:9px 0;border-bottom:1px solid #f0f2f6;font-size:13px}")
                .append("ul{padding:0;margin:0}a{color:#2f6bff;text-decoration:none}")
                .append("</style></head><body>")
                .append("<h1>cosine 传文件</h1><p>同一个 WiFi 下，手机和这台设备都要连着同一个网络</p>")
                .append("<div class='c'><form method='post' action='/up' enctype='multipart/form-data'>")
                .append("<input type='file' name='f' multiple style='margin-bottom:12px'><br>")
                .append("<button type='submit'>上传到手机</button></form></div>")
                .append("<div class='c'><div style='font-weight:600;margin-bottom:8px'>手机里的文件</div><ul>");
        File[] fs = dir.listFiles();
        int n = 0;
        if (fs != null) {
            java.util.Arrays.sort(fs, new java.util.Comparator<File>() {
                @Override public int compare(File a, File b) {
                    return Long.compare(b.lastModified(), a.lastModified());
                }
            });
            for (File f : fs) {
                if (!f.isFile() || n++ > 40) continue;
                String enc;
                try {
                    enc = java.net.URLEncoder.encode(f.getName(), "UTF-8");
                } catch (Throwable t) {
                    enc = f.getName();
                }
                sb.append("<li><a href='/file/").append(enc)
                        .append("'>").append(f.getName()).append("</a> <span style='color:#9aa0ae'> ")
                        .append(NetCore.human(f.length())).append("</span></li>");
            }
        }
        if (n == 0) sb.append("<li style='color:#9aa0ae'>还没有文件</li>");
        sb.append("</ul></div></body></html>");
        return sb.toString();
    }
}