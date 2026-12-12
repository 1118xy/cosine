package top.cosine.editor;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;

/**
 * 引擎面板。
 *
 * 这里的名字都对应真动作，没有「点了什么也不发生」的开关：
 * - 加速：清本应用缓存、清 WebView 缓存、清下载目录里的半截文件
 * - 自动：三条规则（下载完校验包名 / 打开站点自动桌面 UA / 空间不够清最旧下载）
 * - 辅助：网页文字抓取（浏览器里有），这里只做入口
 * - 体检：WebView 内核版本、剪辑引擎、存储可写、通知与安装权限
 * - 修复包：重置 WebView、重建工程目录、清空下载记录
 *
 * 做不到的（写在界面上，不装样子）：改不了硬件，修不了坏设备，也杀不了毒。
 */
public class EngineActivity extends Activity {

    private static final String PREF = "engine";
    private LinearLayout page;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);
        page = Ui.column(this);
        page.setPadding(Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 30));
        ScrollView sv = new ScrollView(this);
        sv.addView(page);
        setContentView(sv);
        build();
    }

    private SharedPreferences sp() {
        return getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    private void build() {
        page.removeAllViews();
        page.addView(Ui.title(this, "引擎"));
        page.addView(hint("每个开关都对应真动作，做了什么下面会写清楚。改不了硬件的部分我不摆假开关。"));

        // ---------- 体质 ----------
        section("性能体检");
        LinearLayout card = Ui.column(this);
        card.setBackground(Ui.roundRect(0xFFF6F7F9, 12, this));
        card.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        card.addView(Ui.text(this, "设备", 13, Ui.TEXT, true));
        card.addView(line("系统", Build.VERSION.RELEASE + "（API " + Build.VERSION.SDK_INT + "）"));
        card.addView(line("机型", (Build.MANUFACTURER + " " + Build.MODEL).trim()));
        card.addView(line("WebView 内核", webViewVersion()));
        card.addView(line("剪辑引擎", Compat.FFMPEG ? "可用" : "不可用（需安卓 7.0 以上）"));
        card.addView(line("存储位置", shorten(Store.root().getAbsolutePath(), 34)));
        card.addView(line("存储可写", canWriteRoot() ? "可以" : "不可以"));
        card.addView(line("安装权限", Install.canInstall(this) ? "已允许" : "未允许"));
        page.addView(card);

        // ---------- 加速 ----------
        section("加速引擎");
        page.addView(hint("能清的是缓存和半截文件。清完第一次打开工程会慢一点，因为要重建索引。"));
        TextView boost = Ui.button(this, "清缓存加速", true);
        boost.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { boost(); }
        });
        page.addView(boost, Ui.lp(-1, -2));
        page.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        page.addView(hint("顺带把 WebView 的离线缓存、下载目录里没下完的 .part 一起清掉。"));

        // ---------- 自动 ----------
        section("自动引擎");
        page.addView(hint("三条规则，开不开你定。关掉就是纯手动。"));
        toggle("下载完自动校验包名", "apkCheck",
                "下载完的 APK 会读包名和版本，装之前就把信息摆给你看。");
        toggle("打开站点自动电脑版", "autoUa",
                "在浏览器里打开列表里的站点时，自动用电脑版 UA。");
        toggle("空间不够清最旧下载", "autoClean",
                "剩余空间低于 200MB 时，删掉下载记录里最早的那个文件。");

        // ---------- 修复 ----------
        section("修复包");
        page.addView(hint("这些是「出了问题能自救」的动作，不是修硬件。坏了的内存、闪存，软件修不了。"));
        item("重置 WebView（白屏、崩在浏览器时用）", new Runnable() {
            @Override public void run() { resetWebView(); }
        });
        item("重建工程目录（列表空了、路径乱了时用）", new Runnable() {
            @Override public void run() { rebuildDirs(); }
        });
        item("清空下载记录（文件一起删）", new Runnable() {
            @Override public void run() {
                Dl.clearDone(EngineActivity.this);
                Ui.toast(EngineActivity.this, "清完了");
            }
        });
        item("去系统里给「所有文件访问」", new Runnable() {
            @Override public void run() {
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            Uri.parse("package:" + getPackageName())));
                } catch (Throwable t) {
                    Ui.toast(EngineActivity.this, "跳不过去，自己去设置里找");
                }
            }
        });
        item("导出诊断文本（发给作者时用）", new Runnable() {
            @Override public void run() { dump(); }
        });
    }

    // ---------------- 动作 ----------------

    private void boost() {
        long before = dirSize(getCacheDir());
        int n = clearDir(getCacheDir());
        try {
            WebView wv = new WebView(this);
            wv.clearCache(true);
            wv.destroy();
        } catch (Throwable ignored) { }
        int part = 0;
        try {
            File d = Dl.dir(this);
            File[] fs = d.listFiles();
            if (fs != null) {
                for (File f : fs) {
                    if (f.getName().endsWith(".part") || f.getName().endsWith(".tmp")) {
                        if (f.delete()) part++;
                    }
                }
            }
        } catch (Throwable ignored) { }
        long after = dirSize(getCacheDir());
        new android.app.AlertDialog.Builder(this)
                .setTitle("清完了")
                .setMessage("缓存从 " + Dl.size(before) + " 降到 " + Dl.size(after)
                        + "\n删了 " + n + " 个缓存文件" + (part > 0 ? "、" + part + " 个半截下载" : "")
                        + "\n\n工程文件一个都没动。")
                .setPositiveButton("好", null)
                .show();
    }

    private void resetWebView() {
        try {
            WebView wv = new WebView(this);
            WebSettings s = wv.getSettings();
            s.setCacheMode(WebSettings.LOAD_DEFAULT);
            wv.clearCache(true);
            wv.clearHistory();
            wv.clearFormData();
            wv.destroy();
            getSharedPreferences("browser", Context.MODE_PRIVATE).edit().clear().apply();
            Ui.toast(this, "WebView 重置好了，书签和历史也清了");
        } catch (Throwable t) {
            Ui.toast(this, "重置失败：" + t.getMessage());
        }
    }

    private void rebuildDirs() {
        try {
            File r = Store.root();
            new File(r, "projects").mkdirs();
            new File(r, "output").mkdirs();
            new File(r, "keys").mkdirs();
            Ui.toast(this, "目录重建好了：" + r.getAbsolutePath());
        } catch (Throwable t) {
            Ui.toast(this, "建不了：" + t.getMessage());
        }
    }

    private void dump() {
        StringBuilder sb = new StringBuilder();
        sb.append("cosine 诊断\n");
        sb.append("版本：").append(ver()).append("\n");
        sb.append("系统：").append(Build.VERSION.RELEASE).append(" / API ").append(Build.VERSION.SDK_INT).append("\n");
        sb.append("机型：").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append("\n");
        sb.append("ABI：").append(Build.SUPPORTED_ABIS == null ? "?" : Build.SUPPORTED_ABIS[0]).append("\n");
        sb.append("WebView：").append(webViewVersion()).append("\n");
        sb.append("剪辑引擎：").append(Compat.FFMPEG ? "可用" : "不可用").append("\n");
        sb.append("存储根：").append(Store.root().getAbsolutePath()).append("\n");
        sb.append("可写：").append(canWriteRoot()).append("\n");
        sb.append("安装权限：").append(Install.canInstall(this)).append("\n");
        sb.append("下载记录：").append(Dl.list(this).size()).append(" 条\n");
        sb.append("模式：").append(Mode.name(Mode.get(this))).append("\n");
        TextView tv = new TextView(this);
        tv.setText(sb);
        tv.setTextSize(11);
        tv.setTextIsSelectable(true);
        tv.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
        new android.app.AlertDialog.Builder(this)
                .setTitle("诊断")
                .setView(tv)
                .setPositiveButton("关", null)
                .show();
    }

    // ---------------- 小零件 ----------------

    private void toggle(String title, final String key, String desc) {
        final boolean on = sp().getBoolean(key, true);
        LinearLayout box = Ui.column(this);
        box.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(Ui.text(this, title, 14, Ui.TEXT, true), Ui.lp(0, -2, 1));
        final TextView sw = Ui.text(this, on ? "开" : "关", 13, on ? Ui.ACCENT_DARK : Ui.TEXT3, true);
        sw.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6));
        sw.setBackground(Ui.roundRect(on ? 0xFFE8F0FF : 0xFFF0F1F4, 999, this));
        sw.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean now = !sp().getBoolean(key, true);
                sp().edit().putBoolean(key, now).apply();
                sw.setText(now ? "开" : "关");
                sw.setTextColor(now ? Ui.ACCENT_DARK : Ui.TEXT3);
                sw.setBackground(Ui.roundRect(now ? 0xFFE8F0FF : 0xFFF0F1F4, 999, EngineActivity.this));
            }
        });
        row.addView(sw);
        box.addView(row);
        box.addView(Ui.text(this, desc, 11, Ui.TEXT3, false));
        page.addView(box);
    }

    private void item(String title, final Runnable run) {
        TextView t = Ui.text(this, title + "  →", 14, Ui.ACCENT_DARK, false);
        t.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    run.run();
                } catch (Throwable e) {
                    Ui.toast(EngineActivity.this, "出错了：" + e.getMessage());
                }
            }
        });
        page.addView(t);
    }

    private TextView line(String k, String v) {
        TextView t = Ui.text(this, k + "：" + v, 12, Ui.TEXT2, false);
        t.setPadding(0, Ui.dp(this, 3), 0, 0);
        return t;
    }

    private void section(String s) {
        page.addView(Ui.space(this, 0, Ui.dp(this, 22)));
        page.addView(Ui.text(this, s, 17, Ui.TEXT, true));
        page.addView(Ui.space(this, 0, Ui.dp(this, 8)));
    }

    private TextView hint(String s) {
        TextView t = Ui.text(this, s, 12, Ui.TEXT3, false);
        t.setLineSpacing(Ui.dp(this, 3), 1f);
        t.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 8));
        return t;
    }

    private String webViewVersion() {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                android.content.pm.PackageInfo pi = WebView.getCurrentWebViewPackage();
                if (pi != null) return pi.versionName;
            }
        } catch (Throwable ignored) { }
        return "未知";
    }

    private boolean canWriteRoot() {
        try {
            File r = Store.root();
            r.mkdirs();
            File t = new File(r, ".wtest");
            boolean ok = t.exists() || t.createNewFile();
            t.delete();
            return ok;
        } catch (Throwable t) {
            return false;
        }
    }

    private int clearDir(File d) {
        int n = 0;
        try {
            File[] fs = d.listFiles();
            if (fs == null) return 0;
            for (File f : fs) {
                if (f.isDirectory()) n += clearDir(f);
                else if (f.delete()) n++;
            }
        } catch (Throwable ignored) { }
        return n;
    }

    private long dirSize(File d) {
        long s = 0;
        try {
            File[] fs = d.listFiles();
            if (fs == null) return 0;
            for (File f : fs) s += f.isDirectory() ? dirSize(f) : f.length();
        } catch (Throwable ignored) { }
        return s;
    }

    private String ver() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "?";
        }
    }

    private String shorten(String s, int n) {
        return s == null ? "" : (s.length() <= n ? s : "…" + s.substring(s.length() - n));
    }
}