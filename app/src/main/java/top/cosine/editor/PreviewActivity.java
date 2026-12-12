package top.cosine.editor;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.webkit.JavascriptInterface;
import android.webkit.ConsoleMessage;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ScrollView;
import java.util.ArrayList;

import java.io.File;
import java.io.BufferedReader;
import java.io.FileReader;
import android.os.Handler;
import android.os.Looper;
import android.view.Choreographer;

/** 应用内预览：不跳出 cosine，横屏预览时自动横屏，返回后恢复竖屏。 */
public class PreviewActivity extends Activity {
    private WebView web;
    private File currentFile;
    private Store.Project proj;
    private TextView fpsView;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private int frames = 0;
    private long lastFpsTime = 0;
    private final ArrayList<String> logs = new ArrayList<>();
    private TextView logBar;
    private ScrollView logPanel;
    private TextView logText;
    private boolean logOpen = false;
    private LinearLayout chipsRow;
    private boolean wantGuide = false;
    private android.webkit.ValueCallback<android.net.Uri[]> filePathCallback;
    private static final int REQ_PICK_FILE = 9001;
    private static final int REQ_SAVE_FILE = 9002;
    private static final int REQ_UPLOAD = 9003;
    private String pendingSaveName;
    private byte[] pendingSaveData;
    private final WebServer srv = new WebServer();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.scale = getSharedPreferences("cosine", MODE_PRIVATE).getFloat("uiScale", 1f);
        Ui.fullScreen(this);
        String name = getIntent().getStringExtra("project");
        String file = getIntent().getStringExtra("file");
        Store.Project p = Store.find(this, name);
        if (p == null) {
            finish();
            return;
        }
        boolean forceLand = getSharedPreferences("cosine", MODE_PRIVATE)
                .getBoolean("previewLandscape", false);
        if (p.landscape || forceLand) setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        else setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);

        proj = p;
        // 用本机 HTTP 挂工程目录：需要一个「正常网站」的环境，file:// 会拦住脚本和联网
        try { srv.start(p.dir); } catch (Throwable ignored) { }
        File target = file == null ? p.entryFile() : new File(file);
        if (!target.exists()) target = p.entryFile();
        currentFile = target;

        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(p.statusBarColor);

        int statusHeight = statusBarHeight();
        if (p.statusBar) {
            View status = new View(this);
            status.setBackgroundColor(p.statusBarColor);
            root.addView(status, Ui.lp(-1, statusHeight));
        }
        if (p.topBar) {
            LinearLayout bar = Ui.row(this);
            bar.setBackgroundColor(p.topBarColor);
            bar.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
            TextView title = Ui.text(this, p.name, 15, textColorFor(p.topBarColor), true);
            bar.addView(title, Ui.lp(0, -2, 1));
            TextView close = Ui.text(this, "关闭", 12, textColorFor(p.topBarColor), false);
            close.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), 0, Ui.dp(this, 8));
            close.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { finish(); }
            });
            bar.addView(close);
            root.addView(bar, Ui.lp(-1, Ui.dp(this, 48)));
        }

        if (!Compat.webViewOk(this)) {
            LinearLayout box = Ui.column(this);
            box.setPadding(Ui.dp(this, 20), Ui.dp(this, 30), Ui.dp(this, 20), Ui.dp(this, 20));
            box.addView(Ui.text(this, "这台机器没有系统 WebView", 16, Ui.TEXT, true));
            box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
            box.addView(Ui.text(this,
                    "预览要靠系统 WebView 渲染网页。这台机器（" + Compat.androidVersion()
                            + "）里没有装它，编辑器本身能打开，但看不到运行效果。"
                            + "装一个「Android System WebView」或者换台机器就能正常预览。",
                    13, Ui.TEXT2, false));
            try { srv.stop(); } catch (Throwable ignored) { }
            setContentView(box);
            return;
        }
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setAllowFileAccessFromFileURLs(true);
        s.setAllowUniversalAccessFromFileURLs(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setDatabaseEnabled(true);
        web.addJavascriptInterface(new Bridge(), "Cosine");
        // 长按只给「倍速 / 菜单」用，不要系统的复制选择菜单
        web.setLongClickable(false);
        web.setHapticFeedbackEnabled(false);
        web.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) { return true; }
        });
        web.setDownloadListener(new android.webkit.DownloadListener() {
            @Override
            public void onDownloadStart(String url, String ua, String cd, String mime, long len) {
                if (url == null) return;
                if (url.startsWith("data:")) {
                    try {
                        int comma = url.indexOf(',');
                        if (comma < 0) return;
                        String head = url.substring(5, comma);
                        String body = url.substring(comma + 1);
                        byte[] d = head.contains("base64")
                                ? android.util.Base64.decode(body, android.util.Base64.DEFAULT)
                                : java.net.URLDecoder.decode(body, "UTF-8").getBytes("UTF-8");
                        askSave(nameFromCd(cd, mime), d);
                    } catch (Throwable t) {
                        appendLog("error", "保存失败：" + t);
                    }
                } else if (url.startsWith("blob:")) {
                    appendLog("warn", "这个文件需要由页面脚本转成数据后才能保存");
                } else {
                    appendLog("info", "外链不会存到本地：" + url);
                }
            }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                injectHooks();
                if (wantGuide) {
                    wantGuide = false;
                    ui.postDelayed(new Runnable() {
                        @Override public void run() { showGuide(); }
                    }, 260);
                }
            }

            @Override
            public void onReceivedError(WebView view, int code, String desc, String failingUrl) {
                appendLog("error", "加载失败：" + desc);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view,
                                             android.webkit.ValueCallback<android.net.Uri[]> cb,
                                             android.webkit.WebChromeClient.FileChooserParams params) {
                // 上一次没回调完的，先取消，避免 WebView 一直等导致界面卡住
                if (filePathCallback != null) {
                    try { filePathCallback.onReceiveValue(null); } catch (Throwable ignored) {}
                    filePathCallback = null;
                }
                filePathCallback = cb;
                try {
                    Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    String[] accept = params == null ? null : params.getAcceptTypes();
                    String type = "*/*";
                    if (accept != null && accept.length > 0 && accept[0] != null && !accept[0].isEmpty()) {
                        String a = accept[0].trim();
                        if (a.contains(",")) a = a.split(",")[0].trim();
                        if (a.startsWith(".")) {
                            type = "*/*";
                        } else if (a.contains("/")) {
                            type = a;
                        }
                    }
                    i.setType(type);
                    if (params != null && params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) {
                        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    }
                    startActivityForResult(Intent.createChooser(i, "选择文件"), REQ_PICK_FILE);
                    return true;
                } catch (Throwable t) {
                    filePathCallback = null;
                    toast("这台设备没有可用的文件选择器");
                    return false;
                }
            }

            @Override
            public boolean onConsoleMessage(ConsoleMessage m) {
                String msg = m.message() == null ? "" : m.message();
                if (msg.startsWith("[cosine]")) return true;
                int lv = m.messageLevel() == ConsoleMessage.MessageLevel.ERROR ? 1
                        : (m.messageLevel() == ConsoleMessage.MessageLevel.WARNING ? 2 : 0);
                if (lv != 0) appendLog(lv == 1 ? "error" : "warn", msg + "  (" + m.lineNumber() + ")");
                return true;
            }
        });
        web.setBackgroundColor(Color.TRANSPARENT);

        chipsRow = Ui.row(this);
        chipsRow.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
        chipsRow.setBackgroundColor(0xFFF4F6F9);
        chipsRow.addView(chip(p.entryFile(), "主文件"));
        chipsRow.addView(Ui.space(this, Ui.dp(this, 8), 0));
        chipsRow.addView(chip(p.thirdFile(), "副文件"));
        View spring = new View(this);
        chipsRow.addView(spring, Ui.lp(0, 1, 1));
        TextView guideChip = Ui.action(this, "指引", Ui.ACCENT);
        guideChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showGuide(); }
        });
        chipsRow.addView(stepSpace());
        TextView uploadChip = Ui.action(this, "上传", Ui.ACCENT);
        uploadChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickUpload(); }
        });
        chipsRow.addView(uploadChip);
        chipsRow.addView(stepSpace());
        chipsRow.addView(guideChip);
        root.addView(chipsRow, Ui.lp(-1, -2));
        root.addView(web, Ui.lp(-1, 0, 1));

        FrameLayout holder = new FrameLayout(this);
        holder.addView(root, new FrameLayout.LayoutParams(-1, -1));

        fpsView = Ui.text(this, "", 11, 0xFF10131A, false);
        FrameLayout.LayoutParams fp = Ui.flp(Ui.dp(this, -2), Ui.dp(this, -2),
                android.view.Gravity.TOP | android.view.Gravity.END);
        fp.setMargins(0, Ui.dp(this, 8), Ui.dp(this, 12), 0);
        holder.addView(fpsView, fp);
        startFps();

        // 右下角悬浮按钮：上面是沉浸切换，下面是关闭。任何模式都保留，不会出现退不出去的情况
        LinearLayout fabBox = Ui.column(this);
        fabBox.setGravity(android.view.Gravity.END);

        final TextView fabImm = new TextView(this);
        fabImm.setText("全屏");
        fabImm.setTextSize(11);
        fabImm.setGravity(android.view.Gravity.CENTER);
        fabImm.setTextColor(0xFFFFFFFF);
        fabImm.setBackground(Ui.roundRect(0xCC1E222B, 999, this));
        fabImm.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));

        final TextView fabClose = new TextView(this);
        fabClose.setText("×");
        fabClose.setTextSize(20);
        fabClose.setGravity(android.view.Gravity.CENTER);
        fabClose.setTextColor(0xFFFFFFFF);
        fabClose.setBackground(Ui.circle(0xCC1E222B, this));
        fabClose.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });

        LinearLayout.LayoutParams fabCloseLp = new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42));
        fabCloseLp.topMargin = Ui.dp(this, 8);

        final boolean[] quiet = {false};
        fabImm.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                quiet[0] = !quiet[0];
                chipsRow.setVisibility(quiet[0] ? View.GONE : View.VISIBLE);
                logBar.setVisibility(quiet[0] ? View.GONE : View.VISIBLE);
                fabClose.setVisibility(quiet[0] ? View.GONE : View.VISIBLE);
                fabImm.setAlpha(quiet[0] ? 0.3f : 1f);
                fabImm.setText(quiet[0] ? "全屏" : "全屏");
            }
        });

        fabBox.addView(fabImm);
        fabBox.addView(fabClose, fabCloseLp);
        FrameLayout.LayoutParams flp = Ui.flp(Ui.dp(this, -2), Ui.dp(this, -2),
                android.view.Gravity.BOTTOM | android.view.Gravity.END);
        flp.setMargins(0, 0, Ui.dp(this, 14), Ui.dp(this, 20));
        holder.addView(fabBox, flp);
        logBar = Ui.text(this, "日志", 11, 0xFF10131A, false);
        logBar.setPadding(Ui.dp(this, 10), Ui.dp(this, 5), Ui.dp(this, 10), Ui.dp(this, 5));
        logBar.setBackground(Ui.roundRect(0xE6FFFFFF, 8, this));
        logBar.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleLog(); }
        });
        FrameLayout.LayoutParams lpBar = Ui.flp(Ui.dp(this, -2), Ui.dp(this, -2),
                android.view.Gravity.TOP | android.view.Gravity.START);
        int barTop = p.topBar ? Ui.dp(this, 56) : Ui.dp(this, 8);
        lpBar.setMargins(Ui.dp(this, 12), barTop, 0, 0);
        holder.addView(logBar, lpBar);

        logPanel = new ScrollView(this);
        logPanel.setBackgroundColor(0xF7FFFFFF);
        logText = Ui.text(this, "暂无日志", 10, 0xFF2B3140, false);
        logText.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        logPanel.addView(logText);
        logPanel.setVisibility(View.GONE);
        FrameLayout.LayoutParams lpPanel = Ui.flp(-1, Ui.dp(this, 170), android.view.Gravity.BOTTOM);
        holder.addView(logPanel, lpPanel);

        setContentView(holder);
        enterImmersive();

        wantGuide = getIntent().getBooleanExtra("guide", false);
        String openUrl = getIntent().getStringExtra("url");
        if (openUrl != null && !openUrl.trim().isEmpty()) {
            String u = openUrl.trim();
            if (!u.startsWith("http://") && !u.startsWith("https://") && !u.startsWith("file://")) {
                u = "https://" + u;
            }
            web.loadUrl(u);
        } else {
            loadFile(currentFile);
        }
    }

    private TextView chip(final File f, String label) {
        TextView t = Ui.action(this, label, Ui.ACCENT);
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (f.exists()) { currentFile = f; loadFile(f); }
            }
        });
        return t;
    }

    public class Bridge {
        @JavascriptInterface
        public void toast(String msg) {
            final String m = msg == null ? "" : msg;
            ui.post(new Runnable() {
                @Override public void run() {
                    android.widget.Toast.makeText(PreviewActivity.this, m, android.widget.Toast.LENGTH_SHORT).show();
                }
            });
        }

        @JavascriptInterface
        public void vibrate(int ms) {
            try {
                android.os.Vibrator v = (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE);
                if (v == null) return;
                int d = Math.max(10, Math.min(2000, ms));
                if (Build.VERSION.SDK_INT >= 26) {
                    v.vibrate(android.os.VibrationEffect.createOneShot(d, android.os.VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    v.vibrate(d);
                }
            } catch (Exception ignored) {
            }
        }

        @JavascriptInterface
        public String device() {
            try {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("brand", Build.BRAND);
                o.put("model", Build.MODEL);
                o.put("sdk", Build.VERSION.SDK_INT);
                o.put("release", Build.VERSION.RELEASE);
                o.put("width", getResources().getDisplayMetrics().widthPixels);
                o.put("height", getResources().getDisplayMetrics().heightPixels);
                o.put("density", getResources().getDisplayMetrics().density);
                return o.toString();
            } catch (Exception e) {
                return "{}";
            }
        }

        @JavascriptInterface
        public String readFile(String name) {
            try {
                File f = safeProjectFile(name);
                if (f == null || !f.exists()) return "";
                return Store.readText(f);
            } catch (Exception e) {
                return "";
            }
        }

        @JavascriptInterface
        public boolean writeFile(String name, String content) {
            try {
                File f = safeProjectFile(name);
                if (f == null) return false;
                Store.ensure(f.getParentFile());
                Store.writeText(f, content == null ? "" : content);
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public void saveBase64(String name, String b64) {
            try {
                byte[] d = android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
                askSave(name, d);
            } catch (Throwable t) {
                final String err = String.valueOf(t);
                ui.post(new Runnable() { @Override public void run() { appendLog("error", "解码失败：" + err); } });
            }
        }

        @JavascriptInterface
        public void log(String level, String msg) {
            final String lv = level == null ? "info" : level;
            final String m = msg == null ? "" : msg;
            ui.post(new Runnable() {
                @Override public void run() { appendLog(lv, m); }
            });
        }
    }

    private File safeProjectFile(String name) {
        if (name == null) return null;
        String n = name.trim().replace("\\", "/");
        if (n.isEmpty() || n.startsWith("/") || n.contains("..")) return null;
        try {
            File f = new File(proj.dir, n);
            String root = proj.dir.getCanonicalPath();
            if (!f.getCanonicalPath().startsWith(root)) return null;
            return f;
        } catch (Exception e) {
            return null;
        }
    }

    private void injectHooks() {
        String js = "(function(){if(window.__cosineHooked)return;window.__cosineHooked=true;"
                // 长按不弹系统文字菜单
                + "try{var st=document.createElement('style');"
                + "st.textContent='*{-webkit-user-select:none;-webkit-touch-callout:none;user-select:none}'"
                + "+'a,img{-webkit-user-drag:none}';"
                + "document.head.appendChild(st);}catch(e){}"
                + "document.addEventListener('contextmenu',function(e){e.preventDefault();});"
                + "function send(l,m){try{Cosine.log(l,'[cosine]'+String(m));}catch(e){}}"
                + "window.addEventListener('error',function(e){send('error','脚本错误：'+(e.message||'')+' 行'+(e.lineno||0));});"
                + "window.addEventListener('unhandledrejection',function(e){send('error','Promise 未捕获：'+((e.reason&&e.reason.message)||e.reason));});"
                + "var ce=console.error;console.error=function(){send('error',Array.prototype.slice.call(arguments).join(' '));ce.apply(console,arguments);};"
                + "var cw=console.warn;console.warn=function(){send('warn',Array.prototype.slice.call(arguments).join(' '));cw.apply(console,arguments);};"
                + downloadJs()
                + "send('info','页面已就绪');})();";
        web.evaluateJavascript(js, null);
    }

    private String nameFromCd(String cd, String mime) {
        try {
            if (cd != null && cd.contains("filename=")) {
                String n = cd.substring(cd.indexOf("filename=") + 9).replace("\"", "").trim();
                if (n.contains(";")) n = n.substring(0, n.indexOf(";"));
                if (!n.isEmpty()) return n;
            }
        } catch (Throwable ignored) { }
        return "下载文件" + extOf(mime);
    }

    private String extOf(String mime) {
        String m = mime == null ? "" : mime.toLowerCase();
        if (m.contains("png")) return ".png";
        if (m.contains("jpeg") || m.contains("jpg")) return ".jpg";
        if (m.contains("gif")) return ".gif";
        if (m.contains("webp")) return ".webp";
        if (m.startsWith("audio/")) return ".mp3";
        if (m.startsWith("video/")) return ".mp4";
        if (m.contains("json")) return ".json";
        if (m.contains("html")) return ".html";
        if (m.contains("css")) return ".css";
        if (m.contains("javascript")) return ".js";
        if (m.contains("zip")) return ".zip";
        return ".bin";
    }

    private void askSave(String name, byte[] data) {
        if (data == null) return;
        final String n = (name == null || name.trim().isEmpty()) ? "下载文件.bin" : name.trim();
        final byte[] d = data;
        ui.post(new Runnable() {
            @Override public void run() {
                pendingSaveName = n;
                pendingSaveData = d;
                LinearLayout box = Ui.column(PreviewActivity.this);
                box.addView(Ui.text(PreviewActivity.this, "保存 " + n, 16, Ui.TEXT, true));
                box.addView(Ui.space(PreviewActivity.this, 0, Ui.dp(PreviewActivity.this, 6)));
                box.addView(Ui.text(PreviewActivity.this,
                        "两个选项都不用你确认提示，点哪个就是哪个。", 11, Ui.TEXT3, false));
                box.addView(Ui.space(PreviewActivity.this, 0, Ui.dp(PreviewActivity.this, 14)));

                TextView album = Ui.button(PreviewActivity.this, "保存到本地相册", true);
                box.addView(album, Ui.lp(-1, -2));
                box.addView(Ui.space(PreviewActivity.this, 0, Ui.dp(PreviewActivity.this, 6)));
                box.addView(Ui.text(PreviewActivity.this,
                        "写进手机相册 / 下载目录，退出应用也还在。", 11, Ui.TEXT3, false));
                box.addView(Ui.space(PreviewActivity.this, 0, Ui.dp(PreviewActivity.this, 12)));

                TextView proj = Ui.button(PreviewActivity.this, "保存到工程菜单", false);
                box.addView(proj, Ui.lp(-1, -2));
                box.addView(Ui.space(PreviewActivity.this, 0, Ui.dp(PreviewActivity.this, 6)));
                box.addView(Ui.text(PreviewActivity.this,
                        "不写手机存储，只出现在工程文件列表里；之后长按它才能「下载」。",
                        11, Ui.TEXT3, false));
                box.addView(Ui.space(PreviewActivity.this, 0, Ui.dp(PreviewActivity.this, 14)));

                TextView cancel = Ui.action(PreviewActivity.this, "取消", Ui.TEXT2);
                box.addView(cancel);

                final android.app.Dialog dlg = Ui.sheet(PreviewActivity.this, box);
                cancel.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        pendingSaveName = null;
                        pendingSaveData = null;
                        dlg.dismiss();
                    }
                });
                album.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        dlg.dismiss();
                        saveToGallery(n, d);
                    }
                });
                proj.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        dlg.dismiss();
                        saveToProject(n, d);
                    }
                });
            }
        });
    }

    /** 选项一：写进相册 / 下载目录。 */
    private void saveToGallery(String name, byte[] data) {
        try {
            String mime = mimeOf(name);
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                android.content.ContentValues cv = new android.content.ContentValues();
                cv.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name);
                cv.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime);
                boolean media = mime.startsWith("image/") || mime.startsWith("video/") || mime.startsWith("audio/");
                cv.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH,
                        (media ? "cosine" : android.os.Environment.DIRECTORY_DOWNLOADS + "/cosine"));
                android.net.Uri uri = getContentResolver().insert(
                        media ? android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                                : android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri != null) {
                    java.io.OutputStream out = getContentResolver().openOutputStream(uri);
                    out.write(data);
                    out.close();
                    appendLog("info", "已保存到相册：" + name);
                    return;
                }
            }
            File dst = new File(android.os.Environment.getExternalStoragePublicDirectory(
                    android.os.Environment.DIRECTORY_DOWNLOADS), "cosine/" + name);
            File parent = dst.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            java.io.FileOutputStream out = new java.io.FileOutputStream(dst);
            out.write(data);
            out.close();
            appendLog("info", "已保存：" + dst.getAbsolutePath());
        } catch (Throwable t) {
            appendLog("error", "保存失败：" + t.getMessage());
        }
    }

    /** 选项二：放进工程目录，只出现在工程文件列表里，不写相册。 */
    private void saveToProject(String name, byte[] data) {
        try {
            File dir = proj == null ? null : proj.dir;
            if (dir == null) { appendLog("error", "没有工程目录"); return; }
            File target = Store.uniqueName(dir, name);
            java.io.FileOutputStream out = new java.io.FileOutputStream(target);
            out.write(data);
            out.close();
            appendLog("info", "已放进工程菜单：" + target.getName());
        } catch (Throwable t) {
            appendLog("error", "放进工程失败：" + t.getMessage());
        }
    }

    private String mimeOf(String name) {
        String n = name == null ? "" : name.toLowerCase();
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".gif")) return "image/gif";
        if (n.endsWith(".webp")) return "image/webp";
        if (n.endsWith(".mp4")) return "video/mp4";
        if (n.endsWith(".mp3")) return "audio/mpeg";
        if (n.endsWith(".wav")) return "audio/wav";
        if (n.endsWith(".m4a")) return "audio/mp4";
        if (n.endsWith(".html")) return "text/html";
        if (n.endsWith(".md")) return "text/markdown";
        if (n.endsWith(".txt")) return "text/plain";
        return "application/octet-stream";
    }

    /** 拦截页面里 blob 形式的下载，转成数据后走系统保存框。 */
    private String downloadJs() {
        return cat("\n",
                "document.addEventListener('click',function(ev){",
                "  var a=ev.target;",
                "  while(a&&a.tagName!=='A'){a=a.parentNode;}",
                "  if(!a||!a.href){return;}",
                "  var h=a.href;",
                "  if(h.indexOf('blob:')!==0){return;}",
                "  ev.preventDefault();",
                "  var nm=a.getAttribute('download')||'下载文件';",
                "  try{",
                "    fetch(h).then(function(r){return r.blob();}).then(function(bl){",
                "      var fr=new FileReader();",
                "      fr.onload=function(){",
                "        var s=String(fr.result);",
                "        var i=s.indexOf(',');",
                "        if(i>0){ Cosine.saveBase64(nm, s.substring(i+1)); }",
                "      };",
                "      fr.readAsDataURL(bl);",
                "    }).catch(function(e){ Cosine.log('error','读取下载内容失败：'+e); });",
                "  }catch(e){ Cosine.log('error','拦截下载失败：'+e); }",
                "},true);");
    }

    /** String.join 是 API 26 才有的，安卓 5 上会崩，这里自己拼。 */
    private static String cat(String sep, String... parts) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append(sep);
            sb.append(parts[i]);
        }
        return sb.toString();
    }

    private void appendLog(String level, String msg) {
        if (msg != null && msg.startsWith("[cosine]")) msg = msg.substring(9);
        String tag = "error".equals(level) ? "错误" : ("warn".equals(level) ? "警告" : "信息");
        logs.add(tag + "  " + msg);
        while (logs.size() > 200) logs.remove(0);
        if ("error".equals(level)) {
            logBar.setText("日志 · " + logs.size() + " · 有错误");
            logBar.setTextColor(0xFFD64545);
        } else {
            logBar.setText("日志 · " + logs.size());
        }
        StringBuilder sb = new StringBuilder();
        for (String l : logs) sb.append(l).append("\n");
        logText.setText(sb.toString());
        if ("error".equals(level) && !logOpen) logPanel.setVisibility(View.VISIBLE);
    }

    private void toggleLog() {
        logOpen = !logOpen;
        logPanel.setVisibility(logOpen ? View.VISIBLE : View.GONE);
    }

    private View stepSpace() {
        return Ui.space(this, Ui.dp(this, 8), 0);
    }

    /** 上传：把手机里的图片 / 音频 / 视频 / 文档复制进当前工程，页面能直接引用。 */
    private void pickUpload() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            startActivityForResult(Intent.createChooser(i, "选择要放进工程的文件"), REQ_UPLOAD);
        } catch (Throwable t) {
            toast("这台设备没有可用的文件选择器");
        }
    }

    private void loadFile(File f) {
        // 优先走本机 HTTP：脚本、样式、fetch、localStorage 都按正常网站处理
        try {
            String rel = f.getAbsolutePath().substring(proj.dir.getAbsolutePath().length());
            rel = rel.replace(File.separatorChar, '/');
            srv.url(rel);
            web.loadUrl(srv.url(rel));
            return;
        } catch (Throwable ignored) { }
        String html;
        try {
            html = Store.readText(f);
        } catch (Exception e) {
            html = "<html><body style='background:#0f1115;color:#e0574a;font-family:sans-serif;padding:24px'>"
                    + "预览失败：无法读取文件</body></html>";
        }
        File localLib = new File(proj.dir, "lib");
        if (!localLib.exists()) {
            html = html.replace("src=\"lib/", "src=\"file:///android_asset/lib/")
                    .replace("href=\"lib/", "href=\"file:///android_asset/lib/");
        }
        web.loadDataWithBaseURL(android.net.Uri.fromFile(proj.dir).toString() + "/", html, "text/html", "UTF-8", null);
    }

    private void startFps() {
        lastFpsTime = System.currentTimeMillis();
        Choreographer.getInstance().postFrameCallback(new Choreographer.FrameCallback() {
            @Override public void doFrame(long frameTimeNanos) {
                frames++;
                long now = System.currentTimeMillis();
                if (now - lastFpsTime >= 1000) {
                    int fps = (int) (frames * 1000 / (now - lastFpsTime));
                    frames = 0;
                    lastFpsTime = now;
                    if (fpsView != null) fpsView.setText("FPS " + fps + "  ·  温度 " + readTemp());
                }
                Choreographer.getInstance().postFrameCallback(this);
            }
        });
    }

    private String readTemp() {
        try {
            BufferedReader r = new BufferedReader(new FileReader("/sys/class/thermal/thermal_zone0/temp"));
            String line = r.readLine();
            r.close();
            long m = Long.parseLong(line.trim());
            return (m >= 1000 ? m / 1000 : m) + "°C";
        } catch (Exception e) {
            return "—";
        }
    }

    private int statusBarHeight() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        int h = id > 0 ? getResources().getDimensionPixelSize(id) : Ui.dp(this, 24);
        if (Build.VERSION.SDK_INT >= 30) {
            android.view.WindowInsets ins = getWindow().getDecorView().getRootWindowInsets();
            if (ins != null) {
                android.graphics.Insets i = ins.getInsets(android.view.WindowInsets.Type.statusBars());
                if (i.top > 0) h = i.top;
            }
        }
        return h;
    }

    private int textColorFor(int bg) {
        int r = (bg >> 16) & 0xFF, g = (bg >> 8) & 0xFF, b = bg & 0xFF;
        double lum = 0.299 * r + 0.587 * g + 0.114 * b;
        return lum > 150 ? 0xFF15181F : 0xFFF2F4F8;
    }

    /** 真全屏：系统状态栏、导航栏一起收起，上滑手势临时出现。 */
    private void enterImmersive() {
        try {
            android.view.Window w = getWindow();
            if (Build.VERSION.SDK_INT >= 30) {
                w.setDecorFitsSystemWindows(false);
                android.view.WindowInsetsController c = w.getInsetsController();
                if (c != null) {
                    c.hide(android.view.WindowInsets.Type.statusBars()
                            | android.view.WindowInsets.Type.navigationBars());
                    c.setSystemBarsBehavior(
                            android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                }
            } else {
                w.getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) enterImmersive();
    }

    @Override
    protected void onResume() {
        super.onResume();
        enterImmersive();
    }

    @Override
    protected void onPause() {
        super.onPause();
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_SAVE_FILE) {
            String nm = pendingSaveName;
            byte[] bytes = pendingSaveData;
            pendingSaveName = null;
            pendingSaveData = null;
            if (res != RESULT_OK || data == null || data.getData() == null || bytes == null) {
                appendLog("info", "已取消保存");
                return;
            }
            try {
                java.io.OutputStream os = getContentResolver().openOutputStream(data.getData());
                os.write(bytes);
                os.flush();
                os.close();
                appendLog("info", "已保存 " + (nm == null ? "文件" : nm) + "（" + bytes.length + " 字节）到 " + data.getData());
                toast("已保存");
            } catch (Throwable t) {
                appendLog("error", "写入失败：" + t);
            }
            return;
        }
        if (req == REQ_UPLOAD) {
            if (res != RESULT_OK || data == null) return;
            int ok = 0;
            String last = "";
            java.util.List<android.net.Uri> uris = new java.util.ArrayList<>();
            try {
                if (data.getClipData() != null) {
                    for (int k = 0; k < data.getClipData().getItemCount(); k++) {
                        uris.add(data.getClipData().getItemAt(k).getUri());
                    }
                } else if (data.getData() != null) {
                    uris.add(data.getData());
                }
            } catch (Throwable ignored) { }
            for (android.net.Uri u : uris) {
                try {
                    String name = MediaCore.displayName(this, u);
                    if (name == null || name.trim().isEmpty()) name = "上传文件";
                    name = name.replace("/", "_").replace("\\", "_");
                    File dst = Store.uniqueName(proj.dir, name);
                    java.io.InputStream in = getContentResolver().openInputStream(u);
                    if (in == null) continue;
                    java.io.FileOutputStream os = new java.io.FileOutputStream(dst);
                    byte[] buf = new byte[256 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
                    in.close();
                    os.close();
                    ok++;
                    last = dst.getName();
                } catch (Throwable t) {
                    appendLog("error", "上传失败：" + t);
                }
            }
            if (ok > 0) {
                toast("已放进工程：" + (ok == 1 ? last : ok + " 个文件"));
                try { web.reload(); } catch (Throwable ignored) { }
            } else {
                toast("没有文件被放进工程");
            }
            return;
        }
        if (req != REQ_PICK_FILE) return;
        android.net.Uri[] out = null;
        if (res == RESULT_OK && data != null) {
            try {
                if (data.getClipData() != null) {
                    int n = data.getClipData().getItemCount();
                    out = new android.net.Uri[n];
                    for (int k = 0; k < n; k++) out[k] = data.getClipData().getItemAt(k).getUri();
                } else if (data.getData() != null) {
                    out = new android.net.Uri[]{data.getData()};
                }
            } catch (Throwable ignored) {
            }
        }
        if (filePathCallback != null) {
            filePathCallback.onReceiveValue(out);
            filePathCallback = null;
        }
    }

    @Override
    protected void onDestroy() {
        try { srv.stop(); } catch (Throwable ignored) { }
        super.onDestroy();
        try {
            if (web != null) {
                web.stopLoading();
                web.loadUrl("about:blank");
                web.removeAllViews();
                web.destroy();
                web = null;
            }
        } catch (Throwable ignored) {
        }
        try {
            android.view.Window w = getWindow();
            if (Build.VERSION.SDK_INT >= 30) {
                w.setDecorFitsSystemWindows(true);
                android.view.WindowInsetsController c = w.getInsetsController();
                if (c != null) c.show(android.view.WindowInsets.Type.statusBars()
                        | android.view.WindowInsets.Type.navigationBars());
            } else {
                w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
            }
        } catch (Exception ignored) {
        }
    }

    // ---------------- 新手指引 ----------------

    /** 在页面上画出指引：每个元素一个虚线框 + 说明，点说明就关掉这一条。 */
    private void showGuide() {
        String json = "";
        try {
            if (proj.guideFile().exists()) json = Store.readText(proj.guideFile());
        } catch (Throwable ignored) {
        }
        if (json == null || json.trim().isEmpty()) {
            toast("这个工程还没有新手指引，可以在工程菜单里新建");
            return;
        }
        String lit = org.json.JSONObject.quote(json);
        String accent = String.format("#%06X", 0xFFFFFF & Ui.ACCENT);
        String js = "(function(){try{"
                + "var old=document.getElementById('__cguide');if(old)old.remove();"
                + "var data=JSON.parse(" + lit + ");"
                + "var items=(data&&data.items)||[];"
                + "if(!items.length){return;}"
                + "var wrap=document.createElement('div');"
                + "wrap.id='__cguide';"
                + "wrap.style.cssText='position:fixed;left:0;top:0;right:0;bottom:0;z-index:2147483000;pointer-events:none';"
                + "document.body.appendChild(wrap);"
                + "var pairs=[];var hits=0;"
                + "items.forEach(function(it,i){"
                + "  var el=null;try{el=document.querySelector(it.sel);}catch(e){el=null;}"
                + "  if(!el)return;"
                + "  var r=el.getBoundingClientRect();"
                + "  if(r.width<2&&r.height<2)return;"
                + "  hits++;"
                + "  var box=document.createElement('div');"
                + "  box.style.cssText='position:absolute;border:2px dashed " + accent + ";border-radius:10px;pointer-events:auto;box-sizing:border-box';"
                + "  var tag=document.createElement('div');"
                + "  tag.textContent=(i+1)+'. '+it.title;"
                + "  tag.style.cssText='position:absolute;left:-2px;top:-24px;background:" + accent + ";color:#fff;font-size:12px;padding:2px 8px;border-radius:8px;white-space:nowrap;font-family:sans-serif';"
                + "  var tip=document.createElement('div');"
                + "  tip.textContent=it.text;"
                + "  tip.style.cssText='position:absolute;left:0;top:calc(100% + 6px);max-width:240px;background:#11141a;color:#e8eaf0;font-size:12px;line-height:1.5;padding:8px 10px;border-radius:10px;border:1px solid #3a4152;pointer-events:auto;font-family:sans-serif;box-shadow:0 6px 18px rgba(0,0,0,.35)';"
                + "  var kill=function(e){if(e)e.stopPropagation();box.remove();};"
                + "  tag.onclick=kill;tip.onclick=kill;"
                + "  box.appendChild(tag);box.appendChild(tip);"
                + "  wrap.appendChild(box);"
                + "  pairs.push([el,box]);"
                + "});"
                + "function place(){for(var k=0;k<pairs.length;k++){var r=pairs[k][0].getBoundingClientRect();var b=pairs[k][1];"
                + "b.style.left=(r.left-4)+'px';b.style.top=(r.top-4)+'px';b.style.width=(r.width+8)+'px';b.style.height=(r.height+8)+'px';}}"
                + "place();window.addEventListener('scroll',place,true);window.addEventListener('resize',place);"
                + "if(hits===0){wrap.remove();}"
                + "}catch(e){}})();";
        web.evaluateJavascript(js, null);
    }

    private void toast(String s) {
        android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show();
    }
}
