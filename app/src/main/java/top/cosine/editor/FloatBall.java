package top.cosine.editor;

import android.app.Notification;
import android.app.Service;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.media.MediaPlayer;
import android.media.audiofx.Visualizer;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/**
 * 悬浮窗（1.57.0 起就是「灵动岛」）：
 *  - 开启后岛一直贴在屏幕顶上，收起是一个小黑胶囊，点一下展开；
 *  - 展开后有歌名、进度、上一首 / 播放暂停 / 下一首；
 *  - 放歌的时候下面画激光线条，线条跟着声音跳（有录音权限走真波形，没有就走节拍曲线）；
 *  - 长按说话、拖动换位置。
 * 老的单球模式还留着（配置里 mode=ball 时）。
 */
public class FloatBall extends Service {

    /** 全局就一个，页面那边直接调 */
    public static FloatBall inst;

    private WindowManager wm;
    private View view;
    private IslandView island;
    private WindowManager.LayoutParams lp;
    private Handler ui = new Handler(Looper.getMainLooper());

    private String mode = "island";
    private String name = "cosine";
    private int size = 56;
    private String color = "#6B4BFF";
    private String shape = "ball";
    private boolean micOn = true;
    private int sens = 60;
    private String style = "laser";

    private MediaPlayer mp;
    private Visualizer viz;
    private final ArrayList<String> list = new ArrayList<String>();
    private final ArrayList<String> titles = new ArrayList<String>();
    private int idx = 0;
    private String title = "";
    private boolean expanded = false;
    private float phase = 0f, amp = 0f;
    private int[] wave = new int[0];
    private boolean tickerRunning = false;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            phase += 0.14f;
            if (amp > 0.02f) amp *= 0.94f;
            if (island != null) island.invalidate();
            tickerRunning = true;
            ui.postDelayed(this, 33);
        }
    };

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        goForeground();
        inst = this;
        if (view != null) { if (intent != null) handle(intent); return START_NOT_STICKY; }
        try {
            SharedPreferences p = getSharedPreferences("toolbox", MODE_PRIVATE);
            JSONObject o = new JSONObject(p.getString("float", "{}"));
            mode = o.optString("mode", "island");
            name = o.optString("name", "cosine");
            size = o.optInt("size", 56);
            color = o.optString("color", "#6B4BFF");
            shape = o.optString("shape", "ball");
            sens = o.optInt("sens", 60);
            style = o.optString("style", "laser");
            readList();

            wm = (WindowManager) getSystemService(WINDOW_SERVICE);
            view = buildView();
            int w = (int) dp(mode.equals("island") ? 232 : size);
            int h = (int) dp(mode.equals("island") ? 40 : size);
            lp = new WindowManager.LayoutParams(w, h,
                    Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                            : WindowManager.LayoutParams.TYPE_PHONE,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    android.graphics.PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            lp.x = 0;
            lp.y = (int) dp(48);
            wm.addView(view, lp);
            if (!tickerRunning) ui.post(ticker);
            log("灵动岛已出现");
        } catch (Throwable t) {
            Toast.makeText(this, "悬浮窗要『显示在其他应用上层』权限", Toast.LENGTH_LONG).show();
            stopSelf();
        }
        if (intent != null) handle(intent);
        return START_NOT_STICKY;
    }

    /* ---------- 页面调过来的动作 ---------- */
    private void handle(Intent i) {
        String a = i.getStringExtra("a");
        if (a == null) return;
        if ("play".equals(a)) playIdx(i.getIntExtra("i", idx));
        else if ("toggle".equals(a)) toggle();
        else if ("next".equals(a)) next();
        else if ("prev".equals(a)) prev();
        else if ("stop".equals(a)) stopAll();
        else if ("cfg".equals(a)) {
            sens = i.getIntExtra("sens", sens);
            if (i.getStringExtra("style") != null) style = i.getStringExtra("style");
            if (island != null) island.invalidate();
        }
    }

    public static void send(Context c, String a, int extraI, String style) {
        try {
            Intent i = new Intent(c, FloatBall.class);
            i.putExtra("a", a);
            i.putExtra("i", extraI);
            if (style != null) i.putExtra("style", style);
            c.startService(i);
        } catch (Throwable ignored) { }
    }

    /* ---------- 播放列表 ---------- */
    private void readList() {
        list.clear();
        titles.clear();
        try {
            SharedPreferences p = getSharedPreferences("toolbox", MODE_PRIVATE);
            JSONArray a = new JSONArray(p.getString("island_music", "[]"));
            JSONArray t = new JSONArray(p.getString("island_titles", "[]"));
            for (int k = 0; k < a.length(); k++) {
                String u = a.optString(k, "");
                if (u.length() > 0) {
                    list.add(u);
                    titles.add(t.optString(k, ""));
                }
            }
        } catch (Throwable ignored) { }
        idx = 0;
    }

    public void setPlaylist(ArrayList<String> uris) {
        list.clear();
        list.addAll(uris);
        try {
            JSONArray a = new JSONArray();
            for (int k = 0; k < uris.size(); k++) a.put(uris.get(k));
            getSharedPreferences("toolbox", MODE_PRIVATE).edit()
                    .putString("island_music", a.toString()).apply();
        } catch (Throwable ignored) { }
        try {
            JSONArray t = new JSONArray(getSharedPreferences("toolbox", MODE_PRIVATE)
                    .getString("island_titles", "[]"));
            titles.clear();
            for (int k = 0; k < list.size(); k++) titles.add(t.optString(k, ""));
        } catch (Throwable ignored) { }
        idx = 0;
        if (!list.isEmpty()) playIdx(0);
    }

    public void playIdx(int k) {
        if (list.isEmpty()) { toast("还没选歌"); return; }
        idx = Math.max(0, Math.min(list.size() - 1, k));
        try {
            if (mp != null) { try { mp.stop(); } catch (Throwable ignored) { } mp.release(); mp = null; }
            dropViz();
            mp = new MediaPlayer();
            String u = list.get(idx);
            if (u.startsWith("content://")) mp.setDataSource(this, Uri.parse(u));
            else mp.setDataSource(u);
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override public void onPrepared(MediaPlayer m) {
                    m.start();
                    hookViz();
                    amp = 0.8f;
                }
            });
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer m) { next(); }
            });
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override public boolean onError(MediaPlayer m, int w, int e) {
                    toast("这首放不了，换个格式试试");
                    return true;
                }
            });
            mp.prepareAsync();
            title = (idx < titles.size() && titles.get(idx) != null && titles.get(idx).length() > 0)
                    ? titles.get(idx) : pretty(u);
            if (island != null) island.invalidate();
        } catch (Throwable t) {
            toast("放不了这首歌");
        }
    }

    private String pretty(String u) {
        try {
            String s = u;
            int q = s.lastIndexOf('/');
            if (q >= 0) s = s.substring(q + 1);
            int d = s.lastIndexOf('.');
            if (d > 0) s = s.substring(0, d);
            return s.length() > 22 ? s.substring(0, 22) + "…" : s;
        } catch (Throwable t) { return "未命名"; }
    }

    public void toggle() {
        try {
            if (mp == null) { playIdx(idx); return; }
            if (mp.isPlaying()) { mp.pause(); amp = 0; }
            else { mp.start(); amp = 0.6f; }
            if (island != null) island.invalidate();
        } catch (Throwable ignored) { }
    }

    public void next() { if (!list.isEmpty()) playIdx((idx + 1) % list.size()); }
    public void prev() { if (!list.isEmpty()) playIdx((idx - 1 + list.size()) % list.size()); }

    /** 一次性关掉：把悬浮窗从屏幕上摘掉、停播放、撤通知、停服务。 */
    public void shutdown() {
        try { ui.removeCallbacks(ticker); } catch (Throwable ignored) { }
        stopAll();
        try { if (wm != null && view != null) wm.removeViewImmediate(view); } catch (Throwable ignored) { }
        view = null;
        island = null;
        try { stopForeground(true); } catch (Throwable ignored) { }
        try {
            android.app.NotificationManager nm = (android.app.NotificationManager)
                    getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.cancelAll();
        } catch (Throwable ignored) { }
        inst = null;
        stopSelf();
    }

    public void stopAll() {
        try { if (mp != null) { mp.stop(); mp.release(); } } catch (Throwable ignored) { }
        mp = null;
        dropViz();
        amp = 0;
        if (island != null) island.invalidate();
    }

    public boolean isPlaying() {
        try { return mp != null && mp.isPlaying(); } catch (Throwable t) { return false; }
    }

    public int posSec() { try { return mp == null ? 0 : mp.getCurrentPosition() / 1000; } catch (Throwable t) { return 0; } }
    public int durSec() { try { return mp == null ? 0 : mp.getDuration() / 1000; } catch (Throwable t) { return 0; } }

    public String statusJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("ok", 1);
            o.put("on", view != null);
            o.put("playing", isPlaying());
            o.put("title", title);
            o.put("pos", posSec());
            o.put("dur", durSec());
            o.put("n", list.size());
            o.put("i", idx);
            o.put("sens", sens);
            o.put("style", style);
            return o.toString();
        } catch (Throwable t) { return "{\"ok\":0}"; }
    }

    /* ---------- 真波形：有录音权限就走它 ---------- */
    private void hookViz() {
        try {
            if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != 0) return;
            if (mp == null) return;
            viz = new Visualizer(mp.getAudioSessionId());
            viz.setCaptureSize(Visualizer.getCaptureSizeRange()[0]);
            viz.setDataCaptureListener(new Visualizer.OnDataCaptureListener() {
                @Override public void onWaveFormDataCapture(Visualizer v, byte[] bytes, int rate) {
                    if (bytes == null) return;
                    int n = Math.min(36, bytes.length);
                    int[] w = new int[36];
                    int peak = 0;
                    for (int k = 0; k < n; k++) {
                        int val = Math.abs((int) bytes[k] - 128);
                        w[k] = val;
                        if (val > peak) peak = val;
                    }
                    wave = w;
                    amp = Math.min(1f, peak / 64f);
                }
                @Override public void onFftDataCapture(Visualizer v, byte[] bytes, int rate) { }
            }, Visualizer.getMaxCaptureRate() / 2, true, false);
            viz.setEnabled(true);
        } catch (Throwable t) { viz = null; }
    }

    private void dropViz() {
        try { if (viz != null) { viz.setEnabled(false); viz.release(); } } catch (Throwable ignored) { }
        viz = null;
        wave = new int[0];
    }

    /* ---------- 视图 ---------- */
    private View buildView() {
        island = new IslandView();
        return island;
    }

    private float dp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private class IslandView extends View {
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final Path pth = new Path();
        private float downX, downY;
        private long downAt;
        private boolean moved;
        private int ox, oy;

        IslandView() {
            super(FloatBall.this);
            setLayerType(LAYER_TYPE_SOFTWARE, null);
            txt.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            txt.setColor(Color.WHITE);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(dp(1.4f));
        }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            float rad = h / 2f;
            if (rad <= 0) return;
            r.set(1, 1, w - 1, h - 1);

            bg.setStyle(Paint.Style.FILL);
            bg.setShader(null);
            bg.setColor(mode.equals("island") ? 0xF20A0A12 : 0xF26B4BFF);
            bg.setShadowLayer(dp(10), 0, dp(2), 0x55000000);
            c.drawRoundRect(r, rad, rad, bg);

            line.setShader(new LinearGradient(0, 0, w, h,
                    new int[]{0xFF9A6BFF, 0xFF37E6FF, 0xFFFF6BD6, 0xFF9A6BFF},
                    null, Shader.TileMode.CLAMP));
            c.drawRoundRect(r, rad, rad, line);

            if (!mode.equals("island")) {
                txt.setTextSize(dp(13));
                txt.setTextAlign(Paint.Align.CENTER);
                c.drawText(name, w / 2f, h / 2f + dp(4.5f), txt);
                txt.setTextAlign(Paint.Align.LEFT);
                return;
            }

            boolean play = isPlaying();
            txt.setTextSize(dp(15));
            txt.setColor(0xFF9A6BFF);
            c.drawText(play ? "♪" : "·", dp(13), h / 2f + dp(5), txt);
            txt.setColor(Color.WHITE);

            if (!expanded) {
                txt.setTextSize(dp(12.5f));
                String t = title.length() == 0 ? "灵动岛 · 点开听歌" : title;
                c.drawText(cut(t, w - dp(96)), dp(30), h / 2f + dp(4.4f), txt);
                txt.setTextSize(dp(10.5f));
                txt.setColor(0xFFB9C6DA);
                c.drawText(play ? time(posSec()) : "待机", w - dp(52), h / 2f + dp(3.6f), txt);
                txt.setColor(Color.WHITE);
                return;
            }

            txt.setTextSize(dp(13.5f));
            c.drawText(cut(title.length() == 0 ? "还没放歌，点 ▶ 选几首" : title, w - dp(150)), dp(16), dp(26), txt);

            txt.setTextSize(dp(10));
            txt.setColor(0xFF8FE9FF);
            c.drawText(styleName() + " · 灵敏度 " + sens, dp(16), dp(42), txt);
            txt.setColor(Color.WHITE);

            float cy = h - dp(26), cx3 = w - dp(26), cx2 = w - dp(72), cx1 = w - dp(118);
            drawCtrl(c, cx1, cy, "‹‹", 0x33FFFFFF);
            drawCtrl(c, cx2, cy, play ? "❚❚" : "▶", 0xFF7A5CFF);
            drawCtrl(c, cx3, cy, "››", 0x33FFFFFF);

            int d = Math.max(1, durSec());
            float prog = Math.min(1f, posSec() / (float) d);
            Paint pr = new Paint(Paint.ANTI_ALIAS_FLAG);
            pr.setColor(0x33FFFFFF);
            c.drawRoundRect(new RectF(dp(16), h - dp(14), w - dp(150), h - dp(11)), dp(2), dp(2), pr);
            pr.setShader(new LinearGradient(dp(16), 0, w - dp(150), 0,
                    new int[]{0xFF9A6BFF, 0xFF37E6FF}, null, Shader.TileMode.CLAMP));
            c.drawRoundRect(new RectF(dp(16), h - dp(14), dp(16) + (w - dp(166)) * prog, h - dp(11)), dp(2), dp(2), pr);

            float bx = dp(16), bw = w - dp(150), by = h - dp(40), bh = dp(20);
            int n = 32;
            float step = bw / n;
            for (int k = 0; k < n; k++) {
                float a;
                if (wave.length > k) a = Math.min(1f, wave[k] / 48f);
                else a = amp * (0.35f + 0.65f * Math.abs((float) Math.sin(phase * 1.6f + k * 0.55f)));
                a = Math.max(0.06f, a * (sens / 60f));
                float hh = bh * Math.min(1f, a);
                if ("dots".equals(style)) {
                    bar.setShader(null);
                    bar.setStyle(Paint.Style.FILL);
                    bar.setColor(0xFF9A6BFF);
                    c.drawCircle(bx + k * step + step / 2, by + bh - hh, dp(1.6f) + hh * 0.1f, bar);
                } else {
                    pth.reset();
                    float x1 = bx + k * step + step * 0.22f;
                    float x2 = bx + k * step + step * 0.78f;
                    pth.moveTo(x1, by + bh);
                    pth.lineTo(x1, by + bh - hh);
                    if ("wave".equals(style)) pth.lineTo(x2, by + bh - hh * 0.55f);
                    else pth.lineTo(x2, by + bh - hh);
                    pth.lineTo(x2, by + bh);
                    pth.close();
                    bar.setShader(new LinearGradient(0, by, 0, by + bh,
                            new int[]{0xFF37E6FF, 0xFF9A6BFF, 0xFFFF6BD6}, null, Shader.TileMode.CLAMP));
                    bar.setStyle(Paint.Style.FILL);
                    c.drawPath(pth, bar);
                }
            }
        }

        private String styleName() {
            if ("wave".equals(style)) return "波浪线条";
            if ("dots".equals(style)) return "点阵线条";
            return "激光线条";
        }

        private void drawCtrl(Canvas c, float x, float y, String s, int col) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(col);
            c.drawCircle(x, y, dp(15), p);
            Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
            t.setColor(Color.WHITE);
            t.setTextSize(dp(11));
            t.setTextAlign(Paint.Align.CENTER);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            c.drawText(s, x, y + dp(4), t);
        }

        private String cut(String s, float maxW) {
            String o = s;
            while (o.length() > 3 && txt.measureText(o) > maxW) o = o.substring(0, o.length() - 2);
            return o;
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX();
                    downY = e.getRawY();
                    ox = lp.x;
                    oy = lp.y;
                    downAt = System.currentTimeMillis();
                    moved = false;
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                    if (Math.abs(dx) > 10 || Math.abs(dy) > 10) moved = true;
                    if (moved) {
                        lp.x = (int) (ox + dx);
                        lp.y = (int) (oy + dy);
                        try { wm.updateViewLayout(view, lp); } catch (Throwable ignored) { }
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP: {
                    long held = System.currentTimeMillis() - downAt;
                    if (moved) return true;
                    if (held > 620) { talk(); return true; }
                    if (!expanded) { expand(true); return true; }
                    float x = e.getX(), y = e.getY();
                    float cy = getHeight() - dp(26);
                    if (y > cy - dp(22) && y < cy + dp(22)) {
                        if (x > getWidth() - dp(44)) { next(); return true; }
                        if (x > getWidth() - dp(90)) { toggle(); return true; }
                        if (x > getWidth() - dp(136)) { prev(); return true; }
                    }
                    expand(false);
                    return true;
                }
            }
            return true;
        }
    }

    /** 展开 / 收起：宽高一起换，位置保持顶部居中 */
    private void expand(boolean on) {
        expanded = on;
        try {
            lp.width = (int) dp(on ? 380 : 232);
            lp.height = (int) dp(on ? 118 : 40);
            wm.updateViewLayout(view, lp);
            if (island != null) island.invalidate();
        } catch (Throwable ignored) { }
    }

    private void toast(String s) {
        try { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) { }
    }

    /** 进前台：26 以上建低优先级通知，34 以上带 specialUse + 媒体播放类型。全程 catch。 */
    private void goForeground() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            Notification n;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel("cosine_float", "灵动岛",
                        NotificationManager.IMPORTANCE_MIN);
                ch.setShowBadge(false);
                ch.setSound(null, null);
                ch.enableVibration(false);
                nm.createNotificationChannel(ch);
                n = new Notification.Builder(this, "cosine_float")
                        .setContentTitle("Cosine 灵动岛在运行")
                        .setContentText("点开听歌，长按说话")
                        .setSmallIcon(android.R.drawable.ic_menu_edit)
                        .setOngoing(true).setShowWhen(false).build();
            } else {
                n = new Notification.Builder(this)
                        .setContentTitle("Cosine 灵动岛在运行")
                        .setSmallIcon(android.R.drawable.ic_menu_edit)
                        .setOngoing(true).build();
            }
            if (Build.VERSION.SDK_INT >= 34) {
                int type = android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                        | android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK;
                startForeground(7301, n, type);
            } else {
                startForeground(7301, n);
            }
        } catch (Throwable t) {
            try { startForeground(7301, new Notification()); } catch (Throwable ignored) { }
        }
    }

    private void open() {
        try {
            Intent i = new Intent(this, ToolboxActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable ignored) { }
    }

    private void talk() {
        try {
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN");
            i.putExtra(RecognizerIntent.EXTRA_PROMPT, "说一句，我记下来");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            toast("这台手机没有语音识别");
        }
    }

    private String time(int sec) {
        int m = sec / 60, s = sec % 60;
        return (m < 10 ? "0" : "") + m + ":" + (s < 10 ? "0" : "") + s;
    }

    private void log(String act) {
        try {
            java.io.File d = new java.io.File(new java.io.File(getFilesDir(), "Cosine"), "工具箱");
            Store.ensure(d);
            java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(d, "工具箱记录.txt"), true);
            String t = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA)
                    .format(new java.util.Date());
            o.write((t + "  " + act + "\n").getBytes("UTF-8"));
            o.close();
        } catch (Throwable ignored) { }
    }

    @Override public void onDestroy() {
        inst = null;
        try { ui.removeCallbacks(ticker); } catch (Throwable ignored) { }
        try { stopAll(); } catch (Throwable ignored) { }
        try { if (wm != null && view != null) wm.removeView(view); } catch (Throwable ignored) { }
        view = null;
        island = null;
        super.onDestroy();
    }
}
