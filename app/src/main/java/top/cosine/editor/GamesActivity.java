package top.cosine.editor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.io.InputStream;
import java.io.ByteArrayOutputStream;

/**
 * 离线游戏厅。整个游戏厅就是 assets/games/index.html 一个文件，
 * 断网能玩，不引任何引擎。10 个游戏共用一份代码。
 *
 * 点游戏里的「打包成 APK」→ 这里的 Bridges.pack() 会：把这个 Html 复制成一个
 * 真正的 cosine 工程（project.json + cosine02.html，并把 __GAME__ 换成该游戏 id），
 * 然后跳进 ProjectActivity 走已有的「打包成 APK」链路。
 */
public class GamesActivity extends Activity {

    private WebView web;

    public class Bridges {
        /** 由网页按钮调用：把当前游戏做成一个可打包的工程。 */
        @JavascriptInterface
        public void pack(final String id) {
            runOnUiThread(new Runnable() {
                @Override public void run() { makeProject(id); }
            });
        }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0E1117);
        try {
            web = new WebView(this);
            WebSettings s = web.getSettings();
            s.setJavaScriptEnabled(true);
            s.setDomStorageEnabled(true);
            s.setAllowFileAccess(true);
            web.setWebViewClient(new WebViewClient());
            web.setBackgroundColor(0xFF0E1117);
            web.addJavascriptInterface(new Bridges(), "CosineGame");
            try {
                s.setAllowFileAccessFromFileURLs(true);
                s.setAllowUniversalAccessFromFileURLs(true);
            } catch (Throwable ignored) { }
            web.loadUrl("file:///android_asset/games/index.html");
            root.addView(web, new FrameLayout.LayoutParams(-1, -1));

            // 右上角一颗「26 款 3D 合集」：把作者自创那套也挂到同一个入口，一个地方玩全
            TextView hub = Ui.text(this, "26 款 3D ›", 11, 0xFFE8EEF9, true);
            hub.setPadding(Ui.dp(this, 12), Ui.dp(this, 7), Ui.dp(this, 12), Ui.dp(this, 7));
            hub.setBackground(Ui.roundRect(0xCC1B2436, 16, 0xFF33415C, this));
            hub.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    GameWindowActivity.openFull(GamesActivity.this,
                            "file:///android_asset/selfmade/index.html", "3D 小游戏合集");
                }
            });
            FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(
                    -2, -2, android.view.Gravity.TOP | android.view.Gravity.RIGHT);
            hlp.topMargin = Ui.dp(this, 10);
            hlp.rightMargin = Ui.dp(this, 10);
            root.addView(hub, hlp);
        } catch (Throwable t) {
            TextView tv = Ui.text(this, "游戏厅起不来：" + t, 13, Ui.DANGER, false);
            tv.setPadding(40, 60, 40, 40);
            root.addView(tv);
        }
        setContentView(root);
    }

    private String idToName(String id) {
        if ("snake".equals(id)) return "贪吃蛇";
        if ("brick".equals(id)) return "打砖块";
        if ("shoot".equals(id)) return "太空枪战";
        if ("tetris".equals(id)) return "俄罗斯方块";
        if ("g2048".equals(id)) return "2048";
        if ("mine".equals(id)) return "扫雷";
        if ("memory".equals(id)) return "记忆翻牌";
        if ("tictac".equals(id)) return "井字棋";
        if ("whack".equals(id)) return "打地鼠";
        if ("react".equals(id)) return "反应测速";
        if ("fps3d".equals(id)) return "3D 射击";
        if ("maze3d".equals(id)) return "3D 迷宫";
        if ("runner3d".equals(id)) return "3D 跑酷";
        return "";
    }

    private void makeProject(String id) {
        String name = idToName(id);
        if (name.length() == 0) {
            Ui.toast(this, "先打开一个游戏再打包");
            return;
        }
        try {
            String html = readAsset("games/index.html");
            if (html == null || html.length() < 100) {
                Ui.toast(this, "游戏文件读不出来");
                return;
            }
            html = html.replace("__GAME__", id);
            String pname = "游戏-" + name;
            Store.Project p = Store.find(this, pname);
            if (p == null) {
                p = Store.create(this, pname, Store.nextPackage(this), "小游戏");
            }
            Store.writeText(p.mainFile(), html);
            p.versionName = "1.0.0";
            p.versionCode = 1;
            p.framework = "小游戏";
            p.landscape = false;
            p.save();
            final Store.Project fp = p;
            new AlertDialog.Builder(this)
                    .setTitle("工程做好了")
                    .setMessage("已生成工程「" + pname + "」。\n\n接下来进工程页，点「打包」就能装成 APK。")
                    .setPositiveButton("去打包", new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(android.content.DialogInterface d, int w) {
                            Intent it = new Intent(GamesActivity.this, ProjectActivity.class);
                            it.putExtra("project", fp.name);
                            startActivity(it);
                        }
                    })
                    .setNegativeButton("留在这", null)
                    .show();
        } catch (Throwable t) {
            Ui.toast(this, "打包失败：" + t);
        }
    }

    private String readAsset(String path) {
        InputStream in = null;
        try {
            in = getAssets().open(path);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return new String(bo.toByteArray(), "UTF-8");
        } catch (Throwable t) {
            return null;
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ignored) { }
        }
    }

    @Override public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
            return;
        }
        super.onBackPressed();
    }

    @Override protected void onDestroy() {
        try {
            if (web != null) {
                web.loadUrl("about:blank");
                web.destroy();
                web = null;
            }
        } catch (Throwable ignored) { }
        super.onDestroy();
    }
}