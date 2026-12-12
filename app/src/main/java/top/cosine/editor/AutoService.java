package top.cosine.editor;

import android.accessibilityservice.AccessibilityService;
import android.os.Build;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * 无障碍服务：让 cosine 能「看见」屏幕、能在别的应用里点按钮。
 *
 * 只做三件事，不多做：
 *   1) 读屏：把当前窗口里的文字、按钮名、输入框内容全部抓成一个字符串；
 *   2) 点按：按文字 / 描述找到控件并点它；
 *   3) 手势：点坐标、滑动（安卓 7.0 起才有 dispatchGesture，低版本自动跳过）。
 *
 * 不做的事：不后台偷偷点、不上传任何屏幕内容、不在你没开的时候自己启动。
 * 用户不开这个服务，应用其它功能照常。
 */
public class AutoService extends AccessibilityService {

    private static volatile AutoService inst;

    public static boolean ready() {
        return inst != null;
    }

    public static AutoService get() {
        return inst;
    }

    @Override public void onServiceConnected() {
        super.onServiceConnected();
        inst = this;
    }

    @Override public boolean onUnbind(android.content.Intent intent) {
        inst = null;
        return super.onUnbind(intent);
    }

    @Override public void onDestroy() {
        inst = null;
        super.onDestroy();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        // 不需要常驻监听，读屏时现读现取，省电也少惹麻烦
    }

    @Override public void onInterrupt() { }

    // ---------------- 读屏 ----------------

    /** 当前窗口全部可读文字，一行一个，带类型标记。没开服务返回 null。 */
    public String screenText() {
        if (inst == null) return null;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return "（当前窗口读不到内容，可能是游戏或系统界面）";
        StringBuilder sb = new StringBuilder();
        collect(root, sb, 0);
        return sb.length() == 0 ? "（这一屏没有可读文字）" : sb.toString();
    }

    private void collect(AccessibilityNodeInfo n, StringBuilder sb, int depth) {
        if (n == null || depth > 24 || sb.length() > 8000) return;
        CharSequence t = n.getText();
        CharSequence d = n.getContentDescription();
        if (t != null && t.length() > 0) {
            sb.append(t).append(n.isEditable() ? "  [输入框]" : "").append('\n');
        } else if (d != null && d.length() > 0) {
            sb.append('[').append(d).append("]\n");
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            collect(n.getChild(i), sb, depth + 1);
        }
    }

    public String currentPackage() {
        if (inst == null) return "";
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return "";
        CharSequence p = root.getPackageName();
        return p == null ? "" : p.toString();
    }

    // ---------------- 点按 ----------------

    /** 按文字点。返回是否点到了。 */
    public boolean clickText(String text) {
        if (inst == null || text == null || text.isEmpty()) return false;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        return clickIn(root, text, 0);
    }

    private boolean clickIn(AccessibilityNodeInfo n, String text, int depth) {
        if (n == null || depth > 24) return false;
        String t = n.getText() == null ? "" : n.getText().toString();
        String d = n.getContentDescription() == null ? "" : n.getContentDescription().toString();
        if (t.contains(text) || d.contains(text)) {
            AccessibilityNodeInfo p = n;
            while (p != null) {
                if (p.isClickable()) {
                    return p.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                }
                p = p.getParent();
            }
            // 控件自己不可点，就用坐标硬点一下（安卓 7 起支持）
            if (Build.VERSION.SDK_INT >= 24) {
                android.graphics.Rect r = new android.graphics.Rect();
                n.getBoundsInScreen(r);
                if (!r.isEmpty()) {
                    tap(r.centerX(), r.centerY());
                    return true;
                }
            }
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            if (clickIn(n.getChild(i), text, depth + 1)) return true;
        }
        return false;
    }

    /** 往当前焦点输入框里写字。 */
    public boolean typeText(String text) {
        if (inst == null || text == null) return false;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        AccessibilityNodeInfo focus = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (focus == null) return false;
        android.os.Bundle b = new android.os.Bundle();
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        return focus.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
    }

    // ---------------- 手势（安卓 7.0 起） ----------------

    public boolean tap(float x, float y) {
        if (!gestureOk()) return false;
        return Gest.tap(this, x, y);
    }

    public boolean swipe(float x1, float y1, float x2, float y2, long ms) {
        if (!gestureOk()) return false;
        return Gest.swipe(this, x1, y1, x2, y2, ms);
    }

    private boolean gestureOk() {
        return inst != null && Build.VERSION.SDK_INT >= 24;
    }

    public void back() {
        if (inst == null) return;
        try { performGlobalAction(GLOBAL_ACTION_BACK); } catch (Throwable ignored) { }
    }

    public void home() {
        if (inst == null) return;
        try { performGlobalAction(GLOBAL_ACTION_HOME); } catch (Throwable ignored) { }
    }

    // ---------------- 给自动化用的简单脚本 ----------------

    /**
     * 跑一段「拟人指令」：每行一条，支持
     *   等 1.5      等 1.5 秒
     *   点 登录      点文字包含「登录」的控件
     *   输 你好      往焦点输入框写字
     *   划 500 1500 500 500   从 (500,1500) 划到 (500,500)
     *   返回  /  主页
     * 返回执行日志。
     */
    public String runScript(String script, final List<String> log) {
        if (inst == null) return "无障碍服务没开，先去设置里打开。";
        if (script == null) return "";
        String[] lines = script.split("\n");
        int done = 0;
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            try {
                if (line.startsWith("等")) {
                    float s = Float.parseFloat(line.substring(1).trim());
                    Thread.sleep((long) (s * 1000));
                } else if (line.startsWith("点")) {
                    boolean ok = clickText(line.substring(1).trim());
                    note(log, "点 " + line.substring(1).trim() + (ok ? " 成功" : " 没找到"));
                } else if (line.startsWith("输")) {
                    note(log, typeText(line.substring(1).trim()) ? "输入成功" : "输入失败（没找到焦点输入框）");
                } else if (line.startsWith("划")) {
                    String[] p = line.substring(1).trim().split("\\s+");
                    if (p.length == 4) {
                        swipe(Float.parseFloat(p[0]), Float.parseFloat(p[1]),
                                Float.parseFloat(p[2]), Float.parseFloat(p[3]), 300);
                        note(log, "滑动完成");
                    }
                } else if (line.equals("返回")) {
                    back();
                    note(log, "返回");
                } else if (line.equals("主页")) {
                    home();
                    note(log, "回到桌面");
                } else {
                    note(log, "看不懂这一行：" + line);
                }
                done++;
            } catch (Throwable t) {
                note(log, "第 " + done + " 行出错：" + t);
            }
        }
        return "执行完 " + done + " 条指令。";
    }

    private void note(List<String> log, String s) {
        if (log != null) {
            synchronized (log) { log.add(s); }
        }
    }
}