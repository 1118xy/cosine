package top.cosine.editor;

import android.app.Activity;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * 设置里的「展开音乐」。
 *
 * 只放你自己手机里的歌：装进来的时候不给人塞任何别人的录音，
 * 因为这包里发东西，第三方成片是要授权的，没有授权就是侵权。
 *
 * 用法：点一首 → 30 秒试听 / 完整播放。
 * 优化版只给 30 秒：这是用户提的——优化版跑高码率会卡，只听 30 秒正好。
 */
public class MusicActivity extends Activity {

    private LinearLayout page;
    private LinearLayout list;
    private MediaPlayer player;
    private final Handler ui = new Handler();
    private TextView nowBar;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (player == null) return;
            try {
                int pos = player.getCurrentPosition() / 1000;
                int dur = player.getDuration() / 1000;
                if (nowBar != null) nowBar.setText("正在放 " + clock(pos) + " / " + clock(dur));
            } catch (Throwable ignored) { }
            ui.postDelayed(this, 500);
        }
    };
    private boolean only30() { return Mode.isOpt(); }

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
        page.addView(Ui.title(this, "音乐"));
        TextView tip = Ui.text(this,
                only30()
                        ? "优化版只放 30 秒。高码率的歌整首放会卡，30 秒够听个调子；要整首听，用安卓版或高难版打开。"
                        : "点一首选 30 秒试听或完整播放。这里只读你手机里已有的歌，装包的时候没有夹带任何别人的音频。",
                12, Ui.TEXT3, false);
        tip.setLineSpacing(Ui.dp(this, 3), 1f);
        tip.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 12));
        page.addView(tip);

        nowBar = Ui.text(this, "没在放", 12, Ui.TEXT2, false);
        nowBar.setPadding(0, 0, 0, Ui.dp(this, 6));
        page.addView(nowBar);
        TextView stop = Ui.action(this, "停一下", Ui.TEXT3);
        stop.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { stopPlay(); }
        });
        page.addView(stop);

        page.addView(Ui.space(this, 0, Ui.dp(this, 14)));
        LinearLayout head = Ui.row(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(this, "手机里的歌", 15, Ui.TEXT, true), Ui.lp(0, -2, 1));
        TextView re = Ui.action(this, "重新找一遍", Ui.ACCENT);
        re.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { fill(); }
        });
        head.addView(re);
        page.addView(head);

        list = Ui.column(this);
        page.addView(list);
        fill();
    }

    private void fill() {
        list.removeAllViews();
        List<File> songs = scan();
        if (songs.isEmpty()) {
            TextView t = Ui.text(this, "没找到歌。\n把 mp3 / m4a / mp4 放进手机的「音乐」或「下载」文件夹，再点右上角重新找。",
                    12, Ui.TEXT3, false);
            t.setLineSpacing(Ui.dp(this, 4), 1f);
            t.setPadding(0, Ui.dp(this, 12), 0, 0);
            list.addView(t);
            return;
        }
        int n = 0;
        for (final File f : songs) {
            if (n++ >= 300) break;
            LinearLayout row = Ui.row(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, Ui.dp(this, 11), 0, Ui.dp(this, 11));
            LinearLayout col = Ui.column(this);
            col.addView(Ui.text(this, f.getName(), 14, Ui.TEXT, false));
            col.addView(Ui.text(this, clock((int) (f.length() / 32000)) + " 左右 · " + Dl.size(f.length()),
                    11, Ui.TEXT3, false));
            row.addView(col, Ui.lp(0, -2, 1));
            TextView play = Ui.action(this, "放", Ui.ACCENT);
            play.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { ask(f); }
            });
            row.addView(play);
            list.addView(row);
            list.addView(divider());
        }
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(Ui.STROKE);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, 1);
        v.setLayoutParams(p);
        return v;
    }

    /** 扫手机里的音频与视频（mp3/m4a/mp4）。 */
    private List<File> scan() {
        List<File> out = new ArrayList<File>();
        String[] proj = {MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.DISPLAY_NAME};
        String[] mimes = {"audio/%", "video/mp4%"};
        for (String m : mimes) {
            Cursor c = null;
            try {
                c = getContentResolver().query(
                        m.startsWith("audio") ? MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                                : MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        proj, MediaStore.MediaColumns.MIME_TYPE + " LIKE ?", new String[]{m},
                        MediaStore.MediaColumns.DATE_ADDED + " DESC");
                if (c != null) {
                    int idx = c.getColumnIndex(MediaStore.MediaColumns.DATA);
                    while (c.moveToNext()) {
                        String p = idx >= 0 ? c.getString(idx) : null;
                        if (p == null) continue;
                        File f = new File(p);
                        if (f.exists() && f.length() > 0) out.add(f);
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                if (c != null) try { c.close(); } catch (Throwable ignored) { }
            }
        }
        // 再补一遍下载和应用目录里的，MediaStore 有时候收录不到
        for (File d : new File[]{Dl.dir(this), new File("/sdcard/Download"), new File("/sdcard/Music")}) {
            try {
                File[] fs = d.listFiles();
                if (fs == null) continue;
                for (File f : fs) {
                    String n = f.getName().toLowerCase();
                    if (n.endsWith(".mp3") || n.endsWith(".m4a") || n.endsWith(".mp4") || n.endsWith(".aac")) {
                        if (!out.contains(f)) out.add(f);
                    }
                }
            } catch (Throwable ignored) { }
        }
        return out;
    }

    private void ask(final File f) {
        String[] items = only30()
                ? new String[]{"30 秒试听", "完整播放（优化版关了）"}
                : new String[]{"30 秒试听", "完整播放"};
        new android.app.AlertDialog.Builder(this)
                .setTitle(f.getName())
                .setItems(items, new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int which) {
                        if (which == 0) play(f, 30);
                        else if (only30()) {
                            Ui.toast(MusicActivity.this, "优化版只听 30 秒。整首要用安卓版/高难版");
                        } else play(f, 0);
                    }
                })
                .show();
    }

    private void play(File f, int seconds) {
        stopPlay();
        try {
            player = new MediaPlayer();
            player.setDataSource(f.getAbsolutePath());
            player.prepare();
            player.start();
            if (nowBar != null) nowBar.setText("正在放 " + f.getName());
            ui.post(tick);
            if (seconds > 0) {
                ui.postDelayed(new Runnable() {
                    @Override public void run() {
                        if (player != null && player.isPlaying()) {
                            stopPlay();
                            Ui.toast(MusicActivity.this, "30 秒到了");
                        }
                    }
                }, seconds * 1000L);
            }
            player.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer mp) {
                    if (nowBar != null) nowBar.setText("放完了");
                }
            });
        } catch (Throwable t) {
            stopPlay();
            Ui.toast(this, "这首歌放不了：" + t.getMessage());
        }
    }

    private void stopPlay() {
        ui.removeCallbacksAndMessages(null);
        try {
            if (player != null) {
                if (player.isPlaying()) player.stop();
                player.release();
            }
        } catch (Throwable ignored) { }
        player = null;
        if (nowBar != null) nowBar.setText("没在放");
    }

    @Override protected void onPause() {
        super.onPause();
        stopPlay();
    }

    @Override protected void onDestroy() {
        stopPlay();
        super.onDestroy();
    }

    private String clock(int s) {
        if (s < 0) s = 0;
        return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
    }
}