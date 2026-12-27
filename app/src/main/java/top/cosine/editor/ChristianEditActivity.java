package top.cosine.editor;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.ValueCallback;
import android.content.Intent;
import android.net.Uri;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;

/**
 * Christian 的场景编辑器页面：WebView 里跑 three.js，外面套一层最小工具栏。
 *
 * 为什么用 127.0.0.1 的本地服务加载，而不是 file:// 直接开：
 * file:// 下 three.js 的贴图、纹理会踩跨域，经常白屏；挂成本地站点就没这个毛病。
 */
public class ChristianEditActivity extends Activity {

    public static final String EXTRA_SCENE = "scene";
    public static final String EXTRA_NEW = "new";

    private WebView web;
    private WebServer server;
    private String sceneName;
    private boolean ready = false;
    private TextView status;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);
        sceneName = getIntent().getStringExtra(EXTRA_SCENE);
        isNew = getIntent().getBooleanExtra(EXTRA_NEW, false);
        if (sceneName == null || sceneName.trim().isEmpty()) sceneName = "未命名场景";

        if (ChristianCore.landscape(this)) {
            setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        } else {
            setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        }

        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(0xFF0F1218);

        LinearLayout top = Ui.row(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(0xFF0F1218);
        top.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        TextView back = Ui.text(this, "‹ 返回", 13, 0xFF9AA6BA, true);
        back.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        top.addView(back);
        TextView t = Ui.text(this, sceneName, 13, 0xFFE8ECF4, true);
        top.addView(t, Ui.lp(0, -2, 1f));
        status = Ui.text(this, "加载中", 11, 0xFF8F9AAD, false);
        top.addView(status);
        root.addView(top, Ui.lp(-1, -2));

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        if (android.os.Build.VERSION.SDK_INT >= 16) s.setAllowFileAccessFromFileURLs(false);
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }
        web.setBackgroundColor(0xFF0F1218);
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView v, String url) {
                ready = true;
                status.setText("就绪");
                injectScene();
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb,
                                                      FileChooserParams params) {
                if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                filePathCallback = cb;
                try {
                    Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    String[] extra = params != null ? params.getAcceptTypes() : null;
                    if (extra != null && extra.length > 0 && extra[0] != null && extra[0].contains(".")) {
                        // 网页给的是 .glb,.gltf 这种后缀列表，系统只认 MIME，这里放开 */* 让用户自己挑
                        i.setType("*/*");
                    }
                    startActivityForResult(Intent.createChooser(i, "选择文件"), REQ_PICK);
                } catch (Throwable e) {
                    filePathCallback = null;
                    toastOnUi("打不开文件选择器：" + e.getMessage());
                    return false;
                }
                return true;
            }

            @Override public void onConsoleMessage(String msg, int line, String src) {
                // 页面报错时留在状态栏里，别让用户对着黑屏猜
                if (msg != null && msg.toLowerCase(java.util.Locale.ROOT).contains("error")) {
                    status.setText("页面报错");
                }
            }
        });
        root.addView(web, Ui.lp(-1, 0, 1f));
        setContentView(root);

        try {
            server = new WebServer();
            int port = server.start(ChristianCore.engineDir(this));
            String q = "?q=" + (ChristianCore.quality());
            web.loadUrl("http://127.0.0.1:" + port + "/editor.html" + q);
        } catch (Throwable e) {
            status.setText("编辑器起不来");
            Ui.toast(this, "本地服务启动失败：" + e.getMessage());
        }
    }

    private boolean isNew;

    /** WebView 里点「导入模型 / 导入工程包」时，把系统文件选择器的结果回传给网页。 */
    private ValueCallback<Uri[]> filePathCallback;
    private static final int REQ_PICK = 4211;

    /** 页面加载完再把场景灌进去：先 newScene 还是 load，按入口区分。 */
    private void injectScene() {
        String json = isNew ? "" : ChristianCore.readScene(this, sceneName);
        String nameArg = jsStr(sceneName);
        if (json == null || json.trim().isEmpty()) {
            runJs("window.ChristianEditor.newScene(" + nameArg + ")");
        } else {
            runJs("window.ChristianEditor.load(" + jsStr(json) + "," + nameArg + ")");
        }
    }

    private void runJs(final String js) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                try { web.evaluateJavascript(js, null); } catch (Throwable ignored) { }
            }
        });
    }

    /** 把任意字符串安全地塞进 JS 字面量。 */
    private static String jsStr(String s) {
        if (s == null) return "\"\"";
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                case '\u2028': b.append("\\u2028"); break;
                case '\u2029': b.append("\\u2029"); break;
                default:
                    if (ch < 0x20) b.append(String.format("\\u%04x", (int) ch));
                    else b.append(ch);
            }
        }
        return b.append('"').toString();
    }

    private class Bridge {
        @JavascriptInterface
        public void saveScene(String json) {
            try {
                ChristianCore.writeScene(ChristianEditActivity.this, sceneName, json);
                toastOnUi("已保存 · " + ChristianCore.countItems(json) + " 个物件");
            } catch (Throwable t) {
                toastOnUi("保存失败：" + t.getMessage());
            }
        }

        @JavascriptInterface
        public void autoSave(String json) {
            try { ChristianCore.writeScene(ChristianEditActivity.this, sceneName, json); } catch (Throwable ignored) { }
        }

        /** 工程包（zip）导出：网页把 zip 转成 base64 传过来，这里落盘。 */
        @JavascriptInterface
        public void exportZip(String name, String b64) {
            try {
                byte[] raw = android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
                java.io.File dir = ChristianCore.exportDir(ChristianEditActivity.this);
                java.io.File out = new java.io.File(dir, name == null || name.trim().isEmpty()
                        ? "scene.cscene.zip" : name);
                java.io.FileOutputStream fo = new java.io.FileOutputStream(out);
                fo.write(raw);
                fo.close();
                toastOnUi("工程包已存：" + out.getName() + "（" + (raw.length / 1024) + "KB）");
            } catch (Throwable t) {
                toastOnUi("工程包导出失败：" + t.getMessage());
            }
        }

        @JavascriptInterface
        public void toast(String msg) {
            toastOnUi(msg);
        }

        @JavascriptInterface
        public void exportScene(String json) {
            try { ChristianCore.writeScene(ChristianEditActivity.this, sceneName, json); } catch (Throwable ignored) { }
            runOnUiThread(new Runnable() {
                @Override public void run() { showExport(); }
            });
        }
    }

    private void toastOnUi(final String m) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                if (status != null) status.setText(m);
                Ui.toast(ChristianEditActivity.this, m);
            }
        });
    }

    /** 导出面板：和总入口那边一样的目标清单，这里就近选。 */
    private void showExport() {
        final String[] items = {"单文件 HTML", "安卓 APK", "Windows 包", "Linux·macOS 包", "iOS 打包说明"};
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "导出场景", 17, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 4)));
        box.addView(Ui.text(this, "导到 Cosine/output/christian", 11, Ui.TEXT3, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        final Dialog d = Ui.sheet(this, box);
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            LinearLayout row = Ui.row(this);
            row.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
            row.setBackground(Ui.roundRect(Ui.SURFACE2, 12, Ui.STROKE, this));
            row.addView(Ui.text(this, items[i], 14, Ui.TEXT, true), Ui.lp(0, -2, 1f));
            row.addView(Ui.text(this, "›", 18, Ui.TEXT3, false));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    d.dismiss();
                    ChristianExport.run(ChristianEditActivity.this, idx, sceneName, status);
                }
            });
            LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
            lp.bottomMargin = Ui.dp(this, 8);
            box.addView(row, lp);
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req == REQ_PICK) {
            Uri[] out = null;
            if (res == RESULT_OK && data != null && data.getData() != null) {
                out = new Uri[]{ data.getData() };
            }
            if (filePathCallback != null) {
                filePathCallback.onReceiveValue(out);
                filePathCallback = null;
            }
            return;
        }
        super.onActivityResult(req, res, data);
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_BACK) { finish(); return true; }
        return super.onKeyDown(code, e);
    }

    @Override protected void onPause() {
        super.onPause();
        if (ready && web != null) {
            web.evaluateJavascript("(window.ChristianEditor&&window.Android&&window.Android.autoSave)"
                    + "?window.Android.autoSave(window.ChristianEditor.json()):0", null);
        }
    }

    @Override protected void onDestroy() {
        try {
            if (server != null) server.stop();
        } catch (Throwable ignored) { }
        try {
            if (web != null) {
                web.removeJavascriptInterface("Android");
                web.stopLoading();
                web.loadUrl("about:blank");
                web.destroy();
                web = null;
            }
        } catch (Throwable ignored) { }
        super.onDestroy();
    }
}
