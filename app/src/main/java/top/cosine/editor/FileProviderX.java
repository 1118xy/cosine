package top.cosine.editor;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;

/** 极简文件提供器，用于分享安装包与触发安装。 */
public class FileProviderX extends ContentProvider {

    // 跟着包名走：优化版 / 高难版各有自己的 authority，
    // 否则三个版本同时装，第二个会报「安装包冲突」装不进去。
    public static final String AUTHORITY = BuildConfig.APPLICATION_ID + ".files";

    public static Uri uriFor(File f) {
        return new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(f.getAbsolutePath()).build();
    }

    @Override public boolean onCreate() { return true; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws java.io.FileNotFoundException {
        String path = uri.getPath();
        if (path == null) throw new java.io.FileNotFoundException("empty");
        return ParcelFileDescriptor.open(new File(path), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri) {
        String p = uri.getPath();
        if (p != null && p.endsWith(".apk")) return "application/vnd.android.package-archive";
        if (p != null && p.endsWith(".zip")) return "application/zip";
        if (p != null && p.endsWith(".png")) return "image/png";
        return "application/octet-stream";
    }

    @Override public Cursor query(Uri uri, String[] projection, String sel, String[] args, String sort) {
        String p = uri.getPath();
        File f = p == null ? null : new File(p);
        MatrixCursor c = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        if (f != null && f.exists()) c.addRow(new Object[]{f.getName(), f.length()});
        return c;
    }

    @Override public Uri insert(Uri uri, ContentValues values) { return null; }

    @Override public int delete(Uri uri, String s, String[] a) { return 0; }

    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
}
