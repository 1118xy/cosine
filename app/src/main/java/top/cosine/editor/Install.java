package top.cosine.editor;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;

import java.io.File;
import java.util.Locale;

/**
 * 在自己壳里装 APK。
 *
 * 安卓 8 起「装别的应用」这件事有两道门：
 *   1. 声明 REQUEST_INSTALL_PACKAGES（清单里已经有）；
 *   2. 用户在这台机器上给过「安装未知应用」—— 每个应用单独给，不是全局一个开关。
 * 第二道没给，系统安装器会直接弹「已被禁止」，所以进来先查 canRequestPackageInstalls()，
 * 没给就把人送到系统那一页去点，回来再装。
 *
 * 文件必须是 content:// 交出去：安卓 7 起把 file:// 丢给别的应用会抛 FileUriExposedException。
 * 这里用自己写的 ApkProvider（不引 androidx，省 1MB 体积）。
 */
public class Install {

    public static boolean canInstall(Context c) {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                return c.getPackageManager().canRequestPackageInstalls();
            }
            return true;
        } catch (Throwable t) {
            return true;
        }
    }

    public static void openPermissionPage(Activity a) {
        try {
            Intent i;
            if (Build.VERSION.SDK_INT >= 26) {
                i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + a.getPackageName()));
            } else {
                i = new Intent(Settings.ACTION_SECURITY_SETTINGS);
            }
            a.startActivity(i);
        } catch (Throwable t) {
            try {
                a.startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
            } catch (Throwable ignored) {
                Ui.toast(a, "打不开系统设置，请自己去「设置 → 应用 → 特殊权限 → 安装未知应用」里打开");
            }
        }
    }

    /** 读 APK 的包名 / 版本 / 应用名，读不出来就返回 null */
    public static PackageInfo info(Context c, File f) {
        try {
            PackageManager pm = c.getPackageManager();
            PackageInfo pi = pm.getPackageArchiveInfo(f.getAbsolutePath(), PackageManager.GET_META_DATA);
            if (pi == null) return null;
            if (pi.applicationInfo != null) {
                pi.applicationInfo.sourceDir = f.getAbsolutePath();
                pi.applicationInfo.publicSourceDir = f.getAbsolutePath();
            }
            return pi;
        } catch (Throwable t) {
            return null;
        }
    }

    public static String label(Context c, PackageInfo pi) {
        try {
            if (pi != null && pi.applicationInfo != null) {
                CharSequence cs = c.getPackageManager().getApplicationLabel(pi.applicationInfo);
                if (cs != null) return cs.toString();
            }
        } catch (Throwable ignored) { }
        return "";
    }

    public static Uri uriOf(File f) {
        return FileProviderX.uriFor(f);
    }

    /** 真的把系统安装器叫起来 */
    public static boolean doInstall(Activity a, File f) {
        try {
            if (f == null || !f.exists() || f.length() == 0) {
                Ui.toast(a, "文件不在了，可能已经被删");
                return false;
            }
            if (f.getName().toLowerCase(Locale.ROOT).endsWith(".apks")
                    || f.getName().toLowerCase(Locale.ROOT).endsWith(".xapk")) {
                Ui.toast(a, "这是拆分包（.apks / .xapk），得用专门的安装器装，单个安装器装不了");
                return false;
            }
            if (!canInstall(a)) {
                Ui.toast(a, "还没给「安装未知应用」权限");
                return false;
            }
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uriOf(f), "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_ACTIVITY_NEW_TASK);
            if (Build.VERSION.SDK_INT >= 26) {
                // 有的机器不认识不带包名的安装 Intent，钉死走系统安装器
                i.setPackage("com.android.packageinstaller");
                if (a.getPackageManager().resolveActivity(i, 0) == null) {
                    i.setPackage(null);
                    i.setPackage("com.google.android.packageinstaller");
                    if (a.getPackageManager().resolveActivity(i, 0) == null) i.setPackage(null);
                }
            }
            a.startActivity(i);
            if (Otav.available()) Otav.log(a, "安装 " + f.getName());
            return true;
        } catch (Throwable t) {
            Ui.toast(a, "叫不起系统安装器：" + t);
            return false;
        }
    }

    /** 已装过这个包名的，给出当前版本，让用户知道是升级还是降级 */
    public static String installedVersion(Context c, String pkg) {
        if (pkg == null || pkg.length() == 0) return null;
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(pkg, 0);
            return pi.versionName + " (" + pi.versionCode + ")";
        } catch (Throwable t) {
            return null;
        }
    }

    public static boolean isSystem(PackageInfo pi) {
        try {
            return pi != null && pi.applicationInfo != null
                    && (pi.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
        } catch (Throwable t) {
            return false;
        }
    }

    public static String sizeText(File f) {
        return Dl.size(f == null ? -1 : f.length());
    }

    static String unusedPath() {
        return Environment.DIRECTORY_DOWNLOADS;
    }
}