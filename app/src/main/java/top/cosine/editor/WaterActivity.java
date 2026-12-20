package top.cosine.editor;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * 去水印 / 去角标。
 *
 * 做法是 ffmpeg 的 delogo：把它当成「这块区域用周围像素补上」，不是魔法，
 * 补出来的地方会有轻微的糊，字越大、背景越花，糊得越明显。
 *
 * 用途限定：只处理你自己拍的、或者你自己加过水印的素材。
 * 拿它去抹别人的成片再发出去，是删改权利管理信息，法律上站不住，别做。
 */
public class WaterActivity extends Activity {

    private LinearLayout page;
    private File src;
    private EditText inX, inY, inW, inH;
    private TextView info;
    private ProgressBar bar;
    private TextView status;
    private int vw = 0, vh = 0;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);
        page = Ui.column(this);
        page.setPadding(Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 30));
        ScrollView sv = new ScrollView(this);
        sv.addView(page);
        setContentView(sv);
        build();
    }

    private void build() {
        page.removeAllViews();
        page.addView(Ui.title(this, "去水印"));
        TextView tip = Ui.text(this,
                "只处理你自己的素材。选一个视频 → 框出水印所在的那块 → 处理。\n"
                        + "原理是用周围像素把这块补上，补出来的地方会有点糊，字越大越明显。", 12, Ui.TEXT3, false);
        tip.setLineSpacing(Ui.dp(this, 3), 1f);
        tip.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 12));
        page.addView(tip);

        TextView pick = Ui.button(this, src == null ? "选一个视频" : "换一个视频", false);
        pick.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickVideo(); }
        });
        page.addView(pick, Ui.lp(-1, -2));

        info = Ui.text(this, src == null ? "还没选" : src.getName() + " · " + Dl.size(src.length()),
                12, Ui.TEXT2, false);
        info.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        page.addView(info);

        page.addView(Ui.text(this, "水印在哪块（单位是像素，左上角是 0,0）", 13, Ui.TEXT, true));
        page.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        LinearLayout r1 = Ui.row(this);
        inX = num("x");
        inY = num("y");
        r1.addView(inX, Ui.lp(0, -2, 1));
        r1.addView(Ui.space(this, Ui.dp(this, 8), 0));
        r1.addView(inY, Ui.lp(0, -2, 1));
        page.addView(r1);
        page.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        LinearLayout r2 = Ui.row(this);
        inW = num("宽");
        inH = num("高");
        r2.addView(inW, Ui.lp(0, -2, 1));
        r2.addView(Ui.space(this, Ui.dp(this, 8), 0));
        r2.addView(inH, Ui.lp(0, -2, 1));
        page.addView(r2);

        page.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        page.addView(Ui.text(this, "懒得量？按常见位置填", 12, Ui.TEXT3, false));
        LinearLayout quick = Ui.row(this);
        addQuick(quick, "右上角", 0);
        addQuick(quick, "右下角", 1);
        addQuick(quick, "左上角", 2);
        addQuick(quick, "底部一条", 3);
        page.addView(quick);

        page.addView(Ui.space(this, 0, Ui.dp(this, 16)));
        TextView go = Ui.button(this, "开始处理", true);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { run(); }
        });
        page.addView(go, Ui.lp(-1, -2));

        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setVisibility(View.GONE);
        page.addView(bar, Ui.lp(-1, Ui.dp(this, 6)));
        status = Ui.text(this, "", 12, Ui.TEXT2, false);
        page.addView(status);

        page.addView(Ui.space(this, 0, Ui.dp(this, 16)));
        TextView back = Ui.action(this, "← 回工具台", Ui.TEXT3);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        page.addView(back);
    }

    private EditText num(String hint) {
        EditText e = Ui.input(this, hint);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        return e;
    }

    private void addQuick(LinearLayout row, String name, final int which) {
        TextView t = Ui.action(this, name, Ui.ACCENT);
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { quick(which); }
        });
        row.addView(t);
    }

    /** 按视频尺寸算常见位置的矩形 */
    private void quick(int which) {
        if (vw <= 0 || vh <= 0) {
            Ui.toast(this, "先选视频，或者手动填");
            return;
        }
        int w = Math.max(60, vw / 3);
        int h = Math.max(40, vh / 12);
        switch (which) {
            case 0: set(vw - w - 10, 10, w, h); break;         // 右上
            case 1: set(vw - w - 10, vh - h - 10, w, h); break; // 右下
            case 2: set(10, 10, w, h); break;                  // 左上
            default: set(0, vh - Math.max(40, vh / 10), vw, Math.max(40, vh / 10)); break;
        }
    }

    private void set(int x, int y, int w, int h) {
        inX.setText(String.valueOf(Math.max(0, x)));
        inY.setText(String.valueOf(Math.max(0, y)));
        inW.setText(String.valueOf(w));
        inH.setText(String.valueOf(h));
    }

    private void pickVideo() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("video/*");
            startActivityForResult(i, 61);
        } catch (Throwable t) {
            Ui.toast(this, "打不开选择器：" + t.getMessage());
        }
    }

    @Override protected void onActivityResult(int r, int res, Intent data) {
        super.onActivityResult(r, res, data);
        if (r != 61 || res != RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        String name = "video.mp4";
        try {
            Cursor c = getContentResolver().query(u, null, null, null, null);
            if (c != null) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (c.moveToFirst() && idx >= 0) name = c.getString(idx);
                c.close();
            }
        } catch (Throwable ignored) { }
        try {
            File dst = new File(Dl.dir(this), "wm_" + System.currentTimeMillis() + "_" + name);
            InputStream in = getContentResolver().openInputStream(u);
            OutputStream out = new FileOutputStream(dst);
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.close();
            in.close();
            src = dst;
            probe(dst);
            build();
            Ui.toast(this, "选好了");
        } catch (Throwable t) {
            Ui.toast(this, "读不进来：" + t.getMessage());
        }
    }

    private void probe(File f) {
        try {
            MediaMetadataRetriever r = new MediaMetadataRetriever();
            r.setDataSource(f.getAbsolutePath());
            String w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            String h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            vw = w == null ? 0 : Integer.parseInt(w);
            vh = h == null ? 0 : Integer.parseInt(h);
            r.release();
        } catch (Throwable t) {
            vw = 0;
            vh = 0;
        }
    }

    private void run() {
        if (src == null) { Ui.toast(this, "先选视频"); return; }
        if (!Compat.FFMPEG) {
            Ui.toast(this, "这台机器是安卓 " + android.os.Build.VERSION.RELEASE
                    + "，没有可用的剪辑引擎，需要安卓 7.0 以上");
            return;
        }
        int x, y, w, h;
        try {
            x = Integer.parseInt(inX.getText().toString().trim());
            y = Integer.parseInt(inY.getText().toString().trim());
            w = Integer.parseInt(inW.getText().toString().trim());
            h = Integer.parseInt(inH.getText().toString().trim());
        } catch (Throwable t) {
            Ui.toast(this, "四个格子都要填数字");
            return;
        }
        if (w <= 0 || h <= 0) { Ui.toast(this, "宽高要大于 0"); return; }
        if (vw > 0 && (x + w > vw || y + h > vh)) {
            Ui.toast(this, "这块超出画面了（画面 " + vw + "×" + vh + "）");
            return;
        }
        File outDir = Store.activeOutputDir(this);
        outDir.mkdirs();
        File out = new File(outDir, "nowm_" + System.currentTimeMillis() + ".mp4");
        String cmd = "ffmpeg -y -i \"" + src.getAbsolutePath() + "\" -vf delogo=x=" + x
                + ":y=" + y + ":w=" + w + ":h=" + h + " -c:a copy \"" + out.getAbsolutePath() + "\"";
        bar.setVisibility(View.VISIBLE);
        bar.setProgress(0);
        status.setText("处理中……（时间大约和视频一样长）");
        MediaCore.run(cmd, 0, out, new MediaCore.Cb() {
            @Override public void onProgress(int pct, String msg) {
                bar.setProgress(pct < 0 ? 0 : pct);
                status.setText(pct < 0 ? msg : pct + "% · " + msg);
            }

            @Override public void onEnd(boolean ok, String msg, File f) {
                bar.setVisibility(View.GONE);
                if (ok && f != null && f.exists()) {
                    status.setText("好了：" + f.getName() + "（" + Dl.size(f.length()) + "）\n" + f.getParent());
                    Opener.askOther(WaterActivity.this, f);
                } else {
                    status.setText("没成：" + msg + "\n可以把区域调小一点，或者往里挪一点再试");
                }
            }
        });
    }
}