package top.cosine.editor;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import com.arthenica.ffmpegkit.FFmpegKit;
import com.arthenica.ffmpegkit.FFmpegSession;
import com.arthenica.ffmpegkit.FFprobeKit;
import com.arthenica.ffmpegkit.MediaInformation;
import com.arthenica.ffmpegkit.StreamInformation;
import com.arthenica.ffmpegkit.ReturnCode;
import com.arthenica.ffmpegkit.Statistics;
import com.arthenica.ffmpegkit.StatisticsCallback;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 音视频处理核心：把 SAF 选来的文件落到本地，拼 ffmpeg 命令，跑任务并回报进度。
 * 全部离线执行，不联网。
 */
public final class MediaCore {

    public interface Cb {
        /** percent 为 -1 表示不确定进度。 */
        void onProgress(int percent, String msg);

        void onEnd(boolean ok, String msg, File out);
    }

    private MediaCore() {}

    // ---------------- 目录 ----------------

    /** 处理结果统一放在 Cosine/studio，没有全盘权限时退回应用私有目录。 */
    public static File studioDir(Context c) {
        File base = Store.hasAllFiles() ? Store.root() : c.getExternalFilesDir(null);
        File d = new File(base, "studio");
        Store.ensure(d);
        // 外置目录可能因为没授权 / 只读而写不进去，这里实测一下，写不动就退回应用私有缓存
        if (!canWrite(d)) {
            File alt = new File(c.getCacheDir(), "studio");
            Store.ensure(alt);
            if (canWrite(alt)) return alt;
        }
        return d;
    }

    /** 真写一个临时文件，别只看 exists()。 */
    public static boolean canWrite(File dir) {
        try {
            if (dir == null || !dir.isDirectory()) return false;
            File probe = new File(dir, ".probe_" + System.currentTimeMillis());
            boolean ok = probe.createNewFile();
            probe.delete();
            return ok;
        } catch (Throwable t) {
            return false;
        }
    }

    public static File cacheDir(Context c) {
        File d = new File(c.getCacheDir(), "studio_src");
        Store.ensure(d);
        return d;
    }

    // ---------------- 文件名 ----------------

    public static String displayName(Context c, Uri uri) {
        String name = null;
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(uri, null, null, null, null);
            if (cur != null && cur.moveToFirst()) {
                int idx = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) name = cur.getString(idx);
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) {
                try { cur.close(); } catch (Throwable ignored) { }
            }
        }
        if (name == null || name.trim().isEmpty()) {
            String s = uri.getLastPathSegment();
            name = (s == null || s.isEmpty()) ? "input" : s;
        }
        return sanitize(name);
    }

    public static String sanitize(String name) {
        String s = name.replace('\\', '_').replace('/', '_')
                .replace(':', '_').replace('*', '_').replace('?', '_')
                .replace('"', '\'').replace('<', '_').replace('>', '_')
                .replace('|', '_');
        if (s.length() > 60) {
            int dot = s.lastIndexOf('.');
            String ext = dot > 0 ? s.substring(dot) : "";
            s = s.substring(0, Math.max(8, 60 - ext.length())) + ext;
        }
        return s;
    }

    public static String extOf(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(dot + 1).toLowerCase() : "";
    }

    public static String baseOf(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    /** 把 content:// 复制到缓存目录，返回本地文件。已经有本地路径的直接返回。 */
    public static File importToCache(Context c, Uri uri, String name) throws Exception {
        File out = new File(cacheDir(c), System.currentTimeMillis() + "_" + sanitize(name));
        InputStream in = c.getContentResolver().openInputStream(uri);
        if (in == null) throw new Exception("读不到这个文件，可能是权限或文件已被移动");
        OutputStream os = new FileOutputStream(out);
        byte[] buf = new byte[256 * 1024];
        int n;
        try {
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
        } finally {
            try { in.close(); } catch (Throwable ignored) { }
            try { os.close(); } catch (Throwable ignored) { }
        }
        if (out.length() == 0) throw new Exception("文件读取结果为 0 字节");
        return out;
    }

    // ---------------- 命令拼装 ----------------

    /** 路径加引号，避免空格和中文出问题。 */
    public static String q(String path) {
        String s = path.replace("'", "'\\''");
        return "'" + s + "'";
    }

    public static String qText(String text) {
        String s = text.replace("\\", "\\\\")
                .replace("'", "")
                .replace(":", "\\:")
                .replace("%", "\\%");
        return "'" + s + "'";
    }

    /** 找系统里的中文字体，drawtext 用。 */
    public static String cjkFont() {
        String[] cand = {
                "/system/fonts/DroidSansFallback.ttf",
                "/system/fonts/DroidSansFallbackFull.ttf",
                "/system/fonts/NotoSansSC-Regular.otf",
                "/system/fonts/NotoSansCJKsc-Regular.otf",
                "/system/fonts/NotoSansCJK-Regular.ttc"
        };
        for (String p : cand) {
            if (new File(p).exists()) return p;
        }
        return null;
    }

    // ---------------- 媒体信息 ----------------

    /** 返回秒数，失败返回 0。安卓 7 以下没有 ffprobe，走 MediaMetadataRetriever。 */
    public static double durationOf(String path) {
        if (!Compat.FFMPEG) return Compat.durationOf(path == null ? null : new File(path));
        try {
            MediaInformation mi = FFprobeKit.getMediaInformation(path).getMediaInformation();
            if (mi == null) return 0;
            String d = mi.getDuration();
            if (d == null) return 0;
            return Double.parseDouble(d);
        } catch (Throwable t) {
            return 0;
        }
    }

    // ---------------- 执行 ----------------

    private static volatile FFmpegSession running;

    public static boolean isRunning() {
        return running != null;
    }

    public static void cancel() {
        if (!Compat.FFMPEG) return;
        FFmpegSession s = running;
        if (s != null) {
            try { FFmpegKit.cancel(s.getSessionId()); } catch (Throwable ignored) { }
        }
    }

    /** 跑一条 ffmpeg 命令。out 只用于回调里告诉界面产物在哪。 */
    public static void run(String command, double totalSeconds, final File out, final Cb cb) {
        runInternal(command, totalSeconds, out, cb, 0);
    }

    /**
     * 硬件编码器不是每台机器都配合，第一次失败就用 mpeg4 再跑一遍。
     * depth 防止无限重试。
     */
    private static void runInternal(final String command, final double totalSeconds, final File out,
                                    final Cb cb, final int depth) {
        // 安卓 5/6 上没有可用的 ffmpeg 引擎，直接给结果，绝不去加载它的 .so
        if (!Compat.FFMPEG) {
            cb.onProgress(-1, "兼容模式");
            if (cb instanceof UiCb) {
                ((UiCb) cb).post(new Runnable() {
                    @Override public void run() { cb.onEnd(false, Compat.noFfmpeg(), out); }
                });
            } else {
                cb.onEnd(false, Compat.noFfmpeg(), out);
            }
            return;
        }
        cb.onProgress(-1, depth == 0 ? "准备中" : "硬件编码不可用，改用兼容模式重试");
        final long[] lastEmit = {0};
        final int[] lastPct = {-1};
        // FFmpegKit 是库调用，参数从 "-y" 开始；命令里带开头的 "ffmpeg" 会被当成输出文件名，
        // 直接报 "Unable to find a suitable output format for 'ffmpeg'"。这里统一剥掉。
        final String args = stripBinary(command);
        running = FFmpegKit.executeAsync(args,
                new com.arthenica.ffmpegkit.FFmpegSessionCompleteCallback() {
                    @Override public void apply(FFmpegSession session) {
                        running = null;
                        final boolean ok = ReturnCode.isSuccess(session.getReturnCode());
                        if (!ok && depth == 0 && args.contains("h264_mediacodec")) {
                            String alt = args.replace("h264_mediacodec", "mpeg4")
                                    .replaceAll("-b:v [0-9.]+M", "-q:v 4");
                            runInternal(alt, totalSeconds, out, cb, 1);
                            return;
                        }
                        String fail = "";
                        if (!ok) {
                            String logs = session.getOutput() == null ? "" : session.getOutput();
                            fail = tail(logs, 320);
                        }
                        final boolean fok = ok;
                        final String ffail = fail;
                        final File fout = out;
                        if (cb instanceof UiCb) {
                            ((UiCb) cb).post(new Runnable() {
                                @Override public void run() {
                                    if (fok) {
                                        cb.onProgress(100, "完成");
                                        cb.onEnd(true, "处理完成", fout);
                                    } else {
                                        cb.onEnd(false, ffail.isEmpty() ? "处理失败" : ffail, fout);
                                    }
                                }
                            });
                        }
                    }
                },
                null,
                new StatisticsCallback() {
                    @Override public void apply(Statistics st) {
                        if (totalSeconds <= 0 || cb == null) return;
                        double ms = st.getTime();
                        int pct = (int) Math.max(0, Math.min(99, ms / (totalSeconds * 1000.0) * 100));
                        long now = System.currentTimeMillis();
                        if (pct == lastPct[0] && now - lastEmit[0] < 700) return;
                        lastPct[0] = pct;
                        lastEmit[0] = now;
                        if (cb instanceof UiCb) {
                            final int p = pct;
                            ((UiCb) cb).post(new Runnable() {
                                @Override public void run() { cb.onProgress(p, "已处理 " + p + "%"); }
                            });
                        }
                    }
                });
    }

    /** 去掉命令开头的 ffmpeg / ffprobe，FFmpegKit 不接受二进制名。 */
    public static String stripBinary(String command) {
        if (command == null) return "";
        String c = command.trim();
        for (String head : new String[]{"ffmpeg ", "ffmpeg\t", "ffprobe ", "ffprobe\t"}) {
            if (c.startsWith(head)) return c.substring(head.length()).trim();
        }
        if (c.equals("ffmpeg") || c.equals("ffprobe")) return "";
        return c;
    }

    private static String tail(String s, int n) {
        if (s == null) return "";
        s = s.trim();
        if (s.length() <= n) return s;
        return s.substring(s.length() - n);
    }

    /** 界面回调需要回到主线程。 */
    public interface UiCb extends Cb {
        void post(Runnable r);
    }

    // ---------------- 音频命令 ----------------

    public static String audioTrim(File in, File out, double start, double end) {
        StringBuilder sb = new StringBuilder("ffmpeg -y -hide_banner ");
        if (start > 0) sb.append("-ss ").append(fmt(start)).append(' ');
        if (end > start) sb.append("-to ").append(fmt(end)).append(' ');
        sb.append("-i ").append(q(in.getAbsolutePath())).append(' ');
        sb.append("-vn -c:a ").append(audioCodec(out)).append(' ');
        if (extOf(out.getName()).equals("mp3")) sb.append("-b:a 192k ");
        sb.append(q(out.getAbsolutePath()));
        return sb.toString();
    }

    public static String audioSpeed(File in, File out, double speed) {
        // atempo 只接受 0.5~2.0，超出就串联
        List<String> chain = new ArrayList<>();
        double v = speed;
        while (v > 2.0) { chain.add("atempo=2.0"); v /= 2.0; }
        while (v < 0.5) { chain.add("atempo=0.5"); v /= 0.5; }
        chain.add("atempo=" + fmt(v));
        StringBuilder sb = new StringBuilder("ffmpeg -y -hide_banner -i ");
        sb.append(q(in.getAbsolutePath())).append(" -vn -filter:a \"");
        for (int i = 0; i < chain.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(chain.get(i));
        }
        sb.append("\" -c:a ").append(audioCodec(out)).append(' ');
        if (extOf(out.getName()).equals("mp3")) sb.append("-b:a 192k ");
        sb.append(q(out.getAbsolutePath()));
        return sb.toString();
    }

    /** 变调，semitone 半音，正数升高。保持时长不变。 */
    public static String audioPitch(File in, File out, int semitone) {
        double f = Math.pow(2.0, semitone / 12.0);
        int sr = 44100;
        String filter = "asetrate=" + sr + "*" + fmt(f) + ",aresample=" + sr + ",atempo=" + fmt(1.0 / f);
        return "ffmpeg -y -hide_banner -i " + q(in.getAbsolutePath())
                + " -vn -filter:a \"" + filter + "\" -c:a " + audioCodec(out) + " "
                + q(out.getAbsolutePath());
    }

    public static String audioVolume(File in, File out, double multiple) {
        return "ffmpeg -y -hide_banner -i " + q(in.getAbsolutePath())
                + " -vn -filter:a \"volume=" + fmt(multiple) + "\" -c:a " + audioCodec(out) + " "
                + q(out.getAbsolutePath());
    }

    public static String audioFade(File in, File out, double inSec, double outSec, double total) {
        StringBuilder f = new StringBuilder();
        if (inSec > 0) f.append("afade=t=in:st=0:d=").append(fmt(inSec));
        if (outSec > 0) {
            if (f.length() > 0) f.append(',');
            double st = Math.max(0, total - outSec);
            f.append("afade=t=out:st=").append(fmt(st)).append(":d=").append(fmt(outSec));
        }
        if (f.length() == 0) f.append("anull");
        return "ffmpeg -y -hide_banner -i " + q(in.getAbsolutePath())
                + " -vn -filter:a \"" + f + "\" -c:a " + audioCodec(out) + " "
                + q(out.getAbsolutePath());
    }

    public static String audioNormalize(File in, File out) {
        return "ffmpeg -y -hide_banner -i " + q(in.getAbsolutePath())
                + " -vn -filter:a loudnorm=I=-16:TP=-1.5:LRA=11 -c:a " + audioCodec(out) + " "
                + q(out.getAbsolutePath());
    }

    public static String audioDenoise(File in, File out) {
        return "ffmpeg -y -hide_banner -i " + q(in.getAbsolutePath())
                + " -vn -filter:a \"afftdn=nf=-25\" -c:a " + audioCodec(out) + " "
                + q(out.getAbsolutePath());
    }

    public static String audioExtract(File video, File out) {
        return "ffmpeg -y -hide_banner -i " + q(video.getAbsolutePath())
                + " -vn -c:a " + audioCodec(out) + " " + q(out.getAbsolutePath());
    }

    public static String audioMix(File a, File b, File out, double volA, double volB) {
        String filter = "[0:a]volume=" + fmt(volA) + "[a0];[1:a]volume=" + fmt(volB)
                + "[a1];[a0][a1]amix=inputs=2:duration=longest:normalize=0[out]";
        return "ffmpeg -y -hide_banner -i " + q(a.getAbsolutePath()) + " -i " + q(b.getAbsolutePath())
                + " -filter_complex \"" + filter + "\" -map \"[out]\" -c:a " + audioCodec(out) + " "
                + q(out.getAbsolutePath());
    }

    /** 把音频换成指定采样率的 wave，供后续处理。 */
    public static String audioToWav(File in, File out) {
        return "ffmpeg -y -hide_banner -i " + q(in.getAbsolutePath())
                + " -vn -ac 2 -ar 44100 -c:a pcm_s16le " + q(out.getAbsolutePath());
    }

    // ---------------- 视频命令 ----------------

    public static String videoTrim(File in, File out, double start, double end, boolean reencode) {
        StringBuilder sb = new StringBuilder("ffmpeg -y -hide_banner ");
        if (start > 0) sb.append("-ss ").append(fmt(start)).append(' ');
        if (end > start) sb.append("-to ").append(fmt(end)).append(' ');
        sb.append("-i ").append(q(in.getAbsolutePath())).append(' ');
        if (reencode) {
            sb.append(videoEncodeArgs()).append(" -c:a aac -b:a 160k ");
        } else {
            sb.append("-c copy -avoid_negative_ts make_zero ");
        }
        sb.append(q(out.getAbsolutePath()));
        return sb.toString();
    }

    public static String videoSpeed(File in, File out, double speed, boolean keepAudio) {
        String vf = "[0:v]setpts=PTS/" + fmt(speed) + "[v]";
        String cmd = "ffmpeg -y -hide_banner -i " + q(in.getAbsolutePath()) + " -filter_complex \"";
        if (keepAudio) {
            String af = audioTempoChain(speed);
            cmd += vf + ";[0:a]" + af + "[a]\" -map \"[v]\" -map \"[a]\" ";
        } else {
            cmd += vf + "\" -map \"[v]\" -an ";
        }
        cmd += videoEncodeArgs() + " ";
        if (keepAudio) cmd += "-c:a aac -b:a 160k ";
        cmd += q(out.getAbsolutePath());
        return cmd;
    }

    public static String videoCompress(File in, File out, int height, int crf) {
        String vf = "scale=-2:" + height;
        return "ffmpeg -y -hide_banner -i " + q(in.getAbsolutePath())
                + " -vf \"" + vf + "\" " + videoEncodeArgs()
                + " -c:a aac -b:a 128k " + q(out.getAbsolutePath());
    }

    /** 转竖屏 1080x1920，背景是原画面放大模糊。 */
    public static String videoVertical(File in, File out) {
        String filter = "[0:v]scale=1080:1920:force_original_aspect_ratio=increase,crop=1080:1920,"
                + "boxblur=24:3[bg];[0:v]scale=1080:1920:force_original_aspect_ratio=decrease[fg];"
                + "[bg][fg]overlay=(W-w)/2:(H-h)/2,format=yuv420p[v]";
        return "ffmpeg -y -hide_banner -i " + q(in.getAbsolutePath())
                + " -filter_complex \"" + filter + "\" -map \"[v]\" -map 0:a? "
                + videoEncodeArgs() + " -c:a aac -b:a 160k "
                + q(out.getAbsolutePath());
    }

    /** 视频宽高，读不到返回 null。安卓 7 以下走 MediaMetadataRetriever。 */
    public static int[] sizeOf(String path) {
        if (!Compat.FFMPEG) return Compat.sizeOf(path == null ? null : new File(path));
        try {
            MediaInformation mi = FFprobeKit.getMediaInformation(path).getMediaInformation();
            if (mi == null) return null;
            java.util.List<StreamInformation> streams = mi.getStreams();
            if (streams == null) return null;
            String w = null, h = null;
            for (StreamInformation st : streams) {
                if (st.getWidth() != null && st.getWidth() != 0L && st.getHeight() != null && st.getHeight() != 0L) {
                    w = String.valueOf(st.getWidth());
                    h = String.valueOf(st.getHeight());
                    break;
                }
            }
            if (w == null || h == null) return null;
            int wi = (int) Double.parseDouble(w);
            int hi = (int) Double.parseDouble(h);
            if (wi <= 0 || hi <= 0) return null;
            return new int[]{wi, hi};
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 水印：字号、颜色、透明度、边距都可调，位置四角加居中偏下。
     * size 是按目标视频高度的百分比算出来的像素值，跟预览保持同一个比例。
     */
    public static String videoWatermark(File in, File out, String text, int size, String pos,
                                        String color, int alphaPct, int marginPct) {
        String font = cjkFont();
        int m = Math.max(0, marginPct);
        String xy;
        if ("左上".equals(pos)) xy = "x=" + m + ":y=" + m;
        else if ("右下".equals(pos)) xy = "x=w-tw-" + m + ":y=h-th-" + m;
        else if ("左下".equals(pos)) xy = "x=" + m + ":y=h-th-" + m;
        else if ("右上".equals(pos)) xy = "x=w-tw-" + m + ":y=" + m;
        else xy = "x=(w-tw)/2:y=h-th-" + (m + 20);
        double a = Math.max(0.1, Math.min(1.0, alphaPct / 100.0));
        StringBuilder dt = new StringBuilder("drawtext=");
        if (font != null) dt.append("fontfile=").append(font).append(':');
        dt.append("text=").append(qText(text)).append(':')
                .append("fontsize=").append(Math.max(8, size)).append(':')
                .append("fontcolor=").append(colorWork(color, a)).append(':')
                .append("box=1:boxcolor=black@").append(String.format(java.util.Locale.US, "%.2f", a * 0.4))
                .append(":boxborderw=").append(Math.max(2, size / 5)).append(':')
                .append(xy);
        return "ffmpeg -y -hide_banner -i " + q(in.getAbsolutePath())
                + " -vf \"" + dt + "\" " + videoEncodeArgs()
                + " -c:a copy " + q(out.getAbsolutePath());
    }

    /** "white" + @透明度，ffmpeg 只认 white/black/red/... 或 0xRRGGBB。 */
    private static String colorWork(String color, double a) {
        String c = color == null || color.trim().isEmpty() ? "white" : color.trim();
        return c + "@" + String.format(java.util.Locale.US, "%.2f", a);
    }

    public static String videoMute(File in, File out) {
        return "ffmpeg -y -hide_banner -i " + q(in.getAbsolutePath())
                + " -c:v copy -an " + q(out.getAbsolutePath());
    }

    public static String videoReplaceAudio(File video, File audio, File out) {
        return "ffmpeg -y -hide_banner -i " + q(video.getAbsolutePath())
                + " -i " + q(audio.getAbsolutePath())
                + " -map 0:v -map 1:a -c:v copy -c:a aac -b:a 192k -shortest "
                + q(out.getAbsolutePath());
    }

    public static String videoToGif(File in, File out, int fps, int width) {
        String f = "fps=" + fps + ",scale=" + width + ":-1:flags=lanczos,split[a][b];"
                + "[a]palettegen[p];[b][p]paletteuse";
        return "ffmpeg -y -hide_banner -i " + q(in.getAbsolutePath())
                + " -filter_complex \"" + f + "\" " + q(out.getAbsolutePath());
    }

    public static String videoFrames(File in, File outDir, double everySec) {
        double fps = everySec <= 0 ? 1 : 1.0 / everySec;
        Store.ensure(outDir);
        return "ffmpeg -y -hide_banner -i " + q(in.getAbsolutePath())
                + " -vf fps=" + fmt(fps) + " " + q(new File(outDir, "frame_%04d.jpg").getAbsolutePath());
    }

    public static String concatList(List<File> files, File out, boolean reencode) {
        StringBuilder sb = new StringBuilder("ffmpeg -y -hide_banner -f concat -safe 0 -i ");
        sb.append(q(out.getParentFile() != null ? new File(out.getParentFile(),
                "concat_" + System.currentTimeMillis() + ".txt").getAbsolutePath() : "list.txt"));
        sb.append(" -c ");
        if (reencode) sb.append("v h264_mediacodec -b:v 4M -c:a aac -b:a 160k ");
        else sb.append("copy ");
        sb.append(q(out.getAbsolutePath()));
        return sb.toString();
    }

    /** 生成 concat 列表文件内容。 */
    public static void writeConcatList(File listFile, List<File> files) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (File f : files) {
            sb.append("file '").append(f.getAbsolutePath().replace("'", "'\\''")).append("'\n");
        }
        FileOutputStream os = new FileOutputStream(listFile);
        os.write(sb.toString().getBytes("UTF-8"));
        os.close();
    }

    // ---------------- 小工具 ----------------

    /** ffmpeg-kit-video 不含 x264，视频编码走系统硬件编码器。 */
    public static String videoEncodeArgs() {
        return "-c:v h264_mediacodec -b:v 4M";
    }

    /** 硬件编码失败时的兜底。 */
    public static String videoEncodeFallback() {
        return "-c:v mpeg4 -q:v 4";
    }

    public static String audioCodec(File out) {
        String e = extOf(out.getName());
        if (e.equals("mp3")) return "libmp3lame";
        if (e.equals("wav")) return "pcm_s16le";
        if (e.equals("flac")) return "flac";
        if (e.equals("ogg")) return "libvorbis";
        return "aac";
    }

    private static String audioTempoChain(double speed) {
        List<String> chain = new ArrayList<>();
        double v = speed;
        while (v > 2.0) { chain.add("atempo=2.0"); v /= 2.0; }
        while (v < 0.5) { chain.add("atempo=0.5"); v /= 0.5; }
        chain.add("atempo=" + fmt(v));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < chain.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(chain.get(i));
        }
        return sb.toString();
    }

    public static String fmt(double v) {
        if (Math.abs(v - Math.round(v)) < 0.0001) return String.valueOf(Math.round(v));
        return String.format(java.util.Locale.US, "%.3f", v);
    }

    public static String humanSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024 * 1024) return String.format(java.util.Locale.US, "%.1f MB", bytes / 1048576.0);
        return String.format(java.util.Locale.US, "%.2f GB", bytes / 1073741824.0);
    }

    public static String humanTime(double sec) {
        if (sec <= 0) return "未知";
        int s = (int) Math.round(sec);
        int m = s / 60;
        int r = s % 60;
        if (m >= 60) return (m / 60) + " 小时 " + (m % 60) + " 分";
        return m + ":" + (r < 10 ? "0" + r : String.valueOf(r));
    }

    public static boolean isAudio(String name) {
        String e = extOf(name);
        return e.equals("mp3") || e.equals("wav") || e.equals("m4a") || e.equals("aac")
                || e.equals("flac") || e.equals("ogg") || e.equals("opus") || e.equals("amr")
                || e.equals("wma") || e.equals("ape");
    }

    public static boolean isVideo(String name) {
        String e = extOf(name);
        return e.equals("mp4") || e.equals("mov") || e.equals("mkv") || e.equals("avi")
                || e.equals("3gp") || e.equals("webm") || e.equals("flv") || e.equals("m4v")
                || e.equals("ts") || e.equals("wmv");
    }
}
