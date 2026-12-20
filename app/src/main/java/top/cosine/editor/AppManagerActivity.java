package top.cosine.editor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * 应用管理：把手机上装了什么摆出来，能看、能开、能卸、能跳系统页。
 *
 * 说清楚能做到哪一步（都写在界面上）：
 * - 「打开」= 拉它的启动页，拉不起来就说明它没有可启动的页面；
 * - 「卸载」= 交给系统卸载器，最后那一下必须你自己点；
 * - 「强行停止」普通应用没权限，只能跳系统应用信息页让你点；
 * - 「省流量」跳系统的流量控制页，改不了它的联网开关（那是系统权限）；
 * - 不读别的应用的私有数据，也拿不到它们的登录信息。
 */
public class AppManagerActivity extends Activity {

    private LinearLayout page;
    private EditText search;
    private String keyword = "";
    private final List<Item> all = new ArrayList<Item>();

    private static class Item {
        String label, pkg, ver;
        int vcode;
        boolean system;
        Drawable icon;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);
        page = Ui.column(this);
        page.setPadding(Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 24));
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(page);
        setContentView(sv);
        load();
    }

    private void load() {
        page.removeAllViews();
        LinearLayout head = Ui.row(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = Ui.text(this, "‹", 26, Ui.TEXT, false);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        head.addView(back);
        head.addView(Ui.title(this, "应用管理"), Ui.lp(0, -2, 1));
        page.addView(head);
        page.addView(Ui.text(this, "点一个应用看详情：打开、卸载、应用信息、强行停止、省流量。",
                11, Ui.TEXT3, false));

        search = Ui.input(this, "搜应用名或包名");
        search.setText(keyword);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.topMargin = Ui.dp(this, 10);
        page.addView(search, slp);
        TextView go = Ui.button(this, "搜一下", true);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                keyword = search.getText().toString().trim();
                render();
            }
        });
        page.addView(go, Ui.lp(-1, -2));

        if (all.isEmpty()) {
            try {
                PackageManager pm = getPackageManager();
                List<PackageInfo> ps = pm.getInstalledPackages(0);
                for (PackageInfo pi : ps) {
                    Item it = new Item();
                    it.pkg = pi.packageName;
                    it.ver = pi.versionName == null ? "—" : pi.versionName;
                    it.vcode = pi.versionCode;
                    it.system = (pi.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                    it.label = String.valueOf(pi.applicationInfo.loadLabel(pm));
                    it.icon = pi.applicationInfo.loadIcon(pm);
                    all.add(it);
                }
                Collections.sort(all, new java.util.Comparator<Item>() {
                    @Override public int compare(Item a, Item c) {
                        if (a.system != c.system) return a.system ? 1 : -1;
                        return a.label.compareToIgnoreCase(c.label);
                    }
                });
            } catch (Throwable t) {
                page.addView(Ui.text(this, "读不到应用列表：" + t, 12, Ui.DANGER, false));
                return;
            }
        }
        render();
    }

    private void render() {
        // 清掉旧的列表（保留表头、搜索框、按钮：简单起见整页重建）
        page.removeAllViews();
        LinearLayout head = Ui.row(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = Ui.text(this, "‹", 26, Ui.TEXT, false);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        head.addView(back);
        head.addView(Ui.title(this, "应用管理"), Ui.lp(0, -2, 1));
        head.addView(Ui.text(this, all.size() + " 个", 11, Ui.TEXT3, false));
        page.addView(head);

        EditText s2 = Ui.input(this, "搜应用名或包名");
        s2.setText(keyword);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.topMargin = Ui.dp(this, 8);
        page.addView(s2, slp);
        final EditText fs = s2;
        TextView go = Ui.button(this, "搜一下", true);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                keyword = fs.getText().toString().trim();
                render();
            }
        });
        page.addView(go, Ui.lp(-1, -2));
        page.addView(Ui.space(this, 0, Ui.dp(this, 10)));

        String k = keyword.toLowerCase(Locale.ROOT);
        int shown = 0;
        for (int i = 0; i < all.size(); i++) {
            final Item it = all.get(i);
            if (k.length() > 0
                    && !it.label.toLowerCase(Locale.ROOT).contains(k)
                    && !it.pkg.toLowerCase(Locale.ROOT).contains(k)) continue;
            shown++;
            LinearLayout row = Ui.row(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(this, 10), Ui.dp(this, 9), Ui.dp(this, 10), Ui.dp(this, 9));
            row.setBackground(Ui.roundRect(Ui.SURFACE2, 12, Ui.STROKE, this));
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(it.icon);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 38));
            ilp.rightMargin = Ui.dp(this, 10);
            row.addView(iv, ilp);
            LinearLayout col = Ui.column(this);
            col.addView(Ui.text(this, it.label, 14, Ui.TEXT, true));
            TextView meta = Ui.text(this, it.pkg + " · " + it.ver + " (" + it.vcode + ")"
                    + (it.system ? " · 系统" : ""), 10, Ui.TEXT3, false);
            meta.setPadding(0, Ui.dp(this, 3), 0, 0);
            col.addView(meta);
            row.addView(col, Ui.lp(0, -2, 1f));
            row.addView(Ui.text(this, "›", 18, Ui.TEXT3, false));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { detail(it); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = Ui.dp(this, 8);
            page.addView(row, lp);
        }
        if (shown == 0) page.addView(Ui.text(this, "没找到", 12, Ui.TEXT3, false));
    }

    private void detail(final Item it) {
        LinearLayout box = Ui.column(this);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 16), Ui.dp(this, 20), Ui.dp(this, 8));
        LinearLayout top = Ui.row(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(it.icon);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 52));
        ilp.rightMargin = Ui.dp(this, 12);
        top.addView(iv, ilp);
        LinearLayout c = Ui.column(this);
        c.addView(Ui.text(this, it.label, 16, Ui.TEXT, true));
        c.addView(Ui.text(this, it.pkg, 11, Ui.TEXT3, false));
        c.addView(Ui.text(this, "版本 " + it.ver + " · code " + it.vcode
                + (it.system ? " · 系统应用" : ""), 11, Ui.TEXT3, false));
        top.addView(c, Ui.lp(0, -2, 1));
        box.addView(top);
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));

        TextView open = Ui.button(this, "打开", true);
        open.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = getPackageManager().getLaunchIntentForPackage(it.pkg);
                if (i == null) { Ui.toast(AppManagerActivity.this, "它没有可启动的页面（服务或插件）"); return; }
                try { startActivity(i); } catch (Throwable t) { Ui.toast(AppManagerActivity.this, "打不开：" + t.getMessage()); }
            }
        });
        box.addView(open, Ui.lp(-1, -2));
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));

        TextView info = Ui.button(this, "应用信息 / 强行停止 / 权限", false);
        info.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + it.pkg));
                    startActivity(i);
                } catch (Throwable t) { Ui.toast(AppManagerActivity.this, "跳不过去：" + t.getMessage()); }
            }
        });
        box.addView(info, Ui.lp(-1, -2));
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));

        TextView data = Ui.button(this, "省流量（跳系统流量控制）", false);
        data.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_DATA_USAGE_SETTINGS));
                } catch (Throwable t) { Ui.toast(AppManagerActivity.this, "这台系统没有这一页"); }
            }
        });
        box.addView(data, Ui.lp(-1, -2));
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));

        if (!it.system) {
            TextView un = Ui.button(this, "卸载", false);
            un.setTextColor(Ui.DANGER);
            un.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try {
                        startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + it.pkg)));
                    } catch (Throwable t) { Ui.toast(AppManagerActivity.this, "卸载器打不开：" + t.getMessage()); }
                }
            });
            box.addView(un, Ui.lp(-1, -2));
        }
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        box.addView(Ui.text(this,
                "普通应用没有 root / 无障碍就拿不到系统级权限：强行停止、改别的应用的联网开关，"
                        + "都只能跳到系统页由你点。这里不假装能替系统做事。",
                11, Ui.TEXT3, false));

        new AlertDialog.Builder(this)
                .setView(box)
                .setNegativeButton("关上", null)
                .show();
    }
}