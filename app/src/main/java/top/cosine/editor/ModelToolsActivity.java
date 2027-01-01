package top.cosine.editor;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;

/**
 * Christian 建模工具：立方体 / 平面 / 圆柱 / 拉伸，改尺寸与材质，转视角，
 * 导出成 .json 场景，存到 Cosine/christian/scenes/，Christian 里能直接打开。
 */
public class ModelToolsActivity extends Activity {

    private WebView web;
    private final Handler h = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0B111A);

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        web.setBackgroundColor(0xFF0B111A);
        web.addJavascriptInterface(new Bridge(), "CosModel");
        web.setWebViewClient(new WebViewClient());
        web.loadUrl("file:///android_asset/model.html");
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));

        TextView exit = Ui.text(this, "✕ 关闭", 11, 0xCCFFFFFF, false);
        exit.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        exit.setBackground(Ui.roundRect(0x88000000, 14, this));
        exit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(android.view.View v) { finish(); }
        });
        FrameLayout.LayoutParams elp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
        elp.topMargin = Ui.dp(this, 8); elp.rightMargin = Ui.dp(this, 8);
        exit.setAlpha(0.7f);
        root.addView(exit, elp);

        setContentView(root);
    }

    private File scenesDir() {
        File base = Store.hasAllFiles() ? Store.root() : getExternalFilesDir(null);
        File d = new File(new File(base, "christian"), "scenes");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private class Bridge {
        @JavascriptInterface public void save(final String json) {
            new Thread(new Runnable() {
                @Override public void run() {
                    String msg;
                    try {
                        File f = new File(scenesDir(), "model-" + System.currentTimeMillis() + ".json");
                        FileOutputStream out = new FileOutputStream(f);
                        out.write(json.getBytes("UTF-8"));
                        out.close();
                        msg = "已存到 christian/scenes/" + f.getName();
                    } catch (Throwable t) {
                        msg = "保存失败：" + t.getMessage();
                    }
                    final String m = msg;
                    h.post(new Runnable() { @Override public void run() { Ui.toast(ModelToolsActivity.this, m); } });
                }
            }).start();
        }
    }

    public static void open(Activity a) {
        try { a.startActivity(new Intent(a, ModelToolsActivity.class)); }
        catch (Throwable t) { Ui.toast(a, "打不开建模工具：" + t.getMessage()); }
    }

    @Override protected void onDestroy() {
        try { if (web != null) { web.loadUrl("about:blank"); web.destroy(); web = null; } } catch (Throwable ignored) { }
        super.onDestroy();
    }
}
