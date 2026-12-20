package top.cosine.editor;

import android.app.Activity;
import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.VideoView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 本地竖屏视频流（抖音式）：只播放手机里已经存下来的视频，**不联网、不取在线片源**。
 *
 * 核心功能：
 *  - 上下滑动切上一条 / 下一条，自动连播；点一下暂停 / 继续
 *  - 点赞、收藏、本地备注、系统分享（本机文件）
 *  - 倍速（0.75 / 1 / 1.25 / 1.5 / 2）、静音切换、进度拖动、续播位置记忆
 *  - 赞 / 藏 / 备注 / 进度 / 历史全部存在本机 feed.json，不上传
 *
 * 额外传一个文件夹（EXTRA_DIR）时，列表就只放这个文件夹里的视频，用作短剧分集播放。
 */
public class FeedActivity extends Activity {

    public static final String EXTRA_DIR = "dir";
    public static final String EXTRA_INDEX = "index";

    private static final String[] SPEEDS = {"0.75", "1.0", "1.25", "1.5", "2.0"};
    private int speedIdx = 1;

    private final Handler h = new Handler(Looper.getMainLooper());
    private final List<File> videos = new ArrayList<File>();
    private int index = 0;
    private boolean prepared = false;
    private boolean muted = false;
    private boolean overlayVisible = true;
    private MediaPlayer preparedMp;

    private VideoView vv;
    private TextView title, sub, cur, total, emptyHint;
    private SeekBar bar;
    private TextView[] railIcon = new TextView[6];
    private LinearLayout[] railWrap = new LinearLayout[6];
    private LinearLayout rail, bottomPanel, topBar;
    private GestureDetector gesture;

    private JSONObject state;
    private File stateFile;
    private String dirMode;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        try { setVolumeControlStream(AudioManager.STREAM_MUSIC); } catch (Throwable ignored) { }
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        dirMode = getIntent().getStringExtra(EXTRA_DIR);
        stateFile = new File(Journal.dataDir(this), "feed/feed.json");
        state = loadState();

        buildUi();
        ensurePermissionAndScan();
    }

    // ---------------- 数据与持久化 ----------------

    private JSONObject loadState() {
        try {
            if (stateFile.exists()) return new JSONObject(Store.readText(stateFile));
        } catch (Throwable ignored) { }
        return new JSONObject();
    }

    private void saveState() {
        try {
            Store.ensure(stateFile.getParentFile());
            Store.writeText(stateFile, state.toString(2));
        } catch (Throwable ignored) { }
    }

    private JSONObject bag(String key) {
        try {
            JSONObject o = state.optJSONObject(key);
            if (o == null) { o = new JSONObject(); state.put(key, o); }
            return o;
        } catch (Throwable t) { return new JSONObject(); }
    }

    private boolean getBool(String bagKey, String path) {
        try { return bag(bagKey).optBoolean(path, false); } catch (Throwable t) { return false; }
    }

    private void toggleBool(String bagKey, String path) {
        try {
            JSONObject o = bag(bagKey);
            o.put(path, !o.optBoolean(path, false));
            saveState();
        } catch (Throwable ignored) { }
    }

    private long getPos(String path) {
        try { return bag("pos").optLong(path, 0); } catch (Throwable t) { return 0; }
    }

    private void putPos(String path, long ms) {
        try {
            JSONObject o = bag("pos");
            if (ms > 1000) o.put(path, ms); else o.remove(path);
            saveState();
        } catch (Throwable ignored) { }
    }

    private String getNote(String path) {
        try { return bag("notes").optString(path, ""); } catch (Throwable t) { return ""; }
    }

    private void setNote(String path, String text) {
        try {
            JSONObject o = bag("notes");
            if (text == null || text.trim().isEmpty()) o.remove(path); else o.put(path, text.trim());
            saveState();
        } catch (Throwable ignored) { }
    }

    private void pushHistory(String path) {
        try {
            JSONArray hist = state.optJSONArray("history");
            if (hist == null) { hist = new JSONArray(); state.put("history", hist); }
            for (int i = hist.length() - 1; i >= 0; i--) if (path.equals(hist.optString(i))) hist.remove(i);
            hist.put(0, path);
            while (hist.length() > 300) hist.remove(hist.length() - 1);
            saveState();
        } catch (Throwable ignored) { }
    }

    // ---------------- 扫描 ----------------

    private void ensurePermissionAndScan() {
        if (Build.VERSION.SDK_INT >= 23) {
            String perm = Build.VERSION.SDK_INT >= 33
                    ? Manifest.permission.READ_MEDIA_VIDEO
                    : Manifest.permission.READ_EXTERNAL_STORAGE;
            if (checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{perm}, 41);
                return;
            }
        }
        scan();
    }

    @Override public void onRequestPermissionsResult(int r, String[] p, int[] res) {
        super.onRequestPermissionsResult(r, p, res);
        scan();
    }

    private void scan() {
        new Thread(new Runnable() {
            @Override public void run() {
                final List<File> found = new ArrayList<File>();
                Set<String> seen = new HashSet<String>();
                if (dirMode != null && dirMode.trim().length() > 0) {
                    File d = new File(dirMode);
                    if (d.isDirectory()) addDir(d, found, seen);
                } else {
                    scanMediaStore(found, seen);
                    if (found.isEmpty()) scanFallbackDirs(found, seen);
                }
                Collections.sort(found, new Comparator<File>() {
                    @Override public int compare(File a, File b) { return a.getName().compareToIgnoreCase(b.getName()); }
                });
                h.post(new Runnable() {
                    @Override public void run() { applyList(found); }
                });
            }
        }).start();
    }

    private void scanMediaStore(List<File> out, Set<String> seen) {
        Cursor c = null;
        try {
            c = getContentResolver().query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    new String[]{"_data"}, null, null, null);
            if (c != null) {
                int col = c.getColumnIndex("_data");
                while (c.moveToNext()) {
                    if (col < 0) continue;
                    String p = c.getString(col);
                    if (p != null && isVideo(p)) addFile(new File(p), out, seen);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            try { if (c != null) c.close(); } catch (Throwable ignored) { }
        }
    }

    private void scanFallbackDirs(List<File> out, Set<String> seen) {
        List<File> roots = new ArrayList<File>();
        try { roots.add(Store.outputDir()); } catch (Throwable ignored) { }
        try { roots.add(new File(android.os.Environment.getExternalStorageDirectory(), "Movies")); } catch (Throwable ignored) { }
        try { roots.add(new File(android.os.Environment.getExternalStorageDirectory(), "DCIM")); } catch (Throwable ignored) { }
        try { roots.add(new File(android.os.Environment.getExternalStorageDirectory(), "Download")); } catch (Throwable ignored) { }
        for (File r : roots) if (r != null && r.isDirectory()) addDir(r, out, seen);
    }

    private void addDir(File d, List<File> out, Set<String> seen) {
        File[] fs = d.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (f.isFile() && isVideo(f.getName())) addFile(f, out, seen);
        }
    }

    private void addFile(File f, List<File> out, Set<String> seen) {
        String p = f.getAbsolutePath();
        if (seen.contains(p)) return;
        seen.add(p);
        out.add(f);
    }

    private boolean isVideo(String n) {
        String s = n.toLowerCase(Locale.ROOT);
        return s.endsWith(".mp4") || s.endsWith(".mkv") || s.endsWith(".webm") || s.endsWith(".3gp")
                || s.endsWith(".mov") || s.endsWith(".ts") || s.endsWith(".flv");
    }

    private void applyList(List<File> found) {
        videos.clear();
        videos.addAll(found);
        int start = getIntent().getIntExtra(EXTRA_INDEX, 0);
        if (start < 0 || start >= videos.size()) start = 0;
        index = videos.isEmpty() ? -1 : start;
        refreshEmpty();
        if (!videos.isEmpty()) playAt(index);
    }

    private void refreshEmpty() {
        if (emptyHint == null) return;
        if (videos.isEmpty()) {
            emptyHint.setVisibility(View.VISIBLE);
            vv.setVisibility(View.GONE);
            rail.setVisibility(View.GONE);
            bottomPanel.setVisibility(View.GONE);
        } else {
            emptyHint.setVisibility(View.GONE);
            vv.setVisibility(View.VISIBLE);
            rail.setVisibility(View.VISIBLE);
            bottomPanel.setVisibility(View.VISIBLE);
        }
    }

    // ---------------- 界面 ----------------

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF07090D);

        vv = new VideoView(this);
        vv.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
        root.addView(vv);

        // 顶部条
        topBar = Ui.row(this);
        topBar.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 10));
        TextView back = Ui.text(this, "‹", 26, 0xFFE8ECF4, false);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        LinearLayout tc = Ui.column(this);
        title = Ui.text(this, "", 15, 0xFFFFFFFF, true);
        sub = Ui.text(this, "", 11, 0xFF9AA0AE, false);
        tc.addView(title);
        tc.addView(sub);
        topBar.addView(back);
        topBar.addView(tc, Ui.lp(0, -2, 1));

        // 底部面板
        bottomPanel = Ui.column(this);
        bottomPanel.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 18));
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
        bottomPanel.addView(bar);
        LinearLayout time = Ui.row(this);
        cur = Ui.text(this, "0:00", 11, 0xFF9AA0AE, false);
        total = Ui.text(this, "0:00", 11, 0xFF9AA0AE, false);
        time.addView(cur, Ui.lp(0, -2, 1));
        total.setGravity(Gravity.RIGHT);
        time.addView(total, Ui.lp(0, -2, 0));
        bottomPanel.addView(time);

        // 右侧操作栏
        rail = Ui.column(this);
        rail.setGravity(Gravity.CENTER_HORIZONTAL);
        rail.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
        String[] icons = {"♥", "⭐", "✎", "↗", "1x", "🔊"};
        String[] labels = {"赞", "藏", "备注", "分享", "倍速", "静音"};
        for (int i = 0; i < icons.length; i++) {
            LinearLayout wrap = Ui.column(this);
            wrap.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView icon = Ui.text(this, icons[i], 24, 0xFFFFFFFF, false);
            icon.setGravity(Gravity.CENTER);
            icon.setPadding(Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 2));
            TextView lab = Ui.text(this, labels[i], 10, 0xFFCFD6E4, false);
            lab.setGravity(Gravity.CENTER);
            wrap.addView(icon);
            wrap.addView(lab);
            railIcon[i] = icon;
            railWrap[i] = wrap;
            rail.addView(wrap);
        }

        FrameLayout.LayoutParams railLp = new FrameLayout.LayoutParams(-2, -1);
        railLp.gravity = Gravity.RIGHT | Gravity.CENTER_VERTICAL;
        railLp.rightMargin = Ui.dp(this, 10);
        root.addView(rail, railLp);

        // 顶部条浮层
        FrameLayout.LayoutParams topLp = new FrameLayout.LayoutParams(-1, -2);
        topLp.gravity = Gravity.TOP;
        root.addView(topBar, topLp);

        // 底部面板浮层
        FrameLayout.LayoutParams botLp = new FrameLayout.LayoutParams(-1, -2);
        botLp.gravity = Gravity.BOTTOM;
        root.addView(bottomPanel, botLp);

        emptyHint = Ui.text(this, "这里还没有本地视频。\n把视频存到手机里（或放进 Cosine/drama/剧名 文件夹），就能在这里离线刷。",
                13, 0xFF9AA0AE, false);
        emptyHint.setGravity(Gravity.CENTER);
        emptyHint.setVisibility(View.GONE);
        FrameLayout.LayoutParams ehLp = new FrameLayout.LayoutParams(-1, -1);
        root.addView(emptyHint, ehLp);

        // 手势：点按暂停，上下滑切条
        gesture = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onSingleTapUp(MotionEvent e) {
                toggle();
                return true;
            }
            @Override public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (e1 == null || e2 == null) return false;
                float dx = e2.getX() - e1.getX();
                float dy = e2.getY() - e1.getY();
                if (Math.abs(dy) > Math.abs(dx) && Math.abs(dy) > 110) {
                    if (dy > 0) step(1); else step(-1);
                    return true;
                }
                return false;
            }
        });
        root.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                gesture.onTouchEvent(e);
                return true;
            }
        });

        setContentView(root);
    }

    // ---------------- 播放 ----------------

    private File current() { return index >= 0 && index < videos.size() ? videos.get(index) : null; }

    private void playAt(int i) {
        if (videos.isEmpty()) return;
        index = (i + videos.size()) % videos.size();
        File f = current();
        stopAll();
        prepared = false;
        preparedMp = null;
        title.setText(f.getName());
        sub.setText((index + 1) + " / " + videos.size() + "　" + Dl.size(f.length()));
        refreshRail();
        pushHistory(f.getAbsolutePath());
        Journal.log(this, dirMode != null ? Journal.ACT_DRAMA : Journal.ACT_VIDEO,
                f.getName(), f.getAbsolutePath(), "离线播放本地视频", null);
        try {
            vv.setVideoURI(Uri.fromFile(f));
            vv.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override public void onPrepared(MediaPlayer m) {
                    prepared = true;
                    preparedMp = m;
                    m.setLooping(false);
                    applySpeed(m);
                    applyVolume(m);
                    long pos = getPos(current().getAbsolutePath());
                    if (pos > 1000 && pos < m.getDuration() - 3000) m.seekTo((int) pos);
                    m.start();
                    tick();
                }
            });
            vv.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer m) { onEnded(); }
            });
            vv.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override public boolean onError(MediaPlayer m, int w, int e2) {
                    Ui.toast(FeedActivity.this, "这条视频放不了（编码不支持）");
                    return true;
                }
            });
            vv.requestFocus();
        } catch (Throwable t) {
            Ui.toast(this, "视频打不开：" + t.getMessage());
        }
    }

    private void refreshRail() {
        File f = current();
        if (f == null) return;
        final String p = f.getAbsolutePath();
        boolean liked = getBool("likes", p);
        boolean faved = getBool("favs", p);
        railIcon[0].setText(liked ? "♥" : "♡");
        railIcon[0].setTextColor(liked ? 0xFFE8405A : 0xFFFFFFFF);
        railIcon[1].setText(faved ? "⭐" : "☆");
        railIcon[4].setText(SPEEDS[speedIdx].replace("1.0", "1") + "x");
        railIcon[5].setText(muted ? "🔇" : "🔊");

        railWrap[0].setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean on = !getBool("likes", p);
                toggleBool("likes", p);
                Journal.log(FeedActivity.this, Journal.ACT_LIKE, f.getName(), p, on ? "点赞" : "取消点赞", null);
                refreshRail();
            }
        });
        railWrap[1].setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean on = !getBool("favs", p);
                toggleBool("favs", p);
                Journal.log(FeedActivity.this, Journal.ACT_FAV, f.getName(), p, on ? "收藏" : "取消收藏", null);
                refreshRail();
            }
        });
        railWrap[2].setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { editNote(); }
        });
        railWrap[3].setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { share(); }
        });
        railWrap[4].setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { cycleSpeed(); }
        });
        railWrap[5].setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                muted = !muted;
                if (preparedMp != null) applyVolume(preparedMp);
                refreshRail();
            }
        });
    }

    private void editNote() {
        final File f = current();
        if (f == null) return;
        final String p = f.getAbsolutePath();
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setText(getNote(p));
        input.setHint("给这条写个本地备注");
        input.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        new android.app.AlertDialog.Builder(this)
                .setTitle("备注 · " + f.getName())
                .setView(input)
                .setPositiveButton("保存", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        setNote(p, input.getText().toString());
                        Ui.toast(FeedActivity.this, "备注已存本机");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void share() {
        File f = current();
        if (f == null) return;
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("video/*");
            i.putExtra(Intent.EXTRA_STREAM, FileProviderX.uriFor(f));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(Intent.createChooser(i, "分享这条视频"));
            Journal.log(this, Journal.ACT_SHARE, f.getName(), f.getAbsolutePath(), "系统分享本机视频文件", null);
        } catch (Throwable t) {
            Ui.toast(this, "分享不了：" + t.getMessage());
        }
    }

    private void cycleSpeed() {
        speedIdx = (speedIdx + 1) % SPEEDS.length;
        if (preparedMp != null) applySpeed(preparedMp);
        refreshRail();
        Ui.toast(this, "倍速 " + SPEEDS[speedIdx] + "x");
    }

    private void applySpeed(MediaPlayer m) {
        if (Build.VERSION.SDK_INT < 23 || m == null) return;
        try {
            float s = Float.parseFloat(SPEEDS[speedIdx]);
            android.media.PlaybackParams p = m.getPlaybackParams();
            if (p == null) p = new android.media.PlaybackParams();
            p.setSpeed(s);
            m.setPlaybackParams(p);
        } catch (Throwable ignored) { }
    }

    private void applyVolume(MediaPlayer m) {
        if (m == null) return;
        try { m.setVolume(muted ? 0f : 1f, muted ? 0f : 1f); } catch (Throwable ignored) { }
    }

    private int duration() {
        try { return vv.getDuration(); } catch (Throwable t) { return 0; }
    }

    private int position() {
        try { return vv.getCurrentPosition(); } catch (Throwable t) { return 0; }
    }

    private void seekTo(int ms) {
        try { vv.seekTo(ms); } catch (Throwable ignored) { }
    }

    private boolean playing() {
        try { return vv.isPlaying(); } catch (Throwable t) { return false; }
    }

    private void toggle() {
        if (!prepared) return;
        try {
            if (playing()) { vv.pause(); } else { vv.start(); tick(); }
        } catch (Throwable ignored) { }
    }

    private void step(int d) {
        if (videos.isEmpty()) return;
        playAt(index + d);
    }

    private void onEnded() {
        if (index + 1 < videos.size()) playAt(index + 1);
        else playAt(0);
    }

    private void tick() {
        h.removeCallbacks(tk);
        h.postDelayed(tk, 150);
    }

    private final Runnable tk = new Runnable() {
        @Override public void run() {
            try {
                if (!prepared) return;
                int d = duration(), p = position();
                if (d > 0) {
                    bar.setProgress((int) (p * 1000L / d));
                    total.setText(fmt(d));
                }
                cur.setText(fmt(p));
                if (playing()) h.postDelayed(this, 250);
            } catch (Throwable ignored) { }
        }
    };

    private String fmt(int ms) {
        if (ms < 0) ms = 0;
        int s = ms / 1000;
        return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    private void stopAll() {
        h.removeCallbacks(tk);
        try { vv.stopPlayback(); } catch (Throwable ignored) { }
        if (bar != null) bar.setProgress(0);
    }

    @Override protected void onPause() {
        super.onPause();
        try {
            File f = current();
            if (f != null) putPos(f.getAbsolutePath(), playing() ? position() : 0);
            if (playing()) vv.pause();
        } catch (Throwable ignored) { }
    }

    @Override protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        try { vv.stopPlayback(); } catch (Throwable ignored) { }
        preparedMp = null;
        super.onDestroy();
    }
}
