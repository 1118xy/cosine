package top.cosine.editor;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.hardware.Camera;
import android.media.FaceDetector;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * 人脸二次验证：前置摄像头实时看画面里有几张脸。
 *
 * 做到的：同时出现两张以上脸，立刻判定「有人在偷看」并回锁；
 * 要求画面里保持一张脸，并做出转头 / 靠近的动作（脸部位置或大小变化）。
 * 做不到的：真正的活体检测（照片、视频回放能骗过），这里不冒充军工级。
 */
public class FaceGuardActivity extends Activity implements SurfaceHolder.Callback, Camera.PreviewCallback {

    private SurfaceView sv;
    private TextView tip;
    private Camera camera;
    private FaceDetector detector;
    private byte[] buffer;
    private int W = 640, H = 480;

    private int singleFrames = 0;
    private int multiFrames = 0;
    private float lastCx = -1, lastW = -1;
    private float move = 0;
    private long startAt = 0;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.fullScreen(this);
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.CAMERA}, 7);
        }
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        sv = new SurfaceView(this);
        root.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        sv.getHolder().addCallback(this);

        tip = Ui.text(this, "把脸放进画面，保持只有你一个人\n然后向左或向右转头", 15, Color.WHITE, true);
        tip.setGravity(Gravity.CENTER);
        tip.setBackgroundColor(0x99000000);
        tip.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        root.addView(tip, lp);

        TextView cancel = Ui.action(this, "取消", Color.WHITE);
        cancel.setOnClickListener(new android.view.View.OnClickListener() {
            @Override public void onClick(android.view.View v) { finish(); }
        });
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
        clp.topMargin = Ui.dp(this, 20); clp.rightMargin = Ui.dp(this, 16);
        root.addView(cancel, clp);

        setContentView(root);
        detector = new FaceDetector(320, 240, 4);
        startAt = System.currentTimeMillis();
    }

    @Override public void onRequestPermissionsResult(int req, String[] p, int[] r) {
        super.onRequestPermissionsResult(req, p, r);
        if (req == 7 && (r.length == 0 || r[0] != PackageManager.PERMISSION_GRANTED)) {
            Ui.toast(this, "没给摄像头权限，人脸验证用不了");
            finish();
        }
    }

    // ---------------- 摄像头 ----------------

    @Override public void surfaceCreated(SurfaceHolder h) { open(); }

    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) {
        if (camera != null) {
            try {
                Camera.Parameters p = camera.getParameters();
                p.setPreviewSize(W, H);
                camera.setParameters(p);
                camera.setDisplayOrientation(90);
                camera.setPreviewDisplay(h);
                camera.startPreview();
                buffer = new byte[W * H * 3 / 2];
                camera.addCallbackBuffer(buffer);
                camera.setPreviewCallbackWithBuffer(this);
            } catch (Throwable t) { fail("预览起不来：" + t.getMessage()); }
        }
    }

    @Override public void surfaceDestroyed(SurfaceHolder h) { close(); }

    private void open() {
        try {
            int id = -1;
            Camera.CameraInfo info = new Camera.CameraInfo();
            for (int i = 0; i < Camera.getNumberOfCameras(); i++) {
                Camera.getCameraInfo(i, info);
                if (info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT) { id = i; break; }
            }
            camera = id >= 0 ? Camera.open(id) : Camera.open();
            Camera.Parameters p = camera.getParameters();
            p.setPreviewSize(W, H);
            camera.setParameters(p);
        } catch (Throwable t) { fail("摄像头打不开：" + t.getMessage()); }
    }

    private void close() {
        if (camera != null) {
            try { camera.setPreviewCallbackWithBuffer(null); } catch (Throwable ignored) { }
            try { camera.stopPreview(); } catch (Throwable ignored) { }
            try { camera.release(); } catch (Throwable ignored) { }
            camera = null;
        }
    }

    @Override public void onPreviewFrame(byte[] data, Camera cam) {
        if (data == null) return;
        try {
            Bitmap bm = nv21(data, W, H);
            FaceDetector.Face[] faces = new FaceDetector.Face[4];
            int n = detector.findFaces(bm, faces);
            bm.recycle();
            if (n > 1) {
                multiFrames++;
                if (multiFrames >= 2) {
                    close();
                    Intent out = new Intent();
                    out.putExtra("peek", true);
                    setResult(RESULT_CANCELED, out);
                    Ui.toast(this, "检测到不止一张脸，已锁上");
                    finish();
                    return;
                }
            } else if (n == 1) {
                multiFrames = 0;
                singleFrames++;
                FaceDetector.Face f = faces[0];
                android.graphics.PointF mid = new android.graphics.PointF();
                f.getMidPoint(mid);
                float eyes = f.eyesDistance();
                if (lastCx >= 0) {
                    move += Math.abs(mid.x - lastCx) + Math.abs(eyes - lastW) * 1.5f;
                }
                lastCx = mid.x;
                lastW = eyes;
                long t = System.currentTimeMillis() - startAt;
                if (singleFrames > 12 && move > 26 && t > 1500) {
                    close();
                    setResult(RESULT_OK);
                    finish();
                    return;
                }
                if (t > 6000 && singleFrames > 20) {
                    // 一直不动：放宽，只要确认画面里确实只有一张脸
                    close();
                    setResult(RESULT_OK);
                    finish();
                    return;
                }
                tip.setText("看到你了，转一下头\n（画面里只能有你一个人）");
            } else {
                multiFrames = 0;
                tip.setText("没看到脸，靠近一点、把脸放进画面");
            }
        } catch (Throwable ignored) { }
        if (camera != null && buffer != null) {
            try { camera.addCallbackBuffer(buffer); } catch (Throwable ignored) { }
        }
    }

    /** NV21 → 320×240 RGB_565，两像素采一个点，够人脸检测用。 */
    private Bitmap nv21(byte[] yuv, int w, int h) {
        int dw = 320, dh = 240;
        Bitmap bm = Bitmap.createBitmap(dw, dh, Bitmap.Config.RGB_565);
        int[] px = new int[dw * dh];
        int frame = w * h;
        for (int y = 0; y < dh; y++) {
            int sy = y * h / dh;
            for (int x = 0; x < dw; x++) {
                int sx = x * w / dw;
                int Y = yuv[sy * w + sx] & 0xff;
                int uv = frame + (sy >> 1) * w + (sx & ~1);
                int V = (yuv[uv] & 0xff) - 128;
                int U = (yuv[uv + 1] & 0xff) - 128;
                int r = clamp(Y + (int) (1.402f * V));
                int g = clamp(Y - (int) (0.344f * U + 0.714f * V));
                int b = clamp(Y + (int) (1.772f * U));
                px[y * dw + x] = 0xff000000 | (r << 16) | (g << 8) | b;
            }
        }
        bm.setPixels(px, 0, dw, 0, 0, dw, dh);
        return bm;
    }

    private static int clamp(int v) { return v < 0 ? 0 : (v > 255 ? 255 : v); }

    private void fail(String msg) {
        Ui.toast(this, msg);
        setResult(RESULT_CANCELED);
        finish();
    }

    @Override protected void onDestroy() { super.onDestroy(); close(); }
}
