package top.cosine.editor;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 整机投屏：电视和电脑上实时看手机画面。
 *
 * 用法是三步：点开始 → 系统弹窗点「开始录制」→ 电视/电脑浏览器打开给出的地址。
 * 抓屏是系统级镜像（MediaProjection），所以整个 App、桌面、别的应用都能看到，
 * 不是只投某一个网页。画面只走局域网，关掉这个页面或点停止就断。
 */
public class CastActivity extends Activity {

    private static final int REQ = 0x51;
    private LinearLayout page, urlBox;
    private TextView status, urlText, frames;
    private Button startBtn, stopBtn, copyBtn;
    private final Handler h = new Handler(Looper.getMainLooper());
    private Runnable tick;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);
        page = Ui.column(this);
        page.setPadding(Ui.dp(this, 20), Ui.dp(this, 22), Ui.dp(this, 20), Ui.dp(this, 24));
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(page);
        setContentView(sv);
        render();
    }

    private void render() {
        page.removeAllViews();

        LinearLayout head = Ui.row(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = Ui.text(this, "‹", 26, Ui.TEXT, false);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        head.addView(back);
        head.addView(Ui.title(this, "投屏到电视 / 电脑"), Ui.lp(0, -2, 1));
        page.addView(head);
        page.addView(Ui.space(this, 0, Ui.dp(this, 10)));

        LinearLayout card = Ui.column(this);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
        card.setBackground(Ui.roundRect(Ui.SURFACE2, 14, Ui.STROKE, this));
        card.addView(Ui.text(this, "会投出整个手机的实时画面，不只是 cosine。", 13, Ui.TEXT, true));
        card.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        card.addView(Ui.text(this,
                "1. 点下面的「开始投屏」，系统会弹出录屏确认，选「开始录制」；\n"
                + "2. 电视端：打开电视自带的浏览器；电脑端：打开任意浏览器；\n"
                + "3. 输入下面给出的地址（同一个 Wi-Fi），就能看到实时画面。\n\n"
                + "画面只在局域网里走，不上传任何服务器；点「停止投屏」立刻断开。",
                12, Ui.TEXT2, false));
        page.addView(card);
        page.addView(Ui.space(this, 0, Ui.dp(this, 12)));

        status = Ui.text(this, CastService.alive() ? "正在投屏" : "未开始", 12,
                CastService.alive() ? 0xFF1F9D63 : Ui.TEXT3, false);
        page.addView(status);
        page.addView(Ui.space(this, 0, Ui.dp(this, 8)));

        urlBox = Ui.column(this);
        urlBox.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        urlBox.setBackground(Ui.roundRect(0xFF0E1520, 14, 0xFF223044, this));
        urlText = Ui.text(this, CastService.alive() ? CastService.url() : "开始后会显示地址", 15, 0xFF9FE6C0, true);
        urlBox.addView(urlText);
        frames = Ui.text(this, "", 10, 0xFF7C8AA0, false);
        frames.setPadding(0, Ui.dp(this, 6), 0, 0);
        urlBox.addView(frames);
        page.addView(urlBox);
        page.addView(Ui.space(this, 0, Ui.dp(this, 10)));

        copyBtn = Ui.button(this, "复制地址", false);
        copyBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String u = CastService.url();
                if (u == null || u.length() == 0) { toast("先开始投屏"); return; }
                try {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("cosine 投屏地址", u));
                    toast("地址已复制，发到电视/电脑上打开");
                } catch (Throwable t) { toast("复制失败"); }
            }
        });
        page.addView(copyBtn, Ui.lp(-1, -2));
        page.addView(Ui.space(this, 0, Ui.dp(this, 8)));

        startBtn = Ui.button(this, "开始投屏", true);
        startBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { ask(); }
        });
        page.addView(startBtn, Ui.lp(-1, -2));
        page.addView(Ui.space(this, 0, Ui.dp(this, 8)));

        stopBtn = Ui.button(this, "停止投屏", false);
        stopBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try { startService(new Intent(CastActivity.this, CastService.class).setAction(CastService.ACTION_STOP)); }
                catch (Throwable ignored) { }
                h.postDelayed(new Runnable() { @Override public void run() { render(); } }, 400);
            }
        });
        page.addView(stopBtn, Ui.lp(-1, -2));

        page.addView(Ui.space(this, 0, Ui.dp(this, 14)));
        page.addView(Ui.text(this,
                "提示：电视和手机要在同一个路由器下；如果电视浏览器不支持连续画面，"
                + "页面会自动切成每 0.25 秒一张的刷新模式。",
                11, Ui.TEXT3, false));

        startBtn.setEnabled(!CastService.alive());
        startBtn.setAlpha(CastService.alive() ? 0.5f : 1f);
        stopBtn.setEnabled(CastService.alive());
        stopBtn.setAlpha(CastService.alive() ? 1f : 0.5f);
        tick();
    }

    private void ask() {
        try {
            MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            startActivityForResult(mpm.createScreenCaptureIntent(), REQ);
        } catch (Throwable t) {
            toast("这台手机不支持投屏：" + t.getMessage());
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ) return;
        if (res != RESULT_OK || data == null) {
            toast("没有拿到录屏权限，投屏取消");
            return;
        }
        Intent it = new Intent(this, CastService.class)
                .setAction(CastService.ACTION_START)
                .putExtra(CastService.EXTRA_CODE, res)
                .putExtra(CastService.EXTRA_DATA, data);
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(it);
            else startService(it);
        } catch (Throwable t) {
            toast("投屏服务起不来：" + t.getMessage());
            return;
        }
        status.setText("正在启动…");
        h.postDelayed(new Runnable() { @Override public void run() { render(); } }, 900);
    }

    private void tick() {
        if (tick != null) h.removeCallbacks(tick);
        tick = new Runnable() {
            @Override public void run() {
                if (isFinishing()) return;
                boolean on = CastService.alive();
                String u = CastService.url();
                if (on && u != null && u.length() > 0) {
                    status.setText("正在投屏");
                    status.setTextColor(0xFF1F9D63);
                    urlText.setText(u);
                    frames.setText("已推送 " + CastService.frames() + " 帧 · 同一 Wi-Fi 打开这个地址");
                } else if (u != null && u.startsWith("启动失败")) {
                    status.setText(u);
                    status.setTextColor(Ui.DANGER);
                } else if (!on) {
                    status.setText("未开始");
                    status.setTextColor(Ui.TEXT3);
                }
                h.postDelayed(this, 900);
            }
        };
        h.postDelayed(tick, 900);
    }

    private void toast(String s) {
        android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show();
    }

    @Override protected void onDestroy() {
        if (tick != null) h.removeCallbacks(tick);
        super.onDestroy();
    }
}
