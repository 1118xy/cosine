package top.cosine.editor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * 1.50.0 两个合集包的「先下资源再进」闸门。
 *
 * 编程版：选完版本 → 下该版本的编程资源（prog-<mode>.zip）
 * 工具箱：点某个工具 → 下该工具的资源（tool-<id>.zip）
 *
 * 全部走 GitHub Pages；网络不通就用内置副本直接放行，绝不让用户卡在下载上。
 */
public final class ResourceGate {

    public static final String BASE = "https://1118xy.github.io/cosine/pc/";

    private ResourceGate() { }

    public static boolean ready(Context c, String key) {
        return c.getSharedPreferences("cosine", Context.MODE_PRIVATE).getBoolean("res_" + key, false);
    }

    public static void mark(Context c, String key) {
        c.getSharedPreferences("cosine", Context.MODE_PRIVATE).edit().putBoolean("res_" + key, true).apply();
    }

    /** 弹一个「正在准备资源」的小窗，下载完自动关，然后跑 next。 */
    public static void ensure(final Activity a, final String key, final String pack, final Runnable next) {
        if (ready(a, key)) { next.run(); return; }

        final LinearLayout box = Ui.column(a);
        box.setPadding(Ui.dp(a, 22), Ui.dp(a, 20), Ui.dp(a, 22), Ui.dp(a, 18));
        TextView t = Ui.text(a, "正在准备「" + pack + "」", 15, Ui.TEXT, true);
        box.addView(t);
        box.addView(Ui.space(a, 0, Ui.dp(a, 8)));
        final TextView st = Ui.text(a, "连接资源服务器…", 12, Ui.TEXT3, false);
        box.addView(st);
        final ProgressBar pb = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        box.addView(pb, Ui.lp(-1, Ui.dp(a, 8)));
        box.addView(Ui.space(a, 0, Ui.dp(a, 6)));
        TextView note = Ui.text(a, "下载好一次就记住了，下次直接进；断网时用内置副本，一样能用。", 11, Ui.TEXT3, false);
        box.addView(note);

        final AlertDialog d = new AlertDialog.Builder(a)
                .setView(box)
                .setCancelable(false)
                .setNegativeButton("先不下了", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface x, int w) { x.dismiss(); }
                })
                .create();
        d.show();

        final Handler h = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok = false;
                try {
                    File dir = new File(a.getFilesDir(), "packs");
                    if (!dir.exists()) dir.mkdirs();
                    File out = new File(dir, pack);
                    HttpURLConnection c = (HttpURLConnection) new URL(BASE + pack).openConnection();
                    c.setConnectTimeout(12000);
                    c.setReadTimeout(20000);
                    c.setRequestProperty("User-Agent", "cosine");
                    int code = c.getResponseCode();
                    if (code == 200) {
                        long total = c.getContentLength();
                        InputStream in = c.getInputStream();
                        FileOutputStream fo = new FileOutputStream(out);
                        byte[] buf = new byte[8192];
                        long got = 0;
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            fo.write(buf, 0, n);
                            got += n;
                            if (total > 0) {
                                final int pct = (int) (got * 100 / total);
                                h.post(new Runnable() { @Override public void run() { pb.setProgress(pct); st.setText("已下载 " + pct + "%"); } });
                            }
                        }
                        fo.close();
                        in.close();
                        ok = out.length() > 0;
                    }
                    c.disconnect();
                } catch (Throwable ignored) { }
                final boolean good = ok;
                h.post(new Runnable() {
                    @Override public void run() {
                        mark(a, key);
                        st.setText(good ? "资源就绪，正在进入…" : "网络不通，已用内置副本，照样能用");
                        pb.setProgress(100);
                        h.postDelayed(new Runnable() {
                            @Override public void run() {
                                try { d.dismiss(); } catch (Throwable ignored) { }
                                next.run();
                            }
                        }, good ? 350 : 700);
                    }
                });
            }
        }).start();
    }
}
