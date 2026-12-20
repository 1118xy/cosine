package top.cosine.editor;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;

/**
 * Shizuku 通道：就是「十ZQ / 游龙」那套做法。
 *
 * 逻辑很简单：
 *   1) 手机上装一个 Shizuku（开源，Play 商店或 GitHub 都有），
 *      它自己靠「无线调试」拿到 adb 权限，启动一个常驻服务；
 *   2) 我们的应用通过 Shizuku 的 binder 请求一次授权，用户点「允许」；
 *   3) 之后我们就能以 shell（uid 2000）身份执行命令，不用电脑、不用数据线。
 *
 * 所以流程是「装软件 → 点授权 → 能用」，不是「装我们的应用就直接有 root」。
 * 安卓 7 以下没有这套机制，自动降级成不能用。
 */
public final class Shx {

    private Shx() {}

    /** Shizuku 本身最低要安卓 7（API 24），再低连 binder 都没有。 */
    public static final boolean SUPPORTED = Build.VERSION.SDK_INT >= 24;

    public static final int REQ_CODE = 0x5A1;

    // ---------------- 状态 ----------------

    public static boolean installed(Context c) {
        return pkg(c, "moe.shizuku.privileged.api") || pkg(c, "moe.shizuku.manager");
    }

    private static boolean pkg(Context c, String p) {
        try {
            c.getPackageManager().getPackageInfo(p, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 服务活着（用户点过「启动」）。 */
    public static boolean alive() {
        if (!SUPPORTED) return false;
        try {
            return rikka.shizuku.Shizuku.pingBinder();
        } catch (Throwable t) {
            return false;
        }
    }

    /** 本应用拿到授权了。 */
    public static boolean granted() {
        if (!alive()) return false;
        try {
            return rikka.shizuku.Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static String stateText(Context c) {
        if (!SUPPORTED) return "安卓 " + Build.VERSION.SDK_INT + "，这套机制要安卓 7.0 以上";
        if (!installed(c)) return "没装 Shizuku（要先装它）";
        if (!alive()) return "装了，但服务没在跑（去 Shizuku 里点「启动」）";
        if (!granted()) return "服务在跑，这个应用还没被授权";
        return "已授权，可以执行命令";
    }

    /** 用户点「允许」之后系统回调会走到这里。 */
    public interface OnAuth {
        void onResult(boolean ok, String msg);
    }

    public static void request(final OnAuth cb) {
        if (!alive()) {
            cb.onResult(false, "Shizuku 服务没在跑，先去 Shizuku 里点启动");
            return;
        }
        try {
            if (granted()) {
                cb.onResult(true, "之前就授权过了");
                return;
            }
            rikka.shizuku.Shizuku.addRequestPermissionResultListener(
                    new rikka.shizuku.Shizuku.OnRequestPermissionResultListener() {
                        @Override public void onRequestPermissionResult(int code, int result) {
                            try {
                                rikka.shizuku.Shizuku.removeRequestPermissionResultListener(this);
                            } catch (Throwable ignored) { }
                            cb.onResult(result == PackageManager.PERMISSION_GRANTED,
                                    result == PackageManager.PERMISSION_GRANTED ? "授权成功" : "被拒绝了");
                        }
                    });
            rikka.shizuku.Shizuku.requestPermission(REQ_CODE);
        } catch (Throwable t) {
            cb.onResult(false, "请求授权失败：" + t);
        }
    }

    // ---------------- 执行 ----------------

    public static final class Result {
        public int code = -1;
        public String out = "";
        public boolean ok() { return code == 0; }
        public String text() {
            String s = out == null ? "" : out.trim();
            return s.isEmpty() ? ("(退出码 " + code + "，没有输出)") : s;
        }
    }

    /** 同步执行，会阻塞，必须放后台线程。 */
    public static Result exec(String cmd) {
        Result r = new Result();
        // WIFI 版的 TCG 提前拦：命令还没发给 shell
        try {
            android.content.Context c = App.ctx();
            if (c != null) {
                String why = Shield.checkCommand(c, cmd);
                if (why != null) {
                    r.code = 126;
                    r.out = why;
                    return r;
                }
            }
        } catch (Throwable ignored) {
        }
        if (!granted()) {
            r.out = "还没授权 Shizuku";
            return r;
        }
        try {
            Process p = rikka.shizuku.Shizuku.newProcess(
                    new String[]{"sh", "-c", cmd}, null, null);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            BufferedInputStream bis = new BufferedInputStream(p.getInputStream());
            byte[] buf = new byte[4096];
            int n;
            while ((n = bis.read(buf)) > 0) {
                bos.write(buf, 0, n);
                if (bos.size() > 200000) break;
            }
            try { p.waitFor(); } catch (Throwable ignored) { }
            r.code = p.exitValue();
            r.out = new String(bos.toByteArray(), "UTF-8");
            try { p.destroy(); } catch (Throwable ignored) { }
        } catch (Throwable t) {
            r.out = "执行失败：" + t;
        }
        return r;
    }

    // ---------------- 招牌功能：一键把自己的无障碍打开 ----------------

    /**
     * 用 shell 把 WRITE_SECURE_SETTINGS 授给自己，再把无障碍服务写进安全设置。
     * 这就是「授权一下就能读屏」的真相：不是绕过系统，是用 adb 替你点那个开关。
     */
    public static String enableAccessibilitySelf(Context c) {
        if (!granted()) return "还没授权 Shizuku";
        String pkg = c.getPackageName();
        String svc = pkg + "/" + AutoService.class.getName();
        Result g = exec("pm grant " + pkg + " android.permission.WRITE_SECURE_SETTINGS");
        StringBuilder sb = new StringBuilder();
        sb.append("授权 WRITE_SECURE_SETTINGS：").append(g.ok() ? "成功" : g.text()).append('\n');
        try {
            String cur = Settings.Secure.getString(c.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            String next = cur == null || cur.isEmpty() ? svc : (cur.contains(svc) ? cur : cur + ":" + svc);
            boolean ok = Settings.Secure.putString(c.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, next);
            Settings.Secure.putInt(c.getContentResolver(),
                    Settings.Secure.ACCESSIBILITY_ENABLED, 1);
            sb.append(ok ? "已写入无障碍开关" : "写不进去（系统拦了，只能手动开）");
            if (ok) {
                // 让系统重新读一遍
                exec("settings put secure enabled_accessibility_services '" + next + "'");
            }
        } catch (Throwable t) {
            sb.append("写设置失败：").append(t);
        }
        return sb.toString();
    }

    /** 常用的一批「adb 能做但普通应用不能做」的事。 */
    public static final String[][] QUICK = {
            // 名称, 命令, 说明
            {"列出第三方应用", "pm list packages -3", "看这台机器装了哪些应用（包名）"},
            {"当前前台应用", "dumpsys activity activities | grep mResumedActivity", "看屏幕上现在是哪个应用"},
            {"屏幕分辨率", "wm size", "物理分辨率和当前覆盖值"},
            {"清理自己的缓存", "pm clear PACKAGE", "等价于设置里清数据，慎用"},
            {"允许装未知来源", "appops set PACKAGE REQUEST_INSTALL_PACKAGES allow", "省得每次点允许"},
            {"截图", "screencap -p /sdcard/cos.png", "存到手机根目录"},
    };
}