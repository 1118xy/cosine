package top.cosine.editor;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.hardware.Camera;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;

/**
 * 热成像仪（伪彩）。
 *
 * 说清楚它是什么：手机没有热传感器，这个页面拿摄像头画面的**亮度**做伪彩映射，
 * 把亮的地方画成"热"、暗的地方画成"冷"。它看起来像热成像，温度是相对估算，不是测量值。
 * 不联网、不上传，画面只在本机处理。
 */
public class ThermalActivity extends Activity implements Camera.PreviewCallback {

    private static final int REQ_CAM = 7501;
    private static final int REQ_PIC = 7502;

    private Camera cam;
    private SurfaceView preview;
    private ImageView out;
    private TextView topInfo, hint;
    private Bitmap bmp;
    private int[] pixels = new int[0];
    private int gw = 120, gh = 90;
    private int palette = 0;          // 0 铁红 1 彩虹 2 白热 3 黑白
    private long lastDraw = 0;
    private float hot = 36.5f, cold = 24.0f;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout paletteRow;
    private TextView permBtn;
    private boolean photoMode = false;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);

        preview = new SurfaceView(this);
        root.addView(preview, new FrameLayout.LayoutParams(-1, -1));

        out = new ImageView(this);
        out.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(out, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(10), dp(8), dp(10), dp(8));
        bar.setBackgroundColor(0xCC05050A);

        TextView back = txt("‹ 返回", 14, 0xFFFFFFFF, true);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        bar.addView(back);
        topInfo = txt("--", 13, 0xFF9FE9FF, true);
        topInfo.setPadding(dp(10), 0, 0, 0);
        bar.addView(topInfo, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(bar, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        LinearLayout docks = new LinearLayout(this);
        docks.setOrientation(LinearLayout.VERTICAL);
        docks.setBackgroundColor(0xCC05050A);
        docks.setPadding(dp(10), dp(6), dp(10), dp(10));

        paletteRow = new LinearLayout(this);
        LinearLayout row1 = paletteRow;
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.addView(chip("铁红", 0), lp());
        row1.addView(chip("彩虹", 1), lp());
        row1.addView(chip("白热", 2), lp());
        row1.addView(chip("黑白", 3), lp());
        docks.addView(row1);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setPadding(0, dp(6), 0, 0);
        TextView save = txt("拍一张存到相册", 12.5f, 0xFFFFFFFF, true);
        save.setBackground(Ui.roundRect(0xFF6B4BFF, 11, this));
        save.setGravity(Gravity.CENTER);
        save.setPadding(dp(12), dp(10), dp(12), dp(10));
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { saveShot(); }
        });
        row2.addView(save, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView pic = txt("选一张照片", 12.5f, 0xFFFFFFFF, true);
        pic.setBackground(Ui.roundRect(0xFF37C6FF, 11, this));
        pic.setGravity(Gravity.CENTER);
        pic.setPadding(dp(10), dp(10), dp(10), dp(10));
        pic.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickPhoto(); }
        });
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, -2, 1f);
        plp.leftMargin = dp(6);
        row2.addView(pic, plp);

        TextView flip = txt("换镜头", 12.5f, 0xFFFFFFFF, true);
        flip.setBackground(Ui.roundRect(0xFF3A2E66, 11, this));
        flip.setGravity(Gravity.CENTER);
        flip.setPadding(dp(10), dp(10), dp(10), dp(10));
        flip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { flipCamera(); }
        });
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(0, -2, 1f);
        flp.leftMargin = dp(6);
        row2.addView(flip, flp);
        docks.addView(row2);

        hint = txt("手机没有热传感器：这里是摄像头画面的伪彩映射，温度是相对估算，不是测量值。", 10.5f, 0xFFB9C6DA, false);
        hint.setPadding(0, dp(6), 0, 0);
        docks.addView(hint);
        root.addView(docks, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        permBtn = txt("点这里去开相机权限", 13, 0xFFFFFFFF, true);
        permBtn.setBackground(Ui.roundRect(0xFFEF4E6A, 12, this));
        permBtn.setGravity(Gravity.CENTER);
        permBtn.setPadding(dp(16), dp(12), dp(16), dp(12));
        permBtn.setVisibility(View.GONE);
        permBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openAppSettings(); }
        });
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        root.addView(permBtn, pl);

        setContentView(root);

        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(android.Manifest.permission.CAMERA) != 0) {
            requestPermissions(new String[]{android.Manifest.permission.CAMERA}, REQ_CAM);
        }
        preview.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override public void surfaceCreated(SurfaceHolder h) { open(); }
            @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int ht) { }
            @Override public void surfaceDestroyed(SurfaceHolder h) { close(); }
        });
    }

    @Override public void onRequestPermissionsResult(int req, String[] p, int[] r) {
        super.onRequestPermissionsResult(req, p, r);
        if (req == REQ_CAM && r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) {
            open();
        } else {
            Toast.makeText(this, "没有相机权限就看不到画面", Toast.LENGTH_LONG).show();
        }
    }

    private void open() {
        if (cam != null) return;
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(android.Manifest.permission.CAMERA) != 0) {
            permBtn.setVisibility(View.VISIBLE);
            topInfo.setText("没有相机权限");
            return;
        }
        if (!openCamera(0)) {
            if (!openCamera(1)) {
                permBtn.setVisibility(View.VISIBLE);
                permBtn.setText("相机打不开，点这里看权限/被别的应用占用");
                topInfo.setText("相机打不开");
            }
        }
    }

    private boolean openCamera(int id) {
        try {
            cam = Camera.open(id);
            Camera.Parameters pp = cam.getParameters();
            Camera.Size best = null;
            for (Camera.Size s : pp.getSupportedPreviewSizes()) {
                if (best == null || Math.abs(s.width - 320) < Math.abs(best.width - 320)) best = s;
            }
            if (best != null) pp.setPreviewSize(best.width, best.height);
            try { pp.setPreviewFpsRange(15000, 30000); } catch (Throwable ignored) { }
            cam.setParameters(pp);
            cam.setPreviewDisplay(preview.getHolder());
            int size = best == null ? 320 * 240 : best.width * best.height;
            for (int i = 0; i < 2; i++) cam.addCallbackBuffer(new byte[size * 3 / 2]);
            cam.setPreviewCallbackWithBuffer(this);
            cam.startPreview();
            gw = 120;
            gh = Math.max(60, best == null ? 90 : (int) (120f * best.height / best.width));
            pixels = new int[gw * gh];
            bmp = Bitmap.createBitmap(gw, gh, Bitmap.Config.ARGB_8888);
            out.setImageBitmap(bmp);
            permBtn.setVisibility(View.GONE);
            photoMode = false;
            cameraId = id;
            return true;
        } catch (Throwable t) {
            try { if (cam != null) cam.release(); } catch (Throwable ignored) { }
            cam = null;
            return false;
        }
    }

    private int cameraId = 0;

    private void flipCamera() {
        close();
        openCamera(cameraId == 0 ? 1 : 0);
        Toast.makeText(this, "已换" + (cameraId == 0 ? "前置" : "后置") + "镜头", Toast.LENGTH_SHORT).show();
    }

    private void openAppSettings() {
        try {
            Intent i = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + getPackageName()));
            startActivity(i);
            Toast.makeText(this, "打开『权限 → 相机』允许后回来就有画面", Toast.LENGTH_LONG).show();
        } catch (Throwable ignored) { }
    }

    /** 没有相机也能玩：选一张照片做伪彩。 */
    private void pickPhoto() {
        try {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            startActivityForResult(i, REQ_PIC);
        } catch (Throwable t) {
            Toast.makeText(this, "没有相册应用", Toast.LENGTH_SHORT).show();
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PIC || res != RESULT_OK || data == null || data.getData() == null) return;
        try {
            java.io.InputStream in = getContentResolver().openInputStream(data.getData());
            Bitmap src = android.graphics.BitmapFactory.decodeStream(in);
            if (in != null) in.close();
            if (src == null) { Toast.makeText(this, "这张图解不开", Toast.LENGTH_SHORT).show(); return; }
            close();
            photoMode = true;
            if (bmp == null) {
                bmp = Bitmap.createBitmap(gw, gh, Bitmap.Config.ARGB_8888);
                out.setImageBitmap(bmp);
            }
            Bitmap small = Bitmap.createScaledBitmap(src, gw, gh, true);
            int[] px = new int[gw * gh];
            small.getPixels(px, 0, gw, 0, 0, gw, gh);
            int min = 255, max = 0, sum = 0;
            int[] lum = new int[px.length];
            for (int i = 0; i < px.length; i++) {
                int p = px[i];
                int l = (int) (0.299 * ((p >> 16) & 0xFF) + 0.587 * ((p >> 8) & 0xFF) + 0.114 * (p & 0xFF));
                lum[i] = l;
                if (l < min) min = l;
                if (l > max) max = l;
                sum += l;
            }
            if (max <= min) max = min + 1;
            int range = max - min;
            for (int i = 0; i < lum.length; i++) px[i] = colorOf((lum[i] - min) * 255 / range);
            bmp.setPixels(px, 0, gw, 0, 0, gw, gh);
            out.invalidate();
            photoMode = true;
            topInfo.setText("照片伪彩 · 最亮 ≈ " + String.format(java.util.Locale.CHINA, "%.1f", 24f + max / 255f * 20f) + "℃");
            Toast.makeText(this, "照片已转成伪彩，点『拍一张存到相册』能保存", Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, "这张图转不了", Toast.LENGTH_SHORT).show();
        }
    }

    private void close() {
        try {
            if (cam != null) {
                cam.setPreviewCallbackWithBuffer(null);
                cam.stopPreview();
                cam.release();
            }
        } catch (Throwable ignored) { }
        cam = null;
    }

    @Override public void onPreviewFrame(byte[] data, Camera c) {
        if (data == null || c == null || photoMode) return;
        long now = System.currentTimeMillis();
        if (now - lastDraw < 70) {
            try { c.addCallbackBuffer(data); } catch (Throwable ignored) { }
            return;
        }
        lastDraw = now;
        try {
            Camera.Size s = c.getParameters().getPreviewSize();
            int w = s.width, h = s.height;
            int min = 255, max = 0;
            long sum = 0;
            for (int y = 0; y < gh; y++) {
                for (int x = 0; x < gw; x++) {
                    int sx = x * w / gw, sy = y * h / gh;
                    int v = data[sy * w + sx] & 0xFF;       // NV21 的 Y 就是亮度
                    if (v < min) min = v;
                    if (v > max) max = v;
                    sum += v;
                    pixels[y * gw + x] = v;
                }
            }
            if (max <= min) max = min + 1;
            int range = max - min;
            for (int i = 0; i < pixels.length; i++) {
                int v = (pixels[i] - min) * 255 / range;
                pixels[i] = colorOf(v);
            }
            bmp.setPixels(pixels, 0, gw, 0, 0, gw, gh);
            final int mn = min, mx = max;
            ui.post(new Runnable() {
                @Override public void run() {
                    out.invalidate();
                    float avg = (mn + mx) / 2f;
                    hot = 24f + mx / 255f * 20f;
                    cold = 24f + mn / 255f * 20f;
                    topInfo.setText(String.format(java.util.Locale.CHINA,
                            "最热 ≈ %.1f℃   最冷 ≈ %.1f℃   中心 ≈ %.1f℃", hot, cold, 24f + avg / 255f * 20f));
                }
            });
        } catch (Throwable ignored) { }
        try { c.addCallbackBuffer(data); } catch (Throwable ignored) { }
    }

    /** 亮度 0-255 → 伪彩色 */
    private int colorOf(int v) {
        v = Math.max(0, Math.min(255, v));
        if (palette == 1) {                      // 彩虹
            float f = v / 255f;
            return Color.rgb(
                    (int) (255 * Math.min(1f, 2 * f)),
                    (int) (255 * Math.min(1f, Math.max(0, 2 * f - 0.5f))),
                    (int) (255 * Math.min(1f, Math.max(0, 1.2f - 2 * f))));
        }
        if (palette == 2) {                      // 白热
            return Color.rgb(v, v, v);
        }
        if (palette == 3) {                      // 黑白负片
            int g = 255 - v;
            return Color.rgb(g, g, g);
        }
        /* 铁红：黑 → 深紫 → 红 → 橙 → 黄 → 白 */
        if (v < 60) return Color.rgb((int) (v * 1.2f), 0, (int) (v * 2.1f));
        if (v < 120) return Color.rgb(70 + (v - 60) * 3, 0, 126 - (v - 60));
        if (v < 190) return Color.rgb(250, (int) ((v - 120) * 3.6f), 0);
        return Color.rgb(255, 250, (int) ((v - 190) * 4.2f));
    }

    private void saveShot() {
        try {
            if (bmp == null) { Toast.makeText(this, "还没画面", Toast.LENGTH_SHORT).show(); return; }
            Bitmap big = Bitmap.createScaledBitmap(bmp, bmp.getWidth() * 4, bmp.getHeight() * 4, false);
            File f = new File(getCacheDir(), "thermal-" + System.currentTimeMillis() + ".png");
            FileOutputStream fo = new FileOutputStream(f);
            big.compress(Bitmap.CompressFormat.PNG, 100, fo);
            fo.close();
            String msg = Saver.toGallery(this, f, f.getName());
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, "保存失败", Toast.LENGTH_SHORT).show();
        }
    }

    private TextView chip(String s, final int p) {
        TextView t = txt(s, 12, 0xFFFFFFFF, true);
        t.setBackground(Ui.roundRect(palette == p ? 0xFF6B4BFF : 0x33FFFFFF, 10, this));
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(10), dp(8), dp(10), dp(8));
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                palette = p;
                paintChips();
                if (bmp != null) out.invalidate();
                Toast.makeText(ThermalActivity.this, "配色已切换", Toast.LENGTH_SHORT).show();
            }
        });
        return t;
    }

    private void paintChips() {
        if (paletteRow == null) return;
        for (int i = 0; i < paletteRow.getChildCount(); i++) {
            View v = paletteRow.getChildAt(i);
            if (v instanceof TextView) {
                v.setBackground(Ui.roundRect(i == palette ? 0xFF6B4BFF : 0x33FFFFFF, 10, this));
            }
        }
    }

    private LinearLayout.LayoutParams lp() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
        p.rightMargin = dp(6);
        return p;
    }

    private TextView txt(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        return t;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    @Override protected void onPause() {
        super.onPause();
        close();
    }

    @Override protected void onResume() {
        super.onResume();
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(android.Manifest.permission.CAMERA) == 0) {
            open();
        } else if (Build.VERSION.SDK_INT >= 23) {
            requestPermissions(new String[]{android.Manifest.permission.CAMERA}, REQ_CAM);
        }
    }
}
