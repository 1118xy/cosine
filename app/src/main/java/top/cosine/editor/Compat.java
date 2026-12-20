package top.cosine.editor;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.os.Build;

import java.io.File;

/**
 * 老系统兼容层。
 *
 * minSdk 是 21（安卓 5.0），但有些东西只有新系统才有：
 *
 *  - ffmpeg 引擎（ffmpeg-kit 6.0）最低要安卓 7.0 / API 24，安卓 5、6 装得上但
 *    一调就 UnsatisfiedLinkError。所以这里统一判版本，低于 24 一律走原生通道，
 *    不再碰 FFmpegKit 的任何类，避免闪退。
 *  - 运行时权限（requestPermissions）是 API 23 才有，安卓 5.0 / 5.1 是安装时授权，
 *    调了会 NoSuchMethodError。
 *  - MediaStore 的 RELATIVE_PATH / IS_PENDING 是 API 29 才有，之前要用文件路径直写。
 *
 * 老机器上的能力降级写在 {@link #featureNote()} 里，界面上直接给用户看。
 */
public final class Compat {

    private Compat() {}

    /** 安卓 7.0 起才有 64 位 ffmpeg 引擎可用。 */
    public static final boolean FFMPEG = Build.VERSION.SDK_INT >= 24;

    /** 运行时权限（6.0 起）。 */
    public static final boolean RUNTIME_PERM = Build.VERSION.SDK_INT >= 23;

    /** MediaStore 分段存储（10 起）。 */
    public static final boolean SCOPED = Build.VERSION.SDK_INT >= 29;

    public static String androidVersion() {
        return "安卓 " + Build.VERSION.RELEASE + "（API " + Build.VERSION.SDK_INT + "）";
    }

    /** 本机能力说明，给创作台顶部那行提示用。 */
    public static String featureNote() {
        if (FFMPEG) return null;
        return androidVersion() + " · 兼容模式：音视频用系统原生解码，"
                + "支持裁剪、转封装、抽帧、加水印位置；"
                + "滤镜类（变速、混音、转码参数自定义）在这台机器上用不了。";
    }

    /** ffmpeg 不可用时的统一提示，别让用户以为是自己文件坏了。 */
    public static String noFfmpeg() {
        return "这台机器是" + androidVersion() + "，ffmpeg 引擎需要安卓 7.0 以上。"
                + "已切到系统原生通道，这个功能暂时不可用。";
    }

    /**
     * 时长：优先 MediaMetadataRetriever，任何版本都能用，不依赖 ffprobe。
     * 返回秒，读不到返回 0。
     */
    public static double durationOf(File f) {
        if (f == null || !f.isFile()) return 0;
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(f.getAbsolutePath());
            String ms = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (ms == null) return 0;
            return Long.parseLong(ms) / 1000.0;
        } catch (Throwable t) {
            return 0;
        } finally {
            try { r.release(); } catch (Throwable ignored) { }
        }
    }

    /** 视频宽高：MediaMetadataRetriever 读，失败再试 BitmapFactory（图片）。 */
    public static int[] sizeOf(File f) {
        if (f == null || !f.isFile()) return null;
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(f.getAbsolutePath());
            String w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            String h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            // 有些机器竖屏视频把宽高反着报，旋转 90/270 时换回来
            String rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            if (w != null && h != null) {
                int wi = Integer.parseInt(w);
                int hi = Integer.parseInt(h);
                if ("90".equals(rot) || "270".equals(rot)) {
                    int t = wi; wi = hi; hi = t;
                }
                if (wi > 0 && hi > 0) return new int[]{wi, hi};
            }
        } catch (Throwable ignored) {
        } finally {
            try { r.release(); } catch (Throwable ignored) { }
        }
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            if (o.outWidth > 0 && o.outHeight > 0) return new int[]{o.outWidth, o.outHeight};
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 系统能不能解这个编码，用来在低版本上提前拦住不支持的格式。 */
    public static boolean canDecodeMime(String mime) {
        if (mime == null) return false;
        try {
            android.media.MediaCodecList list = new android.media.MediaCodecList(
                    android.media.MediaCodecList.REGULAR_CODECS);
            for (android.media.MediaCodecInfo info : list.getCodecInfos()) {
                if (info.isEncoder()) continue;
                for (String t : info.getSupportedTypes()) {
                    if (t.equalsIgnoreCase(mime)) return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * 系统里到底有没有 WebView。安卓 5 时代不少机器刷的是精简包，
     * WebView 被删了，new WebView() 会直接抛异常，得先问一声。
     */
    public static boolean webViewOk(Context c) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                return android.webkit.WebView.getCurrentWebViewPackage() != null;
            }
            String[] pkgs = {"com.google.android.webview", "com.android.webview", "com.android.chrome"};
            for (String p : pkgs) {
                try {
                    c.getPackageManager().getPackageInfo(p, 0);
                    return true;
                } catch (Throwable ignored) { }
            }
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 有外置存储可写目录就直接用（安卓 10 以下走这条）。 */
    public static File legacyPublicDir(Context c) {
        File base = android.os.Environment.getExternalStorageDirectory();
        return base == null ? c.getExternalFilesDir(null) : base;
    }
}