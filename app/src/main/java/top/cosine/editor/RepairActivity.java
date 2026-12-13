package top.cosine.editor;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * 重装系统。
 *
 * 起因：核心文件放在你选的根目录的 system/ 里，整个文件夹删掉之后，
 * 应用自检会发现「系统文件缺失」，只能从这里重建——跟电脑删了系统盘、
 * 要用 U 盘引导修复是一个道理。
 *
 * 每一步都真写盘、真回读，进度是真的阶段，不是演动画。
 */
public class RepairActivity extends Activity {

    private LinearLayout page;
    private ProgressBar bar;
    private TextView tip, log;
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean running = false;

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
        head.addView(Ui.title(this, "系统文件"), Ui.lp(0, -2, 1));
        page.addView(head);

        boolean ok = SystemCore.installed();
        List<String> miss = SystemCore.missing();

        page.addView(Ui.text(this, ok ? "系统文件完整" : "系统文件缺失 " + miss.size() + " 个",
                16, ok ? 0xFF1F9D63 : Ui.DANGER, true));
        page.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        page.addView(Ui.text(this, "位置：" + SystemCore.path(), 11, Ui.TEXT3, false));
        page.addView(Ui.space(this, 0, Ui.dp(this, 8)));

        if (!ok) {
            StringBuilder sb = new StringBuilder();
            for (String m : miss) sb.append("· ").append(m).append(" 不见了\n");
            page.addView(Ui.text(this, sb.toString().trim(), 12, Ui.TEXT2, false));
        }
        page.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        page.addView(Ui.text(this,
                "这套文件就是应用的「系统盘」：删掉整个文件夹，应用打开时会说系统文件缺失，"
                        + "只能在这里重建。电脑上删了 C 盘的系统目录也一样——要用 U 盘或外接设备引导修复，"
                        + "重装一次要几十分钟。这里数据只有几 KB，所以是真的几步重建加校验，不是演十分钟动画。",
                11, Ui.TEXT3, false));

        page.addView(Ui.space(this, 0, Ui.dp(this, 14)));
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(6);
        bar.setProgress(ok ? 6 : 0);
        page.addView(bar, Ui.lp(-1, -2));

        tip = Ui.text(this, ok ? "已就绪" : "还没开始", 12, Ui.TEXT2, false);
        tip.setPadding(0, Ui.dp(this, 6), 0, 0);
        page.addView(tip);

        log = Ui.text(this, "", 11, Ui.TEXT3, false);
        log.setPadding(0, Ui.dp(this, 8), 0, 0);
        log.setLineSpacing(Ui.dp(this, 3), 1f);
        page.addView(log);

        page.addView(Ui.space(this, 0, Ui.dp(this, 16)));
        final TextView go = Ui.button(this, ok ? "重装一遍" : "开始重装系统", true);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!running) rebuild(go);
            }
        });
        page.addView(go, Ui.lp(-1, -2));
    }

    private void rebuild(final TextView go) {
        running = true;
        go.setEnabled(false);
        go.setText("正在重装…");
        bar.setProgress(0);
        log.setText("");
        final StringBuilder lines = new StringBuilder();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    SystemCore.rebuild(RepairActivity.this, new SystemCore.Step() {
                        @Override public void on(final int i, final String what) {
                            h.post(new Runnable() {
                                @Override public void run() {
                                    bar.setProgress(i);
                                    tip.setText("第 " + i + "/6 步：" + what);
                                    lines.append("· ").append(what).append(" 完成\n");
                                    log.setText(lines.toString());
                                }
                            });
                            // 让每一步都看得见；这不是假进度，是把阶段摊开给你看
                            try { Thread.sleep(420); } catch (Throwable ignored) { }
                        }
                    });
                    h.post(new Runnable() {
                        @Override public void run() {
                            running = false;
                            tip.setText("重装完成，回读校验通过");
                            go.setEnabled(true);
                            go.setText("再检查一遍");
                            go.setOnClickListener(new View.OnClickListener() {
                                @Override public void onClick(View v) { render(); }
                            });
                            Ui.toast(RepairActivity.this, "系统文件重建好了");
                        }
                    });
                } catch (final Exception e) {
                    h.post(new Runnable() {
                        @Override public void run() {
                            running = false;
                            tip.setText("重装失败：" + e.getMessage());
                            go.setEnabled(true);
                            go.setText("再试一次");
                            go.setOnClickListener(new View.OnClickListener() {
                                @Override public void onClick(View v) { rebuild(go); }
                            });
                        }
                    });
                }
            }
        }).start();
    }
}