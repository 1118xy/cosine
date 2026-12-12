package top.cosine.editor;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;
import java.util.HashMap;
import java.util.Locale;

/**
 * 创作台：音频、图片、视频、文字四块合在一起。
 * 音视频走 ffmpeg，图片走 Bitmap，文字走本地 OCR 模型。全部离线。
 */
public class StudioActivity extends Activity implements MediaCore.UiCb {

    private static final int REQ_MAIN = 2001;
    private static final int REQ_SECOND = 2002;
    private static final int REQ_IMAGE = 2003;
    private static final int REQ_VIDEO_AUDIO = 2004;

    private LinearLayout body;
    private LinearLayout tabRow;
    private LinearLayout paramBox;
    private TextView statusText;
    private TextView resultText;
    private TextView fileTitle;
    private TextView fileMeta;
    private ProgressBar bar;
    private Button startBtn;
    private TextView[] tabViews = new TextView[4];
    private final String[] TAB_KEYS = {"audio", "image", "video", "text"};
    private final String[] TAB_NAMES = {"音频", "图片", "视频", "文字"};

    private String tab = "audio";
    private File src;
    private File src2;
    private String srcName = "";
    private String src2Name = "";
    private double srcDuration = 0;
    private int srcW = 0;
    private int srcH = 0;
    private boolean busy = false;
    private Bitmap lastBitmap;
    private File lastResult;
    private final HashMap<String, String> opt = new HashMap<>();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);
        // 创作台（修改图片 / 音频 / 视频）一律横屏：竖着放不下时间线和参数
        try {
            setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        } catch (Throwable ignored) { }
        setContentView(buildShell());
        selectTab("audio");
    }

    // ---------------- 骨架 ----------------

    private View buildShell() {
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        root.setFitsSystemWindows(true);

        // 顶栏
        LinearLayout header = Ui.row(this);
        header.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 6));
        TextView back = Ui.text(this, "‹ 返回", 14, Ui.TEXT2, true);
        back.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        header.addView(back);
        LinearLayout titles = Ui.column(this);
        titles.addView(Ui.text(this, "创作台", 18, Ui.TEXT, true));
        titles.addView(Ui.text(this, "音频 图片 视频 文字", 11, Ui.TEXT3, false));
        LinearLayout.LayoutParams tlp = Ui.lp(0, -2, 1);
        tlp.leftMargin = Ui.dp(this, 10);
        header.addView(titles, tlp);
        TextView diagBtn = Ui.action(this, "诊断", Ui.ACCENT);
        diagBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { diagnose(); }
        });
        header.addView(diagBtn);
        TextView dirBtn = Ui.action(this, "保存位置", Ui.ACCENT);
        dirBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showSaveDir(); }
        });
        header.addView(dirBtn);
        root.addView(header);

        // 分区标签
        tabRow = Ui.row(this);
        tabRow.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
        for (int i = 0; i < TAB_KEYS.length; i++) {
            final String key = TAB_KEYS[i];
            TextView t = Ui.text(this, TAB_NAMES[i], 14, Ui.TEXT2, false);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(this, 9), 0, Ui.dp(this, 9));
            LinearLayout.LayoutParams lp = Ui.lp(0, -2, 1);
            lp.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
            t.setBackground(Ui.roundRect(Ui.SURFACE2, 10, Ui.STROKE, this));
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { selectTab(key); }
            });
            tabViews[i] = t;
            tabRow.addView(t, lp);
        }
        root.addView(tabRow);

        // 安卓 5 / 6 没有 ffmpeg 引擎，一进来就把话说明白，别让用户以为是自己的文件坏了
        String note = Compat.featureNote();
        if (note != null) {
            TextView warn = Ui.text(this, note, 11, 0xFF8A6D1F, false);
            warn.setLineSpacing(Ui.dp(this, 2), 1f);
            warn.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
            warn.setBackground(Ui.roundRect(0xFFFFF6DC, 8, 0xFFF0DFAE, this));
            LinearLayout.LayoutParams wlp = Ui.lp(-1, -2);
            wlp.setMargins(Ui.dp(this, 12), 0, Ui.dp(this, 12), Ui.dp(this, 6));
            root.addView(warn, wlp);
        }
        Ui.divider(root, this);

        // 内容
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setFillViewport(true);
        body = Ui.column(this);
        body.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 16));
        sv.addView(body, new ViewGroup.LayoutParams(-1, -2));
        LinearLayout.LayoutParams slp = Ui.lp(-1, 0, 1);
        root.addView(sv, slp);

        // 底栏
        LinearLayout bottom = Ui.column(this);
        bottom.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 14));
        bottom.setBackgroundColor(Ui.BG);
        Ui.divider(bottom, this);
        Ui.Space gap = new Ui.Space(this, 0, Ui.dp(this, 8));
        bottom.addView(gap);
        resultText = Ui.text(this, "", 12, Ui.TEXT2, false);
        resultText.setVisibility(View.GONE);
        bottom.addView(resultText);
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(0);
        bar.setVisibility(View.GONE);
        LinearLayout.LayoutParams blp = Ui.lp(-1, Ui.dp(this, 4));
        blp.topMargin = Ui.dp(this, 6);
        bottom.addView(bar, blp);
        statusText = Ui.text(this, "选一个文件开始", 12, Ui.TEXT3, false);
        LinearLayout.LayoutParams stlp = Ui.lp(-1, -2);
        stlp.topMargin = Ui.dp(this, 6);
        bottom.addView(statusText, stlp);
        startBtn = Ui.button(this, "开始处理", true);
        startBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (busy) {
                    MediaCore.cancel();
                    toast("已请求停止");
                } else {
                    start();
                }
            }
        });
        LinearLayout.LayoutParams blp2 = Ui.lp(-1, -2);
        blp2.topMargin = Ui.dp(this, 6);
        bottom.addView(startBtn, blp2);
        root.addView(bottom);

        return root;
    }

    private void selectTab(String key) {
        tab = key;
        for (int i = 0; i < TAB_KEYS.length; i++) {
            boolean on = TAB_KEYS[i].equals(key);
            tabViews[i].setTextColor(on ? 0xFFFFFFFF : Ui.TEXT2);
            tabViews[i].setTypeface(on ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
            tabViews[i].setBackground(Ui.roundRect(on ? Ui.ACCENT : Ui.SURFACE2, 10,
                    on ? Ui.ACCENT : Ui.STROKE, this));
        }
        body.removeAllViews();
        resultText.setVisibility(View.GONE);
        src2 = null;
        src2Name = "";
        if (key.equals("audio")) { buildAudio(); startBtn.setText("开始处理"); }
        else if (key.equals("image")) { buildImage(); startBtn.setText("生成图片"); }
        else if (key.equals("video")) { buildVideo(); startBtn.setText("开始处理"); }
        else { buildText(); startBtn.setText("识别文字"); }
        setStatus(src == null ? "选一个文件开始" : "已选：" + srcName);
    }

    // ---------------- 通用控件 ----------------

    private LinearLayout card() {
        LinearLayout c = Ui.column(this);
        c.setBackground(Ui.roundRect(Ui.SURFACE, 14, Ui.STROKE, this));
        c.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.bottomMargin = Ui.dp(this, 12);
        c.setLayoutParams(lp);
        return c;
    }

    private TextView sectionTitle(String s) {
        TextView t = Ui.text(this, s, 13, Ui.TEXT, true);
        t.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 8));
        return t;
    }

    /** 文件选择卡。 */
    private View fileCard(final boolean secondary, String label) {
        LinearLayout c = card();
        LinearLayout top = Ui.row(this);
        fileTitle = Ui.text(this, label, 13, Ui.TEXT, true);
        top.addView(fileTitle, Ui.lp(0, -2, 1));
        TextView pick = Ui.action(this, secondary ? "换第二个文件" : "选择文件", Ui.ACCENT);
        pick.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openPicker(secondary ? REQ_SECOND : REQ_MAIN, tab); }
        });
        top.addView(pick);
        c.addView(top);
        fileMeta = Ui.text(this, secondary
                ? (src2 == null ? "还没有选择第二个文件" : src2Name)
                : (src == null ? "支持 mp3、wav、m4a、flac、mp4、mov 等" : srcName + "  ·  " + MediaCore.humanSize(src.length())
                + (srcDuration > 0 ? "  ·  " + MediaCore.humanTime(srcDuration) : "")), 12, Ui.TEXT3, false);
        fileMeta.setPadding(0, Ui.dp(this, 6), 0, 0);
        c.addView(fileMeta);
        return c;
    }

    private LinearLayout rowLabel(String label) {
        LinearLayout r = Ui.row(this);
        r.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 4));
        r.addView(Ui.text(this, label, 13, Ui.TEXT2, false), Ui.lp(0, -2, 1));
        return r;
    }

    private EditText numField(String key, String def, String hint) {
        EditText e = Ui.input(this, hint);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL
                | InputType.TYPE_NUMBER_FLAG_SIGNED);
        e.setText(opt(key, def));
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { opt.put(key, s.toString().trim()); }
        });
        return e;
    }

    private TextView valuePick(final String key, final String[] items, String def) {
        return valuePick(key, items, def, null);
    }

    private TextView valuePick(final String key, final String[] items, String def,
                              final Runnable onChange) {
        final String cur = opt(key, def);
        final TextView v = Ui.text(this, cur, 14, Ui.ACCENT, true);
        v.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9));
        v.setBackground(Ui.roundRect(Ui.SURFACE2, 9, Ui.STROKE, this));
        v.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) {
                Ui.choice(StudioActivity.this, "选一个", items, opt(key, items[0]), new Ui.OnPick() {
                    @Override public void onPick(String value) {
                        opt.put(key, value);
                        v.setText(value);
                        if (onChange != null) onChange.run();
                    }
                });
            }
        });
        return v;
    }

    /** 可横向滑动的模式选择条。 */
    private View chipBar(final String[] items, final String key, String def, final Runnable onChange) {
        opt.put(key, opt(key, def));
        HorizontalScrollView hv = new HorizontalScrollView(this);
        hv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = Ui.row(this);
        for (final String it : items) {
            final TextView t = Ui.text(this, it, 13, it.equals(opt(key, def)) ? 0xFFFFFFFF : Ui.TEXT2,
                    it.equals(opt(key, def)));
            t.setPadding(Ui.dp(this, 13), Ui.dp(this, 8), Ui.dp(this, 13), Ui.dp(this, 8));
            t.setBackground(Ui.roundRect(it.equals(opt(key, def)) ? Ui.ACCENT : Ui.SURFACE2, 999,
                    it.equals(opt(key, def)) ? Ui.ACCENT : Ui.STROKE, this));
            LinearLayout.LayoutParams lp = Ui.lp(-2, -2);
            lp.rightMargin = Ui.dp(this, 7);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    opt.put(key, it);
                    ViewGroup parent = (ViewGroup) t.getParent();
                    for (int i = 0; i < parent.getChildCount(); i++) {
                        TextView o = (TextView) parent.getChildAt(i);
                        boolean on = o.getText().toString().equals(it);
                        o.setTextColor(on ? 0xFFFFFFFF : Ui.TEXT2);
                        o.setTypeface(on ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
                        o.setBackground(Ui.roundRect(on ? Ui.ACCENT : Ui.SURFACE2, 999,
                                on ? Ui.ACCENT : Ui.STROKE, StudioActivity.this));
                    }
                    if (onChange != null) onChange.run();
                }
            });
            row.addView(t, lp);
        }
        hv.addView(row);
        return hv;
    }

    // ---------------- 音频 ----------------

    private static final String[] AUDIO_MODES = {"裁剪", "变速", "变调", "音量", "淡入淡出",
            "响度归一", "降噪", "转格式", "提取音轨", "混音"};

    private void buildAudio() {
        body.addView(fileCard(false, "音频文件"));

        LinearLayout m = card();
        m.addView(sectionTitle("要做什么"));
        m.addView(chipBar(AUDIO_MODES, "audioMode", "裁剪", new Runnable() {
            @Override public void run() { refreshParams(); }
        }));
        body.addView(m);

        paramBox = card();
        body.addView(paramBox);
        refreshAudioParams();

        LinearLayout tip = card();
        tip.addView(Ui.text(this, "输出是 m4a 或按你选的格式，全部存在 Cosine/studio 里。"
                + "处理时长和文件大小成正比，长视频请插着电。", 12, Ui.TEXT3, false));
        body.addView(tip);
    }

    private void refreshAudioParams() {
        if (paramBox == null || !tab.equals("audio")) return;
        paramBox.removeAllViews();
        paramBox.addView(sectionTitle("参数"));
        String mode = opt("audioMode", "裁剪");
        if (mode.equals("裁剪")) {
            paramBox.addView(rowLabel("从第几秒开始"));
            paramBox.addView(numField("aStart", "0", "例如 12"));
            paramBox.addView(rowLabel("到第几秒结束（0 表示到结尾）"));
            paramBox.addView(numField("aEnd", "0", "例如 45"));
        } else if (mode.equals("变速")) {
            paramBox.addView(rowLabel("倍速（0.5 到 4）"));
            paramBox.addView(numField("aSpeed", "1.5", "1.5 表示快 50%"));
            paramBox.addView(Ui.text(this, "变速不变调，人声不会变成尖嗓子。", 12, Ui.TEXT3, false));
        } else if (mode.equals("变调")) {
            paramBox.addView(rowLabel("升降几个半音（正数升，负数降）"));
            paramBox.addView(numField("aPitch", "3", "例如 3 或 -2"));
            paramBox.addView(Ui.text(this, "变调不变速，时长保持原样。", 12, Ui.TEXT3, false));
        } else if (mode.equals("音量")) {
            paramBox.addView(rowLabel("音量倍数（1 是原样，2 是两倍）"));
            paramBox.addView(numField("aVol", "1.5", "建议不超过 3"));
        } else if (mode.equals("淡入淡出")) {
            paramBox.addView(rowLabel("开头淡入几秒"));
            paramBox.addView(numField("aFadeIn", "2", "0 表示不做"));
            paramBox.addView(rowLabel("结尾淡出几秒"));
            paramBox.addView(numField("aFadeOut", "2", "0 表示不做"));
        } else if (mode.equals("转格式")) {
            paramBox.addView(rowLabel("转成什么格式"));
            paramBox.addView(valuePick("aFmt", new String[]{"m4a", "wav", "flac"}, "m4a"));
            paramBox.addView(Ui.text(this, "内置音频编码器只有 aac / pcm / flac。"
                    + "要 mp3 就先出 m4a，再拿别的工具转，不然会直接报编码器不存在。",
                    12, Ui.TEXT3, false));
        } else if (mode.equals("混音")) {
            paramBox.addView(Ui.text(this, "选第二个音频，和上面的文件叠在一起。"
                    + "人声配伴奏、两段音乐拼在一起都用这个。", 12, Ui.TEXT3, false));
            paramBox.addView(fileCard(true, "第二个音频"));
            paramBox.addView(rowLabel("主音量"));
            paramBox.addView(numField("mixA", "1", "1 是原样"));
            paramBox.addView(rowLabel("第二个音量"));
            paramBox.addView(numField("mixB", "1", "0.4 就是垫在下面"));
        } else {
            paramBox.addView(Ui.text(this, "这个模式没有额外参数，直接开始就行。", 12, Ui.TEXT3, false));
        }
    }

    private void runAudio() {
        String mode = opt("audioMode", "裁剪");
        String base = MediaCore.baseOf(srcName);
        File out;
        String cmd;
        double dur = srcDuration;

        if (mode.equals("混音")) {
            if (src2 == null) { toast("先选第二个音频"); return; }
            out = new File(MediaCore.studioDir(this), base + "_混音.m4a");
            cmd = MediaCore.audioMix(src, src2, out, num("mixA", 1), num("mixB", 1));
        } else if (mode.equals("转格式")) {
            String fmt = opt("aFmt", "m4a");
            out = new File(MediaCore.studioDir(this), base + "_转换." + fmt);
            cmd = "ffmpeg -y -hide_banner -i " + MediaCore.q(src.getAbsolutePath())
                    + " -vn -c:a " + MediaCore.audioCodec(out) + " " + MediaCore.q(out.getAbsolutePath());
        } else if (mode.equals("提取音轨")) {
            out = new File(MediaCore.studioDir(this), base + "_音轨.m4a");
            cmd = MediaCore.audioExtract(src, out);
        } else if (mode.equals("裁剪")) {
            out = new File(MediaCore.studioDir(this), base + "_裁剪.m4a");
            cmd = MediaCore.audioTrim(src, out, num("aStart", 0), num("aEnd", 0));
        } else if (mode.equals("变速")) {
            out = new File(MediaCore.studioDir(this), base + "_变速.m4a");
            cmd = MediaCore.audioSpeed(src, out, clamp(num("aSpeed", 1.5), 0.25, 8));
        } else if (mode.equals("变调")) {
            out = new File(MediaCore.studioDir(this), base + "_变调.m4a");
            cmd = MediaCore.audioPitch(src, out, (int) clamp(num("aPitch", 3), -12, 12));
        } else if (mode.equals("音量")) {
            out = new File(MediaCore.studioDir(this), base + "_音量.m4a");
            cmd = MediaCore.audioVolume(src, out, clamp(num("aVol", 1.5), 0.05, 8));
        } else if (mode.equals("淡入淡出")) {
            out = new File(MediaCore.studioDir(this), base + "_淡入淡出.m4a");
            cmd = MediaCore.audioFade(src, out, num("aFadeIn", 2), num("aFadeOut", 2), dur);
        } else if (mode.equals("响度归一")) {
            out = new File(MediaCore.studioDir(this), base + "_归一.m4a");
            cmd = MediaCore.audioNormalize(src, out);
        } else {
            out = new File(MediaCore.studioDir(this), base + "_降噪.m4a");
            cmd = MediaCore.audioDenoise(src, out);
        }

        if (out.exists()) out.delete();
        if (beginNative(mode, out, cmd)) return;
        MediaCore.run(cmd, dur, out, this);
    }

    // ---------------- 图片 ----------------

    private static final String[] IMAGE_MODES = {"裁剪", "旋转", "翻转", "滤镜", "加字", "改尺寸", "压缩", "转格式", "拼图"};

    private void buildImage() {
        body.addView(fileCard(false, "图片文件"));

        LinearLayout m = card();
        m.addView(sectionTitle("要做什么"));
        m.addView(chipBar(IMAGE_MODES, "imgMode", "裁剪", new Runnable() {
            @Override public void run() { refreshParams(); }
        }));
        body.addView(m);

        paramBox = card();
        body.addView(paramBox);
        refreshImageParams();

        // 预览
        final LinearLayout pv = card();
        pv.addView(sectionTitle("预览"));
        final ImageView iv = new ImageView(this);
        iv.setAdjustViewBounds(true);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setBackgroundColor(0xFFF4F6F9);
        LinearLayout.LayoutParams lp = Ui.lp(-1, Ui.dp(this, 200));
        pv.addView(iv, lp);
        body.addView(pv);
        if (src != null) {
            new Thread(new Runnable() {
                @Override public void run() {
                    final Bitmap b = ImageCore.thumb(src, 1200);
                    runOnUiThread(new Runnable() {
                        @Override public void run() { if (b != null) iv.setImageBitmap(b); }
                    });
                }
            }).start();
        }
    }

    private void refreshImageParams() {
        if (paramBox == null) return;
        if (tab.equals("image")) {
            paramBox.removeAllViews();
            paramBox.addView(sectionTitle("参数"));
            String mode = opt("imgMode", "裁剪");
            if (mode.equals("裁剪")) {
                paramBox.addView(rowLabel("裁成什么比例"));
                paramBox.addView(valuePick("imgRatio", new String[]{"1:1", "9:16", "16:9", "4:3", "3:4"}, "1:1"));
            } else if (mode.equals("旋转")) {
                paramBox.addView(rowLabel("旋转角度"));
                paramBox.addView(valuePick("imgRotate", new String[]{"90", "180", "270"}, "90"));
            } else if (mode.equals("滤镜")) {
                paramBox.addView(rowLabel("选滤镜"));
                paramBox.addView(valuePick("imgFilter", ImageCore.FILTERS, "复古"));
            } else if (mode.equals("加字")) {
                paramBox.addView(rowLabel("要加的文字"));
                EditText e = Ui.input(this, "例如 cosine 出品");
                e.setText(opt("imgText", "cosine"));
                e.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                    @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
                    @Override public void afterTextChanged(Editable s) { opt.put("imgText", s.toString()); }
                });
                paramBox.addView(e);
                paramBox.addView(rowLabel("字号占宽度比例（0.02 到 0.15）"));
                paramBox.addView(numField("imgTextSize", "0.05", "0.05 比较合适"));
            } else if (mode.equals("改尺寸")) {
                paramBox.addView(rowLabel("长边缩到多少像素"));
                paramBox.addView(numField("imgSide", "1080", "例如 720 或 1920"));
            } else if (mode.equals("压缩")) {
                paramBox.addView(rowLabel("长边最多多少像素"));
                paramBox.addView(numField("imgSide", "1600", "越小越省空间"));
                paramBox.addView(rowLabel("画质（20 到 100）"));
                paramBox.addView(numField("imgQuality", "80", "80 一般看不出差别"));
            } else if (mode.equals("转格式")) {
                paramBox.addView(rowLabel("转成什么格式"));
                paramBox.addView(valuePick("imgFmt", new String[]{"jpg", "png", "webp"}, "jpg"));
            } else if (mode.equals("拼图")) {
                paramBox.addView(Ui.text(this, "再选一张图，和上面的拼在一起。", 12, Ui.TEXT3, false));
                paramBox.addView(fileCard(true, "第二张图"));
                paramBox.addView(rowLabel("怎么拼"));
                paramBox.addView(valuePick("imgConcat", new String[]{"横着拼", "竖着拼"}, "竖着拼"));
            } else {
                paramBox.addView(Ui.text(this, "不用填参数，点下面的按钮开始。", 12, Ui.TEXT3, false));
            }
        }
    }

    private void runImage() {
        if (src == null) { toast("先选一张图片"); return; }
        final String mode = opt("imgMode", "裁剪");
        setBusy(true);
        setStatus("正在处理图片…");
        new Thread(new Runnable() {
            @Override public void run() {
                File out = null;
                String err = null;
                try {
                    String base = MediaCore.baseOf(srcName);
                    Bitmap b = ImageCore.load(src, 2600);
                    String ext = MediaCore.extOf(srcName);
                    if (ext.isEmpty()) ext = "jpg";
                    String outExt = ext;
                    if (mode.equals("裁剪")) {
                        String r = opt("imgRatio", "1:1");
                        String[] p = r.split(":");
                        b = ImageCore.cropRatio(b, Integer.parseInt(p[0]), Integer.parseInt(p[1]));
                    } else if (mode.equals("旋转")) {
                        b = ImageCore.rotate(b, (int) num("imgRotate", 90));
                    } else if (mode.equals("翻转")) {
                        b = ImageCore.flip(b, true);
                    } else if (mode.equals("滤镜")) {
                        b = ImageCore.filter(b, opt("imgFilter", "复古"));
                    } else if (mode.equals("加字")) {
                        String t = opt("imgText", "cosine");
                        if (t.trim().isEmpty()) t = "cosine";
                        b = ImageCore.watermark(b, t, (float) clamp(num("imgTextSize", 0.05), 0.01, 0.2));
                    } else if (mode.equals("改尺寸")) {
                        b = ImageCore.resize(b, (int) clamp(num("imgSide", 1080), 64, 8000));
                    } else if (mode.equals("压缩")) {
                        b = ImageCore.resize(b, (int) clamp(num("imgSide", 1600), 64, 8000));
                    } else if (mode.equals("转格式")) {
                        outExt = opt("imgFmt", "jpg");
                    } else if (mode.equals("拼图")) {
                        if (src2 == null) throw new Exception("先选第二张图");
                        Bitmap b2 = ImageCore.load(src2, 2600);
                        b = ImageCore.concat(b, b2, opt("imgConcat", "竖着拼").equals("横着拼"));
                    }
                    String suffix = "_" + mode;
                    if (mode.equals("转格式")) suffix = "_转换";
                    out = new File(MediaCore.studioDir(StudioActivity.this), base + suffix + "." + outExt);
                    if (out.exists()) out.delete();
                    ImageCore.save(b, out, (int) clamp(num("imgQuality", 85), 10, 100));
                    final Bitmap show = outExt.equals("webp") ? null : ImageCore.load(out, 1400);
                    final File fout = out;
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            setBusy(false);
                            setStatus("完成：" + fout.getName());
                            showResult(fout, show);
                        }
                    });
                } catch (Throwable t) {
                    final String msg = t.getMessage() == null ? t.toString() : t.getMessage();
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            setBusy(false);
                            setStatus("失败：" + msg);
                            toast("图片处理失败：" + msg);
                        }
                    });
                }
            }
        }).start();
    }

    // ---------------- 视频 ----------------

    /** "白/黑/红/黄/蓝" 或 "white" 统一映射成 ffmpeg 认的颜色名。 */
    private static String colorName(String v) {
        if (v == null) return "white";
        String t = v.trim();
        if (t.equals("白") || t.equals("white")) return "white";
        if (t.equals("黑") || t.equals("black")) return "black";
        if (t.equals("红") || t.equals("red")) return "red";
        if (t.equals("黄") || t.equals("yellow")) return "yellow";
        if (t.equals("蓝") || t.equals("blue")) return "blue";
        return t;
    }

    /** 百分比滑杆：拖动时写回选项并刷新标签，同时通知预览重画。 */
    private View pvSlider(final String key, int def, final int min, final int max,
                          final WmPreview.OnPct onPct) {
        LinearLayout box = Ui.column(this);
        final TextView label = Ui.text(this, "", 12, Ui.TEXT3, false);
        final SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        int start = (int) num(key, def);
        bar.setProgress(Math.max(0, Math.min(max - min, start - min)));
        label.setText("现在 " + (min + bar.getProgress()));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                int val = min + p;
                opt.put(key, String.valueOf(val));
                label.setText("现在 " + val);
                if (onPct != null) onPct.onPct(val);
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        box.addView(bar, Ui.lp(-1, -2));
        box.addView(label, Ui.lp(-1, -2));
        return box;
    }

    /** 水印预览：按视频真实比例画一块画布，字号、位置、透明度都和成品一致。 */
    private static class WmPreview extends android.view.View {
        interface OnPct { void onPct(int v); }

        float aspect = 16f / 9f;
        String text = "cosine";
        int pct = 7;
        String pos = "右下";
        String color = "white";
        int alpha = 85;
        int margin = 5;

        private final android.graphics.Paint bg = new android.graphics.Paint();

        WmPreview(android.content.Context c) {
            super(c);
            bg.setColor(0xFF0C0F14);
        }

        @Override protected void onDraw(android.graphics.Canvas cv) {
            int w = getWidth(), h = getHeight();
            cv.drawRect(0, 0, w, h, bg);
            float ch = h, cw = ch * aspect;
            if (cw > w) { cw = w; ch = cw / aspect; }
            float left = (w - cw) / 2f, top = (h - ch) / 2f;
            android.graphics.Paint frame = new android.graphics.Paint();
            frame.setColor(0xFF1B2129);
            cv.drawRect(left, top, left + cw, top + ch, frame);

            android.graphics.Paint ink = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            float size = Math.max(8f, ch * pct / 100f);
            ink.setTextSize(size);
            ink.setFakeBoldText(true);
            float tw = ink.measureText(text);
            android.graphics.Paint.FontMetrics fm = ink.getFontMetrics();
            float m = cw * margin / 100f;
            float x, y;
            if (pos.startsWith("左")) x = left + m;
            else if (pos.startsWith("右")) x = left + cw - tw - m;
            else x = left + (cw - tw) / 2f;
            if (pos.startsWith("上")) y = top + m - fm.ascent;
            else if (pos.startsWith("下")) y = top + ch - m - fm.descent;
            else y = top + ch - m - fm.descent;

            float pad = Math.max(2f, size / 5f);
            android.graphics.Paint box = new android.graphics.Paint();
            box.setColor((((int) (alpha * 0.4)) << 24) | 0x0A0A0A);
            cv.drawRect(x - pad, y + fm.ascent - pad, x + tw + pad, y + fm.descent + pad, box);

            ink.setColor(colorResolve(color));
            ink.setAlpha((int) (255 * alpha / 100f));
            cv.drawText(text, x, y, ink);

            android.graphics.Paint hint = new android.graphics.Paint();
            hint.setColor(0xFF6B7280);
            hint.setTextSize(Math.max(22f, h * 0.07f));
            cv.drawText("预览 · 和成品同比例", left + 8, top + hint.getTextSize() + 6, hint);
        }

        private static int colorResolve(String v) {
            if ("黑".equals(v) || "black".equals(v)) return 0xFF000000;
            if ("红".equals(v) || "red".equals(v)) return 0xFFE53935;
            if ("黄".equals(v) || "yellow".equals(v)) return 0xFFFFD600;
            if ("蓝".equals(v) || "blue".equals(v)) return 0xFF1E88E5;
            return 0xFFFFFFFF;
        }
    }

    private static final String[] VIDEO_MODES = {"无损裁剪", "压缩", "转竖屏", "变速", "加水印",
            "静音", "换音轨", "转 GIF", "抽帧", "拼接"};

    private void buildVideo() {
        body.addView(fileCard(false, "视频文件"));

        LinearLayout m = card();
        m.addView(sectionTitle("要做什么"));
        m.addView(chipBar(VIDEO_MODES, "videoMode", "无损裁剪", new Runnable() {
            @Override public void run() { refreshParams(); }
        }));
        body.addView(m);

        paramBox = card();
        body.addView(paramBox);
        refreshVideoParams();

        LinearLayout tip = card();
        tip.addView(Ui.text(this, "无损裁剪和静音是直接复制，几秒出结果且不掉画质；"
                + "压缩、转竖屏、加水印要重新编码，时间长一些，手机会发热。", 12, Ui.TEXT3, false));
        body.addView(tip);

        if (BuildConfig.FLAVOR.equals("hard")) {
            LinearLayout adv = card();
            adv.addView(sectionTitle("高难版 · 手写 ffmpeg 参数"));
            adv.addView(Ui.text(this, "给老手用的口子：直接写 ffmpeg 的参数（从 -y 开始就行，"
                    + "开头写不写 ffmpeg 都会自动剥掉）。输入文件用 %IN%，输出用 %OUT%。",
                    12, Ui.TEXT3, false));
            final EditText cmd = Ui.input(this, "-i %IN% -vf scale=1280:-2 -c:v mpeg4 %OUT%");
            cmd.setText(opt("advCmd", "-i %IN% -vf scale=1280:-2 -c:v mpeg4 %OUT%"));
            cmd.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void afterTextChanged(Editable s) { opt.put("advCmd", s.toString()); }
            });
            adv.addView(cmd);
            TextView go = Ui.button(this, "按这个参数跑", true);
            go.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (src == null) { toast("先选一个视频"); return; }
                    String raw = opt("advCmd", "").trim();
                    if (raw.isEmpty()) { toast("先写参数"); return; }
                    File out = new File(MediaCore.studioDir(StudioActivity.this),
                            MediaCore.baseOf(srcName) + "_手动.mp4");
                    String full = raw.replace("%IN%", MediaCore.q(src.getAbsolutePath()))
                            .replace("%OUT%", MediaCore.q(out.getAbsolutePath()));
                    if (!full.contains("-y")) full = "-y " + full;
                    busy = true;
                    setStatus("正在跑手写命令…");
                    resultText.setVisibility(View.GONE);
                    MediaCore.run(full, srcDuration, out, StudioActivity.this);
                }
            });
            adv.addView(go, Ui.lp(-1, -2));
            body.addView(adv);
        }
    }

    private void refreshVideoParams() {
        if (paramBox == null) return;
        paramBox.removeAllViews();
        paramBox.addView(sectionTitle("参数"));
        String mode = opt("videoMode", "无损裁剪");
        if (mode.equals("无损裁剪") || mode.equals("拼接")) {
            if (mode.equals("拼接")) {
                paramBox.addView(Ui.text(this, "再选一个视频，接在后面。两个视频的分辨率最好一样。", 12, Ui.TEXT3, false));
                paramBox.addView(fileCard(true, "第二个视频"));
                return;
            }
            paramBox.addView(rowLabel("从第几秒开始"));
            paramBox.addView(numField("vStart", "0", "例如 5"));
            paramBox.addView(rowLabel("到第几秒结束（0 表示到结尾）"));
            paramBox.addView(numField("vEnd", "0", "例如 30"));
            paramBox.addView(Ui.text(this, "起点会对齐到最近的关键帧，可能差半秒，这是正常的。", 12, Ui.TEXT3, false));
        } else if (mode.equals("压缩")) {
            paramBox.addView(rowLabel("压到多高"));
            paramBox.addView(valuePick("vHeight", new String[]{"1080", "720", "480"}, "720"));
        } else if (mode.equals("转竖屏")) {
            paramBox.addView(Ui.text(this, "输出 1080×1920，画面居中，上下用原画面放大模糊填满。"
                    + "直接发抖音就是满屏的。", 12, Ui.TEXT3, false));
        } else if (mode.equals("变速")) {
            paramBox.addView(rowLabel("倍速（0.5 到 3）"));
            paramBox.addView(numField("vSpeed", "1.5", "1.5 表示快 50%"));
            paramBox.addView(rowLabel("保留原声吗"));
            paramBox.addView(valuePick("vKeepAudio", new String[]{"保留并同速", "不要声音"}, "保留并同速"));
        } else if (mode.equals("加水印")) {
            paramBox.addView(Ui.text(this, "先调大小，下面的预览就是成品的样子，满意再生成。",
                    12, Ui.TEXT3, false));

            final WmPreview pv = new WmPreview(this);
            pv.aspect = (srcW > 0 && srcH > 0) ? (float) srcW / (float) srcH : 16f / 9f;
            pv.text = opt("vText", "cosine");
            pv.pct = (int) num("vSizePct", 7);
            pv.pos = opt("vPos", "右下");
            pv.color = opt("vColor", "white");
            pv.alpha = (int) num("vAlpha", 85);
            pv.margin = (int) num("vMargin", 5);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 180));
            plp.topMargin = Ui.dp(this, 10);
            paramBox.addView(pv, plp);

            paramBox.addView(rowLabel("水印文字"));
            EditText e = Ui.input(this, "例如 @cosine");
            e.setText(pv.text);
            e.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void afterTextChanged(Editable s) {
                    opt.put("vText", s.toString());
                    pv.text = s.toString().isEmpty() ? "cosine" : s.toString();
                    pv.invalidate();
                }
            });
            paramBox.addView(e);

            paramBox.addView(rowLabel("字号 · 占画面高度 " + pv.pct + "%"));
            paramBox.addView(pvSlider("vSizePct", pv.pct, 2, 30, new WmPreview.OnPct() {
                @Override public void onPct(int v) { pv.pct = v; pv.invalidate(); }
            }));

            paramBox.addView(rowLabel("放哪"));
            paramBox.addView(valuePick("vPos", new String[]{"右下", "左下", "右上", "左上", "居中偏下"},
                    "右下", new Runnable() {
                        @Override public void run() {
                            opt.put("vPos", opt("vPos", "右下"));
                            pv.pos = opt("vPos", "右下");
                            pv.invalidate();
                        }
                    }));

            paramBox.addView(rowLabel("颜色"));
            paramBox.addView(valuePick("vColor", new String[]{"白", "黑", "红", "黄", "蓝"}, "白",
                    new Runnable() {
                        @Override public void run() {
                            pv.color = colorName(opt("vColor", "white"));
                            pv.invalidate();
                        }
                    }));

            paramBox.addView(rowLabel("透明度 · " + pv.alpha + "%"));
            paramBox.addView(pvSlider("vAlpha", pv.alpha, 20, 100, new WmPreview.OnPct() {
                @Override public void onPct(int v) { pv.alpha = v; pv.invalidate(); }
            }));

            paramBox.addView(rowLabel("边距 · 占画面宽度 " + pv.margin + "%"));
            paramBox.addView(pvSlider("vMargin", pv.margin, 0, 20, new WmPreview.OnPct() {
                @Override public void onPct(int v) { pv.margin = v; pv.invalidate(); }
            }));
        } else if (mode.equals("换音轨")) {
            paramBox.addView(Ui.text(this, "再选一个音频，把视频原来的声音换掉。", 12, Ui.TEXT3, false));
            paramBox.addView(fileCard(true, "新音频"));
        } else if (mode.equals("转 GIF")) {
            paramBox.addView(rowLabel("每秒几帧"));
            paramBox.addView(numField("gifFps", "10", "8 到 12 比较流畅"));
            paramBox.addView(rowLabel("宽度（像素）"));
            paramBox.addView(numField("gifWidth", "480", "越大文件越大"));
        } else if (mode.equals("抽帧")) {
            paramBox.addView(rowLabel("每隔几秒抽一张"));
            paramBox.addView(numField("frameEvery", "1", "1 表示每秒一张"));
        } else {
            paramBox.addView(Ui.text(this, "这个模式没有额外参数，直接开始。", 12, Ui.TEXT3, false));
        }
    }

    private void refreshParams() {
        if (paramBox == null) return;
        if (tab.equals("video")) refreshVideoParams();
        else if (tab.equals("image")) refreshImageParams();
        else if (tab.equals("audio")) refreshAudioParams();
    }

    private void runVideo() {
        String mode = opt("videoMode", "无损裁剪");
        String base = MediaCore.baseOf(srcName);
        String ext = MediaCore.extOf(srcName);
        if (ext.isEmpty()) ext = "mp4";
        File out;
        String cmd;
        double dur = srcDuration;

        if (mode.equals("无损裁剪")) {
            out = new File(MediaCore.studioDir(this), base + "_裁剪." + ext);
            cmd = MediaCore.videoTrim(src, out, num("vStart", 0), num("vEnd", 0), false);
        } else if (mode.equals("压缩")) {
            out = new File(MediaCore.studioDir(this), base + "_压缩.mp4");
            int h = (int) num("vHeight", 720);
            cmd = MediaCore.videoCompress(src, out, h, 26);
        } else if (mode.equals("转竖屏")) {
            out = new File(MediaCore.studioDir(this), base + "_竖屏.mp4");
            cmd = MediaCore.videoVertical(src, out);
        } else if (mode.equals("变速")) {
            out = new File(MediaCore.studioDir(this), base + "_变速.mp4");
            boolean keep = !opt("vKeepAudio", "保留并同速").equals("不要声音");
            cmd = MediaCore.videoSpeed(src, out, clamp(num("vSpeed", 1.5), 0.25, 4), keep);
        } else if (mode.equals("加水印")) {
            out = new File(MediaCore.studioDir(this), base + "_水印.mp4");
            String t = opt("vText", "cosine");
            if (t.trim().isEmpty()) t = "cosine";
            int vh = srcH > 0 ? srcH : 1080;
            int px = (int) clamp(vh * clamp(num("vSizePct", 7), 2, 30) / 100.0, 10, vh / 3);
            cmd = MediaCore.videoWatermark(src, out, t, px, opt("vPos", "右下"),
                    colorName(opt("vColor", "white")), (int) clamp(num("vAlpha", 85), 20, 100),
                    (int) clamp(srcW * clamp(num("vMargin", 5), 0, 20) / 100.0, 0, srcW / 3));
        } else if (mode.equals("静音")) {
            out = new File(MediaCore.studioDir(this), base + "_静音." + ext);
            cmd = MediaCore.videoMute(src, out);
        } else if (mode.equals("换音轨")) {
            if (src2 == null) { toast("先选一个音频"); return; }
            out = new File(MediaCore.studioDir(this), base + "_换音轨.mp4");
            cmd = MediaCore.videoReplaceAudio(src, src2, out);
        } else if (mode.equals("转 GIF")) {
            out = new File(MediaCore.studioDir(this), base + ".gif");
            cmd = MediaCore.videoToGif(src, out, (int) clamp(num("gifFps", 10), 4, 24),
                    (int) clamp(num("gifWidth", 480), 120, 1080));
        } else if (mode.equals("抽帧")) {
            File dir = new File(MediaCore.studioDir(this), base + "_帧");
            out = dir;
            cmd = MediaCore.videoFrames(src, dir, clamp(num("frameEvery", 1), 0.1, 60));
        } else {
            if (src2 == null) { toast("先选第二个视频"); return; }
            out = new File(MediaCore.studioDir(this), base + "_拼接.mp4");
            File list = new File(MediaCore.cacheDir(this), "concat_" + System.currentTimeMillis() + ".txt");
            try {
                java.util.List<File> fs = new java.util.ArrayList<>();
                fs.add(src);
                fs.add(src2);
                MediaCore.writeConcatList(list, fs);
            } catch (Throwable t) {
                toast("拼接列表写不进去：" + t.getMessage());
                return;
            }
            cmd = "ffmpeg -y -hide_banner -f concat -safe 0 -i " + MediaCore.q(list.getAbsolutePath())
                    + " -c copy " + MediaCore.q(out.getAbsolutePath());
        }

        if (out.isFile() && out.exists()) out.delete();
        if (beginNative(mode, out, cmd)) return;
        setStatus("正在处理…");
        MediaCore.run(cmd, dur, out, this);
    }

    /**
     * 无损裁剪 / 静音 / 抽帧 / 拼接 这几样不需要编码，交给系统自己复制轨道，
     * 秒出结果、不吃硬件编码器；走不通（少见格式）再回落 ffmpeg。
     */
    private boolean beginNative(final String mode, final File out, final String fallbackCmd) {
        final boolean video;
        if (mode.equals("无损裁剪") || mode.equals("静音") || mode.equals("拼接") || mode.equals("抽帧")) {
            video = true;
        } else if (mode.equals("提取音轨")) {
            video = false;
        } else {
            return false;
        }
        setStatus(video ? "正在复制轨道…" : "正在提取音轨…");
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok = false;
                int frames = 0;
                String err = null;
                try {
                    if (mode.equals("无损裁剪")) {
                        ok = VideoNative.trim(src, out, num("vStart", 0), num("vEnd", 0));
                    } else if (mode.equals("静音")) {
                        ok = VideoNative.mute(src, out);
                    } else if (mode.equals("拼接")) {
                        ok = src2 != null && VideoNative.concat(src, src2, out);
                    } else if (mode.equals("抽帧")) {
                        frames = VideoNative.frames(src, out, clamp(num("frameEvery", 1), 0.1, 60));
                        ok = frames > 0;
                    } else {
                        ok = VideoNative.extractAudio(src, out);
                    }
                } catch (Throwable t) {
                    err = t.getMessage() == null ? t.toString() : t.getMessage();
                }
                final boolean fok = ok;
                final int fn = frames;
                final String fe = err;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (fok) {
                            setStatus(mode.equals("抽帧")
                                    ? "完成：" + fn + " 张"
                                    : "完成：" + out.getName());
                            onEnd(true, "原生剪辑完成", out);
                        } else {
                            setStatus("原生路径不适用" + (fe == null ? "" : "（" + fe + "）")
                                    + "，改用 ffmpeg");
                            MediaCore.run(fallbackCmd, srcDuration, out, StudioActivity.this);
                        }
                    }
                });
            }
        }).start();
        return true;
    }

    // ---------------- 文字 ----------------

    private TextView ocrText;

    private void buildText() {
        LinearLayout c = card();
        LinearLayout top = Ui.row(this);
        top.addView(Ui.text(this, "图片文字识别", 13, Ui.TEXT, true), Ui.lp(0, -2, 1));
        TextView pick = Ui.action(this, "选择图片", Ui.ACCENT);
        pick.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openPicker(REQ_IMAGE, "image"); }
        });
        top.addView(pick);
        c.addView(top);
        String meta = src == null ? "支持相册里的截图、照片，识别中文和英文"
                : srcName + "  ·  " + MediaCore.humanSize(src.length());
        c.addView(Ui.text(this, meta, 12, Ui.TEXT3, false));
        body.addView(c);

        LinearLayout out = card();
        out.addView(sectionTitle("识别结果"));
        ocrText = Ui.text(this, "识别出来的文字会显示在这里，可以直接长按复制。", 13, Ui.TEXT2, false);
        ocrText.setTextIsSelectable(true);
        ocrText.setLineSpacing(0, 1.25f);
        out.addView(ocrText);
        LinearLayout ops = Ui.row(this);
        ops.setPadding(0, Ui.dp(this, 10), 0, 0);
        Button copy = Ui.button(this, "复制", false);
        copy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                android.content.ClipboardManager cm = (android.content.ClipboardManager)
                        getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(android.content.ClipData.newPlainText("cosine", ocrText.getText()));
                toast("已复制");
            }
        });
        Button save = Ui.button(this, "存成 txt", false);
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { saveTxt(); }
        });
        ops.addView(copy, Ui.lp(0, -2, 1));
        ops.addView(Ui.space(this, Ui.dp(this, 10), 0));
        ops.addView(save, Ui.lp(0, -2, 1));
        out.addView(ops);
        body.addView(out);

        body.addView(Ui.text(this, "识别在本地完成，图片不会上传到任何地方。", 12, Ui.TEXT3, false));
    }

    private void saveTxt() {
        String t = ocrText == null ? "" : ocrText.getText().toString().trim();
        if (t.isEmpty()) { toast("还没有可保存的文字"); return; }
        try {
            String base = src == null ? "ocr" : MediaCore.baseOf(srcName);
            File out = new File(MediaCore.studioDir(this), base + "_文字.txt");
            java.io.FileOutputStream os = new java.io.FileOutputStream(out);
            os.write(t.getBytes("UTF-8"));
            os.close();
            setStatus("已保存：" + out.getName());
            toast("已存到 " + out.getName());
        } catch (Throwable e) {
            toast("保存失败：" + e.getMessage());
        }
    }

    private void runText() {
        if (src == null) { toast("先选一张图片"); return; }
        setBusy(true);
        setStatus("正在识别…");
        OcrCore.recognize(src, new OcrCore.Cb() {
            @Override public void onResult(final boolean ok, final String text, final String msg) {
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        setBusy(false);
                        setStatus(msg);
                        if (ocrText != null) {
                            ocrText.setText(ok && !text.isEmpty() ? text : "没有识别到文字");
                        }
                    }
                });
            }
        });
    }

    // ---------------- 分发 ----------------

    private void start() {
        if (src == null) { toast("先选一个文件"); return; }
        if (tab.equals("audio")) runAudio();
        else if (tab.equals("video")) runVideo();
        else if (tab.equals("image")) runImage();
        else runText();
    }

    // ---------------- 文件选择 ----------------

    private void openPicker(int req, String kind) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        String[] mimes;
        if (tab.equals("audio")) {
            mimes = new String[]{"audio/*", "video/*"};
        } else if (tab.equals("video")) {
            if (req == REQ_SECOND && opt("videoMode", "").equals("换音轨")) mimes = new String[]{"audio/*"};
            else mimes = new String[]{"video/*"};
        } else {
            mimes = new String[]{"image/*"};
        }
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, mimes);
        try {
            startActivityForResult(i, req);
        } catch (Throwable t) {
            toast("打不开文件选择器");
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        final int request = req;
        final String name = MediaCore.displayName(this, uri);
        setStatus("正在读取文件…");
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final File local = MediaCore.importToCache(StudioActivity.this, uri, name);
                    final double dur = (MediaCore.isAudio(name) || MediaCore.isVideo(name))
                            ? MediaCore.durationOf(local.getAbsolutePath()) : 0;
                    final boolean isVid = MediaCore.isVideo(name);
                    final int[] wh = isVid ? MediaCore.sizeOf(local.getAbsolutePath()) : null;
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            if (request == REQ_MAIN || request == REQ_IMAGE) {
                                src = local;
                                srcName = name;
                                srcDuration = dur;
                                srcW = wh == null ? 0 : wh[0];
                                srcH = wh == null ? 0 : wh[1];
                            } else {
                                src2 = local;
                                src2Name = name;
                            }
                            setStatus("已选：" + name);
                            selectTabRefreshOnly();
                        }
                    });
                } catch (final Throwable t) {
                    runOnUiThread(new Runnable() {
                        @Override public void run() { setStatus("读取失败：" + t.getMessage()); }
                    });
                }
            }
        }).start();
    }

    /** 重新画当前分区，但保留已经选好的文件。 */
    private void selectTabRefreshOnly() {
        String keep = tab;
        body.removeAllViews();
        resultText.setVisibility(View.GONE);
        if (keep.equals("audio")) buildAudio();
        else if (keep.equals("image")) buildImage();
        else if (keep.equals("video")) buildVideo();
        else buildText();
    }

    // ---------------- 状态与结果 ----------------

    private void setStatus(String s) {
        if (statusText != null) statusText.setText(s);
    }

    /** 失败不要只弹一句「失败」，把原始报错摊开，还能一键复制。 */
    private void showError(final String msg) {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "处理失败", 16, Ui.DANGER, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        box.addView(Ui.text(this, msg, 12, Ui.TEXT2, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 12)));
        TextView copy = Ui.button(this, "复制报错", false);
        copy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager)
                            getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("cosine", msg));
                    toast("已复制，发给我就能定位");
                } catch (Throwable t) {
                    toast("复制失败");
                }
            }
        });
        box.addView(copy, Ui.lp(-1, -2));
        Ui.sheet(this, box).show();
    }

    /** 诊断：目录能不能写、ffmpeg 在不在、上次报什么错。 */
    private void diagnose() {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "诊断", 16, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        final TextView out = Ui.text(this, "正在检查…", 12, Ui.TEXT2, false);
        box.addView(out);
        Ui.sheet(this, box).show();
        new Thread(new Runnable() {
            @Override public void run() {
                StringBuilder sb = new StringBuilder();
                File dir = MediaCore.studioDir(StudioActivity.this);
                sb.append("输出目录：").append(dir.getAbsolutePath()).append("\n");
                sb.append("可写：").append(MediaCore.canWrite(dir) ? "是" : "否（会退回应用缓存）").append("\n");
                File sd = android.os.Environment.getExternalStorageDirectory();
                sb.append("整盘授权：").append(Store.hasAllFiles() ? "已给" : "没给").append("\n");
                sb.append("缓存目录可写：")
                        .append(MediaCore.canWrite(getCacheDir()) ? "是" : "否").append("\n\n");
                String last = getSharedPreferences("cosine", MODE_PRIVATE)
                        .getString("lastStudioError", "");
                sb.append("上次报错：").append(last.isEmpty() ? "无" : last).append("\n\n");
                String ver = "未知";
                try {
                    if (!Compat.FFMPEG) throw new Throwable("本机 " + android.os.Build.VERSION.SDK_INT
                            + " 低于 24，引擎不支持");
                    com.arthenica.ffmpegkit.FFmpegSession se =
                            com.arthenica.ffmpegkit.FFmpegKit.execute("-version");
                    String logText = se.getOutput() == null ? "" : se.getOutput();
                    int nl = logText.indexOf('\n');
                    ver = nl > 0 ? logText.substring(0, nl) : logText;
                    if (ver.length() > 90) ver = ver.substring(0, 90);
                } catch (Throwable t) {
                    ver = "调不起来：" + t;
                }
                sb.append("ffmpeg：").append(ver);
                final String text = sb.toString();
                runOnUiThread(new Runnable() {
                    @Override public void run() { out.setText(text); }
                });
            }
        }).start();
    }

    private void setBusy(boolean b) {
        busy = b;
        if (startBtn != null) {
            startBtn.setText(b ? "停止" : (tab.equals("image") ? "生成图片"
                    : tab.equals("text") ? "识别文字" : "开始处理"));
        }
        if (bar != null) {
            bar.setVisibility(b ? View.VISIBLE : View.GONE);
            if (!b) bar.setProgress(0);
        }
    }

    @Override public void onProgress(final int percent, final String msg) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                setBusy(true);
                if (percent >= 0 && bar != null) bar.setProgress(percent);
                setStatus(msg);
            }
        });
    }

    @Override public void onEnd(final boolean ok, final String msg, final File out) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                setBusy(false);
                if (ok && out != null) {
                    setStatus("完成：" + out.getName() + "  ·  "
                            + (out.isDirectory() ? "一个文件夹" : MediaCore.humanSize(out.length())));
                    showResult(out, null);
                } else {
                    setStatus("失败 · 点右上角「诊断」看原因");
                    String m = msg == null || msg.isEmpty() ? "处理失败" : msg;
                    getSharedPreferences("cosine", MODE_PRIVATE).edit()
                            .putString("lastStudioError", m).apply();
                    showError(m);
                }
            }
        });
    }

    @Override public void post(Runnable r) {
        runOnUiThread(r);
    }

    /** 处理完成后弹出结果卡片。 */
    private void showResult(final File out, Bitmap bmp) {
        lastResult = out;
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "处理完成", 17, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        box.addView(Ui.text(this, out.getName(), 13, Ui.TEXT2, false));
        if (!out.isDirectory()) {
            box.addView(Ui.text(this, MediaCore.humanSize(out.length()) + "  ·  存在 Cosine/studio",
                    12, Ui.TEXT3, false));
        } else {
            File[] fs = out.listFiles();
            box.addView(Ui.text(this, "共 " + (fs == null ? 0 : fs.length) + " 张，存在 Cosine/studio/"
                    + out.getName(), 12, Ui.TEXT3, false));
        }
        box.addView(Ui.space(this, 0, Ui.dp(this, 14)));
        LinearLayout ops = Ui.row(this);
        Button open = Ui.button(this, "打开", true);
        open.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openFile(out); }
        });
        Button share = Ui.button(this, "分享", false);
        share.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { shareFile(out); }
        });
        Button save = Ui.button(this, "保存", false);
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (out.isDirectory()) {
                    // 抽帧是一整个文件夹，打包成 zip 再按两个选项保存
                    File zip = zipFolder(out);
                    if (zip == null) { toast("打包失败"); return; }
                    Saver.askSave(StudioActivity.this, zip, saveProjectDir());
                } else {
                    Saver.askSave(StudioActivity.this, out, saveProjectDir());
                }
            }
        });
        ops.addView(open, Ui.lp(0, -2, 1));
        ops.addView(Ui.space(this, Ui.dp(this, 8), 0));
        ops.addView(save, Ui.lp(0, -2, 1));
        ops.addView(Ui.space(this, Ui.dp(this, 8), 0));
        ops.addView(share, Ui.lp(0, -2, 1));
        box.addView(ops);
        Ui.sheet(this, box);
        resultText.setText("最近一次：" + out.getName());
        resultText.setVisibility(View.VISIBLE);
    }

    private void openFile(File f) {
        try {
            if (f.isDirectory()) {
                listFolder(f);
                return;
            }
            String mime = "application/octet-stream";
            String e = MediaCore.extOf(f.getName());
            if (e.equals("mp3")) mime = "audio/mpeg";
            else if (e.equals("m4a") || e.equals("aac")) mime = "audio/mp4";
            else if (e.equals("wav")) mime = "audio/wav";
            else if (e.equals("mp4")) mime = "video/mp4";
            else if (e.equals("gif")) mime = "image/gif";
            else if (e.equals("jpg") || e.equals("jpeg")) mime = "image/jpeg";
            else if (e.equals("png")) mime = "image/png";
            else if (e.equals("txt")) mime = "text/plain";
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(FileProviderX.uriFor(f), mime);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(i);
        } catch (Throwable t) {
            // 应用内没有能接这个格式的，就明说，再交给系统 chooser
            Opener.askOther(this, f);
        }
    }

    /** 抽帧这类输出是一个文件夹，弹层里列出来。 */
    private void listFolder(final File dir) {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, dir.getName(), 17, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 4)));
        box.addView(Ui.text(this, dir.getAbsolutePath(), 11, Ui.TEXT3, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        File[] fs = dir.listFiles();
        if (fs == null || fs.length == 0) {
            box.addView(Ui.text(this, "这个文件夹是空的", 13, Ui.TEXT2, false));
        } else {
            ScrollView sv = new ScrollView(this);
            sv.setVerticalScrollBarEnabled(false);
            LinearLayout list = Ui.column(this);
            int n = Math.min(fs.length, 40);
            for (int i = 0; i < n; i++) {
                final File f = fs[i];
                TextView t = Ui.text(this, f.getName() + "   " + MediaCore.humanSize(f.length()),
                        13, Ui.TEXT2, false);
                t.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
                t.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { openFile(f); }
                });
                list.addView(t);
                if (i < n - 1) Ui.divider(list, StudioActivity.this);
            }
            sv.addView(list, new ViewGroup.LayoutParams(-1, -2));
            box.addView(sv, Ui.lp(-1, Ui.dp(this, 360)));
        }
        box.addView(Ui.text(this, "共 " + (fs == null ? 0 : fs.length) + " 个文件", 11, Ui.TEXT3, false));
        Ui.sheet(this, box);
    }

    /** 保存到工程菜单时，统一放进「工具成果」这个工程，列表里能直接看到。 */
    private File saveProjectDir() {
        try {
            for (Store.Project p : Store.list(this)) {
                if ("工具成果".equals(p.name) && p.dir != null) return p.dir;
            }
            Store.Project p = Store.create(this, "工具成果", "top.cosine.tools", "空白 HTML");
            return p.dir;
        } catch (Throwable t) {
            return Store.projectsDir();
        }
    }

    /** 抽帧出来的文件夹打成 zip，方便当成一个文件保存。 */
    private File zipFolder(File dir) {
        try {
            File[] fs = dir.listFiles();
            if (fs == null || fs.length == 0) return null;
            File zip = new File(MediaCore.studioDir(this), dir.getName() + ".zip");
            java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(
                    new java.io.FileOutputStream(zip));
            byte[] buf = new byte[128 * 1024];
            try {
                for (File f : fs) {
                    zos.putNextEntry(new java.util.zip.ZipEntry(f.getName()));
                    java.io.FileInputStream in = new java.io.FileInputStream(f);
                    int n;
                    while ((n = in.read(buf)) > 0) zos.write(buf, 0, n);
                    in.close();
                    zos.closeEntry();
                }
            } finally {
                zos.close();
            }
            return zip;
        } catch (Throwable t) {
            return null;
        }
    }

    private void shareFile(File f) {
        try {
            if (f.isDirectory()) { openFile(f); return; }
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("application/octet-stream");
            i.putExtra(Intent.EXTRA_STREAM, FileProviderX.uriFor(f));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "分享到"));
        } catch (Throwable t) {
            toast("分享失败：" + t.getMessage());
        }
    }

    private void showSaveDir() {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "成品存在哪", 17, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        box.addView(Ui.text(this, MediaCore.studioDir(this).getAbsolutePath(), 12, Ui.TEXT2, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        box.addView(Ui.text(this, Store.hasAllFiles()
                ? "用的是手机存储里的 Cosine/studio，文件管理器能看到，也能直接分享。"
                : "没有拿到全部文件访问权限，暂时存在应用私有目录。去设置里打开存储权限就能存到 Cosine。",
                12, Ui.TEXT3, false));
        Ui.sheet(this, box);
    }

    // ---------------- 小工具 ----------------

    private String opt(String key, String def) {
        String v = opt.get(key);
        return (v == null || v.isEmpty()) ? def : v;
    }

    private double num(String key, double def) {
        String s = opt.get(key);
        if (s == null || s.trim().isEmpty()) return def;
        try { return Double.parseDouble(s.trim()); } catch (Throwable t) { return def; }
    }

    private double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private void toast(String s) {
        android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (lastBitmap != null) { lastBitmap.recycle(); lastBitmap = null; }
        MediaCore.cancel();
    }
}
