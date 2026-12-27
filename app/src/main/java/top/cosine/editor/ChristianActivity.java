package top.cosine.editor;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Christian：手机上的 3D 场景模块总入口。
 *
 * 一个页面把这条线走完：装引擎 → 登录 → 建场景 → 进编辑器 → 导出（HTML / APK / Windows / Linux）
 * → 传 GitHub。iOS 只出说明，原因在页底写着，不糊弄。
 */
public class ChristianActivity extends Activity {

    private LinearLayout page;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private ChristianCore.PairSession pair;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);
        page = Ui.column(this);
        page.setPadding(Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 30));
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        sv.addView(page);
        setContentView(sv);
        build();
    }

    @Override protected void onResume() {
        super.onResume();
        build();
    }

    @Override protected void onDestroy() {
        if (pair != null) { try { pair.close(); } catch (Throwable ignored) { } }
        super.onDestroy();
    }

    // ---------------- 页面 ----------------

    private void build() {
        page.removeAllViews();
        page.addView(header());
        page.addView(gap(16));
        page.addView(envCard());
        page.addView(gap(12));
        page.addView(engineCard());
        page.addView(gap(12));
        page.addView(pluginCard());
        page.addView(gap(12));
        page.addView(accountCard());
        page.addView(gap(12));
        page.addView(pairCard());
        page.addView(gap(18));
        page.addView(sceneSection());
        page.addView(gap(18));
        page.addView(githubCard());
        page.addView(gap(18));
        page.addView(limitsCard());
    }

    private View header() {
        LinearLayout col = Ui.column(this);
        LinearLayout row = Ui.row(this);
        row.addView(Ui.text(this, "Christian", 22, Ui.TEXT, true), Ui.lp(0, -2, 1f));
        TextView tag = Ui.text(this, "引擎 " + ChristianCore.ENGINE_VER, 11, Ui.ACCENT, true);
        tag.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4));
        tag.setBackground(Ui.roundRect(0x142F6BFF, 20, this));
        row.addView(tag);
        col.addView(row);
        col.addView(Ui.text(this, "在手机上搭 3D 场景，导出成 HTML / 安卓包 / 电脑包", 12, Ui.TEXT2, false));
        return col;
    }

    private View card(String title, String sub) {
        LinearLayout c = Ui.column(this);
        c.setPadding(Ui.dp(this, 14), Ui.dp(this, 13), Ui.dp(this, 14), Ui.dp(this, 13));
        c.setBackground(Ui.roundRect(Ui.SURFACE, 14, Ui.STROKE, this));
        if (title != null) c.addView(Ui.text(this, title, 14, Ui.TEXT, true));
        if (sub != null) {
            TextView s = Ui.text(this, sub, 11, Ui.TEXT3, false);
            s.setPadding(0, Ui.dp(this, 4), 0, 0);
            c.addView(s);
        }
        return c;
    }

    private View envCard() {
        LinearLayout c = (LinearLayout) card("这台手机的运行环境", null);
        String[][] rows = {
                {"系统", ChristianCore.androidName() + "（API " + android.os.Build.VERSION.SDK_INT + "）"},
                {"CPU 架构", ChristianCore.abi()},
                {"画质档", ChristianCore.qualityText()},
                {"渲染方式", "本机 WebView + WebGL，不联网"}
        };
        for (String[] r : rows) {
            LinearLayout line = Ui.row(this);
            line.setPadding(0, Ui.dp(this, 5), 0, Ui.dp(this, 5));
            TextView k = Ui.text(this, r[0], 12, Ui.TEXT3, false);
            line.addView(k, Ui.lp(Ui.dp(this, 72), -2));
            line.addView(Ui.text(this, r[1], 12, Ui.TEXT, false), Ui.lp(0, -2, 1f));
            c.addView(line);
        }
        c.addView(Ui.text(this, "画质档是按系统版本自动定的：安卓 5.x / 6 的 WebView 跑 WebGL 容易掉帧，"
                + "所以那些机器自动关阴影、把像素比压到 1。", 11, Ui.TEXT3, false));
        return c;
    }

    private View engineCard() {
        final boolean ready = ChristianCore.engineReady(this);
        LinearLayout c = (LinearLayout) card("引擎资源（单独下载，不占安装包）",
                ready ? "已就绪 · " + ChristianCore.engineInstalledAt(this)
                      : "第一次用要联网下载约 200KB（three.js + 编辑器 + 播放器），装一次之后离线可用");
        final ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setVisibility(View.GONE);
        final TextView line = Ui.text(this, "", 11, Ui.TEXT3, false);

        TextView btn = Ui.button(this, ready ? "重新下载并覆盖" : "下载引擎资源", true);
        btn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(final View v) {
                v.setEnabled(false);
                bar.setVisibility(View.VISIBLE);
                bar.setProgress(0);
                line.setText("开始下载…");
                new Thread(new Runnable() {
                    @Override public void run() {
                        try {
                            String path = ChristianCore.installEngine(ChristianActivity.this, new ChristianCore.Step() {
                                @Override public void onStep(final int pct, final String text) {
                                    ui.post(new Runnable() {
                                        @Override public void run() {
                                            bar.setProgress(pct);
                                            line.setText(text);
                                        }
                                    });
                                }
                            });
                            ui.post(new Runnable() {
                                @Override public void run() {
                                    Ui.toast(ChristianActivity.this, "引擎就绪，可以进场景编辑了");
                                    bar.setVisibility(View.GONE);
                                    build();
                                }
                            });
                            Journal.log(ChristianActivity.this, "CHRISTIAN", "引擎资源",
                                    path, "解出引擎资源", null);
                        } catch (final Throwable t) {
                            ui.post(new Runnable() {
                                @Override public void run() {
                                    bar.setVisibility(View.GONE);
                                    line.setText("没装好：" + t.getMessage());
                                    v.setEnabled(true);
                                }
                            });
                        }
                    }
                }).start();
            }
        });
        c.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        c.addView(btn, Ui.lp(-1, -2));

        TextView importZip = Ui.button(this, "没网？导入 engine-3.zip", false);
        LinearLayout.LayoutParams zipLp = Ui.lp(-1, -2);
        zipLp.topMargin = Ui.dp(this, 8);
        importZip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                    i.setType("*/*");
                    startActivityForResult(i, 4321);
                } catch (Throwable t) {
                    Ui.toast(ChristianActivity.this, "打不开文件选择器");
                }
            }
        });
        c.addView(importZip, zipLp);

        c.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        c.addView(bar);
        c.addView(line);
        final TextView zipLine = Ui.text(this, "引擎包下载地址：" + ChristianCore.ENGINE_URL, 10, Ui.TEXT3, false);
        zipLine.setTextIsSelectable(true);
        zipLine.setPadding(0, Ui.dp(this, 6), 0, 0);
        c.addView(zipLine);
        return c;
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 4321 || res != RESULT_OK || data == null || data.getData() == null) return;
        try {
            java.io.File tmp = new java.io.File(getCacheDir(), "engine-import.zip");
            java.io.InputStream in = getContentResolver().openInputStream(data.getData());
            java.io.FileOutputStream os = new java.io.FileOutputStream(tmp);
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            in.close();
            os.close();
            ChristianCore.installEngineFromZip(this, tmp, null);
            Ui.toast(this, "引擎装好了");
            build();
        } catch (Throwable t) {
            Ui.toast(this, "导入失败：" + t.getMessage());
        }
    }

    private View pluginCard() {
        LinearLayout c = (LinearLayout) card("插件与资源",
                "按系统版本自动选档；每条都能在「" + shortPath(ChristianCore.engineDir(this)) + "」里找到实体文件");
        List<String[]> list = ChristianCore.plugins(this);
        for (String[] p : list) {
            LinearLayout row = Ui.row(this);
            row.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
            LinearLayout col = Ui.column(this);
            col.addView(Ui.text(this, p[0], 13, Ui.TEXT, true));
            TextView d = Ui.text(this, p[3] + " · " + p[1], 10, Ui.TEXT3, false);
            d.setPadding(0, Ui.dp(this, 3), 0, 0);
            col.addView(d);
            row.addView(col, Ui.lp(0, -2, 1f));
            TextView sz = Ui.text(this, p[2], 11, Ui.TEXT2, false);
            row.addView(sz);
            c.addView(row);
            Ui.divider(c, this);
        }
        c.addView(Ui.text(this, "说明：这几个文件来自单独下载的引擎包（engine-" + ChristianCore.ENGINE_VER
                + ".zip），不在安装包里，所以 APK 小了一截；装好之后编辑器离线就能跑。"
                + "「按系统版本选档」指的是画质档，不是换安装包。", 11, Ui.TEXT3, false));
        return c;
    }

    private View accountCard() {
        LinearLayout c = (LinearLayout) card("账号（只存在这台手机）", null);
        if (ChristianCore.loggedIn(this)) {
            c.addView(Ui.text(this, ChristianCore.user(this), 15, Ui.TEXT, true));
            String email = ChristianCore.sp(this).getString("email", "");
            String phone = ChristianCore.sp(this).getString("phone", "");
            StringBuilder sb = new StringBuilder();
            if (!email.isEmpty()) sb.append(email);
            if (!phone.isEmpty()) sb.append(sb.length() > 0 ? " · " : "").append(phone);
            if (sb.length() > 0) c.addView(Ui.text(this, sb.toString(), 11, Ui.TEXT3, false));

            c.addView(Ui.space(this, 0, Ui.dp(this, 10)));
            LinearLayout row = Ui.row(this);
            TextView ori = Ui.button(this, ChristianCore.landscape(this) ? "当前：横屏" : "当前：竖屏", false);
            ori.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    ChristianCore.setOrient(ChristianActivity.this, !ChristianCore.landscape(ChristianActivity.this));
                    build();
                }
            });
            row.addView(ori, Ui.lp(0, -2, 1f));
            TextView out = Ui.button(this, "退出账号", false);
            out.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    ChristianCore.logout(ChristianActivity.this);
                    build();
                    Ui.toast(ChristianActivity.this, "已退出（工程和导出的文件都还在）");
                }
            });
            row.addView(out, Ui.lp(0, -2, 1f));
            c.addView(row, Ui.lp(-1, -2));
            c.addView(Ui.text(this, "换横屏 / 竖屏会影响编辑器和导出播放器的画面方向。", 11, Ui.TEXT3, false));
        } else {
            c.addView(Ui.text(this, "还没登录。注册只要一个用户名，邮箱和手机号选填。",
                    12, Ui.TEXT2, false));
            c.addView(Ui.space(this, 0, Ui.dp(this, 10)));
            TextView btn = Ui.button(this, "注册 / 登录", true);
            btn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { showRegister(); }
            });
            c.addView(btn, Ui.lp(-1, -2));
        }
        return c;
    }

    private void showRegister() {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "注册 Christian 账号", 17, Ui.TEXT, true));
        box.addView(Ui.text(this, "这不是联网账号：用户名、邮箱、手机号只写进本机设置，不会上传到任何服务器。",
                11, Ui.TEXT3, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 12)));

        final EditText user = Ui.input(this, "用户名（必填）");
        final EditText email = Ui.input(this, "邮箱（选填）");
        email.setInputType(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        final EditText phone = Ui.input(this, "手机号（选填，11 位）");
        phone.setInputType(InputType.TYPE_CLASS_PHONE);
        box.addView(user, Ui.lp(-1, -2));
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        box.addView(email, Ui.lp(-1, -2));
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        box.addView(phone, Ui.lp(-1, -2));
        box.addView(Ui.space(this, 0, Ui.dp(this, 12)));

        box.addView(Ui.label(this, "画面方向"));
        box.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        final boolean[] land = {ChristianCore.landscape(this)};
        LinearLayout orow = Ui.row(this);
        final TextView bPort = Ui.button(this, "竖屏", !land[0]);
        final TextView bLand = Ui.button(this, "横屏", land[0]);
        bPort.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { land[0] = false; restyle(bPort, bLand, false); }
        });
        bLand.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { land[0] = true; restyle(bPort, bLand, true); }
        });
        orow.addView(bPort, Ui.lp(0, -2, 1f));
        orow.addView(Ui.space(this, Ui.dp(this, 8), 0));
        orow.addView(bLand, Ui.lp(0, -2, 1f));
        box.addView(orow, Ui.lp(-1, -2));

        box.addView(Ui.space(this, 0, Ui.dp(this, 14)));
        final Dialog d = Ui.sheet(this, box);
        TextView ok = Ui.button(this, "完成注册", true);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String u = user.getText().toString().trim();
                String em = email.getText().toString().trim();
                String ph = phone.getText().toString().trim();
                if (u.length() < 2) { Ui.toast(ChristianActivity.this, "用户名至少 2 个字"); return; }
                if (!em.isEmpty() && em.indexOf('@') < 0) { Ui.toast(ChristianActivity.this, "邮箱格式看着不对"); return; }
                if (!ph.isEmpty() && ph.length() != 11) { Ui.toast(ChristianActivity.this, "手机号要 11 位"); return; }
                ChristianCore.register(ChristianActivity.this, u, em, ph);
                ChristianCore.setOrient(ChristianActivity.this, land[0]);
                d.dismiss();
                build();
                Ui.toast(ChristianActivity.this, "注册好了，欢迎 " + u);
            }
        });
        box.addView(ok, Ui.lp(-1, -2));
    }

    private void restyle(TextView a, TextView b, boolean land) {
        a.setBackground(Ui.roundRect(!land ? Ui.ACCENT : Ui.SURFACE2, 10,
                !land ? Ui.ACCENT : Ui.STROKE, this));
        a.setTextColor(!land ? 0xFFFFFFFF : Ui.TEXT);
        b.setBackground(Ui.roundRect(land ? Ui.ACCENT : Ui.SURFACE2, 10,
                land ? Ui.ACCENT : Ui.STROKE, this));
        b.setTextColor(land ? 0xFFFFFFFF : Ui.TEXT);
    }

    private View pairCard() {
        LinearLayout c = (LinearLayout) card("在电脑上登录（局域网配对）",
                "手机开一个只在同一个 WiFi 里能访问的小服务，电脑用一条命令把配对码送过来");
        final LinearLayout body = Ui.column(this);
        TextView btn = Ui.button(this, "生成配对码", true);
        btn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (pair != null) { pair.close(); pair = null; }
                body.removeAllViews();
                try {
                    pair = ChristianCore.startPair(new ChristianCore.PairCb() {
                        @Override public void onResult(final boolean ok, final String msg) {
                            ui.post(new Runnable() {
                                @Override public void run() {
                                    if (pair != null) { pair.close(); pair = null; }
                                    build();
                                    Ui.toast(ChristianActivity.this, msg);
                                }
                            });
                        }
                    });
                    body.addView(Ui.space(ChristianActivity.this, 0, Ui.dp(ChristianActivity.this, 10)));
                    TextView code = Ui.text(ChristianActivity.this, pair.code, 30, Ui.ACCENT, true);
                    code.setLetterSpacing(0.22f);
                    body.addView(code);
                    body.addView(Ui.text(ChristianActivity.this,
                            "在电脑的 cmd 里粘这条命令，回车：", 11, Ui.TEXT3, false));
                    final TextView cmd = Ui.text(ChristianActivity.this, pair.cmd, 11, Ui.TEXT, false);
                    cmd.setPadding(Ui.dp(ChristianActivity.this, 10), Ui.dp(ChristianActivity.this, 8),
                            Ui.dp(ChristianActivity.this, 10), Ui.dp(ChristianActivity.this, 8));
                    cmd.setBackground(Ui.roundRect(Ui.SURFACE2, 8, Ui.STROKE, ChristianActivity.this));
                    body.addView(cmd, Ui.lp(-1, -2));
                    TextView copy = Ui.button(ChristianActivity.this, "复制命令", false);
                    copy.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            android.content.ClipboardManager cm =
                                    (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("cmd", pair.cmd));
                            Ui.toast(ChristianActivity.this, "命令已复制");
                        }
                    });
                    body.addView(Ui.space(ChristianActivity.this, 0, Ui.dp(ChristianActivity.this, 8)));
                    body.addView(copy, Ui.lp(-1, -2));
                    body.addView(Ui.text(ChristianActivity.this,
                            "配对码 2 分钟内有效；电脑和手机必须连同一个 WiFi。电脑上没有 curl 就用浏览器打开这条地址。",
                            11, Ui.TEXT3, false));
                } catch (Throwable t) {
                    body.addView(Ui.text(ChristianActivity.this, "配对服务起不来：" + t.getMessage(),
                            11, Ui.DANGER, false));
                }
            }
        });
        c.addView(btn, Ui.lp(-1, -2));
        c.addView(body);
        return c;
    }

    private View sceneSection() {
        LinearLayout c = Ui.column(this);
        LinearLayout head = Ui.row(this);
        head.addView(Ui.text(this, "我的 3D 场景", 16, Ui.TEXT, true), Ui.lp(0, -2, 1f));
        TextView add = Ui.button(this, "新建", true);
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showNewScene(); }
        });
        head.addView(add);
        c.addView(head);
        c.addView(Ui.space(this, 0, Ui.dp(this, 8)));

        if (!ChristianCore.engineReady(this)) {
            c.addView(Ui.text(this, "先把上面的引擎资源解出来，不然编辑器打不开。", 12, Ui.TEXT2, false));
            return c;
        }

        List<String> scenes = ChristianCore.listScenes(this);
        if (scenes.isEmpty()) {
            c.addView(Ui.text(this, "还没有场景。点「新建」，会自动给一个基础城市，再自己改。",
                    12, Ui.TEXT3, false));
            return c;
        }
        for (final String name : scenes) {
            String json = ChristianCore.readScene(this, name);
            int n = ChristianCore.countItems(json);
            LinearLayout row = Ui.row(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(this, 12), Ui.dp(this, 11), Ui.dp(this, 12), Ui.dp(this, 11));
            row.setBackground(Ui.roundRect(Ui.SURFACE, 12, Ui.STROKE, this));
            LinearLayout col = Ui.column(this);
            col.addView(Ui.text(this, name, 14, Ui.TEXT, true));
            TextView sub = Ui.text(this, n + " 个物件 · " + ChristianCore.sizeText(
                    new File(ChristianCore.scenesDir(this), Store.safeName(name) + ".json").length()),
                    10, Ui.TEXT3, false);
            sub.setPadding(0, Ui.dp(this, 3), 0, 0);
            col.addView(sub);
            row.addView(col, Ui.lp(0, -2, 1f));
            TextView exp = Ui.text(this, "导出", 12, Ui.ACCENT, true);
            exp.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6));
            exp.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { showExportMenu(name); }
            });
            row.addView(exp);
            TextView open = Ui.text(this, "编辑 ›", 12, Ui.TEXT2, true);
            open.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), 0, Ui.dp(this, 6));
            open.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openEditor(name, false); }
            });
            row.addView(open);
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) { confirmDelete(name); return true; }
            });
            LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
            lp.bottomMargin = Ui.dp(this, 8);
            c.addView(row, lp);
        }
        c.addView(Ui.text(this, "长按一行可以删除场景。场景文件在 " + shortPath(ChristianCore.scenesDir(this))
                + "，是自己的 json，可以拷走。", 11, Ui.TEXT3, false));
        return c;
    }

    private void showNewScene() {
        final EditText in = Ui.input(this, "场景名，比如 我的城市");
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "新建 3D 场景", 17, Ui.TEXT, true));
        box.addView(Ui.text(this, "会先给一个基础城市（楼房、树、路灯），进去后随便改。", 11, Ui.TEXT3, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 12)));
        box.addView(in, Ui.lp(-1, -2));
        box.addView(Ui.space(this, 0, Ui.dp(this, 12)));
        final Dialog d = Ui.sheet(this, box);
        TextView ok = Ui.button(this, "建立并进编辑器", true);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String n = in.getText().toString().trim();
                if (n.isEmpty()) { Ui.toast(ChristianActivity.this, "先写个名字"); return; }
                File f = new File(ChristianCore.scenesDir(ChristianActivity.this), Store.safeName(n) + ".json");
                if (f.exists()) { Ui.toast(ChristianActivity.this, "这个名字已经有场景了"); return; }
                try {
                    ChristianCore.writeScene(ChristianActivity.this, n, ChristianCore.blankScene());
                } catch (Throwable t) {
                    Ui.toast(ChristianActivity.this, "建不了：" + t.getMessage());
                    return;
                }
                d.dismiss();
                openEditor(n, true);
            }
        });
        box.addView(ok, Ui.lp(-1, -2));
    }

    private void openEditor(String name, boolean isNew) {
        if (!ChristianCore.engineReady(this)) {
            Ui.toast(this, "引擎还没解出来，先点上面的按钮");
            return;
        }
        if (!ChristianCore.loggedIn(this)) {
            Ui.toast(this, "先注册 / 登录一下再进编辑器");
            showRegister();
            return;
        }
        Intent i = new Intent(this, ChristianEditActivity.class);
        i.putExtra(ChristianEditActivity.EXTRA_SCENE, name);
        i.putExtra(ChristianEditActivity.EXTRA_NEW, isNew);
        startActivity(i);
    }

    private void confirmDelete(final String name) {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "删除「" + name + "」？", 17, Ui.TEXT, true));
        box.addView(Ui.text(this, "场景的 json 文件会一起删掉，删了找不回来。", 11, Ui.TEXT3, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 12)));
        final Dialog d = Ui.sheet(this, box);
        LinearLayout row = Ui.row(this);
        TextView no = Ui.button(this, "不删", false);
        no.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        TextView yes = Ui.button(this, "删除", false);
        yes.setTextColor(Ui.DANGER);
        yes.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ChristianCore.deleteScene(ChristianActivity.this, name);
                d.dismiss();
                build();
                Ui.toast(ChristianActivity.this, "已删除");
            }
        });
        row.addView(no, Ui.lp(0, -2, 1f));
        row.addView(yes, Ui.lp(0, -2, 1f));
        box.addView(row, Ui.lp(-1, -2));
    }

    private void showExportMenu(final String name) {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "导出「" + name + "」", 17, Ui.TEXT, true));
        box.addView(Ui.text(this, "全部导到 " + shortPath(ChristianCore.exportDir(this)), 11, Ui.TEXT3, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        final Dialog d = Ui.sheet(this, box);
        String[] names = {"单文件 HTML（双击就开）", "安卓 APK（装到手机上）",
                "Windows 包（启动.bat / 安装.cmd）", "Linux·macOS 包（启动.sh）",
                "iOS 打包说明（不出包，写清原因）"};
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            LinearLayout row = Ui.row(this);
            row.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
            row.setBackground(Ui.roundRect(Ui.SURFACE2, 12, Ui.STROKE, this));
            row.addView(Ui.text(this, names[i], 13.5f, Ui.TEXT, true), Ui.lp(0, -2, 1f));
            row.addView(Ui.text(this, "›", 18, Ui.TEXT3, false));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    d.dismiss();
                    ChristianExport.run(ChristianActivity.this, idx, name, null);
                }
            });
            LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
            lp.bottomMargin = Ui.dp(this, 8);
            box.addView(row, lp);
        }
    }

    private View githubCard() {
        LinearLayout c = (LinearLayout) card("传到 GitHub 仓库",
                "用 GitHub 的 Contents 接口，令牌只存这台手机；传的是你已经导出的文件");
        final EditText repo = Ui.input(this, "仓库，写成 用户名/仓库名");
        repo.setText(ChristianCore.sp(this).getString("gh_repo", ""));
        final EditText token = Ui.input(this, "个人令牌（repo 权限）");
        token.setText(ChristianCore.sp(this).getString("gh_token", ""));
        final EditText prefix = Ui.input(this, "仓库里的目录，比如 cosine/christian/");
        prefix.setText(ChristianCore.sp(this).getString("gh_prefix", "cosine/christian/"));

        c.addView(repo, Ui.lp(-1, -2));
        c.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        c.addView(token, Ui.lp(-1, -2));
        c.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        c.addView(prefix, Ui.lp(-1, -2));
        c.addView(Ui.space(this, 0, Ui.dp(this, 10)));

        TextView go = Ui.button(this, "选择要上传的文件", true);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String r = repo.getText().toString().trim();
                String t = token.getText().toString().trim();
                String p = prefix.getText().toString().trim();
                if (r.indexOf('/') <= 0) { Ui.toast(ChristianActivity.this, "仓库要写成 用户名/仓库名"); return; }
                if (t.length() < 8) { Ui.toast(ChristianActivity.this, "令牌太短，先填对"); return; }
                ChristianCore.sp(ChristianActivity.this).edit()
                        .putString("gh_repo", r).putString("gh_token", t).putString("gh_prefix", p).apply();
                showPickExport(r, t, p);
            }
        });
        c.addView(go, Ui.lp(-1, -2));

        final File[] exports = exportFiles();
        c.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        c.addView(Ui.text(this, exports.length == 0
                ? "导出目录还是空的，先在上面导一个出来。"
                : "导出目录里现在有 " + exports.length + " 个文件，点上面按钮挑一个上传。",
                11, Ui.TEXT3, false));
        return c;
    }

    private File[] exportFiles() {
        File dir = ChristianCore.exportDir(this);
        File[] fs = dir.listFiles();
        if (fs == null) return new File[0];
        List<File> list = new ArrayList<>();
        for (File f : fs) if (f.isFile()) list.add(f);
        java.util.Collections.sort(list, new java.util.Comparator<File>() {
            @Override public int compare(File a, File b) { return Long.compare(b.lastModified(), a.lastModified()); }
        });
        return list.toArray(new File[0]);
    }

    private void showPickExport(final String repo, final String token, final String prefix) {
        final File[] fs = exportFiles();
        if (fs.length == 0) { Ui.toast(this, "导出目录是空的"); return; }
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "要传哪个文件", 17, Ui.TEXT, true));
        box.addView(Ui.text(this, "传到 " + repo + " 的 " + (prefix.isEmpty() ? "根目录" : prefix), 11, Ui.TEXT3, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        final Dialog d = Ui.sheet(this, box);
        for (final File f : fs) {
            LinearLayout row = Ui.row(this);
            row.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
            row.setBackground(Ui.roundRect(Ui.SURFACE2, 10, Ui.STROKE, this));
            LinearLayout col = Ui.column(this);
            col.addView(Ui.text(this, f.getName(), 12.5f, Ui.TEXT, true));
            col.addView(Ui.text(this, ChristianCore.sizeText(f.length()), 10, Ui.TEXT3, false));
            row.addView(col, Ui.lp(0, -2, 1f));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    d.dismiss();
                    uploadOne(repo, token, prefix, f);
                }
            });
            LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
            lp.bottomMargin = Ui.dp(this, 6);
            box.addView(row, lp);
        }
        TextView all = Ui.button(this, "全部上传", false);
        all.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                uploadAll(repo, token, prefix, fs);
            }
        });
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        box.addView(all, Ui.lp(-1, -2));
    }

    private void uploadOne(String repo, String token, String prefix, File f) {
        Ui.toast(this, "开始上传 " + f.getName());
        ChristianCore.githubUpload(token, repo, prefix + f.getName(), f, null, new ChristianCore.GHCb() {
            @Override public void onDone(final boolean ok, final String msg) {
                ui.post(new Runnable() {
                    @Override public void run() {
                        showNote(ok ? "上传成功" : "上传失败", msg, ok);
                    }
                });
            }
        });
    }

    private void uploadAll(String repo, String token, String prefix, File[] fs) {
        Ui.toast(this, "开始上传 " + fs.length + " 个文件");
        List<File> list = new ArrayList<>();
        for (File f : fs) list.add(f);
        ChristianCore.githubUploadMany(token, repo, prefix, list, new ChristianCore.GHCb() {
            @Override public void onDone(final boolean ok, final String msg) {
                ui.post(new Runnable() {
                    @Override public void run() { showNote(ok ? "上传完成" : "部分没传上去", msg, ok); }
                });
            }
        });
    }

    private void showNote(String title, String msg, boolean good) {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, title, 17, good ? Ui.TEXT : Ui.DANGER, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        box.addView(Ui.text(this, msg, 12, Ui.TEXT2, false));
        Ui.sheet(this, box);
    }

    private View limitsCard() {
        LinearLayout c = (LinearLayout) card("这个模块能做到什么，做不到什么", null);
        String[] ok = {
                "能在手机上搭 3D 场景：方块、长方体、圆柱、球、楼房、围墙、台阶、桥、树、路灯、水面",
                "能改位置、高度、旋转、大小、颜色，能复制和删除",
                "能导出单文件 HTML、安卓 APK、Windows 包、Linux·macOS 包",
                "导出前会按系统版本选画质档，老机型不至于卡死"
        };
        String[] no = {
                "不能把 Unity 工程导进来，也不会编译 Unity 的 C# 脚本",
                "iOS 不能在这里出包：签名要 Mac + Xcode，手机上做不了",
                "安卓包用的是 cosine 的壳 + WebView，不是原生 OpenGL 工程",
                "「大型游戏」的规模受手机内存和 WebGL 限制，手机上的上限比电脑低很多"
        };
        c.addView(Ui.text(this, "做得到", 12, 0xFF1F9D63, true));
        for (String s : ok) c.addView(bullet(s));
        c.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        c.addView(Ui.text(this, "做不到（先说清楚，省得你按错的预期用）", 12, Ui.DANGER, true));
        for (String s : no) c.addView(bullet(s));
        return c;
    }

    private TextView bullet(String s) {
        TextView t = Ui.text(this, "· " + s, 11.5f, Ui.TEXT2, false);
        t.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        t.setLineSpacing(Ui.dp(this, 2), 1f);
        return t;
    }

    // ---------------- 小工具 ----------------

    private View gap(int dp) { return Ui.space(this, 0, Ui.dp(this, dp)); }

    private static String shortPath(File f) {
        String p = f.getAbsolutePath();
        int i = p.indexOf("/Cosine/");
        return i >= 0 ? p.substring(i + 1) : p;
    }
}
