package top.cosine.editor;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 从「设置 → 体验音乐」进来：把这个版本的原始压缩包解成一个人工程。
 *
 * 只解一次：第一次点，屏幕显示「正在解压中」，解完直接跳进这个工程的工程页面，
 * 工程图标用压缩包里的 appIcon.png，工程里就是压缩包的全部文件。
 * 以后每次点，工程已经在了，直接跳过去，不再解第二遍。
 *
 * 在工程里点 index.html 预览，预览页是本机 HTTP 挂出来的正常网站，
 * 所以 css、js、联网接口都能用，跟编辑器里看到的一致。
 */
public class MusicDemoActivity extends Activity {

    public static final String EXTRA_VER = "ver";

    private TextView titleView;
    private TextView subView;
    private ProgressBar bar;
    private final Handler h = new Handler(Looper.getMainLooper());

    public static String titleOf(String ver) {
        if ("v3".equals(ver)) return "AnySound 1.15.0 版";
        if ("v2".equals(ver)) return "AnySound 副本版 26.6.7";
        return "AnySound 原始版 26.6.7";
    }

    private static String zipOf(String ver) {
        if ("v3".equals(ver)) return "v3.zip";
        if ("v2".equals(ver)) return "v2.zip";
        return "v1.zip";
    }

    public static void open(Activity from, String ver) {
        Intent i = new Intent(from, MusicDemoActivity.class);
        i.putExtra(EXTRA_VER, ver);
        from.startActivity(i);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        final String ver = getIntent().getStringExtra(EXTRA_VER);
        final String v = (ver == null || ver.isEmpty()) ? "v1" : ver;
        final String projName = titleOf(v);

        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        Ui.fullScreen(this);

        titleView = Ui.text(this, "正在解压中", 17, Ui.TEXT, true);
        titleView.setGravity(Gravity.CENTER);
        subView = Ui.text(this, projName, 12, Ui.TEXT3, false);
        subView.setGravity(Gravity.CENTER);
        subView.setPadding(0, Ui.dp(this, 8), 0, 0);
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);

        LinearLayout box = Ui.column(this);
        box.setGravity(Gravity.CENTER);
        box.addView(titleView, Ui.lp(-1, -2));
        box.addView(subView, Ui.lp(-1, -2));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(this, 240), Ui.dp(this, 4));
        blp.topMargin = Ui.dp(this, 18);
        box.addView(bar, blp);

        FrameLayout wrap = new FrameLayout(this);
        wrap.addView(box, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        root.addView(wrap, Ui.lp(-1, 0, 1f));
        setContentView(root);

        new Thread(new Runnable() {
            @Override public void run() {
                Store.Project exist = Store.find(MusicDemoActivity.this, projName);
                boolean ready = exist != null && exist.dir != null
                        && new File(exist.dir, "index.html").isFile();
                if (ready) {
                    Store.cleanImported(exist.dir);
                    final String readyName = exist.name;
                    h.post(new Runnable() {
                        @Override public void run() { jump(readyName); }
                    });
                    return;
                }
                try {
                    if (exist == null) {
                        exist = Store.createImported(MusicDemoActivity.this, projName);
                    }
                    Store.cleanImported(exist.dir);
                    unzip("anysound/zips/" + zipOf(v), exist.dir);
                    File idx = new File(exist.dir, "index.html");
                    if (!idx.isFile()) throw new Exception("压缩包里没有 index.html");
                    // 工程图标用压缩包里的 appIcon.png
                    File icon = new File(exist.dir, "appIcon.png");
                    if (icon.isFile()) copy(icon, new File(exist.dir, "cosine01.png"));
                    final Store.Project fp = exist;
                    h.post(new Runnable() {
                        @Override public void run() {
                            titleView.setText("已导入工程");
                            subView.setText(fp.name + " · " + countFiles(fp.dir) + " 个文件");
                            jump(fp.name);
                        }
                    });
                } catch (final Throwable t) {
                    h.post(new Runnable() {
                        @Override public void run() {
                            titleView.setText("解压失败");
                            subView.setText(t.getMessage() == null ? t.toString() : t.getMessage());
                            bar.setVisibility(View.GONE);
                        }
                    });
                }
            }
        }).start();
    }

    private void jump(String project) {
        Intent i = new Intent(this, ProjectActivity.class);
        i.putExtra("project", project);
        startActivity(i);
        finish();
    }

    private int countFiles(File dir) {
        int n = 0;
        File[] fs = dir.listFiles();
        if (fs == null) return 0;
        for (File f : fs) {
            if (f.isDirectory()) n += countFiles(f);
            else n++;
        }
        return n;
    }

    private void unzip(String asset, File dest) throws Exception {
        InputStream in = getAssets().open(asset);
        ZipInputStream zis = new ZipInputStream(in);
        byte[] buf = new byte[64 * 1024];
        int done = 0;
        ZipEntry e;
        try {
            while ((e = zis.getNextEntry()) != null) {
                if (e.isDirectory()) {
                    new File(dest, e.getName()).mkdirs();
                    continue;
                }
                File f = new File(dest, e.getName());
                File parent = f.getParentFile();
                if (parent != null) parent.mkdirs();
                FileOutputStream os = new FileOutputStream(f);
                try {
                    int n;
                    while ((n = zis.read(buf)) > 0) os.write(buf, 0, n);
                } finally {
                    try { os.close(); } catch (Throwable ignored) { }
                }
                done++;
                final int d = done;
                h.post(new Runnable() {
                    @Override public void run() {
                        if (bar != null) bar.setProgress(Math.min(96, 10 + d * 4));
                        if (subView != null) subView.setText("正在解压 · 已解出 " + d + " 个文件");
                    }
                });
            }
        } finally {
            try { zis.close(); } catch (Throwable ignored) { }
        }
    }

    private void copy(File src, File dst) {
        try {
            FileInputStream in = new FileInputStream(src);
            FileOutputStream os = new FileOutputStream(dst);
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            in.close();
            os.close();
        } catch (Throwable ignored) { }
    }

    @Override
    public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_BACK) { finish(); return true; }
        return super.onKeyDown(code, e);
    }

    @Override
    protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
