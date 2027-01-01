package top.cosine.editor;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.view.KeyEvent;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;

/**
 * Cosine 安装包：十四个版本集中下载 + 智能切换 + 隐私空间。
 * 下载走系统 DownloadManager（天然支持断点续传与断网自动续期），
 * 页面每 400ms 轮询一次进度，画粒子进度条。
 */

    /** 「保存到手机」时一起写出去的链接清单，纯文本，谁都能看。 */
public class SetupActivity extends Activity {

    private WebView web;
    private static final String LINKS =
            "cosine 下载链接清单\n"
          + "版本 1.51.0 / versionCode 71 / 2026-12-29\n"
          + "作者 谢勇（xy）　仓库 github.com/1118xy/cosine\n"
          + "下载页 1118xy.github.io/cosine/pc/\n\n"
          + "—— 十四个版本（包名 → 链接）——\n"
          + "安卓版（原始版）  top.cosine.editor         https://aka.doubaocdn.com/s/W7PlMpVQPn\n"
          + "优化版            top.cosine.editor.opt    https://aka.doubaocdn.com/s/ZQvm3MD6Up\n"
          + "高难版            top.cosine.editor.hard   https://aka.doubaocdn.com/s/Qju63yVlZ9\n"
          + "WIFI 版           top.cosine.editor.wifi   https://aka.doubaocdn.com/s/BFRiFZnZTz\n"
          + "全面版            top.cosine.editor.full   https://aka.doubaocdn.com/s/sdt0VfEtnR\n"
          + "专业版            top.cosine.editor.pro    https://aka.doubaocdn.com/s/q9g67ED0ev\n"
          + "商店精简版        top.cosine.editor.store  https://aka.doubaocdn.com/s/Ra5XzBRrbK\n"
          + "增强版            top.cosine.editor.plus   https://aka.doubaocdn.com/s/SjaqRNBpY0\n"
          + "安全中心版        top.cosine.editor.sec    https://aka.doubaocdn.com/s/5U6XnyWXVO\n"
          + "团队版            top.cosine.editor.team   https://aka.doubaocdn.com/s/ZLqrmx6JV7\n"
          + "多样式版          top.cosine.editor.style  https://aka.doubaocdn.com/s/YgN5UVmYAf\n"
          + "64位笔记本电脑    top.cosine.editor.laptop https://aka.doubaocdn.com/s/cE7MIPST6f\n"
          + "32位智能电脑      top.cosine.editor.smart  https://aka.doubaocdn.com/s/ZyUKUO1DSv\n"
          + "建模工具版        top.cosine.editor.model  https://aka.doubaocdn.com/s/NQgtkzBPUr\n\n"
          + "—— 资源 ——\n"
          + "本安装包            top.cosine.setup          https://aka.doubaocdn.com/s/NvQV3m7nBh\n"
          + "完整包 ZIP          https://aka.doubaocdn.com/s/cFE0pHStAk\n"
          + "安装包合集 ZIP      https://aka.doubaocdn.com/s/efTvU3oKIe\n"
          + "系统包              https://aka.doubaocdn.com/s/XlMW34xDf0\n"
          + "电脑包              https://aka.doubaocdn.com/s/2spYfriB5L\n"
          + "引擎包              https://aka.doubaocdn.com/s/VvdDP4LiSk\n";

    private static final String VERS =
            "cosine 十四个版本对照表\n"
          + "包名旁边就是 APK 名字，别下错版本。\n\n"
          + "1  cosine-1.51.0-normal.apk   top.cosine.editor        全功能，默认推荐\n"
          + "2  cosine-1.51.0-opt.apk      top.cosine.editor.opt    只留编辑/预览/打包\n"
          + "3  cosine-1.51.0-hard.apk     top.cosine.editor.hard   语音圆钮/ADB/无障碍\n"
          + "4  cosine-1.51.0-wifi.apk     top.cosine.editor.wifi   编程 + 网络蓝牙\n"
          + "5  cosine-1.51.0-full.apk     top.cosine.editor.full   一个包装七版\n"
          + "6  cosine-1.51.0-pro.apk      top.cosine.editor.pro    密码箱/引擎/终端全开\n"
          + "7  cosine-1.51.0-store.apk    top.cosine.editor.store  低风险上架版\n"
          + "8  cosine-1.51.0-enh.apk      top.cosine.editor.plus   原七版 + 四中心\n"
          + "9  cosine-1.51.0-sec.apk      top.cosine.editor.sec    开屏安全中心\n"
          + "10 cosine-1.51.0-team.apk     top.cosine.editor.team   开屏团队中心\n"
          + "11 cosine-1.51.0-style.apk    top.cosine.editor.style  六种屏幕形态\n"
          + "12 cosine-1.51.0-laptop.apk   top.cosine.editor.laptop 64 位笔记本形态\n"
          + "13 cosine-1.51.0-smart.apk    top.cosine.editor.smart  32 位智能电脑形态\n"
          + "14 cosine-1.51.0-model.apk    top.cosine.editor.model  建模工具\n"
          + "15 cosine-1.51.0-setup.apk    top.cosine.setup         就是本安装包\n";

    private final Map<Long, String> names = new HashMap<>();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        // 老机器 / WebView 坏掉 / 内存不足：任何一步出错都要给出能点的界面，绝不白屏闪退
        try {
            Ui.loadAccent(this);
            FrameLayout root = new FrameLayout(this);
            root.setBackgroundColor(0xFF0B1017);
            web = new WebView(this);
            WebSettings s = web.getSettings();
            s.setJavaScriptEnabled(true);
            s.setDomStorageEnabled(true);
            s.setAllowFileAccess(true);
            s.setAllowFileAccessFromFileURLs(true);
            s.setAllowUniversalAccessFromFileURLs(true);
            // 安卓 5/6 上关掉省内存模式，避免页面被系统回收后一片白
            try { if (Build.VERSION.SDK_INT >= 26) s.setSafeBrowsingEnabled(false); } catch (Throwable ignored) { }
            try { s.setMediaPlaybackRequiresUserGesture(true); } catch (Throwable ignored) { }
            web.setBackgroundColor(0xFF0B1017);
            web.addJavascriptInterface(new Bridge(), "CosSet");
            web.setWebViewClient(new WebViewClient());
            web.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            web.loadUrl("file:///android_asset/setup.html");
            root.addView(web, new FrameLayout.LayoutParams(-1, -1));
            setContentView(root);
        } catch (Throwable t) {
            showFallback(t);
        }
    }

    /** 页面起不来时的兜底页：能看、能点、能重试，带版本与机型，方便排查。 */
    private void showFallback(Throwable t) {
        try {
            android.widget.ScrollView sc = new android.widget.ScrollView(this);
            android.widget.LinearLayout box = new android.widget.LinearLayout(this);
            box.setOrientation(android.widget.LinearLayout.VERTICAL);
            box.setBackgroundColor(0xFF0B1017);
            int pad = (int) (getResources().getDisplayMetrics().density * 18);
            box.setPadding(pad, pad, pad, pad);

            android.widget.TextView h = new android.widget.TextView(this);
            h.setText("Cosine 没能打开页面");
            h.setTextColor(0xFFFFFFFF);
            h.setTextSize(20);
            h.setTypeface(null, android.graphics.Typeface.BOLD);
            box.addView(h);

            android.widget.TextView d = new android.widget.TextView(this);
            d.setText("原因：" + (t == null ? "未知" : (t.getClass().getSimpleName() + " " + t.getMessage()))
                    + "\n机型：Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\n"
                    + "版本：" + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")\n\n"
                    + "这个页面只是外壳，下载入口仍然可用；也可以直接重试一次。");
            d.setTextColor(0xFFB8C4D6);
            d.setTextSize(13);
            d.setPadding(0, pad / 2, 0, pad / 2);
            box.addView(d);

            android.widget.Button again = new android.widget.Button(this);
            again.setText("再试一次");
            again.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { recreate(); }
            });
            box.addView(again);

            android.widget.Button web = new android.widget.Button(this);
            web.setText("用浏览器打开发布页");
            web.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW,
                                Uri.parse("https://1118xy.github.io/cosine/pc/")));
                    } catch (Throwable ignored) { }
                }
            });
            box.addView(web);

            sc.addView(box);
            setContentView(sc);
        } catch (Throwable ignored) { }
    }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        if (k == KeyEvent.KEYCODE_BACK && web != null && web.canGoBack()) { web.goBack(); return true; }
        return super.onKeyDown(k, e);
    }

    /** 页面能调到的本机能力，全部只做本机能做的事，不联网上报。 */
    class Bridge {

        /** 四个文件：把安装包里内置的文档 / 历史版本网页存到 Download。 */
        @JavascriptInterface public String saveFile(String key) {
            try {
                String a = null, name = null;
                if ("doc".equals(key)) { a = "docs/20-工具箱玩法.md"; name = "工具箱玩法.md"; }
                else if ("usage".equals(key)) { a = "docs/24-使用说明-1.52.3.md"; name = "使用说明-1.52.3.md"; }
                else if ("update".equals(key)) { a = "docs/25-1.52.3更新说明.md"; name = "1.52.3更新说明.md"; }
                else if ("hist".equals(key)) { a = "history.html"; name = "历史版本.html"; }
                else if ("json".equals(key)) { a = "versions.json"; name = "versions.json"; }
                if (a == null) return "fail";
                java.io.File dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                if (!dl.exists()) dl.mkdirs();
                java.io.File out = new java.io.File(dl, name);
                InputStream in = getAssets().open(a);
                FileOutputStream fo = new FileOutputStream(out);
                byte[] b = new byte[8192];
                int n;
                while ((n = in.read(b)) > 0) fo.write(b, 0, n);
                fo.close(); in.close();
                return "ok|" + out.getAbsolutePath();
            } catch (Throwable t) { return "fail|" + t; }
        }

        @JavascriptInterface public String download(String url, String name) {
            try {
                DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
                DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
                r.setTitle(name);
                r.setDescription("cosine 安装包 · 断点续传");
                r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE);
                r.setAllowedOverMetered(true);
                r.setAllowedOverRoaming(true);
                r.setDestinationInExternalFilesDir(SetupActivity.this,
                        Environment.DIRECTORY_DOWNLOADS, name);
                long id = dm.enqueue(r);
                names.put(id, name);
                return String.valueOf(id);
            } catch (Throwable t) {
                return "-1";
            }
        }

        /** 返回 "百分比|状态"，状态 done / running / fail */
        @JavascriptInterface public String progress(String id) {
            try {
                long n = Long.parseLong(id);
                if (n < 0) return "0|fail";
                DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
                Cursor c = dm.query(new DownloadManager.Query().setFilterById(n));
                if (c == null) return "0|fail";
                int pct = 0, st = 1;
                long done = 0, all = 0;
                if (c.moveToFirst()) {
                    st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                    done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                    all = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                }
                c.close();
                if (all > 0) pct = (int) (done * 100 / all);
                if (st == DownloadManager.STATUS_SUCCESSFUL) return "100|done";
                if (st == DownloadManager.STATUS_FAILED) return pct + "|fail";
                return pct + "|running";
            } catch (Throwable t) {
                return "0|fail";
            }
        }

        /** 下完直接弹安装 */
        @JavascriptInterface public void install(String id) {
            try {
                long n = Long.parseLong(id);
                DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
                Uri u = dm.getUriForDownloadedFile(n);
                if (u == null) return;
                Intent i = new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(u, "application/vnd.android.package-archive");
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Throwable ignored) { }
        }

        /** 开屏「进入编辑器」：全面版优先，没装就按 原始版 → 增强版 → 专业版 顺序找，都没有返回 ok=0 */
        @JavascriptInterface public String launchEditor() {
            String[] order = {"top.cosine.editor.full", "top.cosine.editor", "top.cosine.editor.plus",
                    "top.cosine.editor.pro", "top.cosine.editor.opt", "top.cosine.editor.hard",
                    "top.cosine.editor.store", "top.cosine.editor.wifi",
                    "top.cosine.editor.sec", "top.cosine.editor.team", "top.cosine.editor.style",
                    "top.cosine.editor.laptop", "top.cosine.editor.smart", "top.cosine.editor.model"};
            for (String p : order) {
                try {
                    Intent i = getPackageManager().getLaunchIntentForPackage(p);
                    if (i != null) {
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(i);
                        JSONObject o = new JSONObject();
                        o.put("ok", 1);
                        o.put("pkg", p);
                        return o.toString();
                    }
                } catch (Throwable ignored) { }
            }
            return "{\"ok\":0}";
        }

        /** 本机已装了哪些 cosine 版本：{"包名":true} */
        @JavascriptInterface public String installedList() {
            String[] pk = {"top.cosine.editor", "top.cosine.editor.opt", "top.cosine.editor.hard",
                    "top.cosine.editor.wifi", "top.cosine.editor.full", "top.cosine.editor.pro",
                    "top.cosine.editor.store", "top.cosine.editor.plus", "top.cosine.editor.sec",
                    "top.cosine.editor.team", "top.cosine.editor.style", "top.cosine.editor.laptop",
                    "top.cosine.editor.smart", "top.cosine.editor.model"};
            JSONObject o = new JSONObject();
            for (String p : pk) {
                try {
                    if (getPackageManager().getLaunchIntentForPackage(p) != null) o.put(p, true);
                } catch (Throwable ignored) { }
            }
            return o.toString();
        }

        @JavascriptInterface public void launch(String pkg) {
            try {
                Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
                if (i != null) startActivity(i);
            } catch (Throwable ignored) { }
        }

        // —— 隐私空间：密码只做哈希存本机 ——
        private SharedPreferences sp() { return getSharedPreferences("cosine", MODE_PRIVATE); }

        @JavascriptInterface public boolean hasPrivacy() {
            return sp().getString("installer_pw", "") != null
                    && sp().getString("installer_pw", "").length() > 0;
        }

        @JavascriptInterface public void setPrivacy(String pw) {
            sp().edit().putString("installer_pw", sha(pw)).apply();
        }

        @JavascriptInterface public boolean checkPrivacy(String pw) {
            return sha(pw).equals(sp().getString("installer_pw", ""));
        }

        @JavascriptInterface public void openVault() {
            try {
                Intent i = new Intent(SetupActivity.this, VaultBoxActivity.class);
                i.putExtra("from_installer", true);
                startActivity(i);
            } catch (Throwable ignored) { }
        }


        /* ================= 1.51.0：资料库与「保存到手机」 ================= */

        /** 包里带的文档清单：[{n:文件名,s:字节}] */
        @JavascriptInterface public String docs() {
            try {
                org.json.JSONArray a = new org.json.JSONArray();
                String[] list = getAssets().list("docs");
                if (list != null) {
                    java.util.Arrays.sort(list);
                    for (String n : list) {
                        org.json.JSONObject o = new org.json.JSONObject();
                        o.put("n", n);
                        o.put("s", assetSize("docs/" + n));
                        a.put(o);
                    }
                }
                return a.toString();
            } catch (Throwable t) {
                return "[]";
            }
        }

        private int assetSize(String path) {
            try {
                java.io.InputStream in = getAssets().open(path);
                int n = in.available();
                in.close();
                return n;
            } catch (Throwable t) { return 0; }
        }

        /** 直接在安装包里读文档正文，不用先下载 */
        @JavascriptInterface public String readDoc(String name) {
            try {
                java.io.InputStream in = getAssets().open("docs/" + name);
                byte[] buf = new byte[(int) Math.max(1024, in.available())];
                int len = 0, r;
                while ((r = in.read(buf, len, buf.length - len)) > 0) {
                    len += r;
                    if (len == buf.length) {
                        byte[] nb = new byte[buf.length * 2];
                        System.arraycopy(buf, 0, nb, 0, len);
                        buf = nb;
                    }
                }
                in.close();
                return new String(buf, 0, len, "UTF-8");
            } catch (Throwable t) {
                return "读不到这份文档：" + t;
            }
        }

        /** 要保存的文件清单（csv），返回保存结果 JSON */
        @JavascriptInterface public String saveDocs(String csv) {
            String[] want = (csv == null || csv.length() == 0) ? new String[0] : csv.split("\n");
            int ok = 0, fail = 0;
            String where = "";
            StringBuilder errs = new StringBuilder();
            // 1) 先写应用外部目录（一定有，文件管理器能看到 Android/data/.../files/Cosine资料库）
            File appDir = new File(getExternalFilesDir(null), "Cosine资料库");
            if (!appDir.exists()) appDir.mkdirs();
            for (String n : want) {
                if (n == null || n.trim().length() == 0) continue;
                try {
                    byte[] data = readDoc(n).getBytes("UTF-8");
                    writeFile(new File(appDir, n), data);
                    ok++;
                } catch (Throwable t) { fail++; }
            }
            // 2) 再往「下载/Cosine资料库」写一份，图库和文件管理里直接能看见
            String pub = savePublic(appDir, want, errs);
            if (pub != null && pub.length() > 0) where = pub;
            // 3) 附带两份 txt：链接清单 + 版本对照
            try {
                writeFile(new File(appDir, "下载链接清单.txt"), LINKS.getBytes("UTF-8"));
                writePublicText("下载链接清单.txt", LINKS);
                writeFile(new File(appDir, "版本对照表.txt"), VERS.getBytes("UTF-8"));
                writePublicText("版本对照表.txt", VERS);
            } catch (Throwable ignored) { }
            try {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("ok", ok);
                o.put("fail", fail);
                o.put("dir", where.length() > 0 ? where : (appDir.getAbsolutePath()));
                o.put("app", appDir.getAbsolutePath());
                o.put("err", errs.toString());
                return o.toString();
            } catch (Throwable t) {
                return "{\"ok\":0,\"fail\":" + fail + "}";
            }
        }

        private void writeFile(File f, byte[] d) throws Exception {
            File p = f.getParentFile();
            if (p != null && !p.exists()) p.mkdirs();
            java.io.FileOutputStream fo = new java.io.FileOutputStream(f);
            fo.write(d);
            fo.flush();
            fo.close();
        }

        /** 往公共「下载」目录写；安卓 10 起走 MediaStore，不用权限也能落盘。 */
        private String savePublic(File src, String[] want, StringBuilder errs) {
            if (Build.VERSION.SDK_INT >= 29) {
                int ok = 0;
                for (String n : want) {
                    if (n == null || n.trim().length() == 0) continue;
                    try {
                        byte[] data = readDoc(n).getBytes("UTF-8");
                        android.content.ContentValues cv = new android.content.ContentValues();
                        cv.put(android.provider.MediaStore.Downloads.DISPLAY_NAME, n);
                        cv.put(android.provider.MediaStore.Downloads.MIME_TYPE, "text/markdown");
                        cv.put(android.provider.MediaStore.Downloads.RELATIVE_PATH, "Download/Cosine资料库");
                        Uri u = getContentResolver().insert(
                                android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                        if (u == null) continue;
                        java.io.OutputStream os = getContentResolver().openOutputStream(u);
                        os.write(data);
                        os.flush();
                        os.close();
                        ok++;
                    } catch (Throwable t) { errs.append(n).append(":").append(t.getMessage()).append(";"); }
                }
                return ok > 0 ? "内部存储/Download/Cosine资料库" : "";
            }
            try {
                File d = new File(Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOWNLOADS), "Cosine资料库");
                if (!d.exists()) d.mkdirs();
                for (String n : want) {
                    if (n == null || n.trim().length() == 0) continue;
                    writeFile(new File(d, n), readDoc(n).getBytes("UTF-8"));
                }
                return "内部存储/Download/Cosine资料库";
            } catch (Throwable t) {
                errs.append(t.getMessage());
                return "";
            }
        }

        private void writePublicText(String name, String text) {
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    android.content.ContentValues cv = new android.content.ContentValues();
                    cv.put(android.provider.MediaStore.Downloads.DISPLAY_NAME, name);
                    cv.put(android.provider.MediaStore.Downloads.MIME_TYPE, "text/plain");
                    cv.put(android.provider.MediaStore.Downloads.RELATIVE_PATH, "Download/Cosine资料库");
                    Uri u = getContentResolver().insert(
                            android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                    if (u != null) {
                        java.io.OutputStream os = getContentResolver().openOutputStream(u);
                        os.write(text.getBytes("UTF-8"));
                        os.flush();
                        os.close();
                    }
                } else {
                    File d = new File(Environment.getExternalStoragePublicDirectory(
                            Environment.DIRECTORY_DOWNLOADS), "Cosine资料库");
                    if (!d.exists()) d.mkdirs();
                    writeFile(new File(d, name), text.getBytes("UTF-8"));
                }
            } catch (Throwable ignored) { }
        }

        /** 手机里这份资料库现在有什么 */
        @JavascriptInterface public String savedList() {
            try {
                File appDir = new File(getExternalFilesDir(null), "Cosine资料库");
                File[] fs = appDir.listFiles();
                org.json.JSONArray a = new org.json.JSONArray();
                if (fs != null) {
                    java.util.Arrays.sort(fs);
                    for (File f : fs) {
                        org.json.JSONObject o = new org.json.JSONObject();
                        o.put("n", f.getName());
                        o.put("s", f.length());
                        a.put(o);
                    }
                }
                return a.toString();
            } catch (Throwable t) { return "[]"; }
        }

        @JavascriptInterface public String savePath() {
            File appDir = new File(getExternalFilesDir(null), "Cosine资料库");
            return appDir.getAbsolutePath();
        }

        @JavascriptInterface public String ver() {
            return BuildConfig.VERSION_NAME + " · versionCode " + BuildConfig.VERSION_CODE;
        }

        // ===== 1.53.0：一个包里塞的全套资料，页面直接调 =====

        /** 本应用的包名，页面用来判断「哪个版本就是我自己」 */
        @JavascriptInterface public String myPkg() { return getPackageName(); }

        /** 内置的 14 个版本 + 压缩包清单（assets/apk/list.json 原文） */
        @JavascriptInterface public String assetList() {
            try {
                java.io.InputStream in = getAssets().open("apk/list.json");
                java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
                byte[] b = new byte[8192]; int n;
                while ((n = in.read(b)) > 0) o.write(b, 0, n);
                in.close();
                return o.toString("UTF-8");
            } catch (Throwable t) { return "{}"; }
        }

        /** 装包里自带的 APK：从 assets/apk 拷到缓存再弹系统安装器 */
        @JavascriptInterface public String installAsset(String name) {
            try {
                java.io.File dir = new java.io.File(getCacheDir(), "apk");
                dir.mkdirs();
                java.io.File f = new java.io.File(dir, name);
                if (!f.exists() || f.length() == 0) {
                    java.io.InputStream in = getAssets().open("apk/" + name);
                    java.io.FileOutputStream out = new java.io.FileOutputStream(f);
                    byte[] b = new byte[65536]; int n;
                    while ((n = in.read(b)) > 0) out.write(b, 0, n);
                    in.close(); out.close();
                }
                Opener.install(SetupActivity.this, f);
                return "ok|" + f.length();
            } catch (Throwable t) { return "fail|" + t.getMessage(); }
        }

        /** 解压包内的 zip：assets/pack/xxx.zip → Download/Cosine解压/xxx/ */
        @JavascriptInterface public String unzipAsset(String name) {
            try {
                java.io.File outDir = new java.io.File(
                        android.os.Environment.getExternalStoragePublicDirectory(
                                android.os.Environment.DIRECTORY_DOWNLOADS),
                        "Cosine解压/" + name.replace(".zip", ""));
                outDir.mkdirs();
                java.util.zip.ZipInputStream zin = new java.util.zip.ZipInputStream(
                        new java.io.BufferedInputStream(getAssets().open("pack/" + name), 65536));
                java.util.zip.ZipEntry e; int cnt = 0; long total = 0;
                while ((e = zin.getNextEntry()) != null) {
                    java.io.File f = new java.io.File(outDir, e.getName());
                    if (!f.getCanonicalPath().startsWith(outDir.getCanonicalPath())) continue;
                    if (e.isDirectory()) { f.mkdirs(); continue; }
                    f.getParentFile().mkdirs();
                    java.io.FileOutputStream o = new java.io.FileOutputStream(f);
                    byte[] b = new byte[65536]; int n;
                    while ((n = zin.read(b)) > 0) { o.write(b, 0, n); total += n; }
                    o.close(); cnt++;
                }
                zin.close();
                return "ok|" + cnt + "|" + total + "|" + outDir.getAbsolutePath();
            } catch (Throwable t) { return "fail|" + t.getMessage(); }
        }

        /** 包内压缩包清单 */
        @JavascriptInterface public String packList() {
            try {
                String[] a = getAssets().list("pack");
                StringBuilder sb = new StringBuilder("[");
                for (int i = 0; i < a.length; i++) {
                    if (i > 0) sb.append(',');
                    sb.append("\"").append(a[i]).append("\"");
                }
                return sb.append("]").toString();
            } catch (Throwable t) { return "[]"; }
        }

        /** 截当前页面存到 Download，返回文件名 */
        @JavascriptInterface public String shot() {
            try {
                if (web == null) return "fail|null";
                int w = web.getWidth(), h = web.getHeight();
                if (w <= 0 || h <= 0) return "fail|size";
                android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(w, h,
                        android.graphics.Bitmap.Config.ARGB_8888);
                web.draw(new android.graphics.Canvas(bm));
                java.io.File dir = new java.io.File(
                        android.os.Environment.getExternalStoragePublicDirectory(
                                android.os.Environment.DIRECTORY_DOWNLOADS), "Cosine截图");
                dir.mkdirs();
                String nm = "cosine-" + new java.text.SimpleDateFormat("MMdd-HHmmss",
                        java.util.Locale.CHINA).format(new java.util.Date()) + ".png";
                java.io.File f = new java.io.File(dir, nm);
                java.io.FileOutputStream o = new java.io.FileOutputStream(f);
                bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o);
                o.close(); bm.recycle();
                return "ok|" + f.getAbsolutePath();
            } catch (Throwable t) { return "fail|" + t.getMessage(); }
        }

        /** 开拦广告设置页（系统 VPN 授权后才拦，只在本机） */
        @JavascriptInterface public void openAdBlock() {
            try { startActivity(new Intent(SetupActivity.this, AdBlockActivity.class)); }
            catch (Throwable ignored) { }
        }

        /** 缓存占用（MB，两位小数） */
        @JavascriptInterface public String cacheInfo() {
            double mb = 0;
            try {
                mb += sizeOf(getCacheDir());
                java.io.File ext = getExternalCacheDir();
                if (ext != null) mb += sizeOf(ext);
            } catch (Throwable ignored) { }
            return String.format(java.util.Locale.CHINA, "%.2f", mb / 1048576.0);
        }

        private long sizeOf(java.io.File f) {
            if (f == null || !f.exists()) return 0;
            if (f.isFile()) return f.length();
            long s = 0;
            java.io.File[] a = f.listFiles();
            if (a != null) for (java.io.File x : a) s += sizeOf(x);
            return s;
        }

        /** 清缓存：缓存目录 + 页面缓存都清掉 */
        @JavascriptInterface public String clearCache() {
            try {
                deleteIn(getCacheDir());
                java.io.File ext = getExternalCacheDir();
                if (ext != null) deleteIn(ext);
                if (web != null) { web.clearCache(true); web.clearHistory(); }
                return "ok";
            } catch (Throwable t) { return "fail|" + t.getMessage(); }
        }

        private void deleteIn(java.io.File dir) {
            if (dir == null || !dir.exists()) return;
            java.io.File[] a = dir.listFiles();
            if (a == null) return;
            for (java.io.File f : a) {
                if (f.isDirectory()) deleteIn(f);
                f.delete();
            }
        }

        private String sha(String s) {
            try {
                MessageDigest m = MessageDigest.getInstance("SHA-256");
                byte[] d = m.digest(("cos_inst_" + s).getBytes("UTF-8"));
                StringBuilder sb = new StringBuilder();
                for (byte x : d) sb.append(String.format("%02x", x));
                return sb.toString();
            } catch (Throwable t) { return s; }
        }
    }
}
