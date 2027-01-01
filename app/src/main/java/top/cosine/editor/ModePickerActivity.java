package top.cosine.editor;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 全面版启动时先选版本：五个版本任选一个，点确定，加载一会儿，
 * 进到那个版本的界面。之后可以在设置里随时换。
 */
public class ModePickerActivity extends Activity {

    private int pick;
    private final TextView[] cards = new TextView[6];
    private final Handler h = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);
        pick = Mode.get(this);

        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        root.setPadding(Ui.dp(this, 18), Ui.dp(this, 26), Ui.dp(this, 18), Ui.dp(this, 18));

        root.addView(Ui.text(this, "选择你的版本", 22, Ui.TEXT, true));
        root.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        root.addView(Ui.text(this, "全面版一个包，五个版本都能用。选完点下面的确定，"
                + "加载一会儿就进对应界面。选错了不要紧，设置里随时能换。", 12, Ui.TEXT3, false));
        root.addView(Ui.space(this, 0, Ui.dp(this, 16)));

        ScrollView sv = new ScrollView(this);
        LinearLayout list = Ui.column(this);
        for (int i = 0; i < 6; i++) list.addView(card(i));
        list.addView(pcCard());
        sv.addView(list);
        root.addView(sv, Ui.lp(-1, 0, 1));

        root.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        final TextView go = Ui.button(this, "开始使用", true);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!ChristianCore.engineReady(ModePickerActivity.this)) {
                    askProPack();
                    return;
                }
                // 编程版：每个版本第一次用先下它自己的资源包
                ResourceGate.ensure(ModePickerActivity.this, "prog" + pick, "prog-" + pick + ".zip",
                        new Runnable() {
                            @Override public void run() { confirm(); }
                        });
            }
        });
        root.addView(go, Ui.lp(-1, -2));

        if (!Mode.chosen(this)) {
            root.addView(Ui.space(this, 0, Ui.dp(this, 8)));
            root.addView(Ui.text(this, "默认选中「主文件」：什么都不裁，所有入口都在。", 11, Ui.TEXT3, false));
        }

        setContentView(root);
        paint();
    }

    /** 第七张卡：电脑。点一下直接进 Win10 桌面，不用先选版本。 */
    private LinearLayout pcCard() {
        LinearLayout box = Ui.column(this);
        box.setPadding(Ui.dp(this, 14), Ui.dp(this, 13), Ui.dp(this, 14), Ui.dp(this, 13));
        box.setBackground(Ui.roundRect(Ui.SURFACE2, 14, 0xFF2B78C2, this));

        LinearLayout top = Ui.row(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView ico = Ui.text(this, "🖥", 13, Ui.TEXT, false);   // 图标故意小，不抢戏
        top.addView(ico);
        TextView name = Ui.text(this, "电脑", 15, Ui.TEXT, true);
        LinearLayout.LayoutParams nlp = Ui.lp(0, -2, 1);
        nlp.leftMargin = Ui.dp(this, 8);
        top.addView(name, nlp);
        TextView go = Ui.text(this, "直接进入 ›", 12, 0xFF2B78C2, true);
        top.addView(go);
        box.addView(top);

        TextView ds = Ui.text(this, "Windows 10 桌面：此电脑、回收站、Edge、Store、设置、控制面板、"
                + "任务管理器、RTX 5090 面板、记事本、计算器、画图；另有 210 条安全法规、娱乐与生活、使用说明。"
                + "点这张卡就直接进系统，不占版本名额。", 11, Ui.TEXT2, false);
        ds.setLineSpacing(Ui.dp(this, 3), 1f);
        ds.setPadding(Ui.dp(this, 23), Ui.dp(this, 6), 0, 0);
        box.addView(ds);

        box.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try { startActivity(new Intent(ModePickerActivity.this, Win10Activity.class)); }
                catch (Throwable t) { Ui.toast(ModePickerActivity.this, "打不开电脑：" + t.getMessage()); }
            }
        });
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.bottomMargin = Ui.dp(this, 8);
        box.setLayoutParams(lp);
        return box;
    }

    private LinearLayout card(final int m) {
        LinearLayout box = Ui.column(this);
        box.setPadding(Ui.dp(this, 14), Ui.dp(this, 13), Ui.dp(this, 14), Ui.dp(this, 13));
        LinearLayout top = Ui.row(this);
        TextView dot = Ui.text(this, "○", 15, Ui.TEXT3, true);
        top.addView(dot);
        TextView name = Ui.text(this, Mode.name(m), 15, Ui.TEXT, true);
        LinearLayout.LayoutParams nlp = Ui.lp(0, -2, 1);
        nlp.leftMargin = Ui.dp(this, 8);
        top.addView(name, nlp);
        TextView tag = Ui.text(this, pkgOf(m), 10, Ui.TEXT3, false);
        top.addView(tag);
        box.addView(top);
        TextView ds = Ui.text(this, Mode.desc(m), 11, Ui.TEXT2, false);
        ds.setLineSpacing(Ui.dp(this, 3), 1f);
        ds.setPadding(Ui.dp(this, 23), Ui.dp(this, 6), 0, 0);
        box.addView(ds);

        final TextView[] dots = new TextView[]{dot};
        box.setTag(dots);
        box.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                pick = m;
                paint();
                if (!ChristianCore.engineReady(ModePickerActivity.this)) {
                    Ui.toast(ModePickerActivity.this, "这个版本要先下资源包，点「开始使用」会提示下载");
                }
            }
        });
        cards[m] = dot;
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.bottomMargin = Ui.dp(this, 8);
        box.setLayoutParams(lp);
        return box;
    }

    private String pkgOf(int m) {
        switch (m) {
            case Mode.OPT: return "优化版";
            case Mode.HARD: return "高难版";
            case Mode.WIFI: return "WIFI 版";
            case Mode.NORMAL: return "安卓版";
            case Mode.PRO: return "专业版";
            default: return "主文件";
        }
    }

    private void paint() {
        try {
            View root = findViewById(android.R.id.content);
            // 按钮文案跟着选中的版本走：专业版要资源包就绪才能「开始使用」
            if (root instanceof android.view.ViewGroup) {
                ViewGroup vg = (ViewGroup) root;
                View child = vg.getChildAt(0);
                if (child instanceof LinearLayout) {
                    LinearLayout ll = (LinearLayout) child;
                    View last = ll.getChildAt(ll.getChildCount() - 1);
                    if (last instanceof TextView && ((TextView) last).getText().toString().matches("确定|开始使用")) {
                        ((TextView) last).setText("开始使用");
                    }
                }
            }
        } catch (Throwable ignored) { }

        for (int i = 0; i < 6; i++) {
            TextView d = cards[i];
            if (d == null) continue;
            boolean on = i == pick;
            d.setText(on ? "●" : "○");
            d.setTextColor(on ? Ui.ACCENT : Ui.TEXT3);
            View parent = (View) d.getParent().getParent();
            parent.setBackground(Ui.roundRect(on ? Ui.SURFACE2 : Ui.SURFACE, 13,
                    on ? Ui.ACCENT : Ui.STROKE, this));
            if (on) {
                View name = ((LinearLayout) d.getParent()).getChildAt(1);
                if (name instanceof TextView) ((TextView) name).setTypeface(null, Typeface.BOLD);
            }
        }
    }

    private void confirm() {
        final int m = pick;
        Mode.set(this, m);

        // 加载动画：换成一张全屏提示
        LinearLayout box = Ui.column(this);
        box.setBackgroundColor(Ui.BG);
        box.setGravity(Gravity.CENTER);
        TextView t = Ui.text(this, "正在加载 " + Mode.name(m), 17, Ui.TEXT, true);
        t.setGravity(Gravity.CENTER);
        box.addView(t);
        TextView s = Ui.text(this, "把界面对成「" + Mode.name(m) + "」…", 12, Ui.TEXT3, false);
        s.setGravity(Gravity.CENTER);
        s.setPadding(0, Ui.dp(this, 8), 0, 0);
        box.addView(s);
        setContentView(box);

        h.postDelayed(new Runnable() {
            @Override public void run() {
                // 选完版本，接着选新手/老手
                Intent i = new Intent(ModePickerActivity.this, SkillPickerActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                finish();
            }
        }, 900);
    }

    /** 专业版资源包：就是引擎资源 + 模板库，没下过先下，下完自动选中并变成「开始使用」。 */
    private void askProPack() {
        android.app.AlertDialog.Builder ab = new android.app.AlertDialog.Builder(this);
        ab.setTitle("这个版本要先下载资源包");
        ab.setMessage("每个版本都用到同一套引擎资源（three.js、物理库、编辑器、模板库），"
                + "这些不塞在安装包里。下载一次存在本机，之后断网也能用，约 238KB。");
        ab.setPositiveButton("下载并安装", new android.content.DialogInterface.OnClickListener() {
            @Override public void onClick(android.content.DialogInterface d, int w) { installProPack(); }
        });
        ab.setNegativeButton("取消", null);
        ab.show();
    }

    private void installProPack() {
        final android.app.ProgressDialog pd = new android.app.ProgressDialog(this);
        pd.setTitle("正在下载资源包");
        pd.setMessage("连接资源站…");
        pd.setCancelable(false);
        pd.show();
        new Thread(new Runnable() {
            @Override public void run() {
                String err = null;
                try {
                    ChristianCore.installEngine(ModePickerActivity.this, new ChristianCore.Step() {
                        @Override public void onStep(final int pct, final String text) {
                            h.post(new Runnable() {
                                @Override public void run() {
                                    pd.setMessage(text + "（" + pct + "%）");
                                }
                            });
                        }
                    });
                } catch (Exception e) {
                    err = e.getMessage() == null ? "下载失败" : e.getMessage();
                }
                final String fe = err;
                h.post(new Runnable() {
                    @Override public void run() {
                        pd.dismiss();
                        if (fe != null) {
                            Ui.toast(ModePickerActivity.this, "资源包没装上：" + fe);
                            return;
                        }
                        pick = Mode.PRO;
                        paint();
                        Ui.toast(ModePickerActivity.this, "资源包就绪，点「开始使用」进 " + Mode.name(pick));
                    }
                });
            }
        }).start();
    }
}
