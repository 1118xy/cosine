package top.cosine.editor;

import android.graphics.Bitmap;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;

/**
 * 原生剪辑：不重新编码，直接把音视频轨复制/裁掉，稳定且快。
 *
 * ffmpeg 能做的花活（压缩、变速、水印、竖屏）要重编码，手机上靠硬件编码器，
 * 有的机型不吃；而裁剪、静音、抽音轨、抽帧、拼接这几样是「剪辑」的骨架，
 * 用 MediaExtractor + MediaMuxer 一行都不编，绝对不会失败。
 *
 * 全部同步调用，调用方自己放进子线程。
 */
public class VideoNative {

    /** 无损裁剪。start/end 单位秒，end<=start 表示到结尾。返回 false 表示这条路走不通，调用方改用 ffmpeg。 */
    public static boolean trim(File in, File out, double start, double end) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        ex.setDataSource(in.getAbsolutePath());
        long startUs = (long) (Math.max(0, start) * 1_000_000L);
        long endUs = end > start ? (long) (end * 1_000_000L) : 0;

        int count = ex.getTrackCount();
        MediaMuxer mx = new MediaMuxer(out.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        int[] map = new int[count];
        for (int i = 0; i < count; i++) map[i] = -1;
        boolean hasVideo = false;
        try {
            for (int i = 0; i < count; i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime == null) continue;
                if (mime.startsWith("video/")) hasVideo = true;
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    map[i] = mx.addTrack(f);
                }
            }
            if (!hasVideo) { mx.release(); ex.release(); return false; }
            mx.start();
            ByteBuffer buf = ByteBuffer.allocate(4 * 1024 * 1024);
            long written = 0;
            for (int i = 0; i < count; i++) {
                if (map[i] < 0) continue;
                ex.selectTrack(i);
                if (startUs > 0) ex.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
                MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
                while (true) {
                    long pts = ex.getSampleTime();
                    if (pts < 0) break;
                    if (endUs > 0 && pts > endUs) break;
                    buf.clear();
                    int size = ex.readSampleData(buf, 0);
                    if (size <= 0) { ex.advance(); continue; }
                    info.offset = 0;
                    info.size = size;
                    long rel = pts - startUs;
                    info.presentationTimeUs = rel < 0 ? 0 : rel;
                    info.flags = ex.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC;
                    mx.writeSampleData(map[i], buf, info);
                    written += size;
                    ex.advance();
                }
                ex.unselectTrack(i);
            }
            mx.stop();
            if (written == 0) throw new Exception("裁剪后没有数据，起点可能超出时长");
        } finally {
            try { mx.release(); } catch (Throwable ignored) { }
            try { ex.release(); } catch (Throwable ignored) { }
            if (!out.isFile() || out.length() < 1024) {
                out.delete();
                return false;
            }
        }
        return true;
    }

    /** 只留画面，去掉声音。 */
    public static boolean mute(File in, File out) throws Exception {
        return copyTracks(in, out, true, false);
    }

    /** 只留声音，抽成 m4a。视频里的音轨不是 aac 时这条路会失败，交给 ffmpeg 重编码。 */
    public static boolean extractAudio(File in, File out) throws Exception {
        return copyTracks(in, out, false, true);
    }

    /** 按 mime 挑轨道复制。 */
    private static boolean copyTracks(File in, File out, boolean wantVideo, boolean wantAudio) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        ex.setDataSource(in.getAbsolutePath());
        int count = ex.getTrackCount();
        MediaMuxer mx = new MediaMuxer(out.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        int[] map = new int[count];
        for (int i = 0; i < count; i++) map[i] = -1;
        boolean picked = false;
        try {
            for (int i = 0; i < count; i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime == null) continue;
                boolean v = mime.startsWith("video/");
                boolean a = mime.startsWith("audio/");
                if ((wantVideo && v) || (wantAudio && a)) {
                    map[i] = mx.addTrack(f);
                    picked = true;
                }
            }
            if (!picked) { mx.release(); ex.release(); return false; }
            mx.start();
            ByteBuffer buf = ByteBuffer.allocate(4 * 1024 * 1024);
            long written = 0;
            for (int i = 0; i < count; i++) {
                if (map[i] < 0) continue;
                ex.selectTrack(i);
                MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
                while (true) {
                    long pts = ex.getSampleTime();
                    if (pts < 0) break;
                    buf.clear();
                    int size = ex.readSampleData(buf, 0);
                    if (size <= 0) { ex.advance(); continue; }
                    info.offset = 0;
                    info.size = size;
                    info.presentationTimeUs = pts;
                    info.flags = ex.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC;
                    mx.writeSampleData(map[i], buf, info);
                    written += size;
                    ex.advance();
                }
                ex.unselectTrack(i);
            }
            mx.stop();
            if (written == 0) throw new Exception("没有可复制的轨道数据");
        } finally {
            try { mx.release(); } catch (Throwable ignored) { }
            try { ex.release(); } catch (Throwable ignored) { }
            if (!out.isFile() || out.length() < 1024) {
                out.delete();
                return false;
            }
        }
        return true;
    }

    /** 两个视频参数一致时直接接在一起，不做重编码。 */
    public static boolean concat(File a, File b, File out) throws Exception {
        MediaExtractor ea = new MediaExtractor();
        MediaExtractor eb = new MediaExtractor();
        ea.setDataSource(a.getAbsolutePath());
        eb.setDataSource(b.getAbsolutePath());
        int na = ea.getTrackCount();
        int nb = eb.getTrackCount();
        if (na != nb) { release(ea, eb); return false; }

        // 每个轨道 i 在 b 里找 mime 相同的轨道
        int[] bi = new int[na];
        for (int i = 0; i < na; i++) {
            MediaFormat fa = ea.getTrackFormat(i);
            String mime = fa.getString(MediaFormat.KEY_MIME);
            bi[i] = -1;
            if (mime == null) { release(ea, eb); return false; }
            for (int j = 0; j < nb; j++) {
                MediaFormat fb = eb.getTrackFormat(j);
                if (mime.equals(fb.getString(MediaFormat.KEY_MIME))) {
                    bi[i] = j;
                    if (mime.startsWith("video/")) {
                        Integer wa = fa.getInteger(MediaFormat.KEY_WIDTH);
                        Integer ha = fa.getInteger(MediaFormat.KEY_HEIGHT);
                        Integer wb = fb.getInteger(MediaFormat.KEY_WIDTH);
                        Integer hb = fb.getInteger(MediaFormat.KEY_HEIGHT);
                        if (wa != null && ha != null && wb != null && hb != null
                                && (wa.intValue() != wb.intValue() || ha.intValue() != hb.intValue())) {
                            release(ea, eb);
                            return false;
                        }
                    }
                    break;
                }
            }
            if (bi[i] < 0) { release(ea, eb); return false; }
        }

        long offsetUs = durationUs(a);
        MediaMuxer mx = new MediaMuxer(out.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        int[] map = new int[na];
        try {
            for (int i = 0; i < na; i++) map[i] = mx.addTrack(ea.getTrackFormat(i));
            mx.start();
            ByteBuffer buf = ByteBuffer.allocate(4 * 1024 * 1024);
            long written = 0;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            for (int round = 0; round < 2; round++) {
                MediaExtractor ex = round == 0 ? ea : eb;
                for (int i = 0; i < na; i++) {
                    int track = round == 0 ? i : bi[i];
                    ex.selectTrack(track);
                    while (true) {
                        long pts = ex.getSampleTime();
                        if (pts < 0) break;
                        buf.clear();
                        int size = ex.readSampleData(buf, 0);
                        if (size <= 0) { ex.advance(); continue; }
                        info.offset = 0;
                        info.size = size;
                        info.presentationTimeUs = pts + (round == 0 ? 0 : offsetUs);
                        info.flags = ex.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC;
                        mx.writeSampleData(map[i], buf, info);
                        written += size;
                        ex.advance();
                    }
                    ex.unselectTrack(track);
                }
            }
            mx.stop();
            if (written == 0) throw new Exception("拼接没有数据");
        } finally {
            release(ea, eb);
            try { mx.release(); } catch (Throwable ignored) { }
            if (!out.isFile() || out.length() < 1024) {
                out.delete();
                return false;
            }
        }
        return true;
    }

    /** 抽帧：每秒一张可以调。失败返回 0。 */
    public static int frames(File in, File dir, double everySec) {
        if (dir.exists()) {
            File[] old = dir.listFiles();
            if (old != null) for (File f : old) f.delete();
        }
        dir.mkdirs();
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        int n = 0;
        try {
            r.setDataSource(in.getAbsolutePath());
            long dur = 0;
            try {
                String d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                if (d != null) dur = Long.parseLong(d);
            } catch (Throwable ignored) { }
            double step = everySec <= 0 ? 1 : everySec;
            if (dur <= 0) {
                Bitmap f = r.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                if (f != null) { write(f, dir, 1); n++; f.recycle(); }
                return n;
            }
            for (double t = 0; t * 1000 < dur && n < 400; t += step) {
                Bitmap f = r.getFrameAtTime((long) (t * 1_000_000L),
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                if (f == null) continue;
                n++;
                write(f, dir, n);
                f.recycle();
            }
        } catch (Throwable ignored) {
        } finally {
            try { r.release(); } catch (Throwable ignored) { }
        }
        return n;
    }

    private static void write(Bitmap b, File dir, int idx) {
        try {
            FileOutputStream os = new FileOutputStream(
                    new File(dir, String.format(java.util.Locale.US, "frame_%04d.jpg", idx)));
            b.compress(Bitmap.CompressFormat.JPEG, 92, os);
            os.close();
        } catch (Throwable ignored) { }
    }

    public static long durationUs(File f) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(f.getAbsolutePath());
            String d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (d != null) return Long.parseLong(d) * 1000L;
        } catch (Throwable ignored) {
        } finally {
            try { r.release(); } catch (Throwable ignored) { }
        }
        return 0;
    }

    private static void release(MediaExtractor a, MediaExtractor b) {
        try { a.release(); } catch (Throwable ignored) { }
        try { b.release(); } catch (Throwable ignored) { }
    }
}
