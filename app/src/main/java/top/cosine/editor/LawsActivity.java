package top.cosine.editor;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;

/** 210 条安全法规 / 娱乐 / 生活 / 使用方法，四个页签同一份本地网页。 */
public class LawsActivity extends Activity {

    public static final String EXTRA_TAB = "tab";   // laws / fun / life / help

    private WebView web;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0F1620);

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(false);
        try {
            s.setAllowFileAccessFromFileURLs(true);
            s.setAllowUniversalAccessFromFileURLs(true);
        } catch (Throwable ignored) { }
        web.setBackgroundColor(0xFF0F1620);
        web.setWebViewClient(new WebViewClient());
        web.loadUrl("file:///android_asset/life.html");
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));

        String tab = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_TAB);
        if (tab != null && tab.length() > 0) {
            final String t = tab;
            web.setWebViewClient(new WebViewClient() {
                @Override public void onPageFinished(WebView v, String url) {
                    v.evaluateJavascript("(function(){var d=document.querySelector('.tabs div[data-t=\""
                            + t + "\"]');if(d)d.click()})()", null);
                }
            });
        }

        TextView exit = Ui.text(this, "✕ 关闭", 11, 0xCCFFFFFF, false);
        exit.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        exit.setBackground(Ui.roundRect(0x88000000, 14, this));
        exit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        FrameLayout.LayoutParams elp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
        elp.topMargin = Ui.dp(this, 8);
        elp.rightMargin = Ui.dp(this, 8);
        exit.setAlpha(0.7f);
        root.addView(exit, elp);

        setContentView(root);
    }

    public static void open(Activity a, String tab) {
        try {
            Intent i = new Intent(a, LawsActivity.class);
            i.putExtra(EXTRA_TAB, tab);
            a.startActivity(i);
        } catch (Throwable t) {
            Ui.toast(a, "打不开：" + t.getMessage());
        }
    }

    @Override public void onBackPressed() {
        if (web != null && web.canGoBack()) { web.goBack(); return; }
        super.onBackPressed();
    }

    @Override protected void onDestroy() {
        try { if (web != null) { web.loadUrl("about:blank"); web.destroy(); web = null; } } catch (Throwable ignored) { }
        super.onDestroy();
    }
}
