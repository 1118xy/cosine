package top.cosine.editor;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * WIFI 版主页：网络、热点、测速、传文件、蓝牙、卫星。
 *
 * 这里所有能力都是系统公开接口：不 root、不 adb、不开无障碍。
 * 也正因为如此，有几件事系统根本不给普通应用做（看下面「做不到的」），
 * 页面上照实写，不拿假按钮糊弄。
 */
public class WifiActivity extends android.app.Activity {

    private TextView head, wlTitle, wlList, btList, btState, satText, log, pill;
    private LinearLayout listBox;
    private FileShareServer share;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final List<NetCore.Ap> aps = new ArrayList<NetCore.Ap>();
    private final List<BtCore.Dev> bts = new ArrayList<BtCore.Dev>();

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
        t.addView(Ui.text(this, "WIFI 版", 17, Ui.TEXT, true));
        t.addView(Ui.text(this, "网络 · 蓝牙 · 传文件 · 卫星", 10, Ui.TEXT3, false));
        LinearLayout.LayoutParams tlp = Ui.lp(0, -2, 1);
        tlp.leftMargin = Ui.dp(this, 8);
        bar.addView(t, tlp);
        TextView perm = Ui.action(this, "权限", Ui.ACCENT);
        perm.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { askAll(); }
        });
        bar.addView(perm);
        root.addView(bar);

        ScrollView sv = new ScrollView(this);
        LinearLayout body = Ui.column(this);
        body.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), Ui.dp(this, 28));

        // 状态
        head = card(body, "当前网络");
        // WiFi 扫描
        body.addView(h2("WiFi 扫描"));
        LinearLayout wf = Ui.row(this);
        wf.addView(btn("扫描附近 WiFi", new View.OnClickListener() {
            @Override public void onClick(View v) { scan(); }
        }), weight());
        wf.addView(btn("开热点", new View.OnClickListener() {
            @Override public void onClick(View v) { hotspot(); }
        }), weight());
        body.addView(wf);
        wlTitle = Ui.text(this, "还没扫描", 11, Ui.TEXT3, false);
        wlTitle.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 4));
        body.addView(wlTitle);
        listBox = Ui.column(this);
        body.addView(listBox);

        // 测速 / 流量
        body.addView(h2("测速与流量"));
        LinearLayout sp = Ui.row(this);
        sp.addView(btn("测一下速度", new View.OnClickListener() {
            @Override public void onClick(View v) { speed(); }
        }), weight());
        sp.addView(btn("流量统计", new View.OnClickListener() {
            @Override public void onClick(View v) {
                log.setText(NetCore.traffic(WifiActivity.this));
            }
        }), weight());
        body.addView(sp);

        // 传文件
        body.addView(h2("局域网传文件"));
        body.addView(Ui.text(this,
                "开一个网址，同一个 WiFi 下的电脑或别人的手机用浏览器打开，就能往这台手机上传文件，"
                        + "也能看到、下载手机里的文件。关掉这个页面服务就停。", 11, Ui.TEXT3, false));
        LinearLayout fs = Ui.row(this);
        fs.addView(btn("开服务", new View.OnClickListener() {
            @Override public void onClick(View v) { shareStart(); }
        }), weight());
        fs.addView(btn("关服务", new View.OnClickListener() {
            @Override public void onClick(View v) { shareStop(); }
        }), weight());
        body.addView(fs);

        // 蓝牙
        body.addView(h2("蓝牙"));
        btState = Ui.text(this, "", 12, Ui.TEXT2, false);
        body.addView(btState);
        btList = Ui.text(this, "", 12, Ui.TEXT2, false);
        btList.setPadding(0, Ui.dp(this, 6), 0, 0);
        body.addView(btList);
        LinearLayout bt = Ui.row(this);
        bt.addView(btn("刷新已配对", new View.OnClickListener() {
            @Override public void onClick(View v) { loadBt(); }
        }), weight());
        bt.addView(btn("扫附近设备", new View.OnClickListener() {
            @Override public void onClick(View v) { scanBt(); }
        }), weight());
        bt.addView(btn("收文件", new View.OnClickListener() {
            @Override public void onClick(View v) { btReceive(); }
        }), weight());
        body.addView(bt);

        // 防护中心：TCG / AVD / OCDT
        body.addView(h2("防护中心"));
        LinearLayout sh = Ui.row(this);
        sh.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 6));
        LinearLayout shT = Ui.column(this);
        shT.addView(Ui.text(this, "防护中心", 13, Ui.TEXT, true));
        shT.addView(Ui.text(this, "TCG 环境体检 · AVD 代码审查 · OCDT 最高防护", 11, Ui.TEXT3, false));
        sh.addView(shT, Ui.lp(0, -2, 1));
        sh.addView(Ui.text(this, "›", 20, Ui.TEXT3, false));
        sh.setBackground(Ui.roundRect(Ui.SURFACE, 12, Ui.STROKE, this));
        sh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    startActivity(new android.content.Intent(WifiActivity.this, ShieldActivity.class));
                } catch (Throwable t) {
                    say("打不开防护中心：" + t);
                }
            }
        });
        body.addView(sh);

        // 卫星
        body.addView(h2("卫星状态"));
        satText = Ui.text(this, "点下面按钮读一次（要定位权限，不会记录你的位置）", 12, Ui.TEXT2, false);
        body.addView(satText);
        body.addView(btn("读取卫星", new View.OnClickListener() {
            @Override public void onClick(View v) { satellites(); }
        }));

        // 日志
        body.addView(h2("输出"));
        log = Ui.text(this, "—", 11, Ui.TEXT2, false);
        log.setTextIsSelectable(true);
        log.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        log.setBackground(Ui.roundRect(Ui.SURFACE2, 10, Ui.STROKE, this));
        body.addView(log);

        // 代码模板：点一下复制，粘到工程里就能用
        body.addView(h2("网络与蓝牙代码模板"));
        body.addView(Ui.text(this, "点一条就复制到剪贴板，粘进工程直接用。", 11, Ui.TEXT3, false));
        for (int i = 0; i < TPL.length; i++) {
            final String title = TPL[i][0];
            final String code = TPL[i][1];
            TextView c = Ui.text(this, title + "\n" + firstLine(code), 11, Ui.TEXT2, false);
            c.setLineSpacing(Ui.dp(this, 3), 1f);
            c.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
            c.setBackground(Ui.roundRect(Ui.SURFACE, 11, Ui.STROKE, this));
            c.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try {
                        android.content.ClipboardManager cm = (android.content.ClipboardManager)
                                getSystemService(Context.CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(android.content.ClipData.newPlainText(title, code));
                        say("已复制：" + title);
                    } catch (Throwable t) {
                        say("复制失败：" + t.getMessage());
                    }
                }
            });
            LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
            lp.bottomMargin = Ui.dp(this, 6);
            body.addView(c, lp);
        }

        // 做不到的
        body.addView(h2("这几件做不到，先说明"));
        body.addView(Ui.text(this,
                "· 看「WiFi 连了几个人」：要登录路由器后台，普通应用读不到，别家做得到的是让你填路由器账号。\n"
                        + "· 广告拦截：要开一个 VPN 一直挂着，会把全部流量绕一圈，老机器上更卡，这一版没做。\n"
                        + "· 连家里监控：要摄像头厂商的协议和账号，不是通用能力，得按牌子单独接。\n"
                        + "· 「最高权限」：不开 root、不开 adb、不开无障碍，就没有系统级权限。安卓的权限只能系统弹窗给。",
                11, Ui.TEXT3, false));

        sv.addView(body);
        root.addView(sv, Ui.lp(-1, 0, 1));

        // 竖屏右下角那条「TCG 已开启 正在为您保护中」
        FrameLayout wrap = new FrameLayout(this);
        wrap.addView(root, new FrameLayout.LayoutParams(-1, -1));
        pill = Ui.text(this, "", 10, Ui.TEXT, true);
        pill.setGravity(Gravity.CENTER);
        pill.setLineSpacing(Ui.dp(this, 1), 1f);
        pill.setPadding(Ui.dp(this, 10), Ui.dp(this, 7), Ui.dp(this, 10), Ui.dp(this, 7));
        pill.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    startActivity(new android.content.Intent(WifiActivity.this, ShieldActivity.class));
                } catch (Throwable t) {
                    say("打不开防护中心：" + t);
                }
            }
        });
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(-2, -2,
                Gravity.BOTTOM | Gravity.END);
        plp.rightMargin = Ui.dp(this, 12);
        plp.bottomMargin = Ui.dp(this, 16);
        wrap.addView(pill, plp);
        setContentView(wrap);

        refreshHead();
        refreshPill();
        loadBt();
        gate();
    }

    @Override protected void onResume() {
        super.onResume();
        refreshHead();
        refreshPill();
    }

    /** 右下角小条：TCG 开着说保护中，关着说没保护。点一下进防护中心。 */
    private void refreshPill() {
        if (pill == null) return;
        boolean tcg = Shield.on(this, Shield.TCG);
        boolean avd = Shield.on(this, Shield.AVD);
        boolean ocdt = Shield.on(this, Shield.OCDT);
        String tag = (tcg ? "TCG" : "") + (avd ? (tcg ? " · " : "") + "AVD" : "")
                + (ocdt ? ((tcg || avd) ? " · " : "") + "OCDT" : "");
        if (tag.isEmpty()) tag = "防护";
        pill.setText(tcg ? tag + " 已开启\n正在为您保护中"
                : tag + " 已关闭\n点这里重新开启");
        pill.setTextColor(tcg ? Ui.TEXT : Ui.DANGER);
        pill.setBackground(Ui.roundRect(tcg ? 0xFFEAF1FF : 0xFFFDEDED, 11,
                tcg ? 0xFFB9CCF5 : 0xFFF0C0C0, this));
    }

    /** 打开就体检一次：root / ADB 开着先拦住，让人先关掉。 */
    private void gate() {
        if (!Shield.on(this, Shield.TCG)) return;
        new Thread(new Runnable() {
            @Override public void run() {
                final Shield.Report r = Shield.scan(WifiActivity.this);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (!r.root && !r.adb) {
                            if (!r.rootApps.isEmpty() || !r.badScripts.isEmpty() || r.magisk) {
                                say("防护中心提示：" + r.line()
                                        + "　点上面的「防护中心」看详情。");
                            }
                            return;
                        }
                        String head = r.root && r.adb ? "请立刻关闭 root 和 ADB"
                                : r.root ? "请立刻关闭 root" : "请立刻关闭 ADB";
                        new android.app.AlertDialog.Builder(WifiActivity.this)
                                .setTitle(head)
                                .setMessage(head + "，关闭之后继续使用。\n\n"
                                        + (r.root ? "· 检测到 root：系统里有 su 或者 Magisk 的痕迹。\n" : "")
                                        + (r.adb ? "· 检测到 USB 调试：开发者选项里的 ADB 是开着的。\n" : "")
                                        + "\n这两样开着，能改动系统文件的东西就能直接进来，格机、锁屏、删数据都是这么发生的。"
                                        + "\n\n关掉之后回来点一下右下角的小条重新体检。")
                                .setPositiveButton("去关闭", new android.content.DialogInterface.OnClickListener() {
                                    @Override public void onClick(android.content.DialogInterface d, int w) {
                                        try {
                                            startActivity(new android.content.Intent(
                                                    android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
                                        } catch (Throwable t) {
                                            say("打不开开发者选项：" + t);
                                        }
                                    }
                                })
                                .setNeutralButton("仍然继续使用", new android.content.DialogInterface.OnClickListener() {
                                    @Override public void onClick(android.content.DialogInterface d, int w) {
                                        Shield.log(WifiActivity.this, "WIFI 版在 root/ADB 环境下继续使用");
                                        say("已按你的选择继续，风险记录写进 Cosine/shield/shield.log。");
                                    }
                                })
                                .setNegativeButton("取消", null)
                                .show();
                    }
                });
            }
        }).start();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (share != null && share.isRunning()) share.stop();
    }

    // ---------------- 控件 ----------------

    private TextView h2(String s) {
        TextView v = Ui.text(this, s, 13, Ui.ACCENT, true);
        v.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 8));
        return v;
    }

    private TextView card(LinearLayout parent, String title) {
        LinearLayout box = Ui.column(this);
        box.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        box.setBackground(Ui.roundRect(Ui.SURFACE, 13, Ui.STROKE, this));
        box.addView(Ui.text(this, title, 12, Ui.TEXT3, false));
        TextView v = Ui.text(this, "", 13, Ui.TEXT, true);
        v.setLineSpacing(Ui.dp(this, 3), 1f);
        v.setPadding(0, Ui.dp(this, 5), 0, 0);
        box.addView(v);
        parent.addView(box, Ui.lp(-1, -2));
        parent.addView(Ui.space(this, 0, Ui.dp(this, 4)));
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

    private LinearLayout.LayoutParams weight() {
        LinearLayout.LayoutParams lp = Ui.lp(0, -2, 1);
        lp.rightMargin = Ui.dp(this, 6);
        return lp;
    }

    private void say(String s) {
        if (log != null) log.setText(s);
    }

    private static String firstLine(String s) {
        int i = s.indexOf('\n');
        return i < 0 ? s : s.substring(0, i);
    }

    /** 六条能直接抄的权限/功能模板。 */
    private static final String[][] TPL = {
        {"① 清单权限块",
            "<uses-permission android:name=\"android.permission.ACCESS_WIFI_STATE\"/>\n"
            + "<uses-permission android:name=\"android.permission.CHANGE_WIFI_STATE\"/>\n"
            + "<uses-permission android:name=\"android.permission.ACCESS_NETWORK_STATE\"/>\n"
            + "<uses-permission android:name=\"android.permission.ACCESS_FINE_LOCATION\"/>\n"
            + "<uses-permission android:name=\"android.permission.BLUETOOTH\"/>\n"
            + "<uses-permission android:name=\"android.permission.BLUETOOTH_ADMIN\"/>"},
        {"② 扫 WiFi（安卓 6 起要定位权限）",
            "WifiManager w = (WifiManager) getSystemService(WIFI_SERVICE);\n"
            + "w.startScan();\n"
            + "for (ScanResult r : w.getScanResults()) {\n"
            + "    // r.SSID  r.level  r.capabilities\n"
            + "}"},
        {"③ 连 WiFi（安卓 10 起用这个）",
            "WifiNetworkSpecifier spec = new WifiNetworkSpecifier.Builder()\n"
            + "        .setSsid(ssid).setWpa2Passphrase(pwd).build();\n"
            + "NetworkRequest req = new NetworkRequest.Builder()\n"
            + "        .addTransportType(TRANSPORT_WIFI)\n"
            + "        .setNetworkSpecifier(spec).build();\n"
            + "cm.requestNetwork(req, new ConnectivityManager.NetworkCallback(){});"},
        {"④ 读流量",
            "NetworkStatsManager sm = getSystemService(NetworkStatsManager.class);\n"
            + "NetworkStats s = sm.querySummaryForDevice(ConnectivityManager.TYPE_WIFI,\n"
            + "        null, 0, System.currentTimeMillis());\n"
            + "long rx = s.getRxBytes(), tx = s.getTxBytes();"},
        {"⑤ 蓝牙扫描",
            "BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();\n"
            + "a.startDiscovery();  // 收 ACTION_FOUND 广播拿设备\n"
            + "// 安卓 12 起要 BLUETOOTH_SCAN / BLUETOOTH_CONNECT"},
        {"⑥ 蓝牙发文件",
            "BluetoothDevice d = a.getRemoteDevice(addr);\n"
            + "BluetoothSocket s = d.createRfcommSocketToServiceRecord(UUID);\n"
            + "s.connect();\n"
            + "s.getOutputStream().write(bytes);"}
    };

    // ---------------- 权限 ----------------

    private void askAll() {
        List<String> ps = new ArrayList<String>();
        ps.add(Manifest.permission.ACCESS_FINE_LOCATION);
        ps.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        if (Build.VERSION.SDK_INT >= 33) {
            ps.add("android.permission.NEARBY_WIFI_DEVICES");
            ps.add("android.permission.POST_NOTIFICATIONS");
        }
        if (Build.VERSION.SDK_INT >= 31) {
            ps.add("android.permission.BLUETOOTH_SCAN");
            ps.add("android.permission.BLUETOOTH_CONNECT");
        }
        if (Build.VERSION.SDK_INT < 23) {
            say("安卓 6 以下没有运行时权限，安装时就给过了。");
            return;
        }
        try {
            requestPermissions(ps.toArray(new String[0]), 21);
        } catch (Throwable t) {
            say("申请权限失败：" + t.getMessage());
        }
    }

    private boolean has(String p) {
        if (Build.VERSION.SDK_INT < 23) return true;
        try {
            return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    // ---------------- 状态 ----------------

    private void refreshHead() {
        if (head == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append("WiFi：").append(NetCore.currentSsid(this)).append('\n');
        sb.append("本机 IP：").append(NetCore.localIp(this)).append('\n');
        sb.append("蓝牙：").append(BtCore.state()).append('\n');
        sb.append("定位权限：").append(has(Manifest.permission.ACCESS_FINE_LOCATION) ? "有" : "没有（扫描会空）");
        head.setText(sb.toString());
    }

    // ---------------- WiFi ----------------

    private void scan() {
        if (!has(Manifest.permission.ACCESS_FINE_LOCATION) && Build.VERSION.SDK_INT >= 23) {
            say("先点右上角「权限」，给定位权限。安卓规定扫 WiFi 必须有定位权限。");
            return;
        }
        try {
            android.net.wifi.WifiManager w = NetCore.wifi(this);
            if (w == null) { say("这台设备没有 WiFi 模块"); return; }
            if (!w.isWifiEnabled()) {
                say("WiFi 是关着的，先打开。");
                return;
            }
            w.startScan();
            h.postDelayed(new Runnable() {
                @Override public void run() { showAps(); }
            }, 1600);
            say("扫描中…");
        } catch (Throwable t) {
            say("扫描失败：" + t.getMessage());
        }
    }

    private void showAps() {
        aps.clear();
        aps.addAll(NetCore.lastScan(this));
        listBox.removeAllViews();
        if (aps.isEmpty()) {
            wlTitle.setText("没扫到。确认 WiFi 开着、定位权限给了、系统定位开关也打开。");
            return;
        }
        wlTitle.setText("扫到 " + aps.size() + " 个，点一个连接");
        for (final NetCore.Ap a : aps) {
            LinearLayout row = Ui.row(this);
            row.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
            row.setBackground(Ui.roundRect(Ui.SURFACE, 11, Ui.STROKE, this));
            LinearLayout col = Ui.column(this);
            col.addView(Ui.text(this, a.ssid, 13, Ui.TEXT, true));
            col.addView(Ui.text(this, (a.open ? "开放网络" : "加密") + " · " + NetCore.pct(a.level) + "%",
                    10, Ui.TEXT3, false));
            row.addView(col, Ui.lp(0, -2, 1));
            row.addView(Ui.text(this, "连", 13, Ui.ACCENT, true));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { connect(a); }
            });
            LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
            lp.bottomMargin = Ui.dp(this, 6);
            listBox.addView(row, lp);
        }
    }

    private void connect(final NetCore.Ap a) {
        if (a.open) {
            doConnect(a.ssid, "");
            return;
        }
        final android.widget.EditText in = Ui.input(this, "输入 WiFi 密码");
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "连接 " + a.ssid, 15, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        box.addView(in);
        box.addView(Ui.space(this, 0, Ui.dp(this, 12)));
        final android.app.Dialog[] d = new android.app.Dialog[1];
        TextView go = Ui.button(this, "连接", true);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String p = in.getText().toString();
                if (d[0] != null) d[0].dismiss();
                doConnect(a.ssid, p);
            }
        });
        box.addView(go, Ui.lp(-1, -2));
        d[0] = Ui.sheet(this, box);
    }

    private void doConnect(String ssid, String pwd) {
        say("正在连 " + ssid + "…");
        NetCore.connect(this, ssid, pwd, new NetCore.Cb() {
            @Override public void done(final boolean ok, final String msg) {
                h.post(new Runnable() {
                    @Override public void run() {
                        say(msg);
                        refreshHead();
                    }
                });
            }
        });
    }

    private void hotspot() {
        say("正在开热点…");
        NetCore.hotspotOn(this, new NetCore.Cb() {
            @Override public void done(final boolean ok, final String msg) {
                h.post(new Runnable() {
                    @Override public void run() { say(msg); }
                });
            }
        });
    }

    private void speed() {
        say("测速中，大概 10 秒…");
        new Thread(new Runnable() {
            @Override public void run() {
                final String r = NetCore.speedTest();
                h.post(new Runnable() {
                    @Override public void run() { say(r); }
                });
            }
        }).start();
    }

    // ---------------- 传文件 ----------------

    private void shareStart() {
        try {
            if (share == null) {
                File dir = new File(Store.root(), "share");
                share = new FileShareServer(dir);
            }
            share.start();
            String ip = NetCore.localIp(this);
            say("服务已开。\n在同一个 WiFi 的电脑或手机上打开：\n\nhttp://" + ip + ":" + share.port()
                    + "\n\n就能上传文件，也能看手机里的东西。手机和对方必须连同一个 WiFi。");
            refreshHead();
        } catch (Throwable t) {
            say("开服务失败：" + t.getMessage());
        }
    }

    private void shareStop() {
        if (share != null) share.stop();
        say("服务已停。");
    }

    // ---------------- 蓝牙 ----------------

    private void loadBt() {
        if (btList == null) return;
        bts.clear();
        bts.addAll(BtCore.bonded());
        btState.setText(BtCore.state() + (Build.VERSION.SDK_INT >= 31 && !has("android.permission.BLUETOOTH_CONNECT")
                ? "（缺「附近设备」权限，读不到列表）" : ""));
        StringBuilder sb = new StringBuilder();
        if (bts.isEmpty()) sb.append("没有已配对的设备。");
        for (BtCore.Dev d : bts) {
            sb.append("· ").append(d.name).append("  ").append(d.addr).append('\n');
        }
        btList.setText(sb.toString());
    }

    private void scanBt() {
        if (Build.VERSION.SDK_INT >= 31 && !has("android.permission.BLUETOOTH_SCAN")) {
            say("先点右上角「权限」给「附近的设备」权限。");
            return;
        }
        say("扫描中…");
        BtCore.startScan(this, new BtCore.Find() {
            @Override public void onDevice(final BtCore.Dev d) {
                bts.add(d);
                StringBuilder sb = new StringBuilder();
                for (BtCore.Dev x : bts) sb.append("· ").append(x.name).append("  ").append(x.addr).append('\n');
                btList.setText(sb.toString());
            }
            @Override public void onEnd(final String msg) { say(msg); }
        }, h);
    }

    private void btReceive() {
        File dir = new File(Store.root(), "share");
        BtCore.startReceive(dir, h, new BtCore.Find() {
            @Override public void onDevice(BtCore.Dev d) { }
            @Override public void onEnd(final String msg) { say(msg); }
        });
    }

    // ---------------- 卫星 ----------------

    private void satellites() {
        if (Build.VERSION.SDK_INT < 24) {
            satText.setText("卫星状态要安卓 7.0 以上才读得到。");
            return;
        }
        if (!has(Manifest.permission.ACCESS_FINE_LOCATION)) {
            satText.setText("先给定位权限，再点一次。");
            return;
        }
        satText.setText("正在读…（室内可能一颗都收不到，去窗边试试）");
        Sat.read(this, h, new Sat.Cb() {
            @Override public void onCount(String text) { satText.setText(text); }
        });
    }
}