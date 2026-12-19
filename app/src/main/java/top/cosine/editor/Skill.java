package top.cosine.editor;

import android.content.Context;

/**
 * 使用者水平：新手 / 老手。
 *
 * 新手：简化首页，只放新建、打开、教程、预览等最常用入口；
 * 老手：保持原本完整编辑器，全部功能可见。
 * 选择存在本地，设置里随时可以换。
 */
public final class Skill {

    public static final int NEWBIE = 0;
    public static final int VETERAN = 1;

    private static final String KEY = "skill";

    /** 进程内缓存。 */
    public static int cur = -1;

    private Skill() {}

    public static int get(Context c) {
        if (cur >= 0) return cur;
        try {
            cur = c.getSharedPreferences("cosine", Context.MODE_PRIVATE).getInt(KEY, NEWBIE);
        } catch (Throwable t) {
            cur = NEWBIE;
        }
        if (cur < 0 || cur > 1) cur = NEWBIE;
        return cur;
    }

    public static void set(Context c, int s) {
        cur = s;
        try {
            c.getSharedPreferences("cosine", Context.MODE_PRIVATE).edit().putInt(KEY, s).apply();
        } catch (Throwable ignored) { }
    }

    public static boolean chosen(Context c) {
        try {
            return c.getSharedPreferences("cosine", Context.MODE_PRIVATE).contains(KEY);
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean newbie() {
        return cur == NEWBIE;
    }

    public static String name(int s) {
        return s == VETERAN ? "老手" : "新手";
    }

    public static String desc(int s) {
        return s == VETERAN
                ? "完整编辑器：全部功能、高级入口、代码操作都在，按原来的样子用。"
                : "简化界面：只放最常用的新建、打开、教程、预览，大按钮一步到位。";
    }
}
