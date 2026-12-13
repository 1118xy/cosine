package top.cosine.editor;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 像电脑窗口一样的小窗口浏览器。
 *
 * 从「选择游戏网址」点确定后进这里：网页装在一个能拖动的窗口里，
 * 标题栏按住能拖着走，右下角能拉着改大小，按钮能放大、缩小、最大化、关掉、后退、刷新。
 *
 * 为什么用单独的 Activity：安卓里网页要在自己的窗口里缩放/拖动，
 * 最干净的做法是给它一层自己的壳，不去动主浏览器那一堆结构。
 */
public class GameWindowActivity extends Activity {

    public static final String EXTRA_URL = "url";
    public static final String EXTRA_TITLE = "title";

    private FrameLayout root;
    private LinearLayout win;
    private WebView web;
    private TextView addr;

    private int winW, winH;
    private float dx, dy;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        String url = getIntent().getStringExtra(EXTRA_URL);
        String title = getIntent().getStringExtra(EXTRA_TITLE);
        if (title == null || title.length() == 0) title = "游戏窗口";

        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        winW = (int) (sw * 0.94f);
        winH = (int) (sh * 0.74f);

        root = new FrameLayout(this);
        root.setBackgroundColor(0x99000000);
        win = Ui.column(this);
        win.setBackground(Ui.roundRect(0xFF0F1420, 16, 0xFF2A3346, this));

        // 标题栏（按住可拖）
        LinearLayout bar = Ui.row(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        bar.setBackground(Ui.roundRect(0xFF181F2C, 16, 0xFF2A3346, this));
        TextView t = Ui.text(this, "◱ " + title, 12, 0xFFD6DDEA, true);
        bar.addView(t, Ui.lp(0, -2, 1));
        bar.addView(btn("－", new View.OnClickListener() {
            @Override public void onClick(View v) { resize(0.85f); }
        }));
        bar.addView(btn("＋", new View.OnClickListener() {
            @Override public void onClick(View v) { resize(1.15f); }
        }));
        bar.addView(btn("▣", new View.OnClickListener() {
            @Override public void onClick(View v) { maxRestore(); }
        }));
        bar.addView(btn("✕", new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        }));
        bar.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        dx = e.getRawX() - win.getX();
                        dy = e.getRawY() - win.getY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        win.setX(e.getRawX() - dx);
                        win.setY(e.getRawY() - dy);
                        return true;
                }
                return false;
            }
        });
        win.addView(bar, Ui.lp(-1, -2));

        // 地址栏
        LinearLayout tools = Ui.row(this);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        tools.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4));
        addr = Ui.text(this, url == null ? "" : url, 10, 0xFF8C94A6, false);
        addr.setSingleLine(true);
        tools.addView(addr, Ui.lp(0, -2, 1));
        tools.addView(btn("↺", new View.OnClickListener() {
            @Override public void onClick(View v) { try { web.reload(); } catch (Throwable ignored) { } }
        }));
        win.addView(tools, Ui.lp(-1, -2));

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient());
        web.setBackgroundColor(0xFF0F1420);
        if (url != null) web.loadUrl(url);
        win.addView(web, Ui.lp(-1, 0, 1f));

        // 右下角拉手：拖着改大小
        TextView grip = Ui.text(this, "◢", 14, 0xFF7E8798, false);
        grip.setGravity(Gravity.CENTER);
        grip.setOnTouchListener(new View.OnTouchListener() {
            float sx, sy;
            int w0, h0;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getRawX(); sy = e.getRawY();
                        w0 = win.getWidth(); h0 = win.getHeight();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int w = (int) Math.max(Ui.dp(GameWindowActivity.this, 220), w0 + (e.getRawX() - sx));
                        int h = (int) Math.max(Ui.dp(GameWindowActivity.this, 260), h0 + (e.getRawY() - sy));
                        winW = w; winH = h;
                        win.setLayoutParams(frameParams());
                        return true;
                }
                return false;
            }
        });
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(
                Ui.dp(this, 26), Ui.dp(this, 26), Gravity.NO_GRAVITY);
        root.addView(grip, glp);
        root.addView(win, frameParams());
        setContentView(root);

        // 拉手跟着窗口右下角走
        win.post(new Runnable() {
            @Override public void run() { syncGrip(); }
        });
        win.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b2, int ol, int ot, int or, int ob) {
                syncGrip();
            }
        });
    }

    private TextView btn(String s, View.OnClickListener c) {
        TextView t = Ui.text(this, s, 15, 0xFFCFD6E4, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(this, 9), Ui.dp(this, 2), Ui.dp(this, 9), Ui.dp(this, 2));
        t.setOnClickListener(c);
        return t;
    }

    private void syncGrip() {
        try {
            View grip = root.getChildAt(0);
            grip.setX(win.getX() + win.getWidth() - Ui.dp(this, 26));
            grip.setY(win.getY() + win.getHeight() - Ui.dp(this, 26));
        } catch (Throwable ignored) { }
    }

    private FrameLayout.LayoutParams frameParams() {
        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(winW, winH);
        lp.leftMargin = Math.max(0, (sw - winW) / 2);
        lp.topMargin = Math.max(Ui.dp(this, 40), (sh - winH) / 2);
        return lp;
    }

    private void resize(float f) {
        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        winW = (int) Math.max(Ui.dp(this, 220), Math.min(sw, winW * f));
        winH = (int) Math.max(Ui.dp(this, 260), Math.min(sh - Ui.dp(this, 40), winH * f));
        win.setLayoutParams(frameParams());
        syncGrip();
    }

    private boolean big = false;
    private int oldW, oldH;

    private void maxRestore() {
        if (!big) {
            oldW = winW; oldH = winH;
            winW = getResources().getDisplayMetrics().widthPixels;
            winH = getResources().getDisplayMetrics().heightPixels;
            big = true;
        } else {
            winW = oldW; winH = oldH;
            big = false;
        }
        win.setLayoutParams(frameParams());
        syncGrip();
    }

    @Override public void onBackPressed() {
        if (web != null && web.canGoBack()) { web.goBack(); return; }
        super.onBackPressed();
    }

    @Override protected void onDestroy() {
        try {
            if (web != null) { web.loadUrl("about:blank"); web.destroy(); web = null; }
        } catch (Throwable ignored) { }
        super.onDestroy();
    }

    public static void open(Activity from, String url, String title) {
        Intent i = new Intent(from, GameWindowActivity.class);
        i.putExtra(EXTRA_URL, url);
        i.putExtra(EXTRA_TITLE, title);
        from.startActivity(i);
    }
}