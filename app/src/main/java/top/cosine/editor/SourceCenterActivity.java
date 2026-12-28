package top.cosine.editor;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * 官方源码（完整包）入口。
 *
 * 这里**不内置**完整包——它 300 多 MB，塞进安装包没意义。
 * 这里只放一个入口：点「下载并解压」，就去 GitHub 上拿最新一版发布里的
 * package-lite.zip，存到工程目录旁边的「官方源码」文件夹里，然后当场解开。
 *
 * 解压走自己写的 ZipCrypto（包是 zip -P 1689 打的），密码不用你输。
 */
public class SourceCenterActivity extends Activity {

    private static final String PWD = "1689";
    private static final String API = "https://api.github.com/repos/1118xy/cosine/releases/latest";

    private LinearLayout page;
    private ProgressBar bar;
    private TextView tip, sub;
    private final Handler h = new Handler(Looper.getMainLooper());
    private volatile boolean busy = false;
    private volatile boolean cancel = false;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);
        page = Ui.column(this);
        page.setPadding(Ui.dp(this, 18), Ui.dp(this, 20), Ui.dp(this, 18), Ui.dp(this, 24));
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(page);
        setContentView(sv);
        render();
    }

    private File outDir() {
        return new File(Store.root(), "官方源码");
    }

    private void render() {
        page.removeAllViews();
        LinearLayout head = Ui.row(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = Ui.text(this, "‹", 26, Ui.TEXT, false);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        head.addView(back);
        head.addView(Ui.title(this, "官方源码"), Ui.lp(0, -2, 1));
        page.addView(head);
        page.addView(Ui.text(this,
                "安装包里不带完整包（约 326MB，太大）。这里只放入口：点了才去下载，下完直接解到工程目录旁。",
                11, Ui.TEXT3, false));
        page.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        page.addView(Ui.text(this, "保存到：" + outDir().getAbsolutePath(), 11, Ui.TEXT2, false));
        File[] fs = outDir().listFiles();
        page.addView(Ui.text(this, fs == null || fs.length == 0 ? "现在还是空的" : "已经有 " + fs.length + " 项",
                11, Ui.TEXT3, false));

        page.addView(Ui.space(this, 0, Ui.dp(this, 14)));
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        page.addView(bar, Ui.lp(-1, -2));
        tip = Ui.text(this, "还没开始", 12, Ui.TEXT2, false);
        tip.setPadding(0, Ui.dp(this, 6), 0, 0);
        page.addView(tip);
        sub = Ui.text(this, "", 11, Ui.TEXT3, false);
        sub.setPadding(0, Ui.dp(this, 4), 0, 0);
        page.addView(sub);

        page.addView(Ui.space(this, 0, Ui.dp(this, 16)));
        final TextView go = Ui.button(this, "下载并解压", true);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (busy) { cancel = true; return; }
                run(go);
            }
        });
        page.addView(go, Ui.lp(-1, -2));
        page.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        page.addView(Ui.text(this,
                "要联网（走 GitHub，国内可能慢）。压缩包密码是 1689，这里自动用，不用你输。\n"
                        + "解出来的东西在手机存储里，可以用文件管理器直接看；不想要了就把「官方源码」整个删掉。",
                11, Ui.TEXT3, false));
    }

    private void run(final TextView go) {
        busy = true;
        cancel = false;
        go.setText("取消");
        bar.setProgress(0);
        tip.setText("找最新发布的包…");
        new Thread(new Runnable() {
            @Override public void run() {
                File tmp = new File(getCacheDir(), "source.zip");
                try {
                    String url = pickAsset();
                    if (url == null) throw new Exception("这个发布里没找到 package-lite.zip");
                    download(url, tmp);
                    h.post(new Runnable() {
                        @Override public void run() { tip.setText("下载完了，正在解密解压…"); }
                    });
                    if (cancel) throw new Exception("取消了");
                    File out = outDir();
                    int n = ZipCrypto.unzip(tmp, PWD, out);
                    final int cnt = n;
                    h.post(new Runnable() {
                        @Override public void run() {
                            busy = false;
                            go.setText("再下一遍");
                            bar.setProgress(1000);
                            tip.setText("解开了 " + cnt + " 个文件");
                            sub.setText("在 " + outDir().getAbsolutePath());
                            Ui.toast(SourceCenterActivity.this, "解压完成");
                            // 装完就能立刻打开：直接弹出目录浏览器，定位到解出来的位置
                            new android.app.AlertDialog.Builder(SourceCenterActivity.this)
                                    .setTitle("官方资源包已就绪")
                                    .setMessage("解出 " + cnt + " 个文件，存在：\n" + outDir().getAbsolutePath())
                                    .setPositiveButton("立即打开", new android.content.DialogInterface.OnClickListener() {
                                        @Override public void onClick(android.content.DialogInterface d, int w) {
                                            FolderBrowser.open(SourceCenterActivity.this,
                                                    outDir().getAbsolutePath(), new FolderBrowser.OnPick() {
                                                        @Override public void onPick(String path) { }
                                                    });
                                        }
                                    })
                                    .setNegativeButton("以后再说", null)
                                    .show();
                        }
                    });
                } catch (final Exception e) {
                    h.post(new Runnable() {
                        @Override public void run() {
                            busy = false;
                            go.setText("重试");
                            tip.setText("没成：" + e.getMessage());
                        }
                    });
                } finally {
                    try { tmp.delete(); } catch (Throwable ignored) { }
                }
            }
        }).start();
    }

    /** 从最新 release 里挑 lite 包；挑不到就用第一个 zip。 */
    private String pickAsset() throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(API).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("Accept", "application/vnd.github+json");
        InputStream in = new BufferedInputStream(c.getInputStream());
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int r;
        while ((r = in.read(buf)) > 0) bo.write(buf, 0, r);
        in.close();
        JSONObject o = new JSONObject(new String(bo.toByteArray(), "UTF-8"));
        JSONArray arr = o.optJSONArray("assets");
        if (arr == null) return null;
        String first = null;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject a = arr.getJSONObject(i);
            String name = a.optString("name", "");
            String url = a.optString("browser_download_url", "");
            if (name.endsWith(".zip") && first == null) first = url;
            if (name.endsWith("package-lite.zip")) return url;
        }
        return first;
    }

    private void download(String url, File out) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(true);
        c.connect();
        final long total = c.getContentLength();
        InputStream in = new BufferedInputStream(c.getInputStream());
        OutputStream fo = new FileOutputStream(out);
        byte[] buf = new byte[32768];
        long done = 0;
        int r, lastPct = -1;
        try {
            while ((r = in.read(buf)) > 0) {
                if (cancel) throw new Exception("取消了");
                fo.write(buf, 0, r);
                done += r;
                if (total > 0) {
                    final int pct = (int) (done * 1000 / total);
                    if (pct != lastPct) {
                        lastPct = pct;
                        final long d = done;
                        h.post(new Runnable() {
                            @Override public void run() {
                                bar.setProgress(pct);
                                tip.setText("下载中 " + (pct / 10) + "%");
                                sub.setText(Dl.size(d) + " / " + Dl.size(total));
                            }
                        });
                    }
                }
            }
        } finally {
            fo.close();
            in.close();
        }
    }
}