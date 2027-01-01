package top.cosine.editor;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.ValueCallback;
import android.webkit.WebSettings;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * HTML 版 Windows 10 桌面。
 *
 * 说清楚它是什么：这是一个**用网页画出来的** Windows 10 桌面，不是真的系统，
 * 不加载系统镜像、看不到手机的真实磁盘，也不需要 root。
 * 它存在的意义是：手机上想看看「电脑版 cosine」长什么样、怎么用鼠标点窗口，
 * 不用真买一台电脑，点进来就能看到一模一样的桌面、任务栏、开始菜单和设置。
 *
 * 桌面上的「cosine 编辑器」图标打开的，就是完整包里那份 3-网页版.html（电脑版同源界面）。
 */
public class Win10Activity extends Activity {

    private static final String URL = "file:///android_asset/win10/index.html";
    private WebView web;
    private final Handler h = new Handler(Looper.getMainLooper());
    // 网页里点「选择文件 / 选择文件夹 / 导入 EXE」时，把安卓的文件选择器接上
    private ValueCallback<Uri[]> fileCb;
    private static final int REQ_PICK = 4101;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF00050F);

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        try {
            s.setAllowFileAccessFromFileURLs(true);
            s.setAllowUniversalAccessFromFileURLs(true);
        } catch (Throwable ignored) { }
        web.setBackgroundColor(0xFF00050F);
        final String dev = getIntent() == null ? null : getIntent().getStringExtra("device");
        final String sm = StyleCenterActivity.mode(this);
        final String dv = StyleCenterActivity.device(this);
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView v, String url) {
                String mode = dev != null ? dev : sm;
                String css = "";
                if ("watch".equals(mode)) css = "html{font-size:80%}body{zoom:.8}";
                else if ("phone".equals(mode)) css = "body{zoom:.86}";
                else if ("tv".equals(mode)) css = "body{zoom:1.12}html{font-size:115%}";
                else if ("pad".equals(mode)) css = "body{zoom:1.05}";
                else if ("smart".equals(mode)) css = "body{zoom:1.18}html{font-size:120%}";
                else if ("laptop".equals(mode)) css = "body{zoom:.94}html{font-size:96%}";
                String js = "(function(){var d=document.createElement('style');d.id='cos-mode';"
                        + "d.textContent=" + org.json.JSONObject.quote(css) + ";document.head.appendChild(d);"
                        + "document.body.classList.add('cos-" + mode + "');"
                        + "try{window.COS_DEVICE=" + org.json.JSONObject.quote(dv == null ? "" : dv) + ";}catch(e){}"
                        + "})()";
                v.evaluateJavascript(js, null);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (fileCb != null) { fileCb.onReceiveValue(null); }
                fileCb = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                try {
                    startActivityForResult(Intent.createChooser(i, "选择文件（电脑里能打开图片 / 文本 / 视频）"), REQ_PICK);
                    return true;
                } catch (Throwable t) {
                    fileCb = null;
                    return false;
                }
            }
        });
        web.loadUrl(URL);
        web.setAlpha(0f);
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));

        // 开机画面：蓝底 + 四个方块 + 转圈，两秒后淡入桌面
        final LinearLayout boot = Ui.column(this);
        boot.setGravity(Gravity.CENTER);
        boot.setBackgroundColor(0xFF0A2B63);
        LinearLayout logo = Ui.column(this);
        logo.setGravity(Gravity.CENTER);
        for (int r = 0; r < 2; r++) {
            LinearLayout line = Ui.row(this);
            line.setGravity(Gravity.CENTER);
            for (int c = 0; c < 2; c++) {
                View q = new View(this);
                q.setBackgroundColor(0xFFFFFFFF);
                LinearLayout.LayoutParams qp = Ui.lp(Ui.dp(this, 26), Ui.dp(this, 26));
                qp.rightMargin = Ui.dp(this, 5);
                qp.bottomMargin = Ui.dp(this, 5);
                line.addView(q, qp);
            }
            logo.addView(line);
        }
        boot.addView(logo);
        boot.addView(Ui.space(this, 0, Ui.dp(this, 22)));
        TextView t = Ui.text(this, "cosine 电脑版", 30, 0xFFFFFFFF, true);
        t.setGravity(Gravity.CENTER);
        boot.addView(t);
        boot.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        final TextView tip = Ui.text(this, "正在启动 Windows 10 桌面…", 14, 0xCCFFFFFF, false);
        tip.setGravity(Gravity.CENTER);
        boot.addView(tip);
        boot.addView(Ui.space(this, 0, Ui.dp(this, 26)));
        boot.addView(Ui.text(this, "这是网页模拟的桌面，不是真的 Windows 系统",
                11, 0x88FFFFFF, false));
        root.addView(boot, new FrameLayout.LayoutParams(-1, -1));

        // 左上角一颗小按钮：退出回 cosine。半透明，不挡桌面
        final TextView exit = Ui.text(this, "✕ 退出", 11, 0xCCFFFFFF, false);
        exit.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        exit.setBackground(Ui.roundRect(0x88000000, 14, this));
        exit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        FrameLayout.LayoutParams elp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
        elp.topMargin = Ui.dp(this, 8);
        elp.rightMargin = Ui.dp(this, 8);
        exit.setAlpha(0f);
        root.addView(exit, elp);

        setContentView(root);

        h.postDelayed(new Runnable() {
            @Override public void run() {
                tip.setText("桌面已加载 · 点图标就能开窗口");
                web.animate().alpha(1f).setDuration(420).start();
                boot.animate().alpha(0f).setDuration(420).start();
                exit.animate().alpha(0.55f).setDuration(300).start();
                h.postDelayed(new Runnable() {
                    @Override public void run() {
                        try { boot.setVisibility(View.GONE); } catch (Throwable ignored) { }
                        exit.animate().alpha(0.1f).setDuration(600).start();
                    }
                }, 500);
            }
        }, 1700);

        // 点一下屏幕右上角那个位置，退出按钮再亮出来
        web.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                exit.animate().alpha(0.75f).setDuration(200).start();
                return true;
            }
        });
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req == REQ_PICK) {
            Uri[] out = null;
            if (res == RESULT_OK && data != null) {
                if (data.getClipData() != null) {
                    int n = data.getClipData().getItemCount();
                    out = new Uri[n];
                    for (int i = 0; i < n; i++) out[i] = data.getClipData().getItemAt(i).getUri();
                } else if (data.getData() != null) {
                    out = new Uri[]{ data.getData() };
                }
            }
            if (fileCb != null) { fileCb.onReceiveValue(out); fileCb = null; }
            return;
        }
        super.onActivityResult(req, res, data);
    }

    @Override public void onBackPressed() {
        if (web != null && web.canGoBack()) { web.goBack(); return; }
        super.onBackPressed();
    }

    @Override protected void onDestroy() {
        try {
            if (web != null) { web.loadUrl("about:blank"); web.destroy(); web = null; }
        } catch (Throwable ignored) { }
        h.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    public static void open(Activity from) {
        from.startActivity(new android.content.Intent(from, Win10Activity.class));
    }
}