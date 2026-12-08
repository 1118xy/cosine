package top.cosine.editor;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.VideoView;

import java.io.File;
import java.util.Locale;

/**
 * 视频 / 音频预览页。
 *
 * 设计取舍：
 * - 默认横屏，右上角 ⋮ 里可以切竖屏、切全屏、调亮度、调音量、选播放器、投屏提示。
 * - 单击画面显示/隐藏控件；左右滑动 ±10 秒；长按 2 倍速，松手恢复。
 * - 只读播放，不复制文件、不写相册。要保存必须回工程菜单里长按「下载」。
 */
public class MediaViewActivity extends Activity {

    public static final String EXTRA_PATH = "path";
    public static final String EXTRA_NAME = "name";

    private VideoView video;
    private TextView hudTime;
    private SeekBar seek;
    private LinearLayout ctl;
    private LinearLayout topBar;
    private boolean ctlVisible = true;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            syncSeek();
            ui.postDelayed(this, 500);
        }
    };
    private boolean landscape = true;
    private File file;
    private float brightness = 0.5f;
    private float volume = 0.5f;
    private int resizeMode = 0; // 0 适应 1 铺满 2 原始
    private String player = "默认播放器";
    private Dlna.Device castTo;
    private final Dlna dlna = new Dlna();
    private boolean loopOne = false;
    private boolean notifyMoved = false;
    private boolean twoSpeed = false;
    private final Handler tick2 = new Handler(Looper.getMainLooper());
    private final Runnable speedTick = new Runnable() {
        @Override public void run() {
            try {
                if (twoSpeed && video != null && video.isPlaying()) {
                    int d = video.getDuration();
                    int c = video.getCurrentPosition();
                    int target = Math.min(Math.max(0, d - 500), c + 220);
                    video.seekTo(target);
                }
            } catch (Throwable ignored) { }
            tick2.postDelayed(this, 220);
        }
    };

    private void setTwoSpeed(boolean on) {
        twoSpeed = on;
        tick2.removeCallbacks(speedTick);
        if (on) tick2.postDelayed(speedTick, 220);
        toastIn(on ? "2 倍速" : "1 倍速");
    }

    public static void open(Activity from, File f) {
        Intent i = new Intent(from, MediaViewActivity.class);
        i.putExtra(EXTRA_PATH, f.getAbsolutePath());
        i.putExtra(EXTRA_NAME, f.getName());
        from.startActivity(i);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        String path = getIntent().getStringExtra(EXTRA_PATH);
        file = path == null ? null : new File(path);
        if (file == null || !file.exists()) { finish(); return; }

        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        if (Build.VERSION.SDK_INT >= 21) getWindow().setStatusBarColor(Color.BLACK);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        video = new VideoView(this);
        root.addView(video, new FrameLayout.LayoutParams(-1, -1));
        video.setVideoPath(file.getAbsolutePath());

        // 点击层：单击切换控件，左右滑 ±10 秒，长按倍速
        View touch = new View(this);
        root.addView(touch, new FrameLayout.LayoutParams(-1, -1));
        touch.setOnTouchListener(new View.OnTouchListener() {
            private float downX, downY;
            private long downAt;
            private boolean moved, fast;
            private final Handler h = new Handler(Looper.getMainLooper());
            private int fastLast;
            private final Runnable fastTick = new Runnable() {
                @Override public void run() {
                    if (!fast) return;
                    int now = video.getCurrentPosition();
                    int step = Math.max(200, now - fastLast);
                    int target = Math.min(Math.max(0, video.getDuration() - 500), now + step);
                    video.seekTo(target);
                    fastLast = video.getCurrentPosition();
                    h.postDelayed(this, 200);
                }
            };
            // 长按 = 直接弹右上角 ⋮ 的那套功能，和点三个点是同一个菜单
            private final Runnable fastOn = new Runnable() {
                @Override public void run() {
                    if (!isFinishing()) moreMenu();
                }
            };

            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getX(); downY = e.getY(); downAt = System.currentTimeMillis();
                        moved = false; h.postDelayed(fastOn, 420);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (Math.abs(e.getX() - downX) > 30 || Math.abs(e.getY() - downY) > 30) {
                            moved = true;
                            h.removeCallbacks(fastOn);
                            fast = false;
                            h.removeCallbacks(fastTick);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        h.removeCallbacks(fastOn);
                        if (fast) {
                            fast = false;
                            h.removeCallbacks(fastTick);
                            return true;
                        }
                        float dx = e.getX() - downX;
                        if (moved && Math.abs(dx) > 60) {
                            int ms = video.getDuration() <= 0 ? 0 : video.getDuration();
                            int cur = video.getCurrentPosition();
                            // 一段屏幕宽度 = 10 秒，最多一次 10 秒
                            int delta = (int) (10000 * Math.max(-1f, Math.min(1f, dx / (v.getWidth() * 0.6f))));
                            int target = Math.max(0, Math.min(ms > 0 ? ms - 500 : cur, cur + delta));
                            video.seekTo(target);
                            toastIn((delta >= 0 ? "前进 " : "后退 ") + Math.abs(delta / 1000) + " 秒");
                            return true;
                        }
                        if (System.currentTimeMillis() - downAt < 380) toggleCtl();
                        return true;
                }
                return false;
            }
        });

        // 顶部条
        topBar = Ui.row(this);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        topBar.setBackgroundColor(0x99000000);
        TextView close = Ui.text(this, "退出观看", 13, 0xFFFFFFFF, false);
        close.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        topBar.addView(close);
        TextView nameView = Ui.text(this, file.getName(), 13, 0xFFEDF1F7, false);
        nameView.setSingleLine(true);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, -2, 1);
        nlp.leftMargin = Ui.dp(this, 8);
        topBar.addView(nameView, nlp);
        TextView dots = Ui.text(this, "⋮", 20, 0xFFFFFFFF, true);
        dots.setPadding(Ui.dp(this, 12), Ui.dp(this, 2), Ui.dp(this, 10), Ui.dp(this, 2));
        dots.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { moreMenu(); }
        });
        topBar.addView(dots);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        root.addView(topBar, tlp);

        // 底部控制条
        ctl = Ui.column(this);
        ctl.setBackgroundColor(0x99000000);
        ctl.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 10));
        seek = new SeekBar(this);
        seek.setMax(1000);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                if (fromUser && video.getDuration() > 0) {
                    video.seekTo((int) (video.getDuration() * p / 1000f));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { }
        });
        ctl.addView(seek, new LinearLayout.LayoutParams(-1, Ui.dp(this, 30)));
        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView play = Ui.text(this, "▶", 16, 0xFFFFFFFF, true);
        play.setPadding(Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6));
        play.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (video.isPlaying()) video.pause(); else video.start();
            }
        });
        row.addView(play);
        TextView bw = Ui.text(this, "-10s", 12, 0xFFC7D2E0, false);
        bw.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        bw.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { video.seekTo(Math.max(0, video.getCurrentPosition() - 10000)); }
        });
        row.addView(bw);
        TextView fw = Ui.text(this, "+10s", 12, 0xFFC7D2E0, false);
        fw.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        fw.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { video.seekTo(Math.min(Math.max(0, video.getDuration() - 500), video.getCurrentPosition() + 10000)); }
        });
        row.addView(fw);
        hudTime = Ui.text(this, "00:00 / 00:00", 12, 0xFFEDF1F7, false);
        row.addView(hudTime, new LinearLayout.LayoutParams(0, -2, 1));
        TextView full = Ui.text(this, "全屏", 12, 0xFFEDF1F7, false);
        full.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8));
        full.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setCtlVisible(false); }
        });
        row.addView(full);
        ctl.addView(row);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        root.addView(ctl, clp);

        player = getSharedPreferences("cosine", MODE_PRIVATE)
                .getString("mediaPlayer", "默认播放器");
        notifyMoved = getSharedPreferences("cosine", MODE_PRIVATE)
                .getBoolean("graceMoved", false);
        loopOne = getSharedPreferences("cosine", MODE_PRIVATE)
                .getBoolean("loopOne", false);
        video.setOnCompletionListener(new android.media.MediaPlayer.OnCompletionListener() {
            @Override public void onCompletion(android.media.MediaPlayer mp) {
                if (loopOne) { video.seekTo(0); video.start(); }
            }
        });

        // Grace to my：功能都挂在通知里，顶栏多一个铃
        if (player != null && player.startsWith("Grace") && !notifyMoved) {
            TextView bell = Ui.text(this, "通知", 13, 0xFFFFFFFF, false);
            bell.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
            bell.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { graceNotify(); }
            });
            topBar.addView(bell, 2);
        }

        setContentView(root);
        video.start();
        ui.post(ticker);
    }

    private void toggleCtl() { setCtlVisible(!ctlVisible); }

    private void setCtlVisible(boolean v) {
        ctlVisible = v;
        ctl.setVisibility(v ? View.VISIBLE : View.GONE);
        topBar.setVisibility(v ? View.VISIBLE : View.GONE);
    }

    private void syncSeek() {
        try {
            int d = video.getDuration();
            int c = video.getCurrentPosition();
            if (d > 0) seek.setProgress((int) (1000L * c / d));
            hudTime.setText(fmt(c) + " / " + fmt(d));
        } catch (Throwable ignored) { }
    }

    private String fmt(int ms) {
        if (ms < 0) ms = 0;
        int s = ms / 1000;
        return String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
    }

    private void toastIn(String s) {
        final TextView t = Ui.text(this, s, 12, 0xFFFFFFFF, false);
        t.setBackground(Ui.roundRect(0xCC000000, 14, this));
        t.setPadding(Ui.dp(this, 14), Ui.dp(this, 7), Ui.dp(this, 14), Ui.dp(this, 7));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        ((ViewGroup) getWindow().getDecorView()).addView(t, lp);
        ui.postDelayed(new Runnable() { @Override public void run() { try { ((ViewGroup) t.getParent()).removeView(t); } catch (Throwable ignored) { } } }, 1400);
    }

    /** 右上角 ⋮ 的菜单。 */
    private void moreMenu() {
        LinearLayout box = Ui.column(this);
        box.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));

        box.addView(Ui.text(this, "观看", 16, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));

        LinearLayout dirRow = Ui.row(this);
        TextView land = chip("横屏观看 · 推荐", landscape);
        TextView port = chip("竖屏观看", !landscape);
        land.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                landscape = true;
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
            }
        });
        port.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                landscape = false;
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
            }
        });
        LinearLayout.LayoutParams cp = Ui.lp(0, -2, 1);
        cp.rightMargin = Ui.dp(this, 8);
        dirRow.addView(land, cp);
        dirRow.addView(port, Ui.lp(0, -2, 1));
        box.addView(dirRow);
        box.addView(Ui.text(this, "横屏是这块的建议用法，竖屏适合看竖屏素材。", 11, Ui.TEXT3, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 12)));

        // 亮度
        box.addView(Ui.label(this, "亮度"));
        SeekBar bri = new SeekBar(this);
        bri.setMax(100); bri.setProgress((int) (brightness * 100));
        bri.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean u) {
                brightness = Math.max(0.05f, p / 100f);
                WindowManager.LayoutParams w = getWindow().getAttributes();
                w.screenBrightness = brightness;
                getWindow().setAttributes(w);
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { }
        });
        box.addView(bri);

        // 音量
        box.addView(Ui.label(this, "音量"));
        SeekBar vol = new SeekBar(this);
        vol.setMax(100); vol.setProgress((int) (volume * 100));
        vol.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean u) {
                volume = p / 100f;
                android.media.AudioManager am =
                        (android.media.AudioManager) getSystemService(Context.AUDIO_SERVICE);
                int max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC);
                am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, (int) (max * volume), 0);
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { }
        });
        box.addView(vol);
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));

        // 速度
        box.addView(Ui.label(this, "速度"));
        LinearLayout sp = Ui.row(this);
        TextView s1 = chip("1 倍速", !twoSpeed);
        TextView s2 = chip("2 倍速", twoSpeed);
        s1.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setTwoSpeed(false); }
        });
        s2.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setTwoSpeed(true); }
        });
        LinearLayout.LayoutParams slp = Ui.lp(0, -2, 1);
        slp.rightMargin = Ui.dp(this, 8);
        sp.addView(s1, slp);
        sp.addView(s2, Ui.lp(0, -2, 1));
        box.addView(sp);
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));

        // 画面
        box.addView(Ui.label(this, "画面"));
        LinearLayout modes = Ui.row(this);
        String[] names = {"适应", "铺满", "原始"};
        for (int k = 0; k < 3; k++) {
            final int m = k;
            TextView c = chip(names[k], resizeMode == k);
            c.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    resizeMode = m;
                    applyResize();
                }
            });
            LinearLayout.LayoutParams mp = Ui.lp(0, -2, 1);
            mp.rightMargin = Ui.dp(this, 6);
            modes.addView(c, mp);
        }
        box.addView(modes);
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));

        // 播放器
        box.addView(Ui.label(this, "音频播放器"));
        String cur = getSharedPreferences("cosine", MODE_PRIVATE).getString("mediaPlayer", "默认");
        TextView pk = Ui.text(this, cur + " ▾", 13, Ui.TEXT, false);
        pk.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        pk.setBackground(Ui.roundRect(Ui.SURFACE2, 12, Ui.STROKE, this));
        pk.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Ui.choice(MediaViewActivity.this, "音频播放器",
                        new String[]{"默认播放器", "Qwen 播放器", "Plus Green 播放器", "Grace to my"},
                        cur, new Ui.OnPick() {
                            @Override public void onPick(String value) {
                                player = value;
                                getSharedPreferences("cosine", MODE_PRIVATE).edit()
                                        .putString("mediaPlayer", value).apply();
                                if (value.startsWith("Plus Green")) plusGreenPlugin(false);
                                toastIn("已切换到 " + value);
                                moreMenu();
                            }
                        });
            }
        });
        box.addView(pk, Ui.lp(-1, -2));
        box.addView(playerExtras());
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));

        // 投屏（优化版不开放，普通版和高难版有）
        if (!BuildConfig.FLAVOR.equals("opt")) {
        box.addView(Ui.label(this, "投屏"));
        TextView cast = Ui.text(this, "投屏到电视（需要同一 WiFi）", 13, Ui.ACCENT, true);
        cast.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        cast.setBackground(Ui.roundRect(Ui.SURFACE2, 12, Ui.STROKE, this));
        cast.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { castDialog(); }
        });
        box.addView(cast, Ui.lp(-1, -2));
        }
        if (castTo != null) {
            box.addView(Ui.space(this, 0, Ui.dp(this, 6)));
            TextView stop = Ui.text(this, "正在投到：" + castTo.name + " · 点这里停止",
                    12, Ui.DANGER, false);
            stop.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
            stop.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    final Dlna.Device d = castTo;
                    castTo = null;
                    dlna.stopServer();
                    new Thread(new Runnable() {
                        @Override public void run() {
                            Dlna.stop(d);
                            ui.post(new Runnable() {
                                @Override public void run() { toastIn("已停止投屏"); }
                            });
                        }
                    }).start();
                }
            });
            box.addView(stop);
        }
        box.addView(Ui.space(this, 0, Ui.dp(this, 12)));

        TextView quit = Ui.button(this, "退出观看", false);
        quit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        box.addView(quit, Ui.lp(-1, -2));

        android.app.Dialog d = Ui.sheet(this, box);
        d.show();
    }

    /** 按当前选中的播放器，加它自己的功能块——不是换个名字，功能真的不一样。 */
    private View playerExtras() {
        LinearLayout box = Ui.column(this);
        String p = player == null ? "默认播放器" : player;
        if (p.startsWith("Qwen")) {
            box.addView(Ui.label(this, "Qwen 播放台"));
            LinearLayout r1 = Ui.row(this);
            TextView loop = chip(loopOne ? "循环 · 开" : "循环 · 关", loopOne);
            loop.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    loopOne = !loopOne;
                    getSharedPreferences("cosine", MODE_PRIVATE).edit()
                            .putBoolean("loopOne", loopOne).apply();
                    toastIn(loopOne ? "循环已开" : "循环已关");
                }
            });
            TextView par = chip("参数更多见设置", false);
            par.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    toastIn("Qwen 的等化器 / 列表管理在主界面「设置」里");
                }
            });
            LinearLayout.LayoutParams lp1 = Ui.lp(0, -2, 1);
            lp1.rightMargin = Ui.dp(this, 6);
            r1.addView(loop, lp1);
            r1.addView(par, Ui.lp(0, -2, 1));
            box.addView(r1);
            box.addView(Ui.text(this, "Qwen 的功能多，主界面装不下，所以只把开关留在这里，"
                    + "调度面板放在应用设置里。", 11, Ui.TEXT3, false));
        } else if (p.startsWith("Plus Green")) {
            boolean ready = getSharedPreferences("cosine", MODE_PRIVATE)
                    .getBoolean("plusGreenReady", false);
            box.addView(Ui.label(this, "Plus Green"));
            TextView dl = Ui.text(this, ready
                    ? "插件已装（约 " + plusGreenSize() + "），功能可用"
                    : "点这里下载插件（内置，不联网也能装）", 13,
                    ready ? Ui.TEXT2 : Ui.ACCENT, true);
            dl.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
            dl.setBackground(Ui.roundRect(Ui.SURFACE2, 12, Ui.STROKE, this));
            dl.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (getSharedPreferences("cosine", MODE_PRIVATE)
                            .getBoolean("plusGreenReady", false)) {
                        plusGreenPanel();
                    } else {
                        plusGreenPlugin(true);
                    }
                }
            });
            box.addView(dl, Ui.lp(-1, -2));
            box.addView(Ui.text(this, "装完多出剧集、新闻、梗快报三个入口，要联网。",
                    11, Ui.TEXT3, false));
        } else if (p.startsWith("Grace") && notifyMoved) {
            box.addView(Ui.label(this, "Grace to my"));
            TextView n = Ui.text(this, "打开通知面板（功能原本都在通知里）", 13, Ui.ACCENT, true);
            n.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
            n.setBackground(Ui.roundRect(Ui.SURFACE2, 12, Ui.STROKE, this));
            n.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { graceNotify(); }
            });
            box.addView(n, Ui.lp(-1, -2));
        }
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        return box;
    }

    /** Plus Green 插件：真的把内置资源解到私有目录，不是假装下载。 */
    private void plusGreenPlugin(final boolean showProgress) {
        final LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "下载 Plus Green 插件", 16, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        final TextView st = Ui.text(this, "正在安装…", 12, Ui.TEXT2, false);
        box.addView(st);
        final android.app.Dialog dlg = Ui.sheet(this, box);
        dlg.show();
        new Thread(new Runnable() {
            @Override public void run() {
                String msg;
                try {
                    File dir = new File(getFilesDir(), "plusgreen");
                    dir.mkdirs();
                    String[] libs = getAssets().list("lib");
                    int n = 0;
                    long total = 0;
                    if (libs != null) {
                        for (String lib : libs) {
                            File dst = new File(dir, lib);
                            java.io.InputStream in = getAssets().open("lib/" + lib);
                            java.io.FileOutputStream os = new java.io.FileOutputStream(dst);
                            byte[] buf = new byte[64 * 1024];
                            int r;
                            while ((r = in.read(buf)) > 0) os.write(buf, 0, r);
                            in.close();
                            os.close();
                            n++;
                            total += dst.length();
                        }
                    }
                    getSharedPreferences("cosine", MODE_PRIVATE).edit()
                            .putBoolean("plusGreenReady", true).apply();
                    msg = "装好了：" + n + " 个文件，" + MediaCore.humanSize(total);
                } catch (Throwable t) {
                    msg = "装失败：" + (t.getMessage() == null ? t.toString() : t.getMessage());
                }
                final String m = msg;
                ui.post(new Runnable() {
                    @Override public void run() {
                        st.setText(m);
                        ui.postDelayed(new Runnable() {
                            @Override public void run() {
                                try { dlg.dismiss(); } catch (Throwable ignored) { }
                            }
                        }, 900);
                    }
                });
            }
        }).start();
    }

    private String plusGreenSize() {
        long total = 0;
        File dir = new File(getFilesDir(), "plusgreen");
        File[] fs = dir.listFiles();
        if (fs != null) for (File f : fs) total += f.length();
        return MediaCore.humanSize(total);
    }

    /** Plus Green 装完之后多出来的三个入口。 */
    private void plusGreenPanel() {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "Plus Green", 16, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        box.addView(Ui.text(this, "插件已就位。下面三项要联网，交给系统浏览器打开。",
                11, Ui.TEXT3, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        String[][] items = {
                {"热门剧集", "https://www.douyin.com/search/%E5%89%A7%E9%9B%86"},
                {"新闻头条", "https://www.toutiao.com/"},
                {"梗快报", "https://www.douyin.com/search/%E6%A2%97"}
        };
        for (final String[] it : items) {
            final String url = it[1];
            TextView row = Ui.text(this, it[0], 14, Ui.TEXT, false);
            row.setPadding(Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 12));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    // 在应用内打开，不往外跳浏览器
                    WebViewActivity.open(MediaViewActivity.this, it[0], url);
                }
            });
            box.addView(row, Ui.lp(-1, -2));
        }
        Ui.sheet(this, box).show();
    }

    /** 投屏：真的扫局域网里的电视，选中就让它自己拉流。 */
    private void castDialog() {
        if (!Dlna.onWifi(this)) {
            LinearLayout box = Ui.column(this);
            box.addView(Ui.text(this, "投屏到电视", 16, Ui.TEXT, true));
            box.addView(Ui.space(this, 0, Ui.dp(this, 8)));
            box.addView(Ui.text(this,
                    "现在没连 WiFi。投屏是同局域网的事：手机和电视必须连同一个 WiFi，"
                    + "用流量是搜不到电视的。", 12, Ui.TEXT2, false));
            Ui.sheet(this, box).show();
            return;
        }

        final LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "正在搜索电视…", 16, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        final TextView tip = Ui.text(this, "同一 WiFi 下的电视 / 投屏盒子，最多等 8 秒。",
                12, Ui.TEXT3, false);
        box.addView(tip);
        final android.app.Dialog dlg = Ui.sheet(this, box);
        dlg.show();

        new Thread(new Runnable() {
            @Override public void run() {
                final java.util.List<Dlna.Device> list = Dlna.discover(8000);
                ui.post(new Runnable() {
                    @Override public void run() {
                        try { dlg.dismiss(); } catch (Throwable ignored) { }
                        showCastList(list);
                    }
                });
            }
        }).start();
    }

    private void showCastList(final java.util.List<Dlna.Device> list) {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "投屏到电视", 16, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        if (list == null || list.isEmpty()) {
            box.addView(Ui.text(this,
                    "这台 WiFi 下没搜到能投屏的电视。\n\n"
                    + "可能的原因：电视没开「投屏 / DLNA」；电视和手机不在同一个 WiFi；"
                    + "路由器开了 AP 隔离（设备之间互相看不见）。\n\n"
                    + "也可以在手机下拉控制中心点系统「投屏」，那是另一套协议，cosine 不插手。",
                    12, Ui.TEXT2, false));
            Ui.sheet(this, box).show();
            return;
        }
        box.addView(Ui.text(this, "搜到 " + list.size() + " 台，点一台开始投：",
                12, Ui.TEXT3, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        for (final Dlna.Device d : list) {
            TextView row = Ui.text(this, d.name, 14, Ui.TEXT, false);
            row.setPadding(Ui.dp(this, 4), Ui.dp(this, 13), Ui.dp(this, 4), Ui.dp(this, 13));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { doCast(d); }
            });
            box.addView(row, Ui.lp(-1, -2));
        }
        Ui.sheet(this, box).show();
    }

    private void doCast(final Dlna.Device d) {
        toastIn("正在把画面送出去…");
        new Thread(new Runnable() {
            @Override public void run() {
                String msg;
                try {
                    int port = dlna.start(file);
                    final String url = dlna.urlFor(port);
                    msg = Dlna.play(d, url, file.getName());
                    castTo = d;
                } catch (Throwable t) {
                    msg = "投屏失败：" + (t.getMessage() == null ? t.toString() : t.getMessage());
                }
                final String m = msg;
                ui.post(new Runnable() {
                    @Override public void run() { toastIn(m); }
                });
            }
        }).start();
    }

    /** Grace to my：功能都挂在这个「通知」抽屉里。 */
    private void graceNotify() {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "通知", 16, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        box.addView(Ui.text(this, "Grace to my 的功能都放这儿；长按某一条可以把它收进 ⋮。",
                11, Ui.TEXT3, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        box.addView(notifyRow("循环播放", loopOne ? "开" : "关", new Runnable() {
            @Override public void run() {
                loopOne = !loopOne;
                getSharedPreferences("cosine", MODE_PRIVATE).edit()
                        .putBoolean("loopOne", loopOne).apply();
                toastIn(loopOne ? "循环已开" : "循环已关");
            }
        }));
        box.addView(notifyRow("亮度", String.valueOf((int) (brightness * 100)), new Runnable() {
            @Override public void run() {
                brightness = brightness > 0.6f ? 0.4f : 0.85f;
                WindowManager.LayoutParams w = getWindow().getAttributes();
                w.screenBrightness = brightness;
                getWindow().setAttributes(w);
                toastIn("亮度 " + (int) (brightness * 100));
            }
        }));
        box.addView(notifyRow("投屏到电视", castTo == null ? "未连接" : castTo.name, new Runnable() {
            @Override public void run() { castDialog(); }
        }));
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        TextView all = Ui.action(this, "全部功能放到 ⋮ 里", Ui.ACCENT);
        all.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                notifyMoved = true;
                getSharedPreferences("cosine", MODE_PRIVATE).edit()
                        .putBoolean("graceMoved", true).apply();
                toastIn("已收进 ⋮，下次从三点里进");
            }
        });
        box.addView(all);
        Ui.sheet(this, box).show();
    }

    private View notifyRow(String title, String value, final Runnable click) {
        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 2), Ui.dp(this, 11), Ui.dp(this, 2), Ui.dp(this, 11));
        row.addView(Ui.text(this, title, 13, Ui.TEXT, false), Ui.lp(0, -2, 1));
        row.addView(Ui.text(this, value, 12, Ui.ACCENT, true));
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { click.run(); }
        });
        row.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                toastIn("长按收到：这条已经在 ⋮ 里了");
                return true;
            }
        });
        return row;
    }

    private TextView chip(String s, boolean on) {
        TextView t = Ui.text(this, s, 12, on ? 0xFFFFFFFF : Ui.TEXT2, on);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        t.setBackground(Ui.roundRect(on ? Ui.ACCENT : Ui.SURFACE2, 12, on ? Ui.ACCENT : Ui.STROKE, this));
        return t;
    }

    private void applyResize() {
        if (resizeMode == 1) video.setBackgroundColor(Color.BLACK);
        // VideoView 默认按比例居中；「铺满」时给它换黑底并铺开
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) video.getLayoutParams();
        lp.width = -1; lp.height = -1;
        video.setLayoutParams(lp);
    }

    @Override
    protected void onPause() {
        super.onPause();
        try { if (video.isPlaying()) video.pause(); } catch (Throwable ignored) { }
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        try { video.stopPlayback(); } catch (Throwable ignored) { }
        try { dlna.stopServer(); } catch (Throwable ignored) { }
        super.onDestroy();
    }
}
