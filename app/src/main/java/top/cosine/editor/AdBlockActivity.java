package top.cosine.editor;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.VpnService;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 广告拦截的设置页：开关 + 模式（推荐 / 严厉 / 严肃）+ 难度（低 / 中 / 高 / 自动）。
 *
 * 开关走系统的 VPN 授权：安卓 5.0 起都支持，第一次点会弹「允许建立 VPN 连接」。
 * 它跟「应用列表」分开摆，不和手机应用混在一起。
 */
public class AdBlockActivity extends Activity {

    private static final int REQ_VPN = 4801;
    private LinearLayout page;
    private SharedPreferences sp;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);
        sp = getSharedPreferences(AdBlockService.PREF, MODE_PRIVATE);
        page = Ui.column(this);
        page.setPadding(Ui.dp(this, 18), Ui.dp(this, 20), Ui.dp(this, 18), Ui.dp(this, 24));
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(page);
        setContentView(sv);
        render();
    }

    private void render() {
        page.removeAllViews();
        boolean on = sp.getBoolean(AdBlockService.K_ON, false);
        int mode = sp.getInt(AdBlockService.K_MODE, 0);
        int level = sp.getInt(AdBlockService.K_LEVEL, 1);
        long blocked = sp.getLong(AdBlockService.K_BLOCKED, 0);

        LinearLayout head = Ui.row(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = Ui.text(this, "‹", 26, Ui.TEXT, false);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        head.addView(back);
        head.addView(Ui.title(this, "广告拦截"), Ui.lp(0, -2, 1));
        head.addView(Ui.text(this, on ? "运行中" : "已关闭", 11, on ? 0xFF1F9D63 : Ui.TEXT3, false));
        page.addView(head);
        page.addView(Ui.text(this, "只接管 DNS：命中广告域名就直接返回「域名不存在」。不读你的内容，不记你访问了什么。",
                11, Ui.TEXT3, false));
        page.addView(Ui.space(this, 0, Ui.dp(this, 14)));

        // 开关
        LinearLayout sw = Ui.row(this);
        sw.setGravity(Gravity.CENTER_VERTICAL);
        sw.setPadding(Ui.dp(this, 14), Ui.dp(this, 13), Ui.dp(this, 14), Ui.dp(this, 13));
        sw.setBackground(Ui.roundRect(Ui.SURFACE2, 12, Ui.STROKE, this));
        LinearLayout sc = Ui.column(this);
        sc.addView(Ui.text(this, on ? "已开启" : "开启拦截", 15, Ui.TEXT, true));
        sc.addView(Ui.text(this, "要一次系统的 VPN 授权，5.0 以上都能开", 11, Ui.TEXT3, false));
        sw.addView(sc, Ui.lp(0, -2, 1f));
        TextView btn = Ui.button(this, on ? "关掉" : "开启", !on);
        sw.addView(btn);
        page.addView(sw, Ui.lp(-1, -2));
        btn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (sp.getBoolean(AdBlockService.K_ON, false)) stop();
                else askVpn();
            }
        });
        page.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        page.addView(Ui.text(this, "已经挡掉 " + blocked + " 次解析", 12, Ui.ACCENT, false));

        page.addView(Ui.space(this, 0, Ui.dp(this, 16)));
        page.addView(Ui.label(this, "模式"));
        String[] modes = {"推荐", "严厉", "严肃"};
        String[] mdesc = {"只挡专门的广告域名，误挡最少", "再加统计、推送、归因 SDK", "再按 ad / track / stat 这类词挡，最狠也最容易误挡"};
        page.addView(chips(modes, mdesc, mode, new OnPick() {
            @Override public void pick(int i) {
                sp.edit().putInt(AdBlockService.K_MODE, i).apply();
                restartIfOn();
                render();
            }
        }));

        page.addView(Ui.space(this, 0, Ui.dp(this, 16)));
        page.addView(Ui.label(this, "难度"));
        String[] lv = {"低", "中", "高", "自动"};
        String[] ldesc = {"只挡完全匹配的域名", "子域也挡（常用）", "子域 + 关键词都挡", "按当前模式自动挑高低"};
        page.addView(chips(lv, ldesc, level, new OnPick() {
            @Override public void pick(int i) {
                sp.edit().putInt(AdBlockService.K_LEVEL, i).apply();
                restartIfOn();
                render();
            }
        }));

        page.addView(Ui.space(this, 0, Ui.dp(this, 18)));
        page.addView(Ui.label(this, "它做不到的"));
        page.addView(Ui.text(this,
                "· 只按域名挡。同一个网站里的广告位（图、视频贴片）挡不住，那要走代理改页面，代价是速度和隐私。\n"
                        + "· HTTPS 内容不解密，也看不到你看了什么。\n"
                        + "· 应用写死 IP、不走 DNS 的广告拦不住。\n"
                        + "· 和别的 VPN（加速器、公司内网）不能同时开，系统只允许一个。",
                11, Ui.TEXT3, false));
    }

    private interface OnPick { void pick(int i); }

    private View chips(String[] names, String[] desc, int sel, final OnPick cb) {
        LinearLayout box = Ui.column(this);
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            LinearLayout r = Ui.row(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
            r.setBackground(Ui.roundRect(i == sel ? 0xFFEDF2FF : Ui.SURFACE2, 10,
                    i == sel ? Ui.ACCENT : Ui.STROKE, this));
            LinearLayout c = Ui.column(this);
            c.addView(Ui.text(this, names[i] + (i == sel ? "　✓" : ""), 13,
                    i == sel ? Ui.ACCENT : Ui.TEXT, i == sel));
            TextView d = Ui.text(this, desc[i], 10, Ui.TEXT3, false);
            d.setPadding(0, Ui.dp(this, 2), 0, 0);
            c.addView(d);
            r.addView(c, Ui.lp(0, -2, 1f));
            r.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { cb.pick(idx); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = Ui.dp(this, 7);
            box.addView(r, lp);
        }
        return box;
    }

    private void askVpn() {
        try {
            Intent i = VpnService.prepare(this);
            if (i != null) startActivityForResult(i, REQ_VPN);
            else start();
        } catch (Throwable t) {
            Ui.toast(this, "这台设备不支持 VPN 服务：" + t.getMessage());
        }
    }

    private void start() {
        Intent i = new Intent(this, AdBlockService.class);
        i.setAction(AdBlockService.ACTION_START);
        try {
            startService(i);
            Ui.toast(this, "开起来了，第一次解析可能慢半秒");
        } catch (Throwable t) {
            Ui.toast(this, "起不来：" + t.getMessage());
        }
        render();
    }

    private void stop() {
        Intent i = new Intent(this, AdBlockService.class);
        i.setAction(AdBlockService.ACTION_STOP);
        try { startService(i); } catch (Throwable ignored) { }
        try { stopService(new Intent(this, AdBlockService.class)); } catch (Throwable ignored) { }
        sp.edit().putBoolean(AdBlockService.K_ON, false).apply();
        Ui.toast(this, "关了");
        render();
    }

    private void restartIfOn() {
        if (!sp.getBoolean(AdBlockService.K_ON, false)) return;
        Intent i = new Intent(this, AdBlockService.class);
        i.setAction(AdBlockService.ACTION_START);
        try { startService(i); } catch (Throwable ignored) { }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_VPN) {
            if (res == RESULT_OK) start();
            else Ui.toast(this, "没给 VPN 授权，开不了");
        }
    }
}