package top.cosine.editor;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 整机投屏：把手机屏幕实时抓成 JPEG，用局域网 HTTP（MJPEG）发出去。
 *
 * 为什么是 MJPEG 而不是 WebRTC：电视浏览器、电脑浏览器、平板都能直接看，
 * 不用装任何插件、不用同一个 App，也没有额外服务器。
 * 抓屏走系统 MediaProjection，必须由用户在系统弹窗里点「开始录制」，
 * 抓到的画面只发到本机局域网，不经过任何外部服务器。
 */
public class CastService extends Service {

    public static final String ACTION_START = "top.cosine.editor.CAST_START";
    public static final String ACTION_STOP = "top.cosine.editor.CAST_STOP";
    public static final String EXTRA_CODE = "code";
    public static final String EXTRA_DATA = "data";

    private static final String CH = "cosine_cast";
    private static final int NOTI = 0x0A5C;

    private static volatile String url = "";
    private static volatile boolean alive = false;
    private static volatile int frames = 0;

    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private HandlerThread capThread;
    private Handler capHandler;
    private ServerSocket server;
    private Thread serverThread;
    private ExecutorService clients;
    private volatile byte[] latest;
    private volatile long lastFrameAt = 0;
    private int port = 8099;
    private int capW, capH;

    public static String url() { return url; }
    public static boolean alive() { return alive; }
    public static int frames() { return frames; }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (intent == null) { stopSelf(); return START_NOT_STICKY; }
        int code = intent.getIntExtra(EXTRA_CODE, 0);
        Intent data = Build.VERSION.SDK_INT >= 33
                ? intent.getParcelableExtra(EXTRA_DATA, Intent.class)
                : (Intent) intent.getParcelableExtra(EXTRA_DATA);
        if (data == null) { stopSelf(); return START_NOT_STICKY; }

        try {
            startForegroundCompat();
            startCapture(code, data);
            startServer();
        } catch (Throwable t) {
            url = "启动失败：" + t.getMessage();
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void startForegroundCompat() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CH, "投屏", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("把手机画面实时投到电视和电脑");
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(this, CastActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 1, open,
                Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        b.setContentTitle("cosine 正在投屏")
                .setContentText("电视/电脑浏览器打开 " + url)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setOngoing(true)
                .setContentIntent(pi);
        Notification n = b.build();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTI, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        } else {
            startForeground(NOTI, n);
        }
    }

    private void startCapture(int code, Intent data) throws Exception {
        DisplayMetrics m = new DisplayMetrics();
        WindowManager wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        wm.getDefaultDisplay().getRealMetrics(m);
        int sw = m.widthPixels, sh = m.heightPixels;
        float scale = Math.min(1f, 960f / Math.max(sw, sh));
        capW = ((int) (sw * scale)) & ~1;
        capH = ((int) (sh * scale)) & ~1;
        if (capW < 160) capW = 160;
        if (capH < 160) capH = 160;
        int density = Math.max(80, (int) (m.densityDpi * scale));

        capThread = new HandlerThread("cosine-cast");
        capThread.start();
        capHandler = new Handler(capThread.getLooper());

        MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        projection = mpm.getMediaProjection(code, data);
        if (projection == null) throw new IOException("系统没有给投屏权限");

        reader = ImageReader.newInstance(capW, capH, PixelFormat.RGBA_8888, 2);
        display = projection.createVirtualDisplay("cosine-cast", capW, capH, density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.getSurface(), null, capHandler);

        projection.registerCallback(new MediaProjection.Callback() {
            @Override public void onStop() { stopSelf(); }
        }, capHandler);

        reader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
            @Override public void onImageAvailable(ImageReader r) {
                Image img = null;
                try {
                    img = r.acquireLatestImage();
                    if (img == null) return;
                    long now = System.currentTimeMillis();
                    if (now - lastFrameAt < 70) return; // 约 14 帧/秒，够看又不烫
                    lastFrameAt = now;
                    Image.Plane p = img.getPlanes()[0];
                    ByteBuffer buf = p.getBuffer();
                    int ps = p.getPixelStride();
                    int rs = p.getRowStride();
                    int padded = capW + (rs - ps * capW) / Math.max(1, ps);
                    Bitmap full = Bitmap.createBitmap(padded, capH, Bitmap.Config.ARGB_8888);
                    full.copyPixelsFromBuffer(buf);
                    Bitmap frame = padded == capW ? full : Bitmap.createBitmap(full, 0, 0, capW, capH);
                    ByteArrayOutputStream bo = new ByteArrayOutputStream(64 * 1024);
                    frame.compress(Bitmap.CompressFormat.JPEG, 58, bo);
                    latest = bo.toByteArray();
                    frames++;
                } catch (Throwable ignored) {
                } finally {
                    if (img != null) try { img.close(); } catch (Throwable ignored) { }
                }
            }
        }, capHandler);
    }

    private void startServer() throws IOException {
        clients = Executors.newFixedThreadPool(4);
        for (int i = 0; i < 12; i++) {
            try {
                server = new ServerSocket();
                server.setReuseAddress(true);
                server.bind(new InetSocketAddress("0.0.0.0", 8099 + i));
                port = 8099 + i;
                break;
            } catch (IOException busy) {
                server = null;
            }
        }
        if (server == null) throw new IOException("端口被占用");
        String ip = Dlna.localIp();
        if (ip == null || ip.length() == 0) ip = "手机IP";
        url = "http://" + ip + ":" + port;
        alive = true;

        serverThread = new Thread(new Runnable() {
            @Override public void run() {
                while (alive) {
                    try {
                        final Socket s = server.accept();
                        try {
                            clients.execute(new Runnable() {
                                @Override public void run() { handle(s); }
                            });
                        } catch (Throwable full) { close(s); }
                    } catch (Throwable t) {
                        if (!alive) break;
                    }
                }
            }
        }, "cosine-cast-http");
        serverThread.setDaemon(true);
        serverThread.start();
    }

    private void handle(Socket s) {
        try {
            s.setSoTimeout(15000);
            InputStream in = s.getInputStream();
            String req = readLine(in);
            if (req == null) { close(s); return; }
            String path = "/";
            try {
                String[] parts = req.split(" ");
                if (parts.length > 1) path = parts[1];
            } catch (Throwable ignored) { }
            OutputStream out = s.getOutputStream();
            if (path.startsWith("/stream")) {
                streamMjpeg(out);
            } else if (path.startsWith("/snap")) {
                byte[] j = latest;
                if (j == null) j = placeholder();
                out.write(("HTTP/1.1 200 OK\r\nContent-Type: image/jpeg\r\nContent-Length: "
                        + j.length + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n")
                        .getBytes("UTF-8"));
                out.write(j);
                out.flush();
            } else if (path.startsWith("/state")) {
                byte[] b = ("{\"alive\":" + alive + ",\"frames\":" + frames + ",\"url\":\"" + url + "\"}")
                        .getBytes("UTF-8");
                out.write(("HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: "
                        + b.length + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").getBytes("UTF-8"));
                out.write(b);
                out.flush();
            } else {
                byte[] page = page().getBytes("UTF-8");
                out.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: "
                        + page.length + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").getBytes("UTF-8"));
                out.write(page);
                out.flush();
            }
        } catch (Throwable ignored) {
        } finally {
            close(s);
        }
    }

    private void streamMjpeg(OutputStream out) throws IOException {
        out.write(("HTTP/1.1 200 OK\r\nContent-Type: multipart/x-mixed-replace; boundary=--cosine\r\n"
                + "Cache-Control: no-store\r\nPragma: no-cache\r\nConnection: close\r\n\r\n").getBytes("UTF-8"));
        out.flush();
        while (alive) {
            byte[] j = latest;
            if (j == null) {
                try { Thread.sleep(120); } catch (InterruptedException e) { return; }
                continue;
            }
            try {
                out.write(("--cosine\r\nContent-Type: image/jpeg\r\nContent-Length: " + j.length + "\r\n\r\n").getBytes("UTF-8"));
                out.write(j);
                out.write("\r\n".getBytes("UTF-8"));
                out.flush();
            } catch (IOException dead) {
                return;
            }
            try { Thread.sleep(80); } catch (InterruptedException e) { return; }
        }
    }

    private byte[] placeholder() {
        Bitmap b = Bitmap.createBitmap(480, 270, Bitmap.Config.ARGB_8888);
        b.eraseColor(0xFF0B0F16);
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, 60, bo);
        return bo.toByteArray();
    }

    private String page() {
        String u = url;
        return "<!DOCTYPE html><html lang=zh><head><meta charset=utf-8>"
                + "<meta name=viewport content='width=device-width,initial-scale=1'>"
                + "<title>cosine 投屏</title><style>"
                + "*{box-sizing:border-box}html,body{margin:0;height:100%;background:#0B0F16;color:#E8ECF4;"
                + "font-family:-apple-system,'PingFang SC','Microsoft YaHei',sans-serif}"
                + "header{padding:12px 16px;display:flex;align-items:center;gap:10px;border-bottom:1px solid #FFFFFF14}"
                + "header b{font-size:15px}header span{font-size:12px;color:#8A94A6}"
                + "main{height:calc(100% - 50px);display:flex;align-items:center;justify-content:center;padding:10px}"
                + "img{max-width:100%;max-height:100%;border-radius:8px;box-shadow:0 10px 40px #000A}"
                + "</style></head><body><header><b>cosine 投屏</b><span>" + u + " · 同一 Wi-Fi 即可</span></header>"
                + "<main><img id=v src='/stream' alt='等待手机画面'></main>"
                + "<script>var v=document.getElementById('v');setTimeout(function(){if(!v.naturalWidth){"
                + "setInterval(function(){v.src='/snap?'+Date.now();},250);}},2500);</script></body></html>";
    }

    private static String readLine(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') break;
            if (c != '\r') sb.append((char) c);
            if (sb.length() > 4096) break;
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    private static void close(Socket s) {
        try { s.close(); } catch (Throwable ignored) { }
    }

    @Override public void onDestroy() {
        alive = false;
        url = "";
        try { if (server != null) server.close(); } catch (Throwable ignored) { }
        try { if (clients != null) clients.shutdownNow(); } catch (Throwable ignored) { }
        try { if (display != null) display.release(); } catch (Throwable ignored) { }
        try { if (reader != null) reader.close(); } catch (Throwable ignored) { }
        try { if (projection != null) projection.stop(); } catch (Throwable ignored) { }
        try { if (capThread != null) capThread.quitSafely(); } catch (Throwable ignored) { }
        stopForeground(true);
        super.onDestroy();
    }
}
