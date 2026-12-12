package top.cosine.editor;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

/**
 * 高级功能页：ADB / 无障碍 / 自动操作 / 代码助手。
 *
 * 这里只做真能跑的事，做不到的直接写在页面上，不糊弄：
 *  - 安卓 11 起系统自带「无线调试」，这是真的；但配对必须在系统弹窗里点一下，
 *    应用拿不到那个端口和配对码，所以这里只能把你带到系统页面，不能替你点。
 *  - 无障碍读屏、点按、输字是真的，开了就能用。
 *  - 「不接接口还能思考」的手机上没有；要么填大模型地址，要么用离线模板。
 */
public class DevActivity extends android.app.Activity {

    private TextView status;
    private TextView shxState;
    private EditText shxCmd;
    private TextView log;
    private EditText script;
    private EditText prompt;
    private EditText out;
    private EditText baseUrl, apiKey, model;
    private TextView modeTpl, modeAi;
    private boolean useAi = false;
    private String kind = "自动判断";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);

        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);

        // 顶栏
        LinearLayout head = Ui.row(this);
        head.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 6));
        TextView back = Ui.text(this, "‹ 返回", 14, Ui.TEXT2, true);
        back.setPadding(Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        head.addView(back);
        LinearLayout tt = Ui.column(this);
        tt.addView(Ui.text(this, "高级功能", 17, Ui.TEXT, true));
        tt.addView(Ui.text(this, "ADB · 无障碍 · 自动操作 · 代码助手", 10, Ui.TEXT3, false));
        LinearLayout.LayoutParams tlp = Ui.lp(0, -2, 1);
        tlp.leftMargin = Ui.dp(this, 8);
        head.addView(tt, tlp);
        root.addView(head);

        ScrollView sv = new ScrollView(this);
        LinearLayout body = Ui.column(this);
        body.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), Ui.dp(this, 28));

        // ---------- 状态 ----------
        LinearLayout card = Ui.column(this);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        card.setBackground(Ui.roundRect(Ui.SURFACE, 14, Ui.STROKE, this));
        status = Ui.text(this, "", 12, Ui.TEXT2, false);
        status.setLineSpacing(Ui.dp(this, 3), 1f);
        card.addView(status);
        body.addView(card, Ui.lp(-1, -2));
        body.addView(Ui.space(this, 0, Ui.dp(this, 14)));

        // ---------- Shizuku ----------
        body.addView(section("零 · Shizuku 授权（「十ZQ」那套）"));
        body.addView(Ui.text(this,
                "流程：装一个 Shizuku（开源，GitHub 或应用商店都有）→ 在它里面点启动（它自己用无线调试拿权限）→ "
                        + "回到这里点「请求授权」→ 系统弹一次「允许」。之后这个应用就拿到 shell 权限，"
                        + "能执行 adb 命令、能替你把无障碍开关打开，不用电脑也不用数据线。",
                12, Ui.TEXT2, false));
        body.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        shxState = Ui.text(this, "", 12, Ui.TEXT, true);
        shxState.setPadding(Ui.dp(this, 10), Ui.dp(this, 9), Ui.dp(this, 10), Ui.dp(this, 9));
        shxState.setBackground(Ui.roundRect(Ui.SURFACE2, 10, Ui.STROKE, this));
        body.addView(shxState, Ui.lp(-1, -2));
        body.addView(Ui.space(this, 0, Ui.dp(this, 8)));

        LinearLayout shxRow = Ui.row(this);
        shxRow.addView(chip("请求授权", new View.OnClickListener() {
            @Override public void onClick(View v) { askShx(); }
        }), weighted());
        shxRow.addView(chip("一键开无障碍", new View.OnClickListener() {
            @Override public void onClick(View v) { autoAcc(); }
        }), weighted());
        body.addView(shxRow);
        body.addView(Ui.space(this, 0, Ui.dp(this, 8)));

        shxCmd = Ui.input(this, "adb 命令，例如 pm list packages -3");
        body.addView(shxCmd, Ui.lp(-1, -2));
        body.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        LinearLayout runShx = Ui.row(this);
        runShx.addView(chip("执行", new View.OnClickListener() {
            @Override public void onClick(View v) { runShx(); }
        }), weighted());
        runShx.addView(chip("常用命令", new View.OnClickListener() {
            @Override public void onClick(View v) { quickShx(); }
        }), weighted());
        body.addView(runShx);
        body.addView(Ui.space(this, 0, Ui.dp(this, 16)));

        // ---------- 模板库 ----------
        body.addView(section("模板库 · " + Snippets.all().size() + " 个离线模板"));
        LinearLayout tplEntry = Ui.row(this);
        tplEntry.setPadding(Ui.dp(this, 14), Ui.dp(this, 13), Ui.dp(this, 14), Ui.dp(this, 13));
        tplEntry.setBackground(Ui.roundRect(Ui.SURFACE, 13, Ui.STROKE, this));
        LinearLayout tplCol = Ui.column(this);
        tplCol.addView(Ui.text(this, "打开模板库", 14, Ui.TEXT, true));
        tplCol.addView(Ui.text(this, "搜索 · " + Snippets.all().size() + " 个 · 8 套配色 · 点一下直接进预览", 10, Ui.TEXT3, false));
        tplEntry.addView(tplCol, Ui.lp(0, -2, 1));
        tplEntry.addView(Ui.text(this, "›", 20, Ui.TEXT3, false));
        tplEntry.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try { startActivity(new Intent(DevActivity.this, TplActivity.class)); }
                catch (Throwable t) { toast("打开失败：" + t.getMessage()); }
            }
        });
        body.addView(tplEntry);
        body.addView(Ui.space(this, 0, Ui.dp(this, 16)));

        // ---------- ADB ----------
        body.addView(section("一 · ADB / 无线调试"));
        body.addView(Ui.text(this,
                "安卓 11 起系统自带「无线调试」，可以不插线用调试通道连手机。"
                        + "但配对码和端口是系统随机生成、只在那个弹窗里显示，应用读不到，"
                        + "所以这一步必须你手动点：设置 → 系统 → 开发者选项 → 无线调试 → 使用配对码配对。",
                12, Ui.TEXT2, false));
        body.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        LinearLayout adbRow = Ui.row(this);
        adbRow.addView(chip("开发者选项", new View.OnClickListener() {
            @Override public void onClick(View v) { open(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS); }
        }), weighted());
        adbRow.addView(chip("无线调试说明", new View.OnClickListener() {
            @Override public void onClick(View v) {
                copy("adb pair 手机IP:配对端口\nadb connect 手机IP:连接端口\n"
                        + "（两条命令的端口不同，都在无线调试页面里看）");
            }
        }), weighted());
        adbRow.addView(chip("探测端口", new View.OnClickListener() {
            @Override public void onClick(View v) { probe(); }
        }), weighted());
        body.addView(adbRow);
        body.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        body.addView(Ui.text(this,
                "探测端口是直接连本机 5555 和 5037，通了说明系统里已经有 adb 服务在听；"
                        + "没通很正常，安卓 11 以后默认不开这个端口。",
                11, Ui.TEXT3, false));
        body.addView(Ui.space(this, 0, Ui.dp(this, 16)));

        // ---------- 无障碍 ----------
        body.addView(section("二 · 无障碍权限"));
        body.addView(Ui.text(this,
                "开了它，cosine 才能读到当前屏幕上的文字、才能替你在别的应用里点按钮、填输入框。"
                        + "不开启的话，下面「自动操作」用不了，其它功能不受影响。",
                12, Ui.TEXT2, false));
        body.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        LinearLayout accRow = Ui.row(this);
        accRow.addView(chip("去开启 / 关闭", new View.OnClickListener() {
            @Override public void onClick(View v) { open(Settings.ACTION_ACCESSIBILITY_SETTINGS); }
        }), weighted());
        accRow.addView(chip("读一下当前屏幕", new View.OnClickListener() {
            @Override public void onClick(View v) { readScreen(); }
        }), weighted());
        body.addView(accRow);
        body.addView(Ui.space(this, 0, Ui.dp(this, 16)));

        // ---------- 自动操作 ----------
        body.addView(section("三 · 自动操作（脚本）"));
        body.addView(Ui.text(this,
                "一行一条：等 1.5 ／ 点 登录 ／ 输 你好 ／ 划 500 1500 500 500 ／ 返回 ／ 主页。"
                        + "执行时请把要操作的应用放到前台，后台点按是系统不允许的。",
                12, Ui.TEXT2, false));
        body.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        script = area("等 1\n点 搜索");
        body.addView(script, Ui.lp(-1, Ui.dp(this, 90)));
        body.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        LinearLayout runRow = Ui.row(this);
        runRow.addView(chip("执行脚本", new View.OnClickListener() {
            @Override public void onClick(View v) { runScript(); }
        }), weighted());
        runRow.addView(chip("清空日志", new View.OnClickListener() {
            @Override public void onClick(View v) { log.setText(""); }
        }), weighted());
        body.addView(runRow);
        body.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        log = Ui.text(this, "日志会打在这里。", 11, Ui.TEXT3, false);
        log.setLineSpacing(Ui.dp(this, 3), 1f);
        log.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        log.setBackground(Ui.roundRect(Ui.SURFACE2, 10, Ui.STROKE, this));
        body.addView(log, Ui.lp(-1, -2));
        body.addView(Ui.space(this, 0, Ui.dp(this, 16)));

        // ---------- 代码助手 ----------
        body.addView(section("四 · 代码助手"));
        body.addView(Ui.text(this,
                "两种模式，差别很大，别搞混：\n"
                        + "· 离线模板：不要网络、不要 Key，按关键词出整套能跑的页面（待办、记账、计算器、倒计时、画板、登录页、轮播）。它不认识你的描述，只认关键词。\n"
                        + "· 大模型：填一个 OpenAI 兼容接口的地址和 Key，它是真的在按你的话写，能写长代码、能联系上下文。手机里没有本地模型，不接接口这件事做不到。",
                12, Ui.TEXT2, false));
        body.addView(Ui.space(this, 0, Ui.dp(this, 10)));

        LinearLayout modeRow = Ui.row(this);
        modeTpl = chip("离线模板", new View.OnClickListener() {
            @Override public void onClick(View v) { setMode(false); }
        });
        modeAi = chip("大模型", new View.OnClickListener() {
            @Override public void onClick(View v) { setMode(true); }
        });
        modeRow.addView(modeTpl, weighted());
        modeRow.addView(modeAi, weighted());
        body.addView(modeRow);
        body.addView(Ui.space(this, 0, Ui.dp(this, 10)));

        baseUrl = Ui.input(this, "接口地址，默认 https://api.openai.com/v1");
        baseUrl.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        apiKey = Ui.input(this, "Key（只存在这台手机的本地设置里）");
        apiKey.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        model = Ui.input(this, "模型名，默认 gpt-4o-mini");
        body.addView(baseUrl, Ui.lp(-1, -2));
        body.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        body.addView(apiKey, Ui.lp(-1, -2));
        body.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        body.addView(model, Ui.lp(-1, -2));
        body.addView(Ui.space(this, 0, Ui.dp(this, 10)));

        prompt = area("说清楚要什么，比如：做一个记账本，能按月统计，数据存在本地");
        body.addView(prompt, Ui.lp(-1, Ui.dp(this, 84)));
        body.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        LinearLayout kinds = Ui.row(this);
        final TextView[] kb = new TextView[1];
        TextView kindBtn = chip("模板类型：" + kind, new View.OnClickListener() {
            @Override public void onClick(View v) { pickKind(kb[0]); }
        });
        kb[0] = kindBtn;
        kinds.addView(kindBtn, weighted());
        kinds.addView(chip("生成", new View.OnClickListener() {
            @Override public void onClick(View v) { gen(kindBtn); }
        }), weighted());
        body.addView(kinds);
        body.addView(Ui.space(this, 0, Ui.dp(this, 10)));

        out = area("生成结果会出现在这里，可以直接改");
        out.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        body.addView(out, Ui.lp(-1, Ui.dp(this, 180)));
        body.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        LinearLayout saveRow = Ui.row(this);
        saveRow.addView(chip("复制", new View.OnClickListener() {
            @Override public void onClick(View v) { copy(out.getText().toString()); }
        }), weighted());
        saveRow.addView(chip("存成新工程", new View.OnClickListener() {
            @Override public void onClick(View v) { saveProject(); }
        }), weighted());
        body.addView(saveRow);

        body.addView(Ui.space(this, 0, Ui.dp(this, 18)));
        LinearLayout crashRow = Ui.row(this);
        crashRow.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        crashRow.setBackground(Ui.roundRect(Ui.SURFACE, 13, Ui.STROKE, this));
        LinearLayout crashCol = Ui.column(this);
        crashCol.addView(Ui.text(this, "上次崩溃记录", 13, Ui.TEXT, true));
        crashCol.addView(Ui.text(this, "有错误就点这里看全文，能一键复制", 10, Ui.TEXT3, false));
        crashRow.addView(crashCol, Ui.lp(0, -2, 1));
        crashRow.addView(Ui.text(this, "›", 18, Ui.TEXT3, false));
        crashRow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try { startActivity(new Intent(DevActivity.this, CrashActivity.class)); }
                catch (Throwable t) { toast("打开失败"); }
            }
        });
        body.addView(crashRow);

        sv.addView(body);
        root.addView(sv, Ui.lp(-1, 0, 1));
        setContentView(root);

        loadSettings();
        setMode(false);
        refreshStatus();
    }

    @Override protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    // ---------------- 小控件 ----------------

    private TextView section(String t) {
        TextView v = Ui.text(this, t, 13, Ui.ACCENT, true);
        v.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 8));
        return v;
    }

    private TextView chip(String t, View.OnClickListener l) {
        TextView v = Ui.text(this, t, 12, Ui.TEXT, false);
        v.setGravity(Gravity.CENTER);
        v.setPadding(Ui.dp(this, 10), Ui.dp(this, 11), Ui.dp(this, 10), Ui.dp(this, 11));
        v.setBackground(Ui.roundRect(Ui.SURFACE, 11, Ui.STROKE, this));
        v.setOnClickListener(l);
        return v;
    }

    private LinearLayout.LayoutParams weighted() {
        LinearLayout.LayoutParams lp = Ui.lp(0, -2, 1);
        lp.rightMargin = Ui.dp(this, 6);
        return lp;
    }

    private EditText area(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextSize(12);
        e.setGravity(Gravity.TOP | Gravity.START);
        e.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        e.setBackground(Ui.roundRect(Ui.SURFACE, 11, Ui.STROKE, this));
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        return e;
    }

    // ---------------- 状态 ----------------

    private void refreshStatus() {
        try {
            refreshStatus0();
        } catch (Throwable t) {
            if (status != null) status.setText("状态读取失败：" + t);
        }
    }

    private void refreshStatus0() {
        StringBuilder sb = new StringBuilder();
        int sdk = Build.VERSION.SDK_INT;
        sb.append("系统：").append(Compat.androidVersion()).append('\n');
        sb.append("无线调试：").append(sdk >= 30 ? "系统支持（安卓 11 起），配对在你手机上手动点" : "系统不支持，需要安卓 11 以上").append('\n');
        sb.append("无障碍服务：").append(AutoService.ready() ? "已开启" : "没开（读屏、自动点按都不可用）").append('\n');
        sb.append("ffmpeg 引擎：").append(Compat.FFMPEG ? "可用" : "不可用（安卓 7.0 起才有）");
        status.setText(sb.toString());
        if (shxState != null) {
            shxState.setText("Shizuku：" + Shx.stateText(this));
            shxState.setTextColor(Shx.granted() ? 0xFF1F9D63 : Ui.TEXT);
        }
    }

    // ---------------- Shizuku ----------------

    private void askShx() {
        if (!Shx.SUPPORTED) {
            toast("这套机制要安卓 7.0 以上，这台机器用不了。");
            return;
        }
        if (!Shx.installed(this)) {
            toast("先装 Shizuku，装完在里面点「启动」再回来。");
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/RikkaApps/Shizuku/releases")));
            } catch (Throwable ignored) { }
            return;
        }
        Shx.request(new Shx.OnAuth() {
            @Override public void onResult(final boolean ok, final String msg) {
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        toast(msg);
                        refreshStatus();
                        if (ok) log.setText("已授权。可以执行命令了，也可以点「一键开无障碍」。");
                    }
                });
            }
        });
    }

    private void autoAcc() {
        if (!Shx.granted()) {
            toast("先点「请求授权」。");
            return;
        }
        log.setText("正在申请权限并写无障碍开关…");
        new Thread(new Runnable() {
            @Override public void run() {
                final String r = Shx.enableAccessibilitySelf(DevActivity.this);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        log.setText(r + "\n\n如果还是没生效，回系统设置里手动勾一下 cosine 的无障碍，"
                                + "有些厂商系统只认手动勾。");
                        refreshStatus();
                    }
                });
            }
        }).start();
    }

    private void runShx() {
        final String cmd = shxCmd.getText().toString().trim();
        if (cmd.isEmpty()) {
            toast("先写命令。");
            return;
        }
        if (!Shx.granted()) {
            toast("还没授权 Shizuku。");
            return;
        }
        log.setText("执行：" + cmd + "\n…");
        new Thread(new Runnable() {
            @Override public void run() {
                final Shx.Result r = Shx.exec(cmd);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        log.setText("$ " + cmd + "\n退出码 " + r.code + "\n\n" + r.text());
                    }
                });
            }
        }).start();
    }

    private void quickShx() {
        String[] names = new String[Shx.QUICK.length];
        for (int i = 0; i < Shx.QUICK.length; i++) names[i] = Shx.QUICK[i][0];
        Ui.choice(this, "常用命令", names, null, new Ui.OnPick() {
            @Override public void onPick(String v) {
                for (String[] q : Shx.QUICK) {
                    if (q[0].equals(v)) {
                        shxCmd.setText(q[1].replace("PACKAGE", getPackageName()));
                        log.setText(q[2]);
                    }
                }
            }
        });
    }

    private void probe() {
        final StringBuilder sb = new StringBuilder();
        new Thread(new Runnable() {
            @Override public void run() {
                int[] ports = {5555, 5037};
                for (int p : ports) {
                    sb.append("127.0.0.1:").append(p).append(" → ");
                    Socket s = new Socket();
                    try {
                        s.connect(new InetSocketAddress("127.0.0.1", p), 900);
                        sb.append("通\n");
                    } catch (Throwable t) {
                        sb.append("不通\n");
                    } finally {
                        try { s.close(); } catch (Throwable ignored) { }
                    }
                }
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        log.setText(sb.toString() + "（不通是正常的，安卓 11+ 默认不开 5555）");
                    }
                });
            }
        }).start();
    }

    private void readScreen() {
        if (!AutoService.ready()) {
            log.setText("无障碍服务没开。先去「去开启 / 关闭」里打开 cosine 的服务。");
            return;
        }
        String t = AutoService.get().screenText();
        log.setText("当前应用：" + AutoService.get().currentPackage() + "\n\n" + t);
    }

    private void runScript() {
        if (!AutoService.ready()) {
            log.setText("无障碍服务没开，脚本跑不了。");
            return;
        }
        final String s = script.getText().toString();
        final List<String> buf = new ArrayList<String>();
        log.setText("开始执行…");
        new Thread(new Runnable() {
            @Override public void run() {
                final String r = AutoService.get().runScript(s, buf);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        StringBuilder sb = new StringBuilder(r).append('\n');
                        synchronized (buf) {
                            for (String line : buf) sb.append("· ").append(line).append('\n');
                        }
                        log.setText(sb.toString());
                    }
                });
            }
        }).start();
    }

    // ---------------- 代码助手 ----------------

    private void setMode(boolean ai) {
        useAi = ai;
        modeAi.setBackground(Ui.roundRect(ai ? Ui.ACCENT : Ui.SURFACE, 11, ai ? Ui.ACCENT : Ui.STROKE, this));
        modeAi.setTextColor(ai ? 0xFFFFFFFF : Ui.TEXT);
        modeTpl.setBackground(Ui.roundRect(ai ? Ui.SURFACE : Ui.ACCENT, 11, ai ? Ui.STROKE : Ui.ACCENT, this));
        modeTpl.setTextColor(ai ? Ui.TEXT : 0xFFFFFFFF);
        int vis = ai ? View.VISIBLE : View.GONE;
        baseUrl.setVisibility(vis);
        apiKey.setVisibility(vis);
        model.setVisibility(vis);
    }

    private void pickKind(final TextView kindBtn) {
        Ui.choice(this, "模板类型", LocalGen.KINDS, kind, new Ui.OnPick() {
            @Override public void onPick(String v) {
                kind = v;
                kindBtn.setText("模板类型：" + kind);
            }
        });
    }

    private void gen(final TextView kindBtn) {
        final String p = prompt.getText().toString().trim();
        if (p.isEmpty() && !useAi) {
            toast("先写一句你要什么。");
            return;
        }
        if (p.isEmpty()) {
            toast("先写一句你要什么。");
            return;
        }
        kindBtn.setBackground(Ui.roundRect(Ui.SURFACE2, 11, Ui.STROKE, this));
        kindBtn.setText("生成中…");
        if (!useAi) {
            final String code = LocalGen.generate(p, kind);
            out.setText(code);
            kindBtn.setText("模板类型：" + kind);
            toast("离线模板生成好了，共 " + code.split("\n").length + " 行");
            return;
        }
        saveSettings();
        Ai.ask(p, baseUrl.getText().toString(), apiKey.getText().toString(),
                model.getText().toString(), 120, new Ai.Cb() {
                    @Override public void done(final boolean ok, final String content, final String err) {
                        runOnUiThread(new Runnable() {
                            @Override public void run() {
                                kindBtn.setText("生成");
                                if (!ok) {
                                    out.setText("生成失败：\n" + err
                                            + "\n\n常见原因：Key 不对、地址少了 /v1、这台手机连不上网、"
                                            + "或者这个中转站不支持 chat/completions 这个路径。");
                                    return;
                                }
                                out.setText(content);
                                toast("生成好了，共 " + content.split("\n").length + " 行");
                            }
                        });
                    }
                });
    }

    private void saveProject() {
        String code = out.getText().toString();
        if (code.trim().isEmpty()) {
            toast("还没有生成内容。");
            return;
        }
        String name = "助手生成-" + new java.text.SimpleDateFormat("MMdd-HHmm", java.util.Locale.CHINA)
                .format(new java.util.Date());
        Store.Project p = Store.create(this, name, "top.cosine." + System.currentTimeMillis() % 100000, "");
        try {
            Store.writeText(p.mainFile(), code);
            toast("已存成工程：" + name);
        } catch (Throwable t) {
            toast("存失败：" + t.getMessage());
        }
    }

    private void loadSettings() {
        android.content.SharedPreferences sp = getSharedPreferences("cosine", MODE_PRIVATE);
        baseUrl.setText(sp.getString("aiBase", ""));
        apiKey.setText(sp.getString("aiKey", ""));
        model.setText(sp.getString("aiModel", ""));
    }

    private void saveSettings() {
        getSharedPreferences("cosine", MODE_PRIVATE).edit()
                .putString("aiBase", baseUrl.getText().toString().trim())
                .putString("aiKey", apiKey.getText().toString().trim())
                .putString("aiModel", model.getText().toString().trim())
                .apply();
    }

    // ---------------- 工具 ----------------

    private void open(String action) {
        try {
            startActivity(new Intent(action));
        } catch (Throwable t) {
            toast("打不开这个系统页面，去 设置 → 系统 里手动找。");
        }
    }

    private void copy(String s) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("cosine", s));
            toast("已复制");
        } catch (Throwable t) {
            toast("复制失败");
        }
    }

    private void toast(String s) {
        android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show();
    }
}