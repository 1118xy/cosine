package top.cosine.editor;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;

/**
 * 防护中心：TCG / AVD / OCDT 三档，开关就在这一个页面。
 *
 * 这一页的原则：能做的写清楚怎么做，做不到的照实写，不留假开关。
 */
public class ShieldActivity extends android.app.Activity {

    private TextView tcgState, avdState, ocdtState, report, logView;
    private final Handler h = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);

        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);

        LinearLayout bar = Ui.row(this);
        bar.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 6));
        TextView back = Ui.text(this, "‹ 返回", 14, Ui.TEXT2, true);
        back.setPadding(Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        bar.addView(back);
        LinearLayout t = Ui.column(this);
        t.addView(Ui.text(this, "防护中心", 17, Ui.TEXT, true));
        t.addView(Ui.text(this, "TCG · AVD · OCDT", 10, Ui.TEXT3, false));
        LinearLayout.LayoutParams tlp = Ui.lp(0, -2, 1);
        tlp.leftMargin = Ui.dp(this, 8);
        bar.addView(t, tlp);
        root.addView(bar);

        ScrollView sv = new ScrollView(this);
        LinearLayout body = Ui.column(this);
        body.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), Ui.dp(this, 28));

        body.addView(Ui.text(this,
                "三档一起管着「环境本身干不干净」和「cosine 里跑的东西干不干净」。"
                        + "默认三档全开，可以单独关，但每次关都会弹一次强提醒。",
                11, Ui.TEXT3, false));

        tcgState = card(body, "TCG · 基础防护（第一档）",
                "查 root、查 USB 调试、查开发者选项、查未知来源、查无障碍和第三方设备管理器。"
                        + "检出 root 或 ADB 就弹提示，让你先关掉再用。"
                        + "同时守住 cosine 唯一的执行通道：命令里有 rm -rf /、dd、mkfs、settings put、"
                        + "curl | sh 这类写法，直接不执行。",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { scanNow(); }
                }, "立刻体检", Shield.TCG);

        avdState = card(body, "AVD · 代码防护（第二档）",
                "写代码、跑脚本之前先把内容过一遍：格机、改系统分区、清别人数据、远程拉脚本的写法"
                        + "都会被打回，不允许编译或执行。巡检 Cosine 和下载目录里的 .sh，"
                        + "命中的直接移进隔离区（不删，随时能拿回来）。",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { clean(); }
                }, "扫一遍脚本", Shield.AVD);

        ocdtState = card(body, "OCDT · 最高防护（第三档）",
                "在前两档之上再加两件事：按包名识别一键 root、临时 root、改机工具（Magisk、KingRoot、"
                        + "KernelSU、Xposed 之类的落地）；发现新脚本落地、root 状态变了，弹通知加震动提醒。"
                        + "不是后台服务，只在 cosine 开着的时候巡检，也不常驻内存。",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { deep(); }
                }, "深度巡检", Shield.OCDT);

        // 巡检报告
        body.addView(h2("最近一次巡检"));
        report = Ui.text(this, "还没跑过。点上面的「立刻体检」。", 11, Ui.TEXT2, false);
        report.setTextIsSelectable(true);
        report.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        report.setBackground(Ui.roundRect(Ui.SURFACE2, 11, Ui.STROKE, this));
        body.addView(report);

        // 巡检脚本
        body.addView(h2("防格机巡检脚本"));
        body.addView(Ui.text(this,
                "生成 Cosine/shield/cosine-check.sh：只读检查，不改任何东西——看谁把 /system 挂成了可写、"
                        + "哪里冒出 su、Magisk 目录在不在、开机脚本里有没有多出来的行、最近七天的 .sh。"
                        + "有 root 或 adb 的人可以 `sh cosine-check.sh` 直接跑，也可以把内容交给 adb shell。",
                11, Ui.TEXT3, false));
        body.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        body.addView(btn("生成巡检脚本", new View.OnClickListener() {
            @Override public void onClick(View v) {
                final String p = Shield.writeSh(ShieldActivity.this);
                h.post(new Runnable() {
                    @Override public void run() {
                        report.setText(p.startsWith("/") ? "已写入：\n" + p
                                + "\n\n跑法（任选）：\n1. 有 root：在终端 sh " + p
                                + "\n2. 有 adb：adb shell sh " + p
                                + "\n3. 用 cosine 的终端：命令里写 sh " + p
                                : p);
                    }
                });
            }
        }));

        // 隔离区
        body.addView(h2("隔离区"));
        body.addView(Ui.text(this,
                "被判定危险的脚本会被挪到 Cosine/quarantine，文件名前面加了时间戳。"
                        + "这里不删你的文件，只是让它不能待在原来的位置被执行。",
                11, Ui.TEXT3, false));
        body.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        LinearLayout qr = Ui.row(this);
        qr.addView(btn("看隔离区", new View.OnClickListener() {
            @Override public void onClick(View v) { showQuarantine(); }
        }), weight());
        qr.addView(btn("全部恢复", new View.OnClickListener() {
            @Override public void onClick(View v) { restoreAll(); }
        }), weight());
        body.addView(qr);

        // 日志
        body.addView(h2("防护日志"));
        logView = Ui.text(this, Shield.tailLog(12), 10, Ui.TEXT2, false);
        logView.setTextIsSelectable(true);
        logView.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        logView.setBackground(Ui.roundRect(Ui.SURFACE2, 11, Ui.STROKE, this));
        body.addView(logView);

        // 做不到的
        body.addView(h2("这三档做不到什么"));
        body.addView(Ui.text(this,
                "· 拦不住真正的格机。格机是拿到 root 之后去写 /system、/data，普通应用没有这个权限，"
                        + "有权限的是恶意程序本身。我们能做的是：进来之前拦命令，落地之后把脚本隔离，出问题第一时间告诉你。\n"
                        + "· 删不掉别的应用里的病毒。安卓不允许一个应用去改另一个应用的数据。\n"
                        + "· 阻止不了被一键 root 工具提权。Magisk 刷进去之后系统就是它的，这个层级谁也拦不住，"
                        + "只能识别出来并提醒你。\n"
                        + "· 关机状态、recovery 里、开机动画之前发生的事，这一层完全看不到。\n"
                        + "· 常驻后台实时拦：这一版没做常驻服务，只在 cosine 开着或者你手动巡检时检查，"
                        + "省电、也不给老机器加负担。",
                11, Ui.TEXT3, false));

        sv.addView(body);
        root.addView(sv, Ui.lp(-1, 0, 1));
        setContentView(root);

        refresh();
        scanNow();
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
        if (logView != null) logView.setText(Shield.tailLog(12));
    }

    // ---------------- 卡片 ----------------

    private TextView card(LinearLayout parent, String title, String desc,
                          View.OnClickListener act, String actName, final int which) {
        LinearLayout box = Ui.column(this);
        box.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        box.setBackground(Ui.roundRect(Ui.SURFACE, 13, Ui.STROKE, this));

        LinearLayout top = Ui.row(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tl = Ui.column(this);
        tl.addView(Ui.text(this, title, 13, Ui.TEXT, true));
        top.addView(tl, Ui.lp(0, -2, 1));

        final TextView sw = Ui.text(this, "", 11, Ui.ACCENT, true);
        sw.setPadding(Ui.dp(this, 10), Ui.dp(this, 5), Ui.dp(this, 10), Ui.dp(this, 5));
        sw.setBackground(Ui.roundRect(Ui.SURFACE2, 9, Ui.STROKE, this));
        sw.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggle(which, sw); }
        });
        top.addView(sw);
        box.addView(top);

        TextView d = Ui.text(this, desc, 11, Ui.TEXT3, false);
        d.setLineSpacing(Ui.dp(this, 3), 1f);
        d.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 10));
        box.addView(d);

        TextView st = Ui.text(this, "", 11, Ui.TEXT2, false);
        st.setPadding(0, 0, 0, Ui.dp(this, 10));
        box.addView(st);

        LinearLayout btns = Ui.row(this);
        btns.addView(btn(actName, act), weight());
        btns.addView(btn("看日志", new View.OnClickListener() {
            @Override public void onClick(View v) { showLog(); }
        }), weight());
        box.addView(btns);

        parent.addView(box, Ui.lp(-1, -2));
        parent.addView(Ui.space(this, 0, Ui.dp(this, 10)));

        if (which == Shield.TCG) tcgState = st;
        else if (which == Shield.AVD) avdState = st;
        else ocdtState = st;
        return st;
    }

    private void refresh() {
        if (tcgState != null) {
            tcgState.setText(Shield.on(this, Shield.TCG)
                    ? "状态：已开启 · 正在为您保护中" : "状态：已关闭（不检查环境，不拦命令）");
        }
        if (avdState != null) {
            String q = count(Shield.quarantined());
            avdState.setText(Shield.on(this, Shield.AVD)
                    ? "状态：已开启 · 隔离区 " + q + " 个文件" : "状态：已关闭（不再审查代码与脚本）");
        }
        if (ocdtState != null) {
            ocdtState.setText(Shield.on(this, Shield.OCDT)
                    ? "状态：已开启 · 巡检与识别都在跑" : "状态：已关闭（不再识别 root 工具、不发提醒）");
        }
    }

    private static String count(File[] fs) {
        return String.valueOf(fs == null ? 0 : fs.length);
    }

    private LinearLayout.LayoutParams weight() {
        LinearLayout.LayoutParams lp = Ui.lp(0, -2, 1);
        lp.rightMargin = Ui.dp(this, 6);
        return lp;
    }

    private TextView h2(String s) {
        TextView v = Ui.text(this, s, 13, Ui.ACCENT, true);
        v.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 8));
        return v;
    }

    private TextView btn(String s, View.OnClickListener l) {
        TextView v = Ui.text(this, s, 12, Ui.TEXT, false);
        v.setGravity(Gravity.CENTER);
        v.setPadding(Ui.dp(this, 8), Ui.dp(this, 11), Ui.dp(this, 8), Ui.dp(this, 11));
        v.setBackground(Ui.roundRect(Ui.SURFACE, 11, Ui.STROKE, this));
        v.setOnClickListener(l);
        return v;
    }

    // ---------------- 开关 ----------------

    /** 开的时候不啰嗦；关的时候一定拦一次，这就是那三个「超级提醒」。 */
    private void toggle(final int which, final TextView sw) {
        final boolean now = Shield.on(this, which);
        if (!now) {
            Shield.set(this, which, true);
            refresh();
            say(Shield.name(which) + " 已重新开启。");
            return;
        }
        String title = "确定要关掉 " + Shield.name(which) + " 吗";
        String msg;
        if (which == Shield.TCG) {
            msg = "TCG 一关，cosine 就不再检查 root 和 USB 调试，也不再拦那些能格机的命令。\n\n"
                    + "说白了：以后谁在 cosine 里粘一段 rm -rf / 或者 dd 命令，它会真的跑。\n\n"
                    + "真要关，点「承担风险，关掉」。";
        } else if (which == Shield.AVD) {
            msg = "AVD 一关，脚本文件不再被审查，可疑的 .sh 也不会被挪进隔离区。\n\n"
                    + "你在网上抄来的脚本，就没人替你先看一眼了。\n\n"
                    + "真要关，点「承担风险，关掉」。";
        } else {
            msg = "OCDT 是最高一档。关了之后不会再去认 Magisk、KingRoot 这些工具，"
                    + "root 状态变了也不提醒，出事了你不会第一时间知道。\n\n"
                    + "真要关，点「承担风险，关掉」。";
        }
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(msg)
                .setPositiveButton("承担风险，关掉", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        Shield.set(ShieldActivity.this, which, false);
                        Shield.vibrate(ShieldActivity.this);
                        refresh();
                        say(Shield.name(which) + " 已关闭。");
                    }
                })
                .setNegativeButton("保持开启", null)
                .show();
    }

    // ---------------- 巡检 ----------------

    private void scanNow() {
        report.setText("正在体检…");
        new Thread(new Runnable() {
            @Override public void run() {
                final Shield.Report r = Shield.scan(ShieldActivity.this);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        report.setText(r.text());
                        refresh();
                        if (r.risky() && Shield.on(ShieldActivity.this, Shield.TCG)) {
                            warnRoot(r);
                        }
                    }
                });
            }
        }).start();
    }

    private void clean() {
        report.setText("正在扫脚本…");
        new Thread(new Runnable() {
            @Override public void run() {
                final Shield.Report r = Shield.scan(ShieldActivity.this);
                StringBuilder b = new StringBuilder();
                if (r.badScripts.isEmpty()) {
                    b.append("扫完了，没发现写了格机/改系统/远程拉脚本那种的 .sh。\n");
                } else if (!Shield.on(ShieldActivity.this, Shield.AVD)) {
                    b.append("发现 ").append(r.badScripts.size()).append(" 个可疑脚本，但 AVD 已关闭，没有处理：\n");
                    for (File f : r.badScripts) b.append("  · ").append(f.getAbsolutePath()).append('\n');
                } else {
                    b.append("发现 ").append(r.badScripts.size()).append(" 个可疑脚本，逐个隔离：\n");
                    for (File f : r.badScripts) b.append("  · ").append(Shield.quarantine(ShieldActivity.this, f)).append('\n');
                    Shield.vibrate(ShieldActivity.this);
                    Shield.notify(ShieldActivity.this, "AVD 隔离了 " + r.badScripts.size() + " 个脚本",
                            "都挪到 Cosine/quarantine，没有删除。");
                }
                final String msg = b.toString();
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        report.setText(msg);
                        refresh();
                    }
                });
            }
        }).start();
    }

    private void deep() {
        report.setText("正在深度巡检（认提权工具 + 查脚本 + 查系统状态）…");
        new Thread(new Runnable() {
            @Override public void run() {
                final Shield.Report r = Shield.scan(ShieldActivity.this);
                final StringBuilder b = new StringBuilder();
                b.append(r.text());
                b.append('\n');
                if (!r.rootApps.isEmpty()) {
                    b.append("结论：这台机器上落着 ")
                            .append(r.rootApps.size()).append(" 个提权/改机类应用。\n")
                            .append("它们本身就带着改系统、提权的能力，OCDT 能做的是让你知道，拦不住它们。\n");
                    Shield.vibrate(ShieldActivity.this);
                    Shield.notify(ShieldActivity.this, "OCDT：发现提权工具",
                            r.rootApps.toString());
                } else if (r.root) {
                    b.append("结论：没扫到提权应用，但系统里有 root 痕迹（su 或 Magisk 目录）。\n")
                            .append("可能是刷进来的隐藏 root。建议先看「看日志」和巡检脚本的输出。\n");
                } else {
                    b.append("结论：环境干净——没有 root、没有提权工具、没有可疑脚本。\n");
                }
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        report.setText(b.toString());
                        refresh();
                    }
                });
            }
        }).start();
    }

    private void warnRoot(Shield.Report r) {
        String who = r.root ? "root" : "USB 调试（ADB）";
        new AlertDialog.Builder(this)
                .setTitle("请立刻关闭 " + (r.root && r.adb ? "root 和 ADB" : who))
                .setMessage((r.root ? "检测到系统里有 root 权限（su 或 Magisk 痕迹）。\n" : "")
                        + (r.adb ? "检测到 USB 调试（ADB）是开着的。\n" : "")
                        + "\n这两样开着的时候，任何拿到它们的东西都能直接改系统文件，"
                        + "格机、锁屏、删数据都是这么来的。\n\n"
                        + "建议顺序：关掉开发者选项里的 USB 调试 → 卸掉 root（Magisk 卸载）→ 回来点「重新体检」。")
                .setPositiveButton("去开发者选项", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        try {
                            startActivity(new android.content.Intent(
                                    android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
                        } catch (Throwable t) {
                            say("打不开系统设置：" + t);
                        }
                    }
                })
                .setNeutralButton("仍然继续使用", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        Shield.log(ShieldActivity.this, "用户选择在 risk 环境下继续使用");
                        say("已按你的选择继续。风险记录已写进日志。");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ---------------- 隔离区 / 日志 ----------------

    private void showQuarantine() {
        File[] fs = Shield.quarantined();
        if (fs.length == 0) {
            say("隔离区是空的。");
            return;
        }
        String[] names = new String[fs.length];
        for (int i = 0; i < fs.length; i++) {
            names[i] = fs[i].getName() + "（" + (fs[i].length() / 1024) + " KB）";
        }
        Ui.choice(this, "隔离区（" + fs.length + " 个）", names, null, new Ui.OnPick() {
            @Override public void onPick(String v) {
                say(v);
            }
        });
    }

    private void restoreAll() {
        File[] fs = Shield.quarantined();
        if (fs.length == 0) {
            say("隔离区是空的。");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("把 " + fs.length + " 个文件放回原处？")
                .setMessage("放回去之后它们还能被执行。确认这些脚本你自己看得懂、信得过，再点确认。")
                .setPositiveButton("放回去", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        int ok = 0;
                        for (File f : Shield.quarantined()) {
                            String n = f.getName();
                            int i = n.indexOf('-');
                            String orig = i > 0 ? n.substring(i + 1) : n;
                            File dst = new File(new File(Store.root(), "restored"), orig);
                            if (!dst.getParentFile().exists()) dst.getParentFile().mkdirs();
                            if (f.renameTo(dst)) ok++;
                        }
                        say("放回去 " + ok + " 个，都在 Cosine/restored 里（没放回原目录，免得又被自动隔离）。");
                        refresh();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showLog() {
        new AlertDialog.Builder(this)
                .setTitle("防护日志")
                .setMessage(Shield.tailLog(40))
                .setPositiveButton("知道了", null)
                .show();
    }

    private void say(String s) {
        if (report != null) report.setText(s);
        if (logView != null) logView.setText(Shield.tailLog(12));
    }
}