package top.cosine.editor;

import android.content.Context;

/**
 * 当前用哪个版本的功能。
 *
 * 四个单独安装包按包名固定；「全面版」是一个包，靠这里的选择切换，
 * 选完之后把功能集合当成对应版本来用，不再需要装四个。
 */
public final class Mode {

    public static final int NORMAL = 0;   // 安卓版（原始版）
    public static final int OPT = 1;      // 优化版
    public static final int HARD = 2;     // 高难版
    public static final int WIFI = 3;     // WIFI 版
    public static final int MAIN = 4;     // 主文件（什么都不裁，最全）
    public static final int PRO  = 5;     // 专业版（全开 + 引擎资源 + 工具箱，需先下资源包）

    private static final String KEY = "mode";

    /** 进程内的当前模式，Application 启动时读进来。 */
    public static int cur = -1;

    private Mode() {}

    public static int get(Context c) {
        if (cur >= 0) return cur;
        try {
            cur = c.getSharedPreferences("cosine", Context.MODE_PRIVATE).getInt(KEY, MAIN);
        } catch (Throwable t) {
            cur = MAIN;
        }
        if (cur < 0 || cur > 5) cur = MAIN;
        return cur;
    }

    public static void set(Context c, int m) {
        cur = m;
        try {
            c.getSharedPreferences("cosine", Context.MODE_PRIVATE).edit().putInt(KEY, m).apply();
        } catch (Throwable ignored) { }
    }

    public static boolean chosen(Context c) {
        try {
            return c.getSharedPreferences("cosine", Context.MODE_PRIVATE).contains(KEY);
        } catch (Throwable t) {
            return false;
        }
    }

    public static String name(int m) {
        switch (m) {
            case OPT: return "优化版";
            case HARD: return "高难版";
            case WIFI: return "WIFI 版";
            case NORMAL: return "安卓版";
            case PRO: return "专业版";
            default: return "主文件";
        }
    }

    public static String desc(int m) {
        switch (m) {
            case OPT: return "只留最稳的：工程、编辑、预览、打包、文件管理。没有创作台，也没有高级功能。";
            case HARD: return "全开 + 语音圆钮 + 手写 ffmpeg 参数。老手用，新手建议先走安卓版和优化版。";
            case WIFI: return "编程全在，另加网络与蓝牙：扫 WiFi、热点、测速、流量、局域网传文件、蓝牙、卫星。";
            case NORMAL: return "默认推荐。编辑、创作台、音乐、投屏、打包都在，稳。";
            case PRO: return "功能全开的一档：密码箱、人脸、Christian 引擎、终端、ADB / 无障碍、虚拟机入口、全套工具箱。"
                    + "要先下载专业版资源包才能切过来，下完点「开始使用」。";
            default: return "什么都不裁：所有入口都在，创作台、高级功能、网络与蓝牙、语音圆钮全给。";
        }
    }

    // ---------------- 判断 ----------------

    /** 优化版：裁掉创作台与高级功能。 */
    public static boolean isOpt() {
        return cur == OPT || Variant.isOpt();
    }

    /** 要不要显示创作台。 */
    public static boolean studio() {
        return cur != OPT && !Variant.isOpt();
    }

    /** 要不要显示高级功能（ADB / 无障碍 / 代码助手）。 */
    public static boolean advanced() {
        return !isOpt() && !Variant.isStore();
    }

    /** 网络与蓝牙入口：WIFI 版或主文件。 */
    public static boolean network() {
        return !Variant.isStore() && (cur == WIFI || cur == MAIN || cur == PRO || Variant.isWifi());
    }

    /** 语音圆钮入口：高难版或主文件。 */
    public static boolean orb() {
        return !Variant.isStore() && (cur == HARD || cur == MAIN || cur == PRO || Variant.isHard());
    }
}