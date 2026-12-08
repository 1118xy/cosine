package top.cosine.editor;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.media.ExifInterface;

import java.io.File;
import java.io.FileOutputStream;

/** 图片处理：裁剪、旋转、滤镜、加水印、改尺寸、压缩。纯本地计算。 */
public final class ImageCore {

    private ImageCore() {}

    /** 按目标长边采样读取，避免大图直接把内存打爆。 */
    public static Bitmap load(File f, int maxSide) throws Exception {
        BitmapFactory.Options probe = new BitmapFactory.Options();
        probe.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), probe);
        if (probe.outWidth <= 0 || probe.outHeight <= 0) throw new Exception("这张图片读不出来");
        int sample = 1;
        int longSide = Math.max(probe.outWidth, probe.outHeight);
        while (longSide / sample > maxSide * 2) sample *= 2;
        BitmapFactory.Options opt = new BitmapFactory.Options();
        opt.inSampleSize = sample;
        opt.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath(), opt);
        if (bmp == null) throw new Exception("这张图片解码失败，可能格式不支持");
        return fixOrientation(f, bmp);
    }

    /** 手机拍的照片方向信息在 EXIF 里，不转正会躺着。 */
    public static Bitmap fixOrientation(File f, Bitmap bmp) {
        try {
            ExifInterface exif = new ExifInterface(f.getAbsolutePath());
            int o = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            Matrix m = new Matrix();
            switch (o) {
                case ExifInterface.ORIENTATION_ROTATE_90: m.postRotate(90); break;
                case ExifInterface.ORIENTATION_ROTATE_180: m.postRotate(180); break;
                case ExifInterface.ORIENTATION_ROTATE_270: m.postRotate(270); break;
                case ExifInterface.ORIENTATION_FLIP_HORIZONTAL: m.postScale(-1, 1); break;
                case ExifInterface.ORIENTATION_FLIP_VERTICAL: m.postScale(1, -1); break;
                default: return bmp;
            }
            Bitmap out = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
            if (out != bmp) bmp.recycle();
            return out;
        } catch (Throwable t) {
            return bmp;
        }
    }

    public static Bitmap rotate(Bitmap src, int degrees) {
        if (degrees % 360 == 0) return src;
        Matrix m = new Matrix();
        m.postRotate(degrees);
        Bitmap out = Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), m, true);
        if (out != src) src.recycle();
        return out;
    }

    public static Bitmap flip(Bitmap src, boolean horizontal) {
        Matrix m = new Matrix();
        m.postScale(horizontal ? -1 : 1, horizontal ? 1 : -1);
        Bitmap out = Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), m, true);
        if (out != src) src.recycle();
        return out;
    }

    /** 居中裁剪到给定宽高比（w:h），尽量保住中间的主体。 */
    public static Bitmap cropRatio(Bitmap src, int rw, int rh) {
        int w = src.getWidth(), h = src.getHeight();
        double target = (double) rw / rh;
        double cur = (double) w / h;
        int nw, nh;
        if (cur > target) {
            nh = h;
            nw = (int) Math.round(h * target);
        } else {
            nw = w;
            nh = (int) Math.round(w / target);
        }
        nw = Math.max(1, Math.min(w, nw));
        nh = Math.max(1, Math.min(h, nh));
        int x = (w - nw) / 2, y = (h - nh) / 2;
        Bitmap out = Bitmap.createBitmap(src, x, y, nw, nh);
        if (out != src) src.recycle();
        return out;
    }

    public static Bitmap resize(Bitmap src, int maxSide) {
        int w = src.getWidth(), h = src.getHeight();
        int longSide = Math.max(w, h);
        if (longSide <= maxSide) return src;
        double s = (double) maxSide / longSide;
        Bitmap out = Bitmap.createScaledBitmap(src, Math.max(1, (int) (w * s)),
                Math.max(1, (int) (h * s)), true);
        if (out != src) src.recycle();
        return out;
    }

    public static final String[] FILTERS = {"原图", "黑白", "复古", "高对比", "冷色", "暖色", "反色", "柔光"};

    public static Bitmap filter(Bitmap src, String name) {
        if (name == null || name.equals("原图")) return src;
        Bitmap out = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        ColorMatrix cm = new ColorMatrix();
        switch (name) {
            case "黑白":
                cm.setSaturation(0);
                break;
            case "复古": {
                cm.setSaturation(0.4f);
                ColorMatrix warm = new ColorMatrix(new float[]{
                        1.1f, 0, 0, 0, 18,
                        0, 1.0f, 0, 0, 8,
                        0, 0, 0.85f, 0, -6,
                        0, 0, 0, 1, 0
                });
                cm.postConcat(warm);
                break;
            }
            case "高对比": {
                float c = 1.5f;
                float t = (-0.5f * c + 0.5f) * 255f;
                cm.set(new float[]{
                        c, 0, 0, 0, t,
                        0, c, 0, 0, t,
                        0, 0, c, 0, t,
                        0, 0, 0, 1, 0
                });
                break;
            }
            case "冷色": {
                cm.set(new float[]{
                        0.90f, 0, 0, 0, 0,
                        0, 1.0f, 0, 0, 0,
                        0, 0, 1.15f, 0, 8,
                        0, 0, 0, 1, 0
                });
                break;
            }
            case "暖色": {
                cm.set(new float[]{
                        1.15f, 0, 0, 0, 10,
                        0, 1.02f, 0, 0, 4,
                        0, 0, 0.88f, 0, 0,
                        0, 0, 0, 1, 0
                });
                break;
            }
            case "反色": {
                cm.set(new float[]{
                        -1, 0, 0, 0, 255,
                        0, -1, 0, 0, 255,
                        0, 0, -1, 0, 255,
                        0, 0, 0, 1, 0
                });
                break;
            }
            case "柔光": {
                cm.setSaturation(1.1f);
                break;
            }
            default:
                break;
        }
        p.setColorFilter(new ColorMatrixColorFilter(cm));
        cv.drawBitmap(src, 0, 0, p);
        if (name.equals("柔光")) {
            Paint fade = new Paint(Paint.ANTI_ALIAS_FLAG);
            fade.setColor(Color.argb(28, 255, 245, 230));
            cv.drawRect(0, 0, out.getWidth(), out.getHeight(), fade);
        }
        if (out != src) src.recycle();
        return out;
    }

    /** 在底部加一条半透明黑带和文字。 */
    public static Bitmap watermark(Bitmap src, String text, float sizeRatio) {
        Bitmap out = src.copy(Bitmap.Config.ARGB_8888, true);
        Canvas cv = new Canvas(out);
        int w = out.getWidth(), h = out.getHeight();
        float size = Math.max(14f, w * sizeRatio);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        p.setTextSize(size);
        p.setShadowLayer(size * 0.12f, 0, size * 0.06f, Color.BLACK);
        float pad = size * 0.6f;
        float tw = p.measureText(text);
        float x = (w - tw) / 2f;
        float y = h - pad - size * 0.25f;
        Paint bg = new Paint();
        bg.setColor(Color.argb(90, 0, 0, 0));
        cv.drawRect(0, y - size * 1.35f, w, h, bg);
        cv.drawText(text, Math.max(pad, x), y, p);
        if (src != out) src.recycle();
        return out;
    }

    /** 两张图横着或竖着拼在一起。 */
    public static Bitmap concat(Bitmap a, Bitmap b, boolean horizontal) {
        int w, h;
        if (horizontal) {
            h = Math.max(a.getHeight(), b.getHeight());
            w = a.getWidth() + b.getWidth();
        } else {
            w = Math.max(a.getWidth(), b.getWidth());
            h = a.getHeight() + b.getHeight();
        }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        cv.drawColor(Color.WHITE);
        if (horizontal) {
            cv.drawBitmap(a, 0, (h - a.getHeight()) / 2f, null);
            cv.drawBitmap(b, a.getWidth(), (h - b.getHeight()) / 2f, null);
        } else {
            cv.drawBitmap(a, (w - a.getWidth()) / 2f, 0, null);
            cv.drawBitmap(b, (w - b.getWidth()) / 2f, a.getHeight(), null);
        }
        return out;
    }

    /** 保存。格式跟随扩展名，jpg 走质量参数。 */
    public static void save(Bitmap bmp, File out, int quality) throws Exception {
        String e = MediaCore.extOf(out.getName());
        Bitmap.Config cfg = bmp.getConfig();
        Bitmap src = bmp;
        if ((e.equals("jpg") || e.equals("jpeg")) && cfg != Bitmap.Config.ARGB_8888) {
            src = bmp.copy(Bitmap.Config.ARGB_8888, false);
        }
        FileOutputStream os = new FileOutputStream(out);
        Bitmap.CompressFormat fmt;
        if (e.equals("png")) fmt = Bitmap.CompressFormat.PNG;
        else if (e.equals("webp")) fmt = Bitmap.CompressFormat.WEBP;
        else fmt = Bitmap.CompressFormat.JPEG;
        boolean ok;
        try {
            ok = src.compress(fmt, fmt == Bitmap.CompressFormat.PNG ? 100 : quality, os);
        } finally {
            try { os.close(); } catch (Throwable ignored) { }
        }
        if (!ok || out.length() == 0) throw new Exception("写入失败，检查存储权限");
    }

    /** 只把图片缩一缩再存，用来做压缩。 */
    public static void compress(File in, File out, int maxSide, int quality) throws Exception {
        Bitmap bmp = load(in, maxSide);
        bmp = resize(bmp, maxSide);
        save(bmp, out, quality);
        bmp.recycle();
    }

    /** 给界面用的缩略图。 */
    public static Bitmap thumb(File f, int side) {
        try {
            return load(f, side);
        } catch (Throwable t) {
            return null;
        }
    }
}
