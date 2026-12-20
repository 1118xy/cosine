package top.cosine.editor;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.JsResult;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * cosine 浏览器。
 *
 * 内核用系统 WebView，不打包内核 —— 这样包只长 1~2MB，代价是老机器得靠系统 WebView 自己的版本。
 * 跟编辑器打通的三件事：看源码、下载工程（把网页拆成工程文件）、JS 控制台。
 * 防护走 Otav，细节和边界都写在 Otav.java 的注释里。
 */
public class BrowserActivity extends Activity {

    private static final String PREF = "browser";
    private static final String HOME = "about:blank";

    private final List<Tab> tabs = new ArrayList<Tab>();
    private int cur = -1;

    private FrameLayout webArea;
    private EditText addr;
    private ProgressBar bar;
    private TextView tabCount;
    private TextView otavPill;
    private LinearLayout errorBox;

    private SharedPreferences sp;

    static class Tab {
        WebView wv;
        String title = "新标签";
        String url = "";
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        sp = getSharedPreferences(PREF, Context.MODE_PRIVATE);
        Ui.loadAccent(this);
        Ui.fullScreen(this);
        try {
            setContentView(buildUi());
        } catch (Throwable t) {
            TextView tv = Ui.text(this, "浏览器启动失败：" + t, 14, Ui.DANGER, false);
            tv.setPadding(40, 60, 40, 40);
            setContentView(tv);
            return;
        }
        openUrl(savedHome(), false);
    }

    private String savedHome() {
        String s = sp.getString("home", "");
        return s == null || s.length() == 0 ? "https://www.baidu.com" : s;
    }

    // ---------------- 界面 ----------------

    private View buildUi() {
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);

        // 地址栏那一行
        LinearLayout top = Ui.row(this);
        top.setPadding(Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 6));
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView back = navBtn("‹", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Tab t = tab();
                if (t != null && t.wv.canGoBack()) t.wv.goBack();
            }
        });
        TextView fwd = navBtn("›", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Tab t = tab();
                if (t != null && t.wv.canGoForward()) t.wv.goForward();
            }
        });
        top.addView(back);
        top.addView(fwd);

        addr = new EditText(this);
        addr.setSingleLine(true);
        addr.setTextSize(14);
        addr.setTextColor(Ui.TEXT);
        addr.setHintTextColor(Ui.TEXT3);
        addr.setHint("输入网址或搜索");
        addr.setBackground(Ui.roundRect(Ui.SURFACE2, 999, Ui.STROKE, this));
        addr.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        addr.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        addr.setImeOptions(EditorInfo.IME_ACTION_GO);
        addr.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int id, KeyEvent e) {
                if (id == EditorInfo.IME_ACTION_GO || (e != null && e.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                    openUrl(addr.getText().toString(), true);
                    hideKeyboard();
                    return true;
                }
                return false;
            }
        });
        top.addView(addr, Ui.lp(0, -2, 1));

        TextView go = navBtn("↻", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Tab t = tab();
                if (t == null) return;
                if (t.wv.getProgress() < 100) t.wv.stopLoading(); else t.wv.reload();
            }
        });
        TextView more = navBtn("⋮", new View.OnClickListener() {
            @Override public void onClick(View v) { menu(); }
        });
        top.addView(go);
        top.addView(more);
        root.addView(top, Ui.lp(-1, -2));

        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setVisibility(View.GONE);
        root.addView(bar, Ui.lp(-1, Ui.dp(this, 2)));

        webArea = new FrameLayout(this);
        root.addView(webArea, Ui.lp(-1, 0, 1));

        errorBox = Ui.column(this);
        errorBox.setVisibility(View.GONE);
        root.addView(errorBox, Ui.lp(-1, -2));

        LinearLayout bottom = Ui.row(this);
        bottom.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 10), Ui.dp(this, 8));
        bottom.setGravity(Gravity.CENTER_VERTICAL);

        tabCount = Ui.action(this, "标签 1", Ui.TEXT2);
        tabCount.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { tabList(); }
        });
        bottom.addView(tabCount);

        TextView plus = Ui.action(this, "＋ 新标签", Ui.ACCENT);
        plus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openUrl(HOME, false); }
        });
        bottom.addView(plus, withLeft(plus, 10));

        TextView home = Ui.action(this, "主页", Ui.TEXT3);
        home.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Tab t = tab();
                if (t != null) t.wv.loadUrl(savedHome());
            }
        });
        bottom.addView(home, withLeft(home, 10));

        bottom.addView(Ui.space(this, 0, 0), Ui.lp(0, 1, 1));

        otavPill = Ui.text(this, Otav.available()
                ? "OTAV " + Otav.levelName(Otav.level(this)) : "OTAV 关闭", 11,
                Otav.available() && Otav.on(this) ? 0xFF1F9D63 : Ui.TEXT3, true);
        otavPill.setBackground(Ui.roundRect(0xFFF1F7F4, 999, 0xFFD5E7DE, this));
        otavPill.setPadding(Ui.dp(this, 10), Ui.dp(this, 5), Ui.dp(this, 10), Ui.dp(this, 5));
        otavPill.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { otavDialog(); }
        });
        bottom.addView(otavPill);
        root.addView(bottom, Ui.lp(-1, -2));
        return root;
    }

    private LinearLayout.LayoutParams withLeft(View v, int dp) {
        LinearLayout.LayoutParams lp = Ui.lp(-2, -2);
        lp.leftMargin = Ui.dp(this, dp);
        return lp;
    }

    private TextView navBtn(String s, View.OnClickListener l) {
        TextView tv = Ui.text(this, s, 20, Ui.TEXT2, false);
        tv.setGravity(Gravity.CENTER);
        tv.setWidth(Ui.dp(this, 36));
        tv.setHeight(Ui.dp(this, 36));
        tv.setOnClickListener(l);
        return tv;
    }

    private void hideKeyboard() {
        try {
            InputMethodManager im = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            im.hideSoftInputFromWindow(addr.getWindowToken(), 0);
        } catch (Throwable ignored) { }
    }

    // ---------------- 标签 ----------------

    private Tab tab() {
        if (cur < 0 || cur >= tabs.size()) return null;
        return tabs.get(cur);
    }

    private void updateTabs() {
        try {
            tabCount.setText("标签 " + (cur + 1) + "/" + tabs.size());
        } catch (Throwable ignored) { }
    }

    private void openUrl(String input, boolean fromBar) {
        String url = smartUrl(input);
        if (url == null || url.length() == 0) return;

        String why = Otav.available() ? Otav.checkUrl(this, url) : null;
        if (why != null) {
            blocked(url, why);
            return;
        }

        Tab t = tab();
        if (t == null) {
            t = newTab();
        }
        Journal.log(this, Journal.ACT_OPEN_PAGE, url, url, "浏览器打开网页", null);
        t.wv.loadUrl(url);
        addr.setText(url);
        updateTabs();
    }

    private Tab newTab() {
        Tab t = new Tab();
        WebView wv = new WebView(this);
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        if (Build.VERSION.SDK_INT >= 21) {
            boolean strict = Otav.available() && Otav.level(this) == Otav.STRICT;
            s.setMixedContentMode(strict
                    ? WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    : WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        }
        String ua = sp.getInt("ua", 0) == 1 ? desktopUa(s.getUserAgentString()) : null;
        if (ua != null) s.setUserAgentString(ua);
        float fs = 100;
        try {
            fs = sp.getInt("font", 100);
        } catch (Throwable ignored) { }
        s.setTextZoom((int) fs);

        try {
            CookieManager cm = CookieManager.getInstance();
            cm.setAcceptCookie(true);
            if (Build.VERSION.SDK_INT >= 21) {
                boolean third = !(Otav.available() && Otav.level(this) == Otav.STRICT);
                cm.setAcceptThirdPartyCookies(wv, third);
            }
        } catch (Throwable ignored) { }

        wv.setWebViewClient(new Client());
        wv.setWebChromeClient(new Chrome());
        wv.setDownloadListener(new DownloadListener() {
            @Override public void onDownloadStart(String url, String ua, String cd, String mime, long len) {
                askDownload(url, cd, mime, len);
            }
        });
        wv.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                WebView.HitTestResult h = ((WebView) v).getHitTestResult();
                if (h == null) return false;
                if (h.getType() == WebView.HitTestResult.IMAGE_TYPE
                        || h.getType() == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) {
                    String u = h.getExtra();
                    if (u != null && u.length() > 0) {
                        askSaveImage(u);
                        return true;
                    }
                }
                return false;
            }
        });

        t.wv = wv;
        tabs.add(t);
        webArea.addView(wv, new FrameLayout.LayoutParams(-1, -1));
        cur = tabs.size() - 1;
        select(cur);
        if (tabs.size() == 1) wv.loadUrl(savedHome());
        updateTabs();
        return t;
    }

    private void select(int i) {
        for (int k = 0; k < tabs.size(); k++) {
            tabs.get(k).wv.setVisibility(k == i ? View.VISIBLE : View.GONE);
        }
        cur = i;
        Tab t = tab();
        if (t != null) {
            addr.setText(t.url == null || t.url.length() == 0 ? "" : t.url);
            updateTitle(t.title);
        }
        updateTabs();
    }

    private void updateTitle(String s) {
        try {
            setTitle(s == null ? "浏览器" : s);
        } catch (Throwable ignored) { }
    }

    private void closeTab(int i) {
        if (i < 0 || i >= tabs.size()) return;
        Tab t = tabs.get(i);
        try {
            webArea.removeView(t.wv);
            t.wv.stopLoading();
            t.wv.destroy();
        } catch (Throwable ignored) { }
        tabs.remove(i);
        if (tabs.isEmpty()) {
            newTab();
        } else {
            select(Math.min(i, tabs.size() - 1));
        }
    }

    private void tabList() {
        final String[] names = new String[tabs.size() + 1];
        for (int i = 0; i < tabs.size(); i++) {
            Tab t = tabs.get(i);
            names[i] = (i == cur ? "● " : "○ ") + shorten(t.title, 18);
        }
        names[tabs.size()] = "＋ 新建标签";
        new AlertDialog.Builder(this)
                .setTitle("标签")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        if (which == tabs.size()) openUrl(HOME, false);
                        else select(which);
                    }
                })
                .setPositiveButton("关掉当前", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) { closeTab(cur); }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private static String shorten(String s, int n) {
        if (s == null) return "";
        return s.length() <= n ? s : s.substring(0, n) + "…";
    }

    // ---------------- 地址处理 ----------------

    private String smartUrl(String input) {
        if (input == null) return null;
        String s = input.trim();
        if (s.length() == 0) return null;
        String low = s.toLowerCase(Locale.ROOT);
        if (low.startsWith("http://") || low.startsWith("https://") || low.startsWith("about:")) return s;
        boolean looksUrl = s.indexOf('.') > 0 && s.indexOf(' ') < 0;
        if (looksUrl) return "https://" + s;
        String engine = sp.getString("engine", "https://www.baidu.com/s?wd=");
        try {
            return engine + java.net.URLEncoder.encode(s, "UTF-8");
        } catch (Throwable t) {
            return "https://www.baidu.com/s?wd=" + s;
        }
    }

    private String desktopUa(String old) {
        return "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) "
                + "Chrome/120.0.0.0 Safari/537.36";
    }

    // ---------------- 拦下来的时候 ----------------

    private void blocked(final String url, String why) {
        if (Otav.available()) Otav.log(this, "拦下 " + url + " —— " + why);
        new AlertDialog.Builder(this)
                .setTitle("OTAV 拦了一下")
                .setMessage(why + "\n\n" + url
                        + "\n\n要是你确定这站没问题，可以这次放行；放行只对这一次有效。")
                .setPositiveButton("返回", null)
                .setNeutralButton("这次放行", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        Tab t = tab();
                        if (t == null) t = newTab();
                        t.wv.loadUrl(url);
                    }
                })
                .show();
    }

    private void askDownload(final String url, String cd, String mime, long len) {
        String name = nameFrom(cd, url);
        String risk = Otav.available() ? Otav.checkDownload(this, url, mime, name) : null;
        String size = len > 0 ? String.format(Locale.CHINA, "%.1f MB", len / 1048576.0) : "大小未知";
        if (risk != null) {
            if (Otav.available()) Otav.log(this, "拦下载 " + name + " —— " + risk);
            new AlertDialog.Builder(this)
                    .setTitle("这个文件有点危险")
                    .setMessage(risk + "\n\n文件名：" + name + "\n" + size
                            + "\n\n点了下载就等于让它进你的手机。确定要下吗？")
                    .setPositiveButton("不要了", null)
                    .setNegativeButton("还是要下", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int i) { download(url, name, null); }
                    })
                    .show();
        } else {
            new AlertDialog.Builder(this)
                    .setTitle("下载")
                    .setMessage(name + "\n" + size)
                    .setPositiveButton("下载", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int i) { download(url, name, null); }
                    })
                    .setNegativeButton("取消", null)
                    .show();
        }
    }

    private String nameFrom(String cd, String url) {
        try {
            if (cd != null) {
                int i = cd.toLowerCase(Locale.ROOT).indexOf("filename=");
                if (i >= 0) {
                    String n = cd.substring(i + 9).replace("\"", "").trim();
                    if (n.length() > 0) return n;
                }
            }
            String u = url;
            int q = u.indexOf('?');
            if (q > 0) u = u.substring(0, q);
            int s = u.lastIndexOf('/');
            String n = s >= 0 ? u.substring(s + 1) : "download";
            return n.length() == 0 ? "download" : n;
        } catch (Throwable t) {
            return "download";
        }
    }

    private void download(String url, String name, String mime) {
        try {
            Dl.Task t = Dl.add(this, url, name);
            if (Otav.available()) Otav.log(this, "下载 " + name + " → " + t.path);
            toast("开始下载：" + t.name + "\n菜单 → 下载记录 里能看速度和暂停");
            if (dlDialog != null && dlDialog.isShowing()) refreshDl();
        } catch (Throwable t) {
            toast("下载失败：" + t.getMessage());
        }
    }

    private void askSaveImage(final String url) {
        new AlertDialog.Builder(this)
                .setTitle("这张图")
                .setMessage("存到手机的「下载」文件夹？\n" + shorten(url, 60))
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        download(url, nameFrom(null, url), "image/*");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ---------------- 菜单 ----------------

    private void menu() {
        final List<String> items = new ArrayList<String>();
        items.add("选择游戏网址");
        items.add("站点快捷");
        items.add("新标签");
        items.add("标签列表");
        items.add("收藏这一页");
        items.add("书签");
        items.add("历史记录");
        items.add("网页内查找");
        items.add(sp.getInt("ua", 0) == 1 ? "切回手机版" : "切到电脑版");
        items.add(sp.getInt("font", 100) >= 130 ? "字号：正常" : "字号：放大");
        items.add("下载工程");
        items.add("下载记录");
        items.add("换别的浏览器打开");
        items.add("查看源码");
        items.add("JS 控制台");
        items.add("注入 CSS / JS");
        if (Otav.available()) items.add("OTAV 防护");
        items.add("分享链接");
        items.add("复制链接");
        items.add("浏览器设置");
        items.add("清掉浏览数据");

        new AlertDialog.Builder(this)
                .setTitle("菜单")
                .setItems(items.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        pick(items.get(which));
                    }
                })
                .show();
    }

    private void pick(String s) {
        Tab t = tab();
        if (s.equals("站点快捷") || s.equals("选择游戏网址")) { shortcuts(); return; }
        if (s.equals("新标签")) { openUrl(HOME, false); return; }
        if (s.equals("标签列表")) { tabList(); return; }
        if (s.equals("收藏这一页")) { addBookmark(); return; }
        if (s.equals("书签")) { showList(true); return; }
        if (s.equals("历史记录")) { showList(false); return; }
        if (s.equals("网页内查找")) { findInPage(); return; }
        if (s.equals("切到电脑版") || s.equals("切回手机版")) { toggleUa(); return; }
        if (s.startsWith("字号")) { toggleFont(); return; }
        if (s.equals("下载工程")) { downloadProject(); return; }
        if (s.equals("下载记录")) { downloads(); return; }
        if (s.equals("换别的浏览器打开")) { openWithOther(); return; }
        if (s.equals("查看源码")) { viewSource(); return; }
        if (s.equals("JS 控制台")) { jsConsole(); return; }
        if (s.equals("注入 CSS / JS")) { injectDialog(); return; }
        if (s.equals("OTAV 防护")) { otavDialog(); return; }
        if (s.equals("分享链接")) {
            if (t != null) {
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("text/plain");
                i.putExtra(Intent.EXTRA_TEXT, t.url);
                startActivity(Intent.createChooser(i, "分享链接"));
            }
            return;
        }
        if (s.equals("复制链接")) {
            if (t != null) {
                android.content.ClipboardManager cm = (android.content.ClipboardManager)
                        getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(android.content.ClipData.newPlainText("url", t.url));
                toast("链接已复制");
            }
            return;
        }
        if (s.equals("浏览器设置")) { settings(); return; }
        if (s.equals("清掉浏览数据")) { clearData(); }
    }

    /**
     * 站点快捷：小游戏网站直接进网页版。
     *
     * 我不内置它们的客户端，也不去改它们的页面——就是打开网页版，
     * 手机上玩小游戏本来就是这么玩的。站点挂了或者改版了，页面自己会说话。
     */
    private void shortcuts() { gameSites(); }

    /**
     * 选择游戏网址：分组、可展开收起、点一条选中，点「确定」开窗口。
     *
     * 打开的网页装在 GameWindowActivity 里：能拖、能放大缩小、能最大化、能关，
     * 像一个电脑窗口，而不是把主浏览器顶掉。
     */
    private void gameSites() {
        final String[][] groups = {
                {"小游戏平台", "4399 小游戏|https://www.4399.com/", "360 小游戏|https://xiaoyouxi.360.cn/",
                        "7k7k 小游戏|https://www.7k7k.com/", "2144 小游戏|https://www.2144.cn/"},
                {"游戏社区与评分", "TapTap|https://www.taptap.cn/", "好游快爆|https://www.3839.com/",
                        "游民星空|https://www.gamersky.com/", "NGA|https://bbs.nga.cn/"},
                {"独立与网页游戏", "itch.io|https://itch.io/games/html5", "CrazyGames|https://www.crazygames.com/",
                        "Poki|https://poki.com/", "GDevelop 示例|https://gdevelop.io/game-example"},
                {"工具", "GitHub|https://github.com/", "即梦|https://jimeng.jianying.com/"}
        };
        final String[] pick = {null, null}; // url, title

        LinearLayout box = Ui.column(this);
        box.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6));
        final TextView chosen = Ui.text(this, "还没选", 11, Ui.TEXT3, false);
        chosen.setPadding(Ui.dp(this, 6), Ui.dp(this, 4), 0, Ui.dp(this, 6));
        box.addView(chosen);

        for (int g = 0; g < groups.length; g++) {
            final String[] arr = groups[g];
            final LinearLayout kids = Ui.column(this);
            kids.setVisibility(g == 0 ? android.view.View.VISIBLE : android.view.View.GONE);

            LinearLayout head = Ui.row(this);
            head.setGravity(android.view.Gravity.CENTER_VERTICAL);
            head.setPadding(Ui.dp(this, 10), Ui.dp(this, 9), Ui.dp(this, 10), Ui.dp(this, 9));
            head.setBackground(Ui.roundRect(Ui.SURFACE2, 10, Ui.STROKE, this));
            head.addView(Ui.text(this, arr[0], 13, Ui.TEXT, true), Ui.lp(0, -2, 1));
            final TextView caret = Ui.text(this, g == 0 ? "▾" : "▸", 13, Ui.TEXT3, false);
            head.addView(caret);
            head.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    boolean show = kids.getVisibility() != android.view.View.VISIBLE;
                    kids.setVisibility(show ? android.view.View.VISIBLE : android.view.View.GONE);
                    caret.setText(show ? "▾" : "▸");
                }
            });
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
            hlp.topMargin = Ui.dp(this, 8);
            box.addView(head, hlp);

            for (int i = 1; i < arr.length; i++) {
                String[] nv = arr[i].split("\\|");
                final String nm = nv[0];
                final String u = nv[1];
                final TextView row = Ui.text(this, "　" + nm, 13, Ui.TEXT2, false);
                row.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
                row.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        pick[0] = u; pick[1] = nm;
                        chosen.setText("已选：" + nm + "　" + u);
                        // 只留一个高亮
                        clearHi(box);
                        row.setBackground(Ui.roundRect(0xFFEDF2FF, 9, Ui.ACCENT, BrowserActivity.this));
                        row.setTextColor(Ui.ACCENT);
                    }
                });
                kids.addView(row, Ui.lp(-1, -2));
            }
            box.addView(kids);
        }

        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(box);
        sv.setLayoutParams(new LinearLayout.LayoutParams(-1, (int) (getResources()
                .getDisplayMetrics().heightPixels * 0.6f)));

        new AlertDialog.Builder(this)
                .setTitle("选择游戏网址")
                .setView(sv)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        if (pick[0] == null) { toast("先选一个"); return; }
                        GameWindowActivity.open(BrowserActivity.this, pick[0], pick[1]);
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    /** 把之前高亮的那一条恢复成普通样式。 */
    private void clearHi(android.view.ViewGroup root) {
        for (int i = 0; i < root.getChildCount(); i++) {
            android.view.View v = root.getChildAt(i);
            if (v instanceof android.view.ViewGroup) { clearHi((android.view.ViewGroup) v); continue; }
            if (v instanceof TextView) {
                TextView t = (TextView) v;
                if (t.getCurrentTextColor() == Ui.ACCENT) {
                    t.setBackground(null);
                    t.setTextColor(Ui.TEXT2);
                }
            }
        }
    }

    // ---------------- 换别的浏览器打开 ----------------

    /**
     * 把当前网址交给手机上装着的别的浏览器。
     *
     * 说实话：cosine 浏览器自己是系统 WebView 内核，没法把 Chrome / Edge 的内核搬进来，
     * 所以「切换浏览器」只能是「把这个链接交给它们打开」。
     * 装了什么浏览器，系统知道，我就列出什么——不是我内置的名单，是这台机器上真实存在的。
     */
    private void openWithOther() {
        Tab t = tab();
        final String u = t == null || t.url == null || t.url.startsWith("about:") ? "" : t.url;
        if (u.length() == 0) {
            toast("先在地址栏打开一个网页，再换");
            return;
        }
        final List<String> labels = new ArrayList<String>();
        final List<String> pkgs = new ArrayList<String>();
        try {
            Intent probe = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.example.com/"));
            probe.addCategory(Intent.CATEGORY_BROWSABLE);
            List<ResolveInfo> rs = getPackageManager().queryIntentActivities(probe, 0);
            for (int i = 0; i < rs.size(); i++) {
                ResolveInfo ri = rs.get(i);
                if (ri == null || ri.activityInfo == null) continue;
                String p = ri.activityInfo.packageName;
                if (p == null || p.equals(getPackageName())) continue;
                if (pkgs.contains(p)) continue;
                String lb;
                try {
                    CharSequence cs = ri.loadLabel(getPackageManager());
                    lb = cs == null ? p : cs.toString();
                } catch (Throwable e) {
                    lb = p;
                }
                labels.add(lb + "\n" + p);
                pkgs.add(p);
            }
        } catch (Throwable ignored) { }

        labels.add(0, "让系统自己挑\n（弹出系统的选择框）");
        pkgs.add(0, "");

        new AlertDialog.Builder(this)
                .setTitle("用哪个打开")
                .setItems(labels.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        String pkg = pkgs.get(which);
                        try {
                            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
                            i.addCategory(Intent.CATEGORY_BROWSABLE);
                            if (pkg.length() > 0) i.setPackage(pkg);
                            startActivity(i);
                            if (Otav.available()) Otav.log(BrowserActivity.this, "转交浏览器 " + pkg);
                        } catch (Throwable e) {
                            toast("打不开：" + e.getMessage());
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ---------------- 下载记录 ----------------

    private android.app.Dialog dlDialog;
    private LinearLayout dlList;
    private LinearLayout dlMarks;
    private final Handler dlHandler = new Handler();
    private final Map<Integer, DlRow> dlRows = new HashMap<Integer, DlRow>();

    private static class DlRow {
        LinearLayout box;
        TextView name;
        TextView meta;
        TextView speed;
        ProgressBar bar;
        Button act1;
        Button act2;
    }

    private final Runnable dlTick = new Runnable() {
        @Override public void run() {
            try {
                refreshDl();
            } catch (Throwable ignored) { }
            if (dlDialog != null && dlDialog.isShowing()) {
                dlHandler.postDelayed(this, 800);
            }
        }
    };

    private void downloads() {
        if (dlDialog != null && dlDialog.isShowing()) {
            refreshDl();
            return;
        }
        LinearLayout root = Ui.column(this);
        int pad = Ui.dp(this, 16);
        root.setPadding(pad, pad, pad, pad);

        LinearLayout head = Ui.row(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView ti = Ui.text(this, "下载记录", 19, Ui.TEXT, true);
        head.addView(ti, Ui.lp(0, -2, 1));
        TextView all = Ui.action(this, "全部暂停", Ui.ACCENT);
        all.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Dl.pauseAll(BrowserActivity.this);
                refreshDl();
                toast("都停下来了，点「继续」能接着下");
            }
        });
        head.addView(all);
        TextView clr = Ui.action(this, "清掉已完成", Ui.TEXT3);
        clr.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Dl.clearDone(BrowserActivity.this);
                refreshDl();
            }
        });
        head.addView(clr);
        root.addView(head);

        TextView tip = Ui.text(this,
                "文件存在应用自己的目录（卸载时会一起删）。装 APK 要点「安装」，系统会再问你一次。",
                12, Ui.TEXT3, false);
        tip.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 10));
        root.addView(tip);

        dlList = Ui.column(this);
        ScrollView sv = new ScrollView(this);
        sv.addView(dlList, new FrameLayout.LayoutParams(-1, -2));
        root.addView(sv, Ui.lp(-1, 0, 1));

        dlDialog = new AlertDialog.Builder(this)
                .setView(root)
                .setNegativeButton("收起（下载继续）", null)
                .create();
        dlDialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) {
                dlHandler.removeCallbacks(dlTick);
                dlRows.clear();
                dlDialog = null;
            }
        });
        dlDialog.show();
        refreshDl();
        dlHandler.removeCallbacks(dlTick);
        dlHandler.postDelayed(dlTick, 800);
    }

    private void refreshDl() {
        if (dlList == null) return;
        List<Dl.Task> all = Dl.list(this);
        List<Integer> alive = new ArrayList<Integer>();
        for (int i = 0; i < all.size(); i++) {
            Dl.Task t = all.get(i);
            alive.add(t.id);
            DlRow r = dlRows.get(t.id);
            if (r == null) {
                r = makeRow();
                dlRows.put(t.id, r);
                dlList.addView(r.box, Ui.lp(-1, -2));
            }
            bindRow(r, t);
        }
        List<Integer> dead = new ArrayList<Integer>();
        for (Integer id : dlRows.keySet()) {
            if (!alive.contains(id)) dead.add(id);
        }
        for (int i = 0; i < dead.size(); i++) {
            DlRow r = dlRows.remove(dead.get(i));
            if (r != null) dlList.removeView(r.box);
        }
        if (all.size() == 0) {
            TextView empty = Ui.text(this, "还没有下载过东西。\n网页里的链接、图片、安装包，只要有下载就用这里管。",
                    13, Ui.TEXT3, false);
            empty.setPadding(0, Ui.dp(this, 20), 0, Ui.dp(this, 20));
            if (dlList.getChildCount() == 0) dlList.addView(empty);
        }
    }

    private DlRow makeRow() {
        DlRow r = new DlRow();
        r.box = Ui.column(this);
        r.box.setBackground(Ui.roundRect(0xFFF5F6F8, 12, this));
        int p = Ui.dp(this, 12);
        r.box.setPadding(p, p, p, p);

        r.name = Ui.text(this, "", 14, Ui.TEXT, true);
        r.name.setMaxLines(2);
        r.box.addView(r.name);
        r.meta = Ui.text(this, "", 11, Ui.TEXT2, false);
        r.meta.setPadding(0, Ui.dp(this, 3), 0, Ui.dp(this, 3));
        r.box.addView(r.meta);

        r.bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        r.bar.setMax(100);
        r.box.addView(r.bar, Ui.lp(-1, Ui.dp(this, 6)));

        LinearLayout line = Ui.row(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        r.speed = Ui.text(this, "", 11, Ui.TEXT3, false);
        line.addView(r.speed, Ui.lp(0, -2, 1));
        r.act1 = Ui.button(this, "暂停", false);
        line.addView(r.act1);
        r.act2 = Ui.button(this, "安装", true);
        line.addView(r.act2);
        r.box.addView(line);
        return r;
    }

    private void bindRow(final DlRow r, final Dl.Task t) {
        r.name.setText(t.name);
        StringBuilder sb = new StringBuilder();
        if (t.pkg != null && t.pkg.length() > 0) {
            sb.append("包名 ").append(t.pkg).append("\n");
            sb.append("版本 ").append(t.ver == null || t.ver.length() == 0 ? "未知" : t.ver).append("\n");
        }
        sb.append("大小 ").append(Dl.size(t.total > 0 ? t.total : t.done));
        if (t.total > 0) sb.append(" · 已下 ").append(Dl.size(t.done));
        sb.append(" · ").append(Dl.stateText(t));
        if (t.state == Dl.RUN) sb.append(" · ").append(Dl.speedText(t.speed));
        if (t.state == Dl.FAIL && t.err != null && t.err.length() > 0) sb.append("\n").append(t.err);
        r.meta.setText(sb.toString());
        int pc = t.percent();
        r.bar.setIndeterminate(pc < 0 && t.state == Dl.RUN);
        if (pc >= 0) r.bar.setProgress(pc);
        r.speed.setText(t.state == Dl.RUN
                ? (pc >= 0 ? pc + "%" : "大小未知") + " · " + Dl.speedText(t.speed)
                : Dl.stateText(t));

        if (t.state == Dl.RUN || t.state == Dl.WAIT) {
            r.act1.setText("暂停");
            r.act1.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Dl.pause(BrowserActivity.this, t);
                    refreshDl();
                }
            });
        } else if (t.state == Dl.DONE) {
            r.act1.setText("删除");
            r.act1.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { confirmDelete(t); }
            });
        } else {
            r.act1.setText(t.state == Dl.FAIL ? "重试" : "继续");
            r.act1.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Dl.resume(BrowserActivity.this, t);
                    refreshDl();
                }
            });
        }

        r.name.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (t.state == Dl.DONE) openFile(t);
            }
        });
        if (t.state == Dl.DONE) {
            if (t.isApk()) {
                r.act2.setText("安装");
                r.act2.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { askInstall(t); }
                });
            } else if (isImage(t.name)) {
                r.act2.setText("存相册");
                r.act2.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { saveToGallery(t); }
                });
            } else {
                r.act2.setText("打开");
                r.act2.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { openFile(t); }
                });
            }
        } else {
            r.act2.setText("删除");
            r.act2.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { confirmDelete(t); }
            });
        }
    }

    private boolean isImage(String name) {
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        return n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg")
                || n.endsWith(".gif") || n.endsWith(".webp") || n.endsWith(".bmp");
    }

    /** 图片存到系统相册，不然安卓 11 起应用自己的目录在图库里根本看不见 */
    private void saveToGallery(final Dl.Task t) {
        File f = new File(t.path);
        if (!f.exists()) { toast("文件不在了"); return; }
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Images.Media.DISPLAY_NAME, t.name);
                v.put(MediaStore.Images.Media.MIME_TYPE, mimeOf(t.name));
                v.put(MediaStore.Images.Media.RELATIVE_PATH,
                        Environment.DIRECTORY_PICTURES + "/cosine");
                Uri u = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                if (u == null) { toast("系统不给写相册"); return; }
                InputStream in = new FileInputStream(f);
                OutputStream out = getContentResolver().openOutputStream(u);
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                out.flush();
                out.close();
                in.close();
                toast("已存到相册：Pictures/cosine/" + t.name);
            } else {
                File d = new File(Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_PICTURES), "cosine");
                if (!d.exists()) d.mkdirs();
                File dst = new File(d, t.name);
                InputStream in = new FileInputStream(f);
                OutputStream out = new FileOutputStream(dst);
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                out.flush();
                out.close();
                in.close();
                MediaScannerConnection.scanFile(this, new String[]{dst.getAbsolutePath()},
                        null, null);
                toast("已存到相册：" + dst.getAbsolutePath());
            }
        } catch (Throwable e) {
            toast("存相册失败：" + e.getMessage() + "（可能是没给存储权限）");
        }
    }

    private void confirmDelete(final Dl.Task t) {
        new AlertDialog.Builder(this)
                .setTitle("删掉这个")
                .setMessage(t.name + "\n\n下载的文件会一起删掉。")
                .setPositiveButton("删", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        Dl.remove(BrowserActivity.this, t);
                        refreshDl();
                    }
                })
                .setNegativeButton("留着", null)
                .show();
    }

    private void openFile(final Dl.Task t) {
        try {
            File f = new File(t.path);
            if (!f.exists()) { toast("文件不在了"); return; }
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(Install.uriOf(f), mimeOf(t.name));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable e) {
            toast("打不开，这台机器没有能看它的应用：" + e.getMessage());
        }
    }

    private String mimeOf(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".gif")) return "image/gif";
        if (n.endsWith(".webp")) return "image/webp";
        if (n.endsWith(".mp4")) return "video/mp4";
        if (n.endsWith(".mp3")) return "audio/mpeg";
        if (n.endsWith(".pdf")) return "application/pdf";
        if (n.endsWith(".txt") || n.endsWith(".md")) return "text/plain";
        if (n.endsWith(".html") || n.endsWith(".htm")) return "text/html";
        if (n.endsWith(".zip")) return "application/zip";
        return "application/octet-stream";
    }

    /** 装之前先把话说清楚：这是什么、什么版本、装上还是覆盖、有没有给权限 */
    private void askInstall(final Dl.Task t) {
        final File f = new File(t.path);
        if (!f.exists() || f.length() == 0) {
            toast("文件不在了，可能被清理了");
            return;
        }
        PackageInfo pi = Install.info(this, f);
        String label = Install.label(this, pi);
        StringBuilder sb = new StringBuilder();
        if (label.length() > 0) sb.append("应用：").append(label).append("\n");
        sb.append("包名：").append(pi != null && pi.packageName != null ? pi.packageName
                : (t.pkg != null && t.pkg.length() > 0 ? t.pkg : "读不出来（可能不是完整 APK）")).append("\n");
        sb.append("版本：").append(pi != null ? pi.versionName + " (" + pi.versionCode + ")"
                : (t.ver.length() > 0 ? t.ver : "未知")).append("\n");
        sb.append("大小：").append(Dl.size(f.length())).append("\n");
        sb.append("文件：").append(f.getName()).append("\n");

        String pkg = pi != null ? pi.packageName : t.pkg;
        String have = Install.installedVersion(this, pkg);
        if (have != null) {
            sb.append("\n这台机器上已经装了同一个包名的应用，当前是 ").append(have)
                    .append("。\n签名一致才会覆盖升级，签名不一致系统会直接拒绝——那不是安装器的问题。");
        }
        if (!Install.canInstall(this)) {
            sb.append("\n\n还没给「安装未知应用」权限，点「去给权限」打开，回来再点安装。");
            new AlertDialog.Builder(this)
                    .setTitle("先给个权限")
                    .setMessage(sb.toString())
                    .setPositiveButton("去给权限", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int i) {
                            Install.openPermissionPage(BrowserActivity.this);
                        }
                    })
                    .setNegativeButton("算了", null)
                    .show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("装这个？")
                .setMessage(sb.toString())
                .setPositiveButton("装", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        Install.doInstall(BrowserActivity.this, f);
                    }
                })
                .setNegativeButton("不装", null)
                .show();
    }

    private void toggleUa() {
        int ua = sp.getInt("ua", 0) == 1 ? 0 : 1;
        sp.edit().putInt("ua", ua).apply();
        for (Tab t : tabs) {
            WebSettings s = t.wv.getSettings();
            if (ua == 1) s.setUserAgentString(desktopUa(s.getUserAgentString()));
            else s.setUserAgentString(null);
            t.wv.reload();
        }
        toast(ua == 1 ? "电脑版" : "手机版");
    }

    private void toggleFont() {
        int f = sp.getInt("font", 100) >= 130 ? 100 : 135;
        sp.edit().putInt("font", f).apply();
        for (Tab t : tabs) t.wv.getSettings().setTextZoom(f);
        toast(f == 100 ? "字号正常" : "字号放大");
    }

    // ---------------- 书签与历史 ----------------

    private void addBookmark() {
        Tab t = tab();
        if (t == null) return;
        try {
            JSONArray arr = arr(sp.getString("marks", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                if (t.url.equals(o.optString("u"))) { toast("已经收藏过了"); return; }
            }
            JSONObject o = new JSONObject();
            o.put("t", t.title);
            o.put("u", t.url);
            arr.put(o);
            sp.edit().putString("marks", arr.toString()).apply();
            toast("已收藏");
        } catch (Throwable e) {
            toast("收藏失败");
        }
    }

    private void pushHistory(String title, String url) {
        try {
            JSONArray arr = arr(sp.getString("history", "[]"));
            JSONObject o = new JSONObject();
            o.put("t", title == null ? url : title);
            o.put("u", url);
            o.put("d", System.currentTimeMillis());
            arr.put(o);
            while (arr.length() > 300) arr.remove(0);
            sp.edit().putString("history", arr.toString()).apply();
        } catch (Throwable ignored) { }
    }

    private JSONArray arr(String s) {
        try {
            return new JSONArray(s == null ? "[]" : s);
        } catch (Throwable t) {
            return new JSONArray();
        }
    }

    private void showList(final boolean marks) {
        try {
            JSONArray arr = arr(sp.getString(marks ? "marks" : "history", "[]"));
            if (arr.length() == 0) {
                toast(marks ? "还没有书签" : "还没有历史");
                return;
            }
            final List<String> urls = new ArrayList<String>();
            final List<String> names = new ArrayList<String>();
            for (int i = arr.length() - 1; i >= 0; i--) {
                JSONObject o = arr.getJSONObject(i);
                urls.add(o.optString("u"));
                names.add(shorten(o.optString("t"), 34));
            }
            new AlertDialog.Builder(this)
                    .setTitle(marks ? "书签" : "历史")
                    .setItems(names.toArray(new String[0]), new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int which) {
                            openUrl(urls.get(which), false);
                        }
                    })
                    .setNegativeButton("取消", null)
                    .setNeutralButton(marks ? "清空书签" : "清空历史", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int i) {
                            sp.edit().putString(marks ? "marks" : "history", "[]").apply();
                        }
                    })
                    .show();
        } catch (Throwable t) {
            toast("读不出来：" + t.getMessage());
        }
    }

    // ---------------- 查找 ----------------

    private void findInPage() {
        final EditText input = Ui.input(this, "要找的字");
        new AlertDialog.Builder(this)
                .setTitle("网页内查找")
                .setView(input)
                .setPositiveButton("找", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        Tab t = tab();
                        if (t != null) t.wv.findAllAsync(input.getText().toString());
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ---------------- 下载工程 ----------------

    private void downloadProject() {
        final Tab t = tab();
        if (t == null) return;
        String html = t.wv.getUrl();
        if (html == null || !html.startsWith("http")) {
            toast("当前页不是网页，存不了工程");
            return;
        }
        final EditText input = Ui.input(this, "工程名字");
        input.setText(guessName(t.title, html));
        new AlertDialog.Builder(this)
                .setTitle("下载工程")
                .setMessage("把这一页拆成工程文件：\nindex.html + 样式 + 脚本，直接进工程列表，"
                        + "之后能编辑、能预览、能打包成 APK。\n\n只抓同源或公开可读的资源，"
                        + "每页最多 4MB，超了就只存 HTML。")
                .setView(input)
                .setPositiveButton("开始抓", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        String name = input.getText().toString().trim();
                        if (name.length() == 0) name = "网页工程";
                        grab(t, name);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private String guessName(String title, String url) {
        String n = title == null ? "" : title.trim();
        if (n.length() == 0 || n.equals("新标签")) {
            n = Otav.hostOf(url);
        }
        if (n.length() > 18) n = n.substring(0, 18);
        n = n.replaceAll("[\\\\/:*?\"<>|\\n\\r]", " ");
        return n.length() == 0 ? "网页工程" : n;
    }

    /** 用 JS 把页面和资源抓成 JSON，再落盘成工程。 */
    private void grab(final Tab t, final String name) {
        toast("正在抓页面…");
        String js = "(function(){"
                + "function abs(u){try{return new URL(u,location.href).href}catch(e){return u}}"
                + "var out={url:location.href,title:document.title,html:'',css:[],js:[],img:[]};"
                + "out.html=document.documentElement.outerHTML;"
                + "var ls=document.querySelectorAll('link[rel~=stylesheet]');"
                + "for(var i=0;i<ls.length;i++){if(ls[i].href)out.css.push(abs(ls[i].href));}"
                + "var ss=document.querySelectorAll('script[src]');"
                + "for(var i=0;i<ss.length;i++){if(ss[i].src)out.js.push(abs(ss[i].src));}"
                + "var im=document.querySelectorAll('img[src]');"
                + "for(var i=0;i<im.length&&i<40;i++){if(im[i].src&&im[i].src.indexOf('data:')!==0)out.img.push(abs(im[i].src));}"
                + "return JSON.stringify(out);})()";
        t.wv.evaluateJavascript(js, new android.webkit.ValueCallback<String>() {
            @Override public void onReceiveValue(String v) {
                try {
                    String json = unquote(v);
                    JSONObject o = new JSONObject(json);
                    writeProject(name, o);
                } catch (Throwable e) {
                    toast("抓取失败：" + e.getMessage());
                }
            }
        });
    }

    /** evaluateJavascript 回来的是一层 JS 字符串字面量，得先解掉。 */
    private String unquote(String v) {
        if (v == null) return "{}";
        String s = v;
        if (s.length() >= 2 && s.charAt(0) == '"' && s.charAt(s.length() - 1) == '"') {
            s = s.substring(1, s.length() - 1);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '\\' && i + 1 < s.length()) {
                    char n = s.charAt(++i);
                    if (n == 'n') sb.append('\n');
                    else if (n == 't') sb.append('\t');
                    else if (n == 'r') sb.append('\r');
                    else if (n == 'u' && i + 4 < s.length()) {
                        try {
                            sb.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16));
                            i += 4;
                        } catch (Throwable e) {
                            sb.append(n);
                        }
                    } else sb.append(n);
                } else sb.append(c);
            }
            return sb.toString();
        }
        return s;
    }

    private void writeProject(String name, JSONObject page) {
        try {
            String html = page.optString("html", "");
            if (html.length() == 0) {
                toast("页面是空的，没东西可存");
                return;
            }
            Store.Project p = Store.createImported(this, name);
            File dir = p.dir;
            File assets = new File(dir, "assets");
            assets.mkdirs();

            long budget = 4L * 1024 * 1024;
            int cssN = 0, jsN = 0, imgN = 0;

            JSONArray css = page.optJSONArray("css");
            if (css != null) {
                for (int i = 0; i < css.length() && budget > 0; i++) {
                    String u = css.optString(i);
                    byte[] data = fetch(u, 512 * 1024);
                    if (data == null) continue;
                    budget -= data.length;
                    String fn = "assets/s" + (cssN++) + ".css";
                    write(new File(dir, fn), data);
                    html = html.replace("\"" + u + "\"", "\"" + fn + "\"")
                            .replace("'" + u + "'", "'" + fn + "'");
                }
            }
            JSONArray jsArr = page.optJSONArray("js");
            if (jsArr != null) {
                for (int i = 0; i < jsArr.length() && budget > 0; i++) {
                    String u = jsArr.optString(i);
                    byte[] data = fetch(u, 1024 * 1024);
                    if (data == null) continue;
                    budget -= data.length;
                    String fn = "assets/j" + (jsN++) + ".js";
                    write(new File(dir, fn), data);
                    html = html.replace("\"" + u + "\"", "\"" + fn + "\"")
                            .replace("'" + u + "'", "'" + fn + "'");
                }
            }
            JSONArray img = page.optJSONArray("img");
            if (img != null) {
                for (int i = 0; i < img.length() && budget > 0; i++) {
                    String u = img.optString(i);
                    byte[] data = fetch(u, 400 * 1024);
                    if (data == null) continue;
                    budget -= data.length;
                    String ext = extOf(u);
                    String fn = "assets/i" + (imgN++) + ext;
                    write(new File(dir, fn), data);
                    html = html.replace("\"" + u + "\"", "\"" + fn + "\"")
                            .replace("'" + u + "'", "'" + fn + "'");
                }
            }

            write(new File(dir, "index.html"), html.getBytes("UTF-8"));
            p.framework = "网页工程";
            p.save();
            if (Otav.available()) Otav.log(this, "下载工程 " + name + " ← " + page.optString("url"));
            toast("已存成工程：" + name + "（" + (cssN + jsN + imgN) + " 个资源）");
        } catch (Throwable e) {
            toast("存工程失败：" + e.getMessage());
        }
    }

    private String extOf(String url) {
        String u = url;
        int q = u.indexOf('?');
        if (q > 0) u = u.substring(0, q);
        int d = u.lastIndexOf('.');
        String e = d >= 0 ? u.substring(d).toLowerCase(Locale.ROOT) : "";
        if (e.length() < 2 || e.length() > 5) return ".img";
        if (!e.matches("\\.[a-z0-9]+")) return ".img";
        return e;
    }

    private void write(File f, byte[] data) throws Exception {
        File parent = f.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        FileOutputStream o = new FileOutputStream(f);
        o.write(data);
        o.close();
    }

    /** 简单 GET，带超时和大小上限。 */
    private byte[] fetch(String url, int max) {
        java.net.HttpURLConnection c = null;
        try {
            java.net.URL u = new java.net.URL(url);
            c = (java.net.HttpURLConnection) u.openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(12000);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 cosine-browser");
            c.setInstanceFollowRedirects(true);
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) return null;
            java.io.InputStream in = c.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bo.write(buf, 0, n);
                if (bo.size() > max) { in.close(); return null; }
            }
            in.close();
            return bo.toByteArray();
        } catch (Throwable t) {
            return null;
        } finally {
            if (c != null) try { c.disconnect(); } catch (Throwable ignored) { }
        }
    }

    // ---------------- 源码 / 控制台 / 注入 ----------------

    private void viewSource() {
        final Tab t = tab();
        if (t == null) return;
        t.wv.evaluateJavascript("document.documentElement.outerHTML", new android.webkit.ValueCallback<String>() {
            @Override public void onReceiveValue(String v) {
                String html = unquote(v);
                new AlertDialog.Builder(BrowserActivity.this)
                        .setTitle("网页源码（前 4000 字）")
                        .setMessage(html.length() > 4000 ? html.substring(0, 4000) + "\n…" : html)
                        .setPositiveButton("复制", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int i) {
                                android.content.ClipboardManager cm = (android.content.ClipboardManager)
                                        getSystemService(Context.CLIPBOARD_SERVICE);
                                cm.setPrimaryClip(android.content.ClipData.newPlainText("html", html));
                                toast("源码已复制");
                            }
                        })
                        .setNeutralButton("存成工程", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int i) { downloadProject(); }
                        })
                        .setNegativeButton("关闭", null)
                        .show();
            }
        });
    }

    private void jsConsole() {
        final Tab t = tab();
        if (t == null) return;
        final EditText input = Ui.input(this, "document.title");
        input.setMinLines(3);
        input.setGravity(Gravity.TOP);
        new AlertDialog.Builder(this)
                .setTitle("JS 控制台")
                .setMessage("在当前页跑一段 JS，结果弹出来。改完的 DOM 不会保存。")
                .setView(input)
                .setPositiveButton("运行", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        String code = input.getText().toString();
                        if (code.trim().length() == 0) return;
                        t.wv.evaluateJavascript("(function(){try{return String(eval("
                                + JSONObject.quote(code) + "))}catch(e){return 'ERR: '+e.message}})()",
                                new android.webkit.ValueCallback<String>() {
                                    @Override public void onReceiveValue(String v) {
                                        new AlertDialog.Builder(BrowserActivity.this)
                                                .setTitle("结果")
                                                .setMessage(shorten(unquote(v), 1500))
                                                .setPositiveButton("好", null)
                                                .show();
                                    }
                                });
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void injectDialog() {
        final EditText input = Ui.input(this, "一段 CSS 或 JS");
        input.setText(sp.getString("inject", ""));
        input.setMinLines(4);
        input.setGravity(Gravity.TOP);
        new AlertDialog.Builder(this)
                .setTitle("注入 CSS / JS")
                .setMessage("每次页面加载完都会跑一次。以 < 开头当 CSS 处理，其余当 JS。\n"
                        + "自己写的注入脚本，出了事自己负责。")
                .setView(input)
                .setPositiveButton("存下", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        sp.edit().putString("inject", input.getText().toString()).apply();
                        Tab t = tab();
                        if (t != null) t.wv.reload();
                        toast("已保存");
                    }
                })
                .setNegativeButton("取消", null)
                .setNeutralButton("清空", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        sp.edit().putString("inject", "").apply();
                    }
                })
                .show();
    }

    private void applyInject(WebView wv) {
        String code = sp.getString("inject", "");
        if (code == null || code.trim().length() == 0) return;
        try {
            if (code.trim().startsWith("<")) {
                JSONObject o = new JSONObject();
                o.put("c", code);
                wv.evaluateJavascript("(function(){var s=document.createElement('style');"
                        + "s.textContent=" + JSONObject.quote(code) + ";document.head.appendChild(s);})()", null);
            } else {
                wv.evaluateJavascript(code, null);
            }
        } catch (Throwable ignored) { }
    }

    // ---------------- OTAV 面板 ----------------

    private void otavDialog() {
        if (!Otav.available()) {
            toast("优化版没有 OTAV");
            return;
        }
        final String[] items = {
                "强度：" + Otav.levelName(Otav.level(this)) + "（点一下换）",
                "黑名单（" + Otav.count(this, true) + " 条）",
                "白名单（" + Otav.count(this, false) + " 条）",
                "拦截日志",
                "它到底能做什么、做不到什么"
        };
        new AlertDialog.Builder(this)
                .setTitle("OTAV 防护")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        if (which == 0) cycleLevel();
                        else if (which == 1) editList(true);
                        else if (which == 2) editList(false);
                        else if (which == 3) showLog();
                        else explain();
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    private void cycleLevel() {
        int lv = Otav.level(this);
        int next = lv == Otav.OFF ? Otav.NORMAL : (lv == Otav.NORMAL ? Otav.STRICT : Otav.OFF);
        Otav.setLevel(this, next);
        refreshOtavPill();
        if (next == Otav.OFF) {
            new AlertDialog.Builder(this)
                    .setTitle("真关掉？")
                    .setMessage("关掉之后，危险下载、钓鱼地址、挖矿脚本这些都不会再拦，"
                            + "点错一下就是点错一下。")
                    .setPositiveButton("我确定关", null)
                    .setNegativeButton("还是开着", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int i) {
                            Otav.setLevel(BrowserActivity.this, Otav.NORMAL);
                            refreshOtavPill();
                        }
                    })
                    .show();
        }
    }

    private void refreshOtavPill() {
        try {
            otavPill.setText("OTAV " + Otav.levelName(Otav.level(this)));
            boolean ok = Otav.on(this);
            otavPill.setTextColor(ok ? 0xFF1F9D63 : Ui.TEXT3);
        } catch (Throwable ignored) { }
    }

    private void editList(final boolean block) {
        final List<String> l = Otav.list(this, block);
        final String[] names = new String[l.size() + 1];
        for (int i = 0; i < l.size(); i++) names[i] = "删掉 " + l.get(i);
        names[l.size()] = "＋ 加一个域名";
        new AlertDialog.Builder(this)
                .setTitle(block ? "黑名单（这些一律不放）" : "白名单（这些直接放）")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        if (which == l.size()) {
                            final EditText in = Ui.input(BrowserActivity.this, "比如 bad.example.com");
                            new AlertDialog.Builder(BrowserActivity.this)
                                    .setTitle("加域名")
                                    .setView(in)
                                    .setPositiveButton("加", new DialogInterface.OnClickListener() {
                                        @Override public void onClick(DialogInterface dd, int ii) {
                                            Otav.add(BrowserActivity.this, block,
                                                    in.getText().toString());
                                            toast("加好了");
                                        }
                                    })
                                    .setNegativeButton("取消", null)
                                    .show();
                        } else {
                            Otav.remove(BrowserActivity.this, block, l.get(which));
                            toast("删掉了");
                        }
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    private void showLog() {
        String text = "";
        try {
            File f = Otav.logFile();
            if (f.exists()) {
                byte[] buf = new byte[(int) Math.min(f.length(), 60000)];
                java.io.FileInputStream in = new java.io.FileInputStream(f);
                int n = in.read(buf);
                in.close();
                text = new String(buf, 0, Math.max(n, 0), "UTF-8");
            }
        } catch (Throwable t) {
            text = "读日志失败：" + t.getMessage();
        }
        if (text.length() == 0) text = "还没有记录。拦到东西才写这里。";
        new AlertDialog.Builder(this)
                .setTitle("OTAV 日志")
                .setMessage(shorten(text, 6000))
                .setPositiveButton("好", null)
                .setNeutralButton("清空", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        try { Otav.logFile().delete(); } catch (Throwable ignored) { }
                    }
                })
                .show();
    }

    private void explain() {
        new AlertDialog.Builder(this)
                .setTitle("OTAV 的边界")
                .setMessage("能做：\n"
                        + "· 拦可疑地址（IP 直连、punycode 同形字、多级子域、非网页 scheme）\n"
                        + "· 拦可执行下载（apk/exe/bat/sh/jar…），先问你一句\n"
                        + "· 禁弹窗、禁混合内容、严格档禁第三方 Cookie\n"
                        + "· 扫页面里的挖矿脚本关键词、盯明文表单\n"
                        + "· 全程记日志，出了事能回看\n\n"
                        + "做不到：\n"
                        + "· 不认识所有坏站，库是本地的规则，不是云端情报\n"
                        + "· 拦不住已经进了系统的病毒\n"
                        + "· 看不到 HTTPS 里的具体内容\n"
                        + "· 域名名单要你自己维护")
                .setPositiveButton("知道了", null)
                .show();
    }

    // ---------------- 设置 ----------------

    private void settings() {
        final String[] items = {
                "主页：" + shorten(savedHome(), 40),
                "搜索引擎：" + (sp.getString("engine", "https://www.baidu.com/s?wd=").contains("baidu")
                        ? "百度" : "必应"),
                "字号：" + sp.getInt("font", 100) + "%",
                "默认打开：电脑版页面 / 手机版页面",
                "清掉浏览数据"
        };
        new AlertDialog.Builder(this)
                .setTitle("浏览器设置")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        if (which == 0) {
                            final EditText in = Ui.input(BrowserActivity.this, "https://…");
                            in.setText(savedHome());
                            new AlertDialog.Builder(BrowserActivity.this)
                                    .setTitle("主页")
                                    .setView(in)
                                    .setPositiveButton("存", new DialogInterface.OnClickListener() {
                                        @Override public void onClick(DialogInterface dd, int ii) {
                                            sp.edit().putString("home", in.getText().toString().trim()).apply();
                                        }
                                    })
                                    .setNegativeButton("取消", null).show();
                        } else if (which == 1) {
                            boolean baidu = sp.getString("engine", "x").contains("baidu");
                            sp.edit().putString("engine", baidu
                                    ? "https://cn.bing.com/search?q="
                                    : "https://www.baidu.com/s?wd=").apply();
                            toast(baidu ? "换成必应" : "换成百度");
                        } else if (which == 2) {
                            int f = sp.getInt("font", 100);
                            f = f >= 130 ? 100 : f + 15;
                            sp.edit().putInt("font", f).apply();
                            for (Tab t : tabs) t.wv.getSettings().setTextZoom(f);
                        } else if (which == 3) {
                            toggleUa();
                        } else {
                            clearData();
                        }
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    private void clearData() {
        new AlertDialog.Builder(this)
                .setTitle("清掉浏览数据")
                .setMessage("Cookie、缓存、表单记录、HTML5 存储全清，书签和历史不动。")
                .setPositiveButton("清", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        for (Tab t : tabs) {
                            try {
                                t.wv.clearCache(true);
                                t.wv.clearFormData();
                                t.wv.clearHistory();
                                WebSettings s = t.wv.getSettings();
                                s.setDomStorageEnabled(false);
                                s.setDomStorageEnabled(true);
                            } catch (Throwable ignored) { }
                        }
                        try {
                            CookieManager.getInstance().removeAllCookies(null);
                            CookieManager.getInstance().flush();
                        } catch (Throwable ignored) { }
                        toast("清完了");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    // ---------------- 回退键 ----------------

    @Override
    public void onBackPressed() {
        Tab t = tab();
        if (t != null && t.wv.canGoBack()) {
            t.wv.goBack();
            return;
        }
        if (tabs.size() > 1) {
            closeTab(cur);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        for (Tab t : tabs) {
            try {
                t.wv.destroy();
            } catch (Throwable ignored) { }
        }
        tabs.clear();
        super.onDestroy();
    }

    // ---------------- WebView 回调 ----------------

    private class Client extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView v, String url) {
            String low = url == null ? "" : url.toLowerCase(Locale.ROOT);
            if (low.startsWith("http://") || low.startsWith("https://") || low.startsWith("about:")) {
                String why = Otav.available() ? Otav.checkUrl(BrowserActivity.this, url) : null;
                if (why != null) {
                    blocked(url, why);
                    return true;
                }
                return false;
            }
            // 别的 scheme：交给系统，但先问
            final String u = url;
            new AlertDialog.Builder(BrowserActivity.this)
                    .setTitle("要交给别的应用打开")
                    .setMessage("这个链接不是网页，是让系统执行动作：\n" + shorten(u, 200)
                            + "\n\nOTAV 不管这一步，你要不要交给系统？")
                    .setPositiveButton("交给系统", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int i) {
                            try {
                                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u)));
                            } catch (Throwable t) {
                                toast("没有应用能处理这个链接");
                            }
                        }
                    })
                    .setNegativeButton("不要", null)
                    .show();
            if (Otav.available()) Otav.log(BrowserActivity.this, "外部 scheme " + shorten(u, 80));
            return true;
        }

        @Override public void onPageStarted(WebView v, String url, Bitmap favicon) {
            Tab t = tab();
            if (t != null && t.wv == v) {
                t.url = url;
                addr.setText(url);
                bar.setVisibility(View.VISIBLE);
                bar.setProgress(0);
            }
        }

        @Override public void onPageFinished(WebView v, String url) {
            Tab t = tab();
            if (t != null && t.wv == v) {
                t.url = url;
                addr.setText(url);
                bar.setVisibility(View.GONE);
                pushHistory(t.title, url);
                applyInject(v);
                if (Otav.available() && Otav.on(BrowserActivity.this)) {
                    v.evaluateJavascript(Otav.guardJs(), new android.webkit.ValueCallback<String>() {
                        @Override public void onReceiveValue(String s) {
                            String found = unquote(s);
                            if (found != null && found.length() > 0) {
                                Otav.log(BrowserActivity.this, "页面可疑 " + found);
                                toast("OTAV 觉得这页有点怪：" + shorten(found, 40));
                            }
                        }
                    });
                }
            }
        }

        @Override public void onReceivedError(WebView v, int code, String desc, String url) {
            if (bar != null) bar.setVisibility(View.GONE);
        }
    }

    private class Chrome extends WebChromeClient {
        @Override public void onProgressChanged(WebView v, int p) {
            bar.setProgress(p);
            if (p >= 100) bar.setVisibility(View.GONE);
        }

        @Override public void onReceivedTitle(WebView v, String title) {
            Tab t = tab();
            if (t != null && t.wv == v) {
                t.title = title == null ? t.url : title;
                updateTitle(t.title);
            }
        }

        @Override public boolean onCreateWindow(WebView v, boolean dialog, boolean gesture, android.os.Message resultMsg) {
            // 弹窗一律不开新窗口，要么拦，要么在当前标签里开
            if (Otav.available()) Otav.log(BrowserActivity.this, "拦弹窗");
            new AlertDialog.Builder(BrowserActivity.this)
                    .setTitle("这页想弹个窗口")
                    .setMessage("弹窗是钓鱼和广告最常用的手法，OTAV 先拦下来。要开吗？")
                    .setPositiveButton("在当前标签打开", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int i) {
                            toast("下次点链接直接在标签里开");
                        }
                    })
                    .setNegativeButton("不开", null)
                    .show();
            return false;
        }

        @Override public boolean onJsAlert(WebView v, String url, String msg, final JsResult r) {
            new AlertDialog.Builder(BrowserActivity.this)
                    .setTitle(Otav.hostOf(url))
                    .setMessage(msg)
                    .setPositiveButton("好", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int i) { r.confirm(); }
                    })
                    .setOnCancelListener(new DialogInterface.OnCancelListener() {
                        @Override public void onCancel(DialogInterface d) { r.cancel(); }
                    })
                    .show();
            return true;
        }
    }
}