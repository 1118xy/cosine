package top.cosine.editor;

/**
 * 判断现在是哪个版本。四个版本共用一套源码，只靠包名区分。
 *
 * normal → top.cosine.editor
 * opt    → top.cosine.editor.opt（优化版：只留稳的基础功能）
 * hard   → top.cosine.editor.hard（高难版：全开 + 语音圆钮）
 * wifi   → top.cosine.editor.wifi（WIFI 版：网络与蓝牙）
 */
public final class Variant {

    private Variant() {}

    public static String id() {
        try {
            return BuildConfig.APPLICATION_ID;
        } catch (Throwable t) {
            return "";
        }
    }

    public static boolean isOpt() {
        return id().endsWith(".opt");
    }

    public static boolean isHard() {
        return id().endsWith(".hard");
    }

    public static boolean isWifi() {
        return id().endsWith(".wifi");
    }

    /** 全面版：一个包装五种模式，启动时自己选。 */
    public static boolean isFull() {
        return id().endsWith(".full");
    }

    /** 商店精简版：只留低风险本地工具。 */
    public static boolean isStore() {
        return id().endsWith(".store");
    }

    public static boolean isNormal() {
        return !isOpt() && !isHard() && !isWifi() && !isFull() && !isStore();
    }

    /** 高难版 / WIFI 版才放出来的东西。 */
    public static boolean advanced() {
        return (isHard() || isWifi() || isNormal()) && !isStore();
    }

    public static String tag() {
        if (isOpt()) return "优化版";
        if (isHard()) return "高难版";
        if (isWifi()) return "WIFI 版";
        if (isFull()) return "全面版";
        if (isStore()) return "商店版";
        return "安卓版";
    }
}