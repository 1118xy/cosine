package top.cosine.editor;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStream;

/**
 * 终端命令符。
 *
 * 用途：工程里点 .sh 脚本直接就进这里；平时也能自己敲命令。
 *  - 普通执行：/system/bin/sh -c "命令"
 *  - root 执行：su -c "命令"（手机没 root 会直接失败，会告诉你是谁的问题）
 *
 * 能干什么：看文件、改文件、跑脚本、起个手机上的小服务（比如 python -m http.server）……
 * 但也正因为能干什么都干，危险也是真的：一条 rm -rf 就能把东西删干净。
 * 所以第一次进一定会弹一次提醒，说清楚「只跑你认识的命令」。
 */
public class TerminalActivity extends Activity {

    public static final String EXTRA_SCRIPT = "script";

    private static final String PREF = "terminal";
    private static final String KEY_WARNED = "warned";

    private TextView out;
    private ScrollView scroll;
    private EditText input;
    private TextView rootBtn;
    private boolean useRoot = false;
    private boolean running = false;
    private Process proc;

    private final Handler h = new Handler(Looper.getMainLooper());
    private final StringBuilder log = new StringBuilder();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        LinearLayout col = Ui.column(this);
        col.setBackgroundColor(0xFF0B0E14);
        col.setFitsSystemWindows(true);

        // 顶栏
        LinearLayout head = Ui.row(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 8));
        TextView close = Ui.text(this, "‹", 26, 0xFFE8ECF4, false);
        close.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 12), 0);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        head.addView(close);
        LinearLayout hc = Ui.column(this);
        hc.addView(Ui.text(this, "终端命令符", 15, 0xFFE8ECF4, true));
        TextView path = Ui.text(this, "工作目录：" + Store.root().getAbsolutePath(), 10, 0xFF7E8798, false);
        path.setSingleLine(true);
        hc.addView(path);
        head.addView(hc, Ui.lp(0, -2, 1));

        rootBtn = Ui.text(this, "普通", 11, 0xFFCFD6E4, false);
        rootBtn.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        rootBtn.setBackground(Ui.roundRect(0xFF1A2130, 10, this));
        rootBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                useRoot = !useRoot;
                paintRoot();
                if (useRoot) append("· 已切到 root 模式：命令会通过 su 执行，没 root 的手机会失败\n");
            }
        });
        head.addView(rootBtn);
        head.addView(Ui.space(this, Ui.dp(this, 8), 0));
        TextView clear = Ui.text(this, "清屏", 11, 0xFFCFD6E4, false);
        clear.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        clear.setBackground(Ui.roundRect(0xFF1A2130, 10, this));
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { log.setLength(0); out.setText(""); }
        });
        head.addView(clear);
        col.addView(head);
        paintRoot();

        // 输出区
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF080B11);
        out = new TextView(this);
        out.setTextSize(11);
        out.setTypeface(Typeface.MONOSPACE);
        out.setTextColor(0xFFCAD3E3);
        out.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 10));
        out.setTextIsSelectable(true);
        scroll.addView(out);
        col.addView(scroll, Ui.lp(-1, 0, 1f));

        // 输入行
        LinearLayout bar = Ui.row(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 8));
        TextView prompt = Ui.text(this, "$", 14, 0xFF5EEAD4, true);
        prompt.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 8), 0);
        bar.addView(prompt);
        input = new EditText(this);
        input.setHint("输入命令，比如 ls -l");
        input.setHintTextColor(0xFF5A6478);
        input.setTextColor(0xFFE8ECF4);
        input.setTextSize(13);
        input.setTypeface(Typeface.MONOSPACE);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setBackgroundColor(0x00000000);
        bar.addView(input, Ui.lp(0, -2, 1f));
        final TextView run = Ui.text(this, "运行", 12, 0xFF0B0E14, true);
        run.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        run.setBackground(Ui.roundRect(0xFF5EEAD4, 10, this));
        run.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { submit(); }
        });
        bar.addView(run);
        final TextView stop = Ui.text(this, "停止", 12, 0xFFE8ECF4, false);
        stop.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        stop.setBackground(Ui.roundRect(0xFF33202A, 10, 0xFF55303C, this));
        stop.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { kill(); }
        });
        LinearLayout.LayoutParams slp = Ui.lp(-2, -2);
        slp.leftMargin = Ui.dp(this, 6);
        bar.addView(stop, slp);
        col.addView(bar);

        setContentView(col);

        append("cosine 终端 · 安卓 " + android.os.Build.VERSION.RELEASE + " · "
                + android.os.Build.MODEL + "\n");
        append("工作目录 " + Store.root().getAbsolutePath() + "\n");
        append("提示：命令直接跑在手机上，删错了没有回收站。\n\n");

        String script = getIntent().getStringExtra(EXTRA_SCRIPT);
        if (script != null) loadScript(new File(script));

        if (!getSharedPreferences(PREF, MODE_PRIVATE).getBoolean(KEY_WARNED, false)) {
            warn();
        }
    }

    private void paintRoot() {
        rootBtn.setText(useRoot ? "root" : "普通");
        rootBtn.setTextColor(useRoot ? 0xFF0B0E14 : 0xFFCFD6E4);
        rootBtn.setBackground(Ui.roundRect(useRoot ? 0xFFF0ABFC : 0xFF1A2130, 10, this));
    }

    private void warn() {
        new AlertDialog.Builder(this)
                .setTitle("先看一眼：这里能真的动你的手机")
                .setMessage("终端可以读文件、改文件、删文件、跑脚本，也能起小服务。\n\n"
                        + "· 只跑你认识的命令，看不懂的先搜一下\n"
                        + "· 删掉的东西不进回收站，找不回来\n"
                        + "· root 模式只有真的 root 过的手机才能用，会弹授权\n\n"
                        + "知道这些再用。")
                .setPositiveButton("我知道了", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        getSharedPreferences(PREF, MODE_PRIVATE).edit()
                                .putBoolean(KEY_WARNED, true).apply();
                    }
                })
                .setNegativeButton("先退出", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { finish(); }
                })
                .setCancelable(false)
                .show();
    }

    private void loadScript(File f) {
        if (f == null || !f.exists()) { append("· 脚本不存在：" + (f == null ? "?" : f.getPath()) + "\n"); return; }
        String text = null;
        try { text = Store.readText(f); } catch (Throwable ignored) { }
        if (text == null) { append("· 读不出脚本内容\n"); return; }
        append("· 已载入脚本 " + f.getName() + "（" + text.split("\n").length + " 行）\n");
        append("———— 脚本内容 ————\n" + text + "\n———— 结束 ————\n\n");
        final String body = text;
        new AlertDialog.Builder(this)
                .setTitle("执行这个脚本？")
                .setMessage("会把 " + f.getName() + " 交给 sh 跑。脚本里写了什么，就真的会做什么。")
                .setPositiveButton("执行", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { exec(body, true); }
                })
                .setNegativeButton("只看不跑", null)
                .show();
    }

    private void submit() {
        String cmd = input.getText().toString().trim();
        if (cmd.isEmpty()) return;
        input.setText("");
        exec(cmd, false);
    }

    private void exec(final String cmd, final boolean asScript) {
        if (running) { append("· 上一条还在跑，先点「停止」\n"); return; }
        if (builtin(cmd)) return;
        running = true;
        append("$ " + (cmd.length() > 200 ? cmd.substring(0, 200) + " …" : cmd) + "\n");
        new Thread(new Runnable() {
            @Override public void run() {
                int code = -1;
                try {
                    ProcessBuilder pb;
                    if (asScript) {
                        File tmp = new File(getCacheDir(), "run.sh");
                        Store.writeText(tmp, cmd);
                        if (useRoot) pb = new ProcessBuilder("su", "-c", "sh " + tmp.getAbsolutePath());
                        else pb = new ProcessBuilder("/system/bin/sh", tmp.getAbsolutePath());
                    } else {
                        if (useRoot) pb = new ProcessBuilder("su", "-c", cmd);
                        else pb = new ProcessBuilder("/system/bin/sh", "-c", cmd);
                    }
                    pb.directory(Store.root());
                    pb.redirectErrorStream(true);
                    proc = pb.start();
                    BufferedReader r = new BufferedReader(new InputStreamReader(proc.getInputStream()));
                    String line;
                    while ((line = r.readLine()) != null) {
                        final String l = line;
                        h.post(new Runnable() {
                            @Override public void run() { append(l + "\n"); }
                        });
                    }
                    code = proc.waitFor();
                } catch (Throwable t) {
                    final String msg = t.getClass().getSimpleName()
                            + (t.getMessage() == null ? "" : "：" + t.getMessage());
                    h.post(new Runnable() {
                        @Override public void run() {
                            append("· 跑不起来：" + msg + "\n"
                                    + (msg.contains("su") || msg.contains("IOException")
                                    ? "  （这台手机可能没 root，或者系统不让应用执行命令）\n" : ""));
                        }
                    });
                } finally {
                    final int c = code;
                    proc = null;
                    running = false;
                    h.post(new Runnable() {
                        @Override public void run() {
                            append("· 结束" + (c >= 0 ? "，返回码 " + c : "") + "\n\n");
                        }
                    });
                }
            }
        }).start();
    }

    private void kill() {
        try {
            if (proc != null) { proc.destroy(); append("· 已强制停止\n"); }
            else append("· 现在没有在跑的命令\n");
        } catch (Throwable t) {
            append("· 停不掉：" + t.getMessage() + "\n");
        }
    }

    private FileShareServer server;

    /** 内置命令：不依赖手机上有没有装 python/node，应用自己就能跑。 */
    private boolean builtin(String cmd) {
        String c = cmd.trim();
        String lower = c.toLowerCase(java.util.Locale.ROOT);
        if ("help".equals(lower) || "?".equals(lower)) {
            append("cosine 终端内置命令：\n"
                    + "· help        查看这份列表\n"
                    + "· pwd         查看工作目录\n"
                    + "· ls / ls -l  列出目录文件（走手机 sh）\n"
                    + "· serve       起本机局域网文件服务（http）\n"
                    + "· stop serve  停止服务\n"
                    + "· 其它命令交给手机 sh 执行；切到 root 后走 su\n");
            return true;
        }
        if ("pwd".equals(lower)) {
            append(Store.root().getAbsolutePath() + "\n");
            return true;
        }
        if ("clear".equals(lower)) {
            log.setLength(0);
            out.setText("");
            return true;
        }
        if ("serve".equals(lower) || "http.server".equals(lower)) {
            try {
                if (server != null && server.isRunning()) {
                    append("· 服务已在跑：端口 " + server.port() + "\n");
                    return true;
                }
                server = new FileShareServer(Store.root());
                server.start();
                String ip = NetCore.localIp(this);
                append("· 本地服务已启动\n"
                        + "  本机：http://127.0.0.1:" + server.port() + "\n"
                        + "  局域网：http://" + ip + ":" + server.port() + "\n");
            } catch (Throwable t) {
                append("· 服务起不来：" + t.getMessage() + "\n");
            }
            return true;
        }
        if ("stop serve".equals(lower) || "stop server".equals(lower)) {
            if (server != null) { server.stop(); append("· 服务已停止\n"); }
            else append("· 没有在跑的服务\n");
            return true;
        }
        // 隐藏彩蛋命令（不写进 help 列表）
        if ("matrix".equals(lower)) {
            java.util.Random rnd = new java.util.Random();
            StringBuilder rain = new StringBuilder();
            String glyphs = "01アイウエオカキクケコサシスセソ";
            for (int i = 0; i < 14; i++) {
                for (int j = 0; j < 28; j++) {
                    rain.append(glyphs.charAt(rnd.nextInt(glyphs.length())));
                }
                rain.append("\n");
            }
            append(rain + "· 代码雨结束\n");
            return true;
        }
        if ("party".equals(lower)) {
            StringBuilder p = new StringBuilder();
            String[] conf = {"🎉", "🎊", "✨", "⭐", "🎈", "💫"};
            for (int i = 0; i < 10; i++) {
                for (int j = 0; j < 12; j++) p.append(conf[new java.util.Random().nextInt(conf.length)]).append(" ");
                p.append("\n");
            }
            append(p + "· 派对时间到\n");
            return true;
        }
        if ("cosine".equals(lower)) {
            append("cosine 编辑器：在手机上写网页，一键打包成安卓应用。\n"
                    + "提示：试试片段库、创作台、记录本和体检测评。\n");
            return true;
        }
        return false;
    }

    private void append(final String s) {
        log.append(s);
        if (log.length() > 200000) log.delete(0, log.length() - 150000);
        out.setText(log.toString());
        scroll.post(new Runnable() {
            @Override public void run() { scroll.fullScroll(View.FOCUS_DOWN); }
        });
    }

    public static void open(Activity from, String scriptPath) {
        Intent i = new Intent(from, TerminalActivity.class);
        if (scriptPath != null) i.putExtra(EXTRA_SCRIPT, scriptPath);
        from.startActivity(i);
    }
}