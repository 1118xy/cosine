package top.cosine.editor;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Vibrator;
import android.provider.Settings;

import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * WIFI 版的防护中心：TCG / AVD / OCDT 三档。
 *
 * 先说清楚这一层能做什么、不能做什么，免得你以为装个应用就不会被格机：
 *
 * 能做的（都是真的，靠系统公开接口）：
 *   · 检测 root（su 路径、Magisk 目录、test-keys、/proc/mounts）
 *   · 检测 USB 调试、开发者选项、未知来源安装、无障碍、设备管理器
 *   · 检测常见的一键 root / 提权应用（按包名比对，走应用可见列表）
 *   · 每次 cosine 自己执行 shell 之前，先扫一遍命令，危险命令直接拦下不执行
 *   · 巡检 Cosine 目录和下载目录里的 .sh 脚本，命中危险写法的移进隔离区（quarantine）
 *   · 发现问题弹通知 + 震动
 *
 * 不能做的（写在这里，页面上也照实写）：
 *   · 拦不住真正的格机。格机靠的是 root 权限去写 /system、/data，普通应用没有这个权限，
 *     有权限的是恶意程序本身。我们只能在它进到 cosine 之前拦、在它落地之后隔离文件。
 *   · 杀不了别的应用里的病毒。安卓不允许一个应用去删别的应用的数据。
 *   · 阻止不了系统被一键 root 工具提权，只能事后第一时间告诉你。
 */
public final class Shield {

    public static final int TCG = 0;   // 基础防护：环境体检 + 危险命令拦截
    public static final int AVD = 1;   // 中级：代码/脚本安全审查 + 自动隔离
    public static final int OCDT = 2;  // 最高：持续巡检 + root 工具识别 + 强提醒

    private static final String SP = "shield";
    private static final String CH = "cosine_shield";
    private static int nid = 4200;

    /** 已知的一键 root / 提权 / 改机工具包名（只做识别，不做处理）。 */
    private static final String[] ROOT_PKGS = {
        "com.topjohnwu.magisk", "eu.chainfire.supersu", "com.koushikdutta.superuser",
        "com.kingroot.kinguser", "com.kingo.root", "com.zhiqupk.root", "com.geohot.towelroot",
        "com.ramdroid.appquarantine", "com.noshufou.android.su", "com.thirdparty.superuser",
        "com.yellowes.su", "com.kingroot.master", "me.weishu.kernelsu", "com.saurik.substrate",
        "de.robv.android.xposed.installer", "org.lsposed.manager", "com.oasisfeng.island",
        "com.termux", "stericson.busybox", "com.speedsoftware.rootexplorer"
    };

    /** 危险命令片段：命中任何一条就不执行。 */
    private static final String[][] DANGER = {
        {"rm -rf /", "整盘删除"},
        {"rm -rf /*", "整盘删除"},
        {"rm -rf /system", "删系统分区"},
        {"rm -rf /data", "删数据分区"},
        {"rm -rf /sdcard", "删外置存储"},
        {"mkfs", "格式化分区"},
        {"mke2fs", "格式化分区"},
        {"dd if=/dev/zero", "往分区写零（格机手法）"},
        {"dd if=/dev/urandom", "往分区写随机数（格机手法）"},
        {"fastboot", "刷机"},
        {"flash_all", "刷机脚本"},
        {"wipe data", "清数据"},
        {"wipe cache", "清缓存"},
        {"factory reset", "恢复出厂"},
        {"recovery --wipe", "recovery 清数据"},
        {"pm clear", "清空别的应用数据"},
        {"pm uninstall", "卸载应用"},
        {"locksettings set-password", "改锁屏密码"},
        {"locksettings clear", "清锁屏密码"},
        {"mount -o rw,remount /system", "把系统分区改成可写"},
        {"mount -o remount,rw /system", "把系统分区改成可写"},
        {"chmod -R 777 /system", "放开系统目录权限"},
        {"chown -R 0.0 /system", "改系统目录属主"},
        {"setprop persist.sys", "改系统持久属性"},
        {"settings put global", "改系统全局设置"},
        {"settings put secure", "改系统安全设置"},
        {"svc power reboot", "强制重启"},
        {":(){:|:&};:", "fork 炸弹"},
        {"curl -s http", "远程拉脚本（配合 | sh 就是投毒）"},
        {"| sh", "管道执行远程脚本"},
        {"|sh", "管道执行远程脚本"},
        {"insmod", "加载内核模块"},
        {"echo 1 > /proc/sys/kernel", "改内核参数"}
    };

    private Shield() {
    }

    // ---------------- 配置 ----------------

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(SP, Context.MODE_PRIVATE);
    }

    /** 这三档只属于 WIFI 版 / 全面版，别的包里一律不生效，免得改了老版本的行为。 */
    public static boolean active() {
        return Variant.isWifi() || Variant.isFull();
    }

    public static boolean on(Context c, int which) {
        if (!active()) return false;
        String k = which == TCG ? "tcg" : which == AVD ? "avd" : "ocdt";
        return sp(c).getBoolean(k, true);   // 三个默认都开着
    }

    public static void set(Context c, int which, boolean v) {
        String k = which == TCG ? "tcg" : which == AVD ? "avd" : "ocdt";
        sp(c).edit().putBoolean(k, v).apply();
        if (!v) notify(c, "防护已关闭", name(which) + " 被关掉了，现在这一层不再检查。");
    }

    public static String name(int w) {
        return w == TCG ? "TCG" : w == AVD ? "AVD" : "OCDT";
    }

    public static String fullName(int w) {
        return w == TCG ? "TCG · 基础防护"
                : w == AVD ? "AVD · 代码防护"
                : "OCDT · 最高防护";
    }

    static String ts(long t) {
        java.text.SimpleDateFormat f =
                new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA);
        return f.format(new java.util.Date(t));
    }

    // ---------------- 体检 ----------------

    public static final class Report {
        public boolean root, adb, devMode, unknownSrc, accessibility, admin, magisk, mountRw;
        public final List<String> rootApps = new ArrayList<String>();
        public final List<String> notes = new ArrayList<String>();
        public final List<File> badScripts = new ArrayList<File>();
        public long at;

        public boolean risky() {
            return root || adb || magisk || !rootApps.isEmpty() || !badScripts.isEmpty();
        }

        public String line() {
            StringBuilder b = new StringBuilder();
            b.append(root ? "root：已开" : "root：没有");
            b.append("　").append(adb ? "USB 调试：已开" : "USB 调试：关");
            b.append("　").append(devMode ? "开发者选项：开" : "开发者选项：关");
            return b.toString();
        }

        public String text() {
            StringBuilder b = new StringBuilder();
            b.append("体检时间 ").append(ts(at)).append('\n');
            b.append("root（su 二进制 / Magisk 目录 / test-keys）：").append(root ? "命中" : "干净").append('\n');
            b.append("Magisk 痕迹（/data/adb/magisk、/proc/mounts）：").append(magisk ? "命中" : "干净").append('\n');
            b.append("系统分区可写（mount rw）：").append(mountRw ? "是，危险" : "否").append('\n');
            b.append("USB 调试（ADB）：").append(adb ? "已开启" : "关闭").append('\n');
            b.append("开发者选项：").append(devMode ? "已开启" : "关闭").append('\n');
            b.append("未知来源安装：").append(unknownSrc ? "已允许" : "不允许").append('\n');
            b.append("无障碍服务：").append(accessibility ? "有第三方开着" : "没有").append('\n');
            b.append("设备管理器：").append(admin ? "有第三方注册" : "没有").append('\n');
            if (!rootApps.isEmpty()) {
                b.append("识别到提权/改机类应用：\n");
                for (String p : rootApps) b.append("  · ").append(p).append('\n');
            }
            if (!badScripts.isEmpty()) {
                b.append("可疑脚本（").append(badScripts.size()).append(" 个）：\n");
                for (File f : badScripts) b.append("  · ").append(f.getAbsolutePath()).append('\n');
            }
            if (!notes.isEmpty()) {
                b.append('\n');
                for (String n : notes) b.append("· ").append(n).append('\n');
            }
            return b.toString();
        }
    }

    /** 跑一遍体检。会读文件、读设置，放后台线程调用更稳。 */
    public static Report scan(Context c) {
        Report r = new Report();
        r.at = System.currentTimeMillis();
        try {
            String[] su = {
                "/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su",
                "/data/local/su", "/data/local/bin/su", "/data/local/xbin/su",
                "/system/sd/xbin/su", "/system/bin/failsafe/su", "/system/app/Superuser.apk",
                "/system/app/Magisk.apk", "/data/adb/magisk", "/sbin/.magisk", "/cache/.disable_magisk"
            };
            for (String p : su) {
                if (new File(p).exists()) r.root = true;
            }
            if (Build.TAGS != null && Build.TAGS.contains("test-keys")) r.root = true;
            try {
                if (new File("/data/adb/magisk").exists() || new File("/sbin/.magisk").exists()) r.magisk = true;
                java.io.BufferedReader br = new java.io.BufferedReader(
                        new java.io.FileReader("/proc/mounts"));
                String ln;
                int guard = 0;
                while ((ln = br.readLine()) != null && guard++ < 400) {
                    String s = ln.toLowerCase(Locale.US);
                    if (s.contains("magisk") || s.contains(" overlay ") && s.contains("/system ")) {
                        if (s.contains("magisk")) r.magisk = true;
                    }
                    if (s.contains("/system ") && (s.contains(" rw,") || s.contains(" rw "))) r.mountRw = true;
                }
                br.close();
            } catch (Throwable ignored) {
            }
            r.root = r.root || r.magisk;
        } catch (Throwable t) {
            r.notes.add("root 检测出错：" + t);
        }
        try {
            r.adb = Settings.Global.getInt(c.getContentResolver(), "adb_enabled", 0) == 1;
            r.devMode = Settings.Global.getInt(c.getContentResolver(),
                    "development_settings_enabled", 0) == 1;
            r.unknownSrc = Settings.Secure.getInt(c.getContentResolver(),
                    "install_non_market_apps", 0) == 1;
        } catch (Throwable ignored) {
        }
        try {
            String svc = Settings.Secure.getString(c.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (svc != null && !svc.isEmpty()) {
                for (String s : svc.split(":")) {
                    if (s != null && !s.isEmpty() && !s.startsWith(c.getPackageName())) {
                        r.accessibility = true;
                        r.notes.add("有第三方无障碍开着：" + s);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            android.app.admin.DevicePolicyManager dpm = (android.app.admin.DevicePolicyManager)
                    c.getSystemService(Context.DEVICE_POLICY_SERVICE);
            if (dpm != null && dpm.getActiveAdmins() != null && dpm.getActiveAdmins().size() > 0) {
                r.admin = true;
            }
        } catch (Throwable ignored) {
        }
        try {
            r.rootApps.addAll(rootApps(c));
        } catch (Throwable ignored) {
        }
        try {
            r.badScripts.addAll(badScripts(c));
        } catch (Throwable ignored) {
        }
        return r;
    }

    private static List<String> rootApps(Context c) {
        List<String> out = new ArrayList<String>();
        try {
            Set<String> known = new HashSet<String>(Arrays.asList(ROOT_PKGS));
            Intent main = new Intent(Intent.ACTION_MAIN, null);
            main.addCategory(Intent.CATEGORY_LAUNCHER);
            List<android.content.pm.ResolveInfo> ris =
                    c.getPackageManager().queryIntentActivities(main, 0);
            Set<String> seen = new HashSet<String>();
            for (android.content.pm.ResolveInfo ri : ris) {
                if (ri == null || ri.activityInfo == null) continue;
                String p = ri.activityInfo.packageName;
                if (p == null || !known.contains(p) || seen.contains(p)) continue;
                seen.add(p);
                out.add(p);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    // ---------------- 脚本巡检 ----------------

    private static File[] scanDirs(Context c) {
        return new File[]{
                Store.root(),
                new File(android.os.Environment.getExternalStorageDirectory(), "Download"),
                new File(android.os.Environment.getExternalStorageDirectory(), "Documents")
        };
    }

    /** 找出 .sh/.shx/.bash 里写了格机、改系统、远程下毒那种的。 */
    public static List<File> badScripts(Context c) {
        List<File> out = new ArrayList<File>();
        for (File dir : scanDirs(c)) {
            walk(dir, out, 0);
        }
        return out;
    }

    private static void walk(File dir, List<File> out, int depth) {
        if (dir == null || depth > 4 || !dir.isDirectory() || out.size() > 60) return;
        File[] fs;
        try {
            fs = dir.listFiles();
        } catch (Throwable t) {
            return;
        }
        if (fs == null) return;
        for (File f : fs) {
            if (f == null) continue;
            if (f.isDirectory()) {
                String n = f.getName();
                if (n.equals("quarantine") || n.equals(".git") || n.equals("node_modules")) continue;
                walk(f, out, depth + 1);
            } else {
                String n = f.getName().toLowerCase(Locale.US);
                if (!(n.endsWith(".sh") || n.endsWith(".shx") || n.endsWith(".bash"))) continue;
                if (f.length() > 400 * 1024) continue;
                String body = read(f, 120 * 1024);
                if (body != null && hit(body) != null) out.add(f);
            }
        }
    }

    private static String read(File f, int max) {
        FileInputStream in = null;
        try {
            in = new FileInputStream(f);
            byte[] buf = new byte[max];
            int n = in.read(buf);
            if (n <= 0) return "";
            return new String(buf, 0, n, "UTF-8");
        } catch (Throwable t) {
            return null;
        } finally {
            try {
                if (in != null) in.close();
            } catch (Throwable ignored) {
            }
        }
    }

    /** 命中返回那句解释，没命中返回 null。 */
    public static String hit(String text) {
        if (text == null) return null;
        String s = text.toLowerCase(Locale.US);
        for (String[] d : DANGER) {
            if (s.contains(d[0])) return d[1];
        }
        return null;
    }

    /** 隔离：挪到 Cosine/quarantine，不删你的东西，随时能拿回来。 */
    public static String quarantine(Context c, File f) {
        try {
            File q = new File(Store.root(), "quarantine");
            if (!q.exists() && !q.mkdirs()) return "建不了隔离区目录";
            long t = System.currentTimeMillis();
            File dst = new File(q, t + "-" + f.getName());
            if (!f.renameTo(dst)) {
                copy(f, dst);
                if (!f.delete()) return "复制成功但原文件删不掉（" + f.getAbsolutePath() + "）";
            }
            log(c, "隔离 " + f.getName() + " → " + dst.getName() + "（" + (hit(read(dst, 4096)) ) + "）");
            return "已隔离：" + f.getName();
        } catch (Throwable t) {
            return "隔离失败：" + t;
        }
    }

    private static void copy(File a, File b) throws Exception {
        FileInputStream in = new FileInputStream(a);
        java.io.FileOutputStream out = new java.io.FileOutputStream(b);
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        out.close();
    }

    public static File[] quarantined() {
        File q = new File(Store.root(), "quarantine");
        File[] fs = q.listFiles();
        return fs == null ? new File[0] : fs;
    }

    // ---------------- 拦截 cosine 自己的 shell ----------------

    /**
     * 每次 cosine 要执行 shell 之前过一遍。返回 null 表示放行，否则是拦下来的原因。
     * 这是这一层唯一能「真的拦住」的地方：命令还没发给 shell。
     */
    public static String checkCommand(Context c, String cmd) {
        if (cmd == null) return null;
        if (on(c, TCG)) {
            String why = hit(cmd);
            if (why != null) {
                log(c, "拦截命令（" + why + "）：" + cmd);
                vibrate(c);
                notify(c, "TCG 拦下一条危险命令", why + "\n" + clip(cmd, 90));
                return "TCG 拦下了这条命令：" + why
                        + "\n\n这类命令会把系统分区改写、清数据或者从网上拉脚本直接执行，"
                        + "格机基本都是这么来的。真要执行，先去防护中心把 TCG 关掉。";
            }
        }
        return null;
    }

    private static String clip(String s, int n) {
        String t = s.replace('\n', ' ');
        return t.length() <= n ? t : t.substring(0, n) + "…";
    }

    // ---------------- 通知 / 震动 / 日志 ----------------

    public static void notify(Context c, String title, String body) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(CH, "cosine 防护",
                        NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("TCG / AVD / OCDT 的提醒");
                nm.createNotificationChannel(ch);
            }
            Intent i = new Intent(c, ShieldActivity.class);
            PendingIntent pi = PendingIntent.getActivity(c, 1, i,
                    Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                            : PendingIntent.FLAG_UPDATE_CURRENT);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(c, CH) : new Notification.Builder(c);
            b.setSmallIcon(android.R.drawable.stat_sys_warning)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(new Notification.BigTextStyle().bigText(body))
                    .setAutoCancel(true)
                    .setContentIntent(pi);
            nm.notify(nid++, b.build());
        } catch (Throwable ignored) {
        }
    }

    public static void vibrate(Context c) {
        try {
            Vibrator v = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null || !v.hasVibrator()) return;
            if (Build.VERSION.SDK_INT >= 26) {
                v.vibrate(android.os.VibrationEffect.createWaveform(
                        new long[]{0, 120, 80, 120, 80, 240}, -1));
            } else {
                v.vibrate(new long[]{0, 120, 80, 120, 80, 240}, -1);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void log(Context c, String s) {
        try {
            File d = new File(Store.root(), "shield");
            if (!d.exists()) d.mkdirs();
            File f = new File(d, "shield.log");
            java.io.FileOutputStream o = new java.io.FileOutputStream(f, true);
            o.write((ts(System.currentTimeMillis()) + "  " + s + "\n").getBytes("UTF-8"));
            o.close();
            if (f.length() > 200 * 1024) {
                File old = new File(d, "shield.old.log");
                if (old.exists()) old.delete();
                f.renameTo(old);
            }
        } catch (Throwable ignored) {
        }
    }

    public static String tailLog(int lines) {
        try {
            File f = new File(new File(Store.root(), "shield"), "shield.log");
            if (!f.exists()) return "还没有记录。";
            String all = read(f, 200 * 1024);
            if (all == null) return "读不出来。";
            String[] ls = all.split("\n");
            StringBuilder b = new StringBuilder();
            int from = Math.max(0, ls.length - lines);
            for (int i = from; i < ls.length; i++) b.append(ls[i]).append('\n');
            return b.toString();
        } catch (Throwable t) {
            return "读日志失败：" + t;
        }
    }

    // ---------------- 那条「防格机」sh 文件 ----------------

    /**
     * 写一个巡检脚本到 Cosine/shield/cosine-check.sh。
     *
     * 这个脚本本身没有任何危险动作，只是把系统状态打出来（谁挂载了 system、哪些目录有 su、
     * 开机脚本里有没有多出来的行）。有 root 或 adb 的人可以 `sh cosine-check.sh` 跑一遍，
     * 或者用 adb shell 推上去跑。它不是「开了就防格机」的开关，脚本没有那个能力。
     */
    public static String writeSh(Context c) {
        try {
            File d = new File(Store.root(), "shield");
            if (!d.exists() && !d.mkdirs()) return "建不了 " + d.getAbsolutePath();
            File f = new File(d, "cosine-check.sh");
            String sh = "#!/system/bin/sh\n"
                    + "# cosine 巡检脚本 1.28.0 —— 只做检查，不改任何东西\n"
                    + "# 用法：sh cosine-check.sh\n"
                    + "echo '=== 1. 谁挂载了 /system（出现 rw 就是被改成可写了）'\n"
                    + "mount | grep -E ' /system | /data '\n"
                    + "echo '=== 2. su 二进制'\n"
                    + "for p in /system/bin/su /system/xbin/su /sbin/su /su/bin/su /data/local/su; do\n"
                    + "  [ -e $p ] && echo \"发现 $p\"\n"
                    + "done\n"
                    + "echo '=== 3. Magisk / KernelSU 痕迹'\n"
                    + "for p in /data/adb/magisk /sbin/.magisk /data/adb/ksu /data/adb/modules; do\n"
                    + "  [ -e $p ] && echo \"发现 $p\"\n"
                    + "done\n"
                    + "echo '=== 4. 开机脚本里多出来的行（格机常写在这里）'\n"
                    + "for f in /system/etc/install-recovery.sh /system/etc/init.d/*; do\n"
                    + "  [ -f $f ] && { echo \"--- $f\"; cat $f; }\n"
                    + "done\n"
                    + "echo '=== 5. 最近改过的可执行脚本'\n"
                    + "find /data/local/tmp /sdcard -name '*.sh' -mtime -7 2>/dev/null | head -40\n"
                    + "echo '=== 6. 调试开关'\n"
                    + "settings get global adb_enabled\n"
                    + "settings get global development_settings_enabled\n"
                    + "echo '=== 完。把上面几段发给作者看，就知道有没有被动手脚。'\n";
            java.io.FileOutputStream o = new java.io.FileOutputStream(f);
            o.write(sh.getBytes("UTF-8"));
            o.close();
            log(c, "生成巡检脚本 " + f.getAbsolutePath());
            return f.getAbsolutePath();
        } catch (Throwable t) {
            return "写不出来：" + t;
        }
    }
}