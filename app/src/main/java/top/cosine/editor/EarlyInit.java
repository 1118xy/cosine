package top.cosine.editor;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;

/**
 * 最早跑起来的那一个。
 *
 * 系统创建 ContentProvider 的顺序在 Application.onCreate 之前，而 Shizuku 的 provider
 * 会在这时候自动去初始化 Sui，某些手机上直接抛异常，表现就是「点开就闪退」。
 * 所以这里放一个排在最前面的空 provider，抢在 Shizuku 之前把它的自动初始化关掉。
 *
 * 不读不写任何数据，只为抢这个时机。
 */
public class EarlyInit extends ContentProvider {

    @Override public boolean onCreate() {
        try {
            rikka.shizuku.ShizukuProvider.disableAutomaticSuiInitialization();
        } catch (Throwable ignored) {
        }
        return true;
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection,
                                  String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override public String getType(Uri uri) {
        return null;
    }

    @Override public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}