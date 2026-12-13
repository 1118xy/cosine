package top.cosine.editor;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.VideoView;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * 工程里的播放器：点工程里任一 mp3 / m4a / mp4，就进这里，**横屏**放。
 *
 * 播放模式跟常见的音乐软件一样四种，点右上角那个按钮循环切：
 *   顺序播放（放完最后一首停）
 *   列表循环（放完回到第一首）
 *   单曲循环（一直放这一首）
 *   随机播放（随便挑下一首）
 *
 * 上一曲 / 下一曲可以手点；列表就是同一目录下的所有音频和视频。
 * 视频用 VideoView 全屏铺满，音频用 MediaPlayer 加一张字幕式的封面。
 */
public class MediaPlayerActivity extends Activity {

    public static final String EXTRA_FILE = "file";
    public static final String EXTRA_DIR = "dir";
    private static final String PREF = "media_player";
    private static final String KEY_MODE = "mode";

    // 0 顺序 1 列表循环 2 单曲循环 3 随机
    private static final String[] MODE_NAME = {"顺序播放", "列表循环", "单曲循环", "随机播放"};
    private static final String[] MODE_ICON = {"→", "🔁", "🔂", "🔀"};

    private final Handler h = new Handler(Looper.getMainLooper());
    private final List<File> list = new ArrayList<File>();
    private int index = 0;
    private int mode = 0;

    private MediaPlayer mp;
    private VideoView vv;
    private boolean isVideo = false;
    private boolean prepared = false;
    private boolean userPaused = false;

    private TextView title, sub, cur, total, playBtn, modeBtn;
    private SeekBar bar;
    private LinearLayout lyricBox;
    private SharedPreferences sp;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        try { setVolumeControlStream(AudioManager.STREAM_MUSIC); } catch (Throwable ignored) { }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        sp = getSharedPreferences(PREF, Context.MODE_PRIVATE);
        mode = sp.getInt(KEY_MODE, 1);
        if (mode < 0 || mode > 3) mode = 1;

        // 先用点进来的那个文件立刻开始播，别等目录扫完——
        // 之前是先扫整个目录再开声，目录一大就要愣一两秒，听起来就是「延迟」。
        String want = getIntent().getStringExtra(EXTRA_FILE);
        setContentView(buildUi());
        if (want != null) {
            File f0 = new File(want);
            if (f0.exists()) {
                list.add(f0);
                index = 0;
                playAt(0);
            }
        }
        scanInBackground(want);
    }

    /**
     * 目录扫描放到后台线程做，扫完再换掉列表。
     * 换列表时不能动正在放的那一首，所以按路径重新定位下标。
     */
    private void scanInBackground(final String want) {
        String dir = getIntent().getStringExtra(EXTRA_DIR);
        String file = getIntent().getStringExtra(EXTRA_FILE);
        File d = null;
        if (dir != null) d = new File(dir);
        else if (file != null) d = new File(file).getParentFile();
        if (d == null || !d.isDirectory()) return;
        final File target = d;
        new Thread(new Runnable() {
            @Override public void run() {
                File[] fs = target.listFiles();
                final List<File> found = new ArrayList<File>();
                if (fs != null) {
                    for (File f : fs) if (f.isFile() && isMedia(f.getName())) found.add(f);
                }
                Collections.sort(found, new java.util.Comparator<File>() {
                    @Override public int compare(File a, File b) {
                        return a.getName().compareToIgnoreCase(b.getName());
                    }
                });
                h.post(new Runnable() {
                    @Override public void run() { applyList(found, want); }
                });
            }
        }).start();
    }

    /** 后台扫完的列表换上来：定位当前这首，更新「第几首/共几首」。 */
    private void applyList(List<File> found, String want) {
        if (found.isEmpty()) return;
        String curPath = list.isEmpty() ? want : list.get(index).getAbsolutePath();
        list.clear();
        list.addAll(found);
        int at = 0;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getAbsolutePath().equals(curPath)) { at = i; break; }
        }
        index = at;
        if (sub != null) {
            sub.setText((index + 1) + " / " + list.size() + "　" + Dl.size(list.get(index).length()));
        }
    }

    private boolean isMedia(String n) {
        String s = n.toLowerCase(Locale.ROOT);
        return s.endsWith(".mp3") || s.endsWith(".m4a") || s.endsWith(".aac") || s.endsWith(".wav")
                || s.endsWith(".flac") || s.endsWith(".ogg") || s.endsWith(".mp4")
                || s.endsWith(".mkv") || s.endsWith(".webm") || s.endsWith(".3gp");
    }

    private boolean videoName(String n) {
        String s = n.toLowerCase(Locale.ROOT);
        return s.endsWith(".mp4") || s.endsWith(".mkv") || s.endsWith(".webm") || s.endsWith(".3gp");
    }

    // ---------------- 界面 ----------------

    private View buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0B0E14);

        vv = new VideoView(this);
        vv.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
        vv.setVisibility(View.GONE);
        root.addView(vv);

        // 上半：封面 / 横幅
        LinearLayout page = Ui.column(this);
        page.setPadding(Ui.dp(this, 26), Ui.dp(this, 16), Ui.dp(this, 26), Ui.dp(this, 16));

        LinearLayout head = Ui.row(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = Ui.text(this, "‹", 26, 0xFFE8ECF4, false);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        head.addView(back);
        LinearLayout hc = Ui.column(this);
        title = Ui.text(this, "", 15, 0xFFE8ECF4, true);
        sub = Ui.text(this, "", 11, 0xFF8C94A6, false);
        hc.addView(title); hc.addView(sub);
        head.addView(hc, Ui.lp(0, -2, 1));

        modeBtn = Ui.text(this, "", 13, 0xFFCFD6E4, false);
        modeBtn.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        modeBtn.setBackground(Ui.roundRect(0xFF1A2130, 10, this));
        modeBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { switchMode(); }
        });
        head.addView(modeBtn);
        page.addView(head);

        // 中间大字：音频时显示歌名，视频时透明
        lyricBox = Ui.column(this);
        lyricBox.setGravity(Gravity.CENTER);
        TextView big = Ui.text(this, "", 26, 0xFFE8ECF4, true);
        big.setLineSpacing(Ui.dp(this, 6), 1f);
        big.setGravity(Gravity.CENTER);
        big.setId(android.R.id.text1);
        lyricBox.addView(big, Ui.lp(-1, -2));
        page.addView(lyricBox, Ui.lp(-1, 0, 1));
        refreshMode();

        // 进度
        bar = new SeekBar(this);
        bar.setMax(1000);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) { }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) {
                int dur = duration();
                if (dur > 0) seekTo((int) (dur * sb.getProgress() / 1000f));
            }
        });
        page.addView(bar);

        LinearLayout time = Ui.row(this);
        cur = Ui.text(this, "0:00", 11, 0xFF8C94A6, false);
        total = Ui.text(this, "0:00", 11, 0xFF8C94A6, false);
        time.addView(cur, Ui.lp(0, -2, 1));
        total.setGravity(Gravity.RIGHT);
        time.addView(total, Ui.lp(0, -2, 0));
        page.addView(time);

        // 控制条
        LinearLayout ctrl = Ui.row(this);
        ctrl.setGravity(Gravity.CENTER);
        ctrl.setPadding(0, Ui.dp(this, 6), 0, 0);
        TextView prev = Ui.text(this, "⏮", 26, 0xFFE8ECF4, false);
        prev.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 18), 0);
        prev.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { step(-1); }
        });
        playBtn = Ui.text(this, "▶", 34, 0xFF2F6BFF, false);
        playBtn.setPadding(Ui.dp(this, 26), 0, Ui.dp(this, 26), 0);
        playBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggle(); }
        });
        TextView next = Ui.text(this, "⏭", 26, 0xFFE8ECF4, false);
        next.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 18), 0);
        next.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { step(1); }
        });
        ctrl.addView(prev); ctrl.addView(playBtn); ctrl.addView(next);
        page.addView(ctrl);

        TextView listBtn = Ui.text(this, "播放列表（" + list.size() + "）", 12, 0xFF8C94A6, false);
        listBtn.setGravity(Gravity.CENTER);
        listBtn.setPadding(0, Ui.dp(this, 10), 0, 0);
        listBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showList(); }
        });
        page.addView(listBtn);

        root.addView(page);
        return root;
    }

    private void refreshMode() {
        if (modeBtn != null) modeBtn.setText(MODE_ICON[mode] + " " + MODE_NAME[mode]);
    }

    private void switchMode() {
        mode = (mode + 1) % 4;
        sp.edit().putInt(KEY_MODE, mode).apply();
        refreshMode();
        Ui.toast(this, MODE_NAME[mode]);
    }

    // ---------------- 播放 ----------------

    private void playAt(int i) {
        if (list.isEmpty()) return;
        index = (i + list.size()) % list.size();
        File f = list.get(index);
        stopAll();
        prepared = false;
        userPaused = false;
        title.setText(f.getName());
        sub.setText((index + 1) + " / " + list.size() + "　" + Dl.size(f.length()));
        setBig(f.getName());
        isVideo = videoName(f.getName());
        if (isVideo) {
            lyricBox.setVisibility(View.INVISIBLE);
            vv.setVisibility(View.VISIBLE);
            try {
                vv.setVideoURI(Uri.fromFile(f));
                vv.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                    @Override public void onPrepared(MediaPlayer m) {
                        prepared = true;
                        m.setLooping(false);
                        vv.start();
                        playBtn.setText("⏸");
                        tick();
                    }
                });
                vv.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                    @Override public void onCompletion(MediaPlayer m) { onEnded(); }
                });
                vv.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                    @Override public boolean onError(MediaPlayer m, int w, int e2) {
                        Ui.toast(MediaPlayerActivity.this, "这个视频放不了（编码不支持）");
                        return true;
                    }
                });
                vv.requestFocus();
            } catch (Throwable t) {
                Ui.toast(this, "视频打不开：" + t.getMessage());
            }
        } else {
            vv.setVisibility(View.GONE);
            lyricBox.setVisibility(View.VISIBLE);
            try {
                // 复用同一个实例：每次切歌都 new 一个再 release，会有明显卡顿
                if (mp == null) {
                    mp = new MediaPlayer();
                    mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
                } else {
                    try { mp.reset(); } catch (Throwable ignored) { }
                }
                mp.setDataSource(f.getAbsolutePath());
                mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                    @Override public void onPrepared(MediaPlayer m) {
                        prepared = true;
                        total.setText(fmt(m.getDuration()));
                        m.start();
                        playBtn.setText("⏸");
                        tick();
                    }
                });
                mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                    @Override public void onCompletion(MediaPlayer m) { onEnded(); }
                });
                mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                    @Override public boolean onError(MediaPlayer m, int w, int e2) {
                        Ui.toast(MediaPlayerActivity.this, "这首放不了（格式或编码不支持）");
                        return true;
                    }
                });
                mp.prepareAsync();
            } catch (Throwable t) {
                Ui.toast(this, "打不开：" + t.getMessage());
            }
        }
    }

    private void setBig(String s) {
        try {
            TextView t = (TextView) lyricBox.findViewById(android.R.id.text1);
            String name = s;
            int dot = name.lastIndexOf('.');
            if (dot > 0) name = name.substring(0, dot);
            t.setText(name);
        } catch (Throwable ignored) { }
    }

    private int duration() {
        try {
            if (isVideo) return vv.getDuration();
            return mp == null ? 0 : mp.getDuration();
        } catch (Throwable t) { return 0; }
    }

    private int position() {
        try {
            if (isVideo) return vv.getCurrentPosition();
            return mp == null ? 0 : mp.getCurrentPosition();
        } catch (Throwable t) { return 0; }
    }

    private void seekTo(int ms) {
        try {
            if (isVideo) vv.seekTo(ms);
            else if (mp != null) mp.seekTo(ms);
        } catch (Throwable ignored) { }
    }

    private boolean playing() {
        try {
            if (isVideo) return vv.isPlaying();
            return mp != null && mp.isPlaying();
        } catch (Throwable t) { return false; }
    }

    private void toggle() {
        if (!prepared) return;
        try {
            if (playing()) {
                if (isVideo) vv.pause(); else mp.pause();
                userPaused = true;
                playBtn.setText("▶");
            } else {
                if (isVideo) vv.start(); else mp.start();
                userPaused = false;
                playBtn.setText("⏸");
                tick();
            }
        } catch (Throwable ignored) { }
    }

    private void step(int d) {
        int n = list.size();
        if (n == 0) return;
        int to;
        if (mode == 3 && d > 0) to = randomOther();
        else to = (index + d + n) % n;
        playAt(to);
    }

    private int randomOther() {
        if (list.size() <= 1) return index;
        int r = index;
        int guard = 0;
        while (r == index && guard++ < 50) r = (int) (Math.random() * list.size());
        return r;
    }

    private void onEnded() {
        if (mode == 2) { playAt(index); return; }          // 单曲循环
        if (mode == 3) { playAt(randomOther()); return; }   // 随机
        if (index + 1 < list.size()) { playAt(index + 1); return; }  // 顺序
        if (mode == 1) { playAt(0); return; }               // 列表循环
        // 顺序：放完停
        playBtn.setText("▶");
    }

    private void tick() {
        h.removeCallbacks(tk);
        h.postDelayed(tk, 120);
    }

    private final Runnable tk = new Runnable() {
        @Override public void run() {
            try {
                if (!prepared) return;   // prepared 之前不空转，等 onPrepared 再 tick
                int d = duration(), p = position();
                if (d > 0) {
                    bar.setProgress((int) (p * 1000L / d));
                    total.setText(fmt(d));
                }
                cur.setText(fmt(p));
                if (playing()) h.postDelayed(this, 200);
            } catch (Throwable ignored) { }
        }
    };

    private String fmt(int ms) {
        if (ms < 0) ms = 0;
        int s = ms / 1000;
        return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    private void showList() {
        String[] names = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            names[i] = (i == index ? "▶ " : "　 ") + list.get(i).getName();
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("播放列表 · " + MODE_NAME[mode])
                .setItems(names, new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int i) { playAt(i); }
                })
                .setNegativeButton("关上", null)
                .show();
    }

    /** 切歌前停一下：只 reset 不 release，下一个还用这个实例。 */
    private void stopAll() {
        h.removeCallbacks(tk);
        try { if (mp != null) mp.reset(); } catch (Throwable ignored) { }
        try { if (vv != null) vv.stopPlayback(); } catch (Throwable ignored) { }
        if (playBtn != null) playBtn.setText("▶");
        if (bar != null) bar.setProgress(0);
    }

    @Override protected void onPause() {
        super.onPause();
        try { if (!isFinishing() && playing()) { if (isVideo) vv.pause(); else mp.pause(); playBtn.setText("▶"); userPaused = true; } } catch (Throwable ignored) { }
    }

    @Override protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        try { if (mp != null) { mp.reset(); mp.release(); } } catch (Throwable ignored) { }
        mp = null;
        try { if (vv != null) { vv.stopPlayback(); } } catch (Throwable ignored) { }
        super.onDestroy();
    }

    /** 从工程里点文件时调这里。 */
    public static void open(Context c, File f) {
        try {
            Intent i = new Intent(c, MediaPlayerActivity.class);
            i.putExtra(EXTRA_FILE, f.getAbsolutePath());
            i.putExtra(EXTRA_DIR, f.getParent());
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Throwable t) {
            Ui.toast(c, "播放器打不开：" + t.getMessage());
        }
    }
}