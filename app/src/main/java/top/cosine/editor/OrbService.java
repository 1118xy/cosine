package top.cosine.editor;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import java.util.ArrayList;

/**
 * 高难版的语音圆钮：屏幕下方浮一个圆，点一下说话，说完按意思跳页面。
 *
 * 只用 SYSTEM_ALERT_WINDOW 悬浮窗 + 系统语音识别，不需要无障碍，也不需要 root。
 * 圆可以按住拖着走，松手会吸附到左右边。
 */
public class OrbService extends Service {

    private WindowManager wm;
    private View orb;
    private WindowManager.LayoutParams lp;
    private SpeechRecognizer sr;
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean busy;

    public static void show(Context c) {
        try {
            c.startService(new Intent(c, OrbService.class));
        } catch (Throwable ignored) { }
    }

    public static void hide(Context c) {
        try {
            c.stopService(new Intent(c, OrbService.class));
        } catch (Throwable ignored) { }
    }

    public static boolean canDraw(Context c) {
        if (Build.VERSION.SDK_INT < 23) return true;
        try {
            return android.provider.Settings.canDrawOverlays(c);
        } catch (Throwable t) {
            return false;
        }
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (orb == null) build();
        return START_STICKY;
    }

    private void build() {
        try {
            wm = (WindowManager) getSystemService(WINDOW_SERVICE);
            orb = circle();
            int type = Build.VERSION.SDK_INT >= 26
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_PHONE;
            lp = new WindowManager.LayoutParams(
                    Ui.dp(this, 52), Ui.dp(this, 52), type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.BOTTOM | Gravity.END;
            lp.x = Ui.dp(this, 16);
            lp.y = Ui.dp(this, 120);
            wm.addView(orb, lp);
            drag();
        } catch (Throwable t) {
            stopSelf();
        }
    }

    private View circle() {
        TextView v = Ui.text(this, "🎙", 22, 0xFFFFFFFF, false);
        v.setGravity(Gravity.CENTER);
        v.setBackground(Ui.circle(Ui.ACCENT, this));
        return v;
    }

    private void drag() {
        orb.setOnTouchListener(new View.OnTouchListener() {
            float dx, dy;
            int sx, sy;
            boolean moved;

            @Override public boolean onTouch(View view, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        dx = e.getRawX();
                        dy = e.getRawY();
                        sx = lp.x;
                        sy = lp.y;
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float mx = dx - e.getRawX();
                        float my = dy - e.getRawY();
                        if (Math.abs(mx) > Ui.dp(OrbService.this, 4) || Math.abs(my) > Ui.dp(OrbService.this, 4))
                            moved = true;
                        lp.x = (int) (sx + mx);
                        lp.y = (int) (sy + my);
                        try { wm.updateViewLayout(orb, lp); } catch (Throwable ignored) { }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) talk();
                        return true;
                }
                return false;
            }
        });
    }

    private void say(final String s) {
        h.post(new Runnable() {
            @Override public void run() {
                android.widget.Toast.makeText(OrbService.this, s, android.widget.Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void talk() {
        if (busy) {
            try { sr.cancel(); } catch (Throwable ignored) { }
            busy = false;
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            say("这台设备没有语音识别，装一个「语音服务」再用");
            return;
        }
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            say("先回 cosine 设置里给麦克风权限");
            return;
        }
        try {
            if (sr == null) {
                sr = SpeechRecognizer.createSpeechRecognizer(this);
                sr.setRecognitionListener(new RecognitionListener() {
                    @Override public void onReadyForSpeech(Bundle b) { setIcon("🔴"); }
                    @Override public void onBeginningOfSpeech() { }
                    @Override public void onRmsChanged(float v) { }
                    @Override public void onBufferReceived(byte[] b) { }
                    @Override public void onEndOfSpeech() { setIcon("🎙"); }
                    @Override public void onError(int code) {
                        busy = false;
                        setIcon("🎙");
                        say(code == 7 ? "没听清，再说一次" : "识别失败（" + code + "）");
                    }
                    @Override public void onResults(Bundle b) {
                        busy = false;
                        setIcon("🎙");
                        ArrayList<String> list = b == null ? null
                                : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        if (list == null || list.isEmpty()) { say("没听清"); return; }
                        route(list.get(0));
                    }
                    @Override public void onPartialResults(Bundle b) { }
                    @Override public void onEvent(int t, Bundle b) { }
                });
            }
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN");
            i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
            busy = true;
            sr.startListening(i);
            say("说吧，比如「打开设置」「打开音乐」「新建工程」");
        } catch (Throwable t) {
            busy = false;
            say("语音起不来：" + t.getMessage());
        }
    }

    private void setIcon(final String s) {
        h.post(new Runnable() {
            @Override public void run() {
                if (orb instanceof TextView) ((TextView) orb).setText(s);
            }
        });
    }

    /** 按说出来的话找功能。找不到就问一句，不瞎猜。 */
    private void route(String raw) {
        String t = raw.replace(" ", "");
        try {
            if (hit(t, "设置")) { open(MainActivity.class, "open_settings"); return; }
            if (hit(t, "音乐", "播放器", "听歌")) {
                Intent i = new Intent(this, MusicDemoActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                i.putExtra(MusicDemoActivity.EXTRA_VER, "v1");
                startActivity(i);
                say("好，打开了");
                return;
            }
            if (hit(t, "模板")) { open(TplActivity.class, null); return; }
            if (hit(t, "代码", "助手", "编程")) { open(DevActivity.class, null); return; }
            if (hit(t, "新建", "新工程", "做应用")) { open(StudioActivity.class, null); return; }
            if (hit(t, "工程", "项目", "主页")) { open(MainActivity.class, null); return; }
            if (hit(t, "崩溃", "报错", "闪退")) { open(CrashActivity.class, null); return; }
            say("没找到「" + raw + "」对应的功能，换个说法试试");
        } catch (Throwable e) {
            say("打不开：" + e.getMessage());
        }
    }

    private boolean hit(String t, String... keys) {
        for (String k : keys) if (t.contains(k)) return true;
        return false;
    }

    private void open(Class<?> c, String action) {
        Intent i = new Intent(this, c);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (action != null) i.setAction(action);
        startActivity(i);
        say("好，打开了");
    }

    @Override public void onDestroy() {
        super.onDestroy();
        try { if (sr != null) sr.destroy(); } catch (Throwable ignored) { }
        sr = null;
        try { if (orb != null && wm != null) wm.removeView(orb); } catch (Throwable ignored) { }
        orb = null;
    }
}