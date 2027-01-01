package top.cosine.editor;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.speech.RecognizerIntent;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/**
 * 悬浮窗（手写稿第 7、8 页）：紫色页里配好大小 / 颜色 / 形状 / 功能 / 名字，
 * 点一下回到工具箱，长按变麦克风直接说话。
 */
public class FloatBall extends Service {

    private WindowManager wm;
    private TextView ball;
    private WindowManager.LayoutParams lp;
    private String name = "cosine";
    private int size = 56;
    private String color = "#6B4BFF";
    private String shape = "圆";
    private boolean micOn = true;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        // 关键：startForegroundService() 之后必须在 5 秒内 startForeground()，
        // 否则安卓 12 以上直接抛 ForegroundServiceDidNotStartInTimeException（闪退）。
        // 所以这里第一件事就是进前台，任何其它活儿都排在后面。
        goForeground();
        if (ball != null) return START_STICKY;
        try {
            JSONObject o = new JSONObject(getSharedPreferences("toolbox", MODE_PRIVATE)
                    .getString("float", "{}"));
            name = o.optString("name", "cosine");
            size = o.optInt("size", 56);
            color = o.optString("color", "#6B4BFF");
            shape = o.optString("shape", "ball");
            JSONArray fa = o.optJSONArray("fn");
            if (fa != null) {
                boolean hasMic = false;
                for (int i = 0; i < fa.length(); i++) if ("麦克风".equals(fa.optString(i))) hasMic = true;
                micOn = hasMic;
            }
            micOn = true;

            wm = (WindowManager) getSystemService(WINDOW_SERVICE);
            ball = new TextView(this);
            ball.setText(name);
            ball.setTextColor(Color.WHITE);
            ball.setGravity(Gravity.CENTER);
            ball.setTextSize(TypedValue.COMPLEX_UNIT_SP, Math.max(10, size / 4));
            ball.setTypeface(ball.getTypeface(), android.graphics.Typeface.BOLD);
            int px = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, size, getResources().getDisplayMetrics());
            GradientDrawable g = new GradientDrawable();
            if ("square".equals(shape) || "方".equals(shape) || "方块".equals(shape)) g.setCornerRadius(px / 6f);
            else if ("pill".equals(shape) || "圆角方".equals(shape) || "胶囊".equals(shape)) g.setCornerRadius(px / 2.2f);
            else g.setShape(GradientDrawable.OVAL);
            try { g.setColor(Color.parseColor(color)); } catch (Exception e) { g.setColor(0xFF6B4BFF); }
            ball.setBackground(g);
            ball.setAlpha(0.92f);
            ball.setElevation(8);

            lp = new WindowManager.LayoutParams(px, px,
                    Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                            : WindowManager.LayoutParams.TYPE_PHONE,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    android.graphics.PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.x = 24;
            lp.y = 320;
            wm.addView(ball, lp);

            ball.setOnTouchListener(new View.OnTouchListener() {
                float dx, dy;
                int ox, oy;
                long down, lastTap;
                boolean moved;

                @Override public boolean onTouch(View v, MotionEvent e) {
                    switch (e.getAction()) {
                        case MotionEvent.ACTION_DOWN:
                            dx = e.getRawX(); dy = e.getRawY();
                            ox = lp.x; oy = lp.y;
                            down = System.currentTimeMillis();
                            moved = false;
                            return true;
                        case MotionEvent.ACTION_MOVE:
                            int nx = (int) (ox + e.getRawX() - dx);
                            int ny = (int) (oy + e.getRawY() - dy);
                            if (Math.abs(nx - ox) > 8 || Math.abs(ny - oy) > 8) moved = true;
                            lp.x = nx; lp.y = ny;
                            try { wm.updateViewLayout(ball, lp); } catch (Throwable ignored) { }
                            return true;
                        case MotionEvent.ACTION_UP:
                            long held = System.currentTimeMillis() - down;
                            if (!moved) {
                                if (held > 550 && micOn) { talk(); return true; }
                                long t = System.currentTimeMillis();
                                if (t - lastTap < 320) talk();
                                else open();
                                lastTap = t;
                            }
                            return true;
                    }
                    return false;
                }
            });
            log("悬浮窗已出现");
        } catch (Throwable t) {
            Toast.makeText(this, "悬浮窗需要『显示在其他应用上层』权限", Toast.LENGTH_LONG).show();
            stopSelf();
        }
        return START_STICKY;
    }

    /** 进前台：26 以上建低优先级通知，34 以上还要带 specialUse 类型。全程 catch，绝不因为通知失败闪退。 */
    private void goForeground() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            Notification n;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel("cosine_float", "悬浮窗",
                        NotificationManager.IMPORTANCE_MIN);
                ch.setShowBadge(false);
                ch.setSound(null, null);
                ch.enableVibration(false);
                nm.createNotificationChannel(ch);
                n = new Notification.Builder(this, "cosine_float")
                        .setContentTitle("Cosine 悬浮窗在运行")
                        .setContentText("点一下回工具箱，长按说话")
                        .setSmallIcon(android.R.drawable.ic_menu_edit)
                        .setOngoing(true).setShowWhen(false).build();
            } else {
                n = new Notification.Builder(this)
                        .setContentTitle("Cosine 悬浮窗在运行")
                        .setSmallIcon(android.R.drawable.ic_menu_edit)
                        .setOngoing(true).build();
            }
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(7301, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(7301, n);
            }
        } catch (Throwable t) {
            // 极端情况（通知被系统禁用等）也要兜一下：再试一次普通 startForeground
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
            Toast.makeText(this, "这台手机没有语音识别", Toast.LENGTH_SHORT).show();
        }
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
        try { if (wm != null && ball != null) wm.removeView(ball); } catch (Throwable ignored) { }
        ball = null;
        super.onDestroy();
    }
}
