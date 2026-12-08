package top.cosine.editor;

import android.app.Activity;
import android.app.Dialog;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * 保存动作统一入口：任何地方存东西，都只给两个选项。
 *
 *  1) 保存到本地相册   → MediaStore 写进相册 / 下载目录，退出应用还在
 *  2) 保存到工程菜单   → 写进工程目录，不进相册、不下载，长按才会下载
 *
 * 音频和视频不进相册也能在「文件管理」里看到，这里按 mime 分流到
 * Images / Video / Audio / Downloads 四张表。
 */
public class Saver {

    public static String mimeOf(String name) {
        String e = MediaCore.extOf(name);
        if (e.equals("mp4") || e.equals("m4v")) return "video/mp4";
        if (e.equals("mov")) return "video/quicktime";
        if (e.equals("3gp")) return "video/3gpp";
        if (e.equals("mkv")) return "video/x-matroska";
        if (e.equals("webm")) return "video/webm";
        if (e.equals("mp3")) return "audio/mpeg";
        if (e.equals("m4a") || e.equals("aac")) return "audio/mp4";
        if (e.equals("wav")) return "audio/wav";
        if (e.equals("flac")) return "audio/flac";
        if (e.equals("ogg")) return "audio/ogg";
        if (e.equals("png")) return "image/png";
        if (e.equals("jpg") || e.equals("jpeg")) return "image/jpeg";
        if (e.equals("gif")) return "image/gif";
        if (e.equals("webp")) return "image/webp";
        return "application/octet-stream";
    }

    /** 弹两个选项。src 是刚做出来的文件；projDir 是工程目录。 */
    public static void askSave(final Activity a, final File src, final File projDir) {
        if (src == null || !src.isFile()) return;
        final String name = src.getName();
        LinearLayout box = Ui.column(a);
        box.addView(Ui.text(a, "保存 " + name, 16, Ui.TEXT, true));
        box.addView(Ui.space(a, 0, Ui.dp(a, 6)));
        box.addView(Ui.text(a,
                "不用再确认，点哪个就是哪个。", 11, Ui.TEXT3, false));
        box.addView(Ui.space(a, 0, Ui.dp(a, 14)));

        TextView album = Ui.button(a, "保存到本地相册", true);
        box.addView(album, Ui.lp(-1, -2));
        box.addView(Ui.space(a, 0, Ui.dp(a, 6)));
        box.addView(Ui.text(a,
                "写进相册 / 下载目录，退出应用也还在，文件管理里能翻到。",
                11, Ui.TEXT3, false));
        box.addView(Ui.space(a, 0, Ui.dp(a, 12)));

        TextView proj = Ui.button(a, "保存到工程菜单", false);
        box.addView(proj, Ui.lp(-1, -2));
        box.addView(Ui.space(a, 0, Ui.dp(a, 6)));
        box.addView(Ui.text(a,
                "不写手机存储，只出现在工程文件列表；之后长按它才有「下载」。",
                11, Ui.TEXT3, false));
        box.addView(Ui.space(a, 0, Ui.dp(a, 14)));

        TextView cancel = Ui.action(a, "取消", Ui.TEXT2);
        box.addView(cancel);

        final Dialog dlg = Ui.sheet(a, box);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dlg.dismiss(); }
        });
        album.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                dlg.dismiss();
                String r = toGallery(a, src, name);
                toast(a, r);
            }
        });
        proj.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                dlg.dismiss();
                String r = toProject(src, projDir);
                toast(a, r);
            }
        });
    }

    private static void toast(Activity a, String msg) {
        if (msg == null) return;
        android.widget.Toast.makeText(a, msg, android.widget.Toast.LENGTH_SHORT).show();
    }

    /** 选项一：进相册 / 下载目录。返回给人看的结果。 */
    public static String toGallery(Activity a, File src, String name) {
        String mime = mimeOf(name);
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                boolean media = mime.startsWith("image/") || mime.startsWith("video/")
                        || mime.startsWith("audio/");
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                cv.put(MediaStore.MediaColumns.RELATIVE_PATH,
                        media ? "cosine" : Environment.DIRECTORY_DOWNLOADS + "/cosine");
                cv.put(MediaStore.MediaColumns.IS_PENDING, 1);
                Uri dir = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
                if (mime.startsWith("image/")) dir = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
                else if (mime.startsWith("video/")) dir = MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
                else if (mime.startsWith("audio/")) dir = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
                Uri uri = a.getContentResolver().insert(dir, cv);
                if (uri == null) throw new Exception("系统不肯创建相册条目");
                OutputStream os = a.getContentResolver().openOutputStream(uri);
                copy(src, os);
                cv.clear();
                cv.put(MediaStore.MediaColumns.IS_PENDING, 0);
                a.getContentResolver().update(uri, cv, null, null);
                return "已保存到相册：" + name;
            }
            File dir = new File(Environment.getExternalStoragePublicDirectory(
                    mime.startsWith("image/") || mime.startsWith("video/") || mime.startsWith("audio/")
                            ? Environment.DIRECTORY_PICTURES : Environment.DIRECTORY_DOWNLOADS), "cosine");
            dir.mkdirs();
            File dst = unique(new File(dir, name));
            copy(src, new FileOutputStream(dst));
            return "已保存到：" + dst.getAbsolutePath();
        } catch (Throwable t) {
            return "保存失败：" + (t.getMessage() == null ? t.toString() : t.getMessage());
        }
    }

    /** 选项二：只进工程目录，不碰相册。 */
    public static String toProject(File src, File projDir) {
        try {
            if (projDir == null) return "保存失败：工程目录不存在";
            projDir.mkdirs();
            File dst = unique(new File(projDir, src.getName()));
            copy(src, new FileOutputStream(dst));
            return "已放进工程文件：" + dst.getName() + "（长按可下载）";
        } catch (Throwable t) {
            return "保存失败：" + (t.getMessage() == null ? t.toString() : t.getMessage());
        }
    }

    /** 重名自动编号：名字.1.ext → 名字.2.ext，和工程里同一套规则。 */
    public static File unique(File f) {
        return Store.uniqueName(f.getParentFile(), f.getName());
    }

    public static void copy(File src, OutputStream os) throws Exception {
        InputStream in = new FileInputStream(src);
        try {
            byte[] buf = new byte[256 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
        } finally {
            try { in.close(); } catch (Throwable ignored) { }
            try { os.close(); } catch (Throwable ignored) { }
        }
    }
}
