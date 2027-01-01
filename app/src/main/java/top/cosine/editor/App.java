package top.cosine.editor;

import android.app.Application;
import android.content.Intent;
import android.os.Build;
import android.os.Process;

import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 全局入口。两件事：
 *
 * 1) 关掉 Shizuku 自带的 Sui 自动初始化。它会在启动时去碰系统的包管理服务，
 *    在某些 ROM 上直接抛异常——而 provider 是在 Application 之后、Activity 之前创建的，
 *    一抛就是「点开就闪退」。所以在这里先把它关掉，我们只用标准 Shizuku 服务。
 *
 * 2) 兜住所有未捕获异常：写进文件，然后弹一个能看、能复制的错误页。
 *    没有电脑也能把错误原样告诉我。
 */
public class App extends Application {

    public static final String CRASH_FILE = "last_crash.txt";

    /** 全局 Context，给没有 Context 参数的静态工具用（比如 Shx.exec 的防护检查）。 */
    private static App inst;

    public static android.content.Context ctx() {
        return inst;
    }

    @Override public void onCreate() {
        super.onCreate();
        inst = this;
        // 必须赶在 ContentProvider 创建之前
        if (Build.VERSION.SDK_INT >= 24) {
            try {
                rikka.shizuku.ShizukuProvider.disableAutomaticSuiInitialization();
            } catch (Throwable ignored) {
            }
        }
        installCatcher();
        try {
            Mode.get(this);
        } catch (Throwable ignored) { }
        // 用户选过的存储位置：越早读越好，后面所有工程路径都跟着它
        try {
            Store.setRoot(getSharedPreferences("cosine", MODE_PRIVATE)
                    .getString(StoragePicker.KEY_ROOT, ""));
        } catch (Throwable ignored) { }
    }

    private void installCatcher() {
        final Thread.UncaughtExceptionHandler def = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override public void uncaughtException(Thread t, Throwable e) {
                try {
                    save(e);
                } catch (Throwable ignored) {
                }
                try {
                    Intent i = new Intent(App.this, CrashActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(i);
                } catch (Throwable ignored) {
                }
                // 崩溃页跑在 :crash 独立进程，主进程死掉它也不受影响，
                // 所以这里不再交给系统默认处理（否则会先弹「已停止运行」再被清掉）。
                try {
                    Thread.sleep(1200);
                } catch (Throwable ignored) {
                }
                Process.killProcess(Process.myPid());
                System.exit(10);
            }
        });
    }

    private void save(Throwable e) throws Exception {
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        pw.println("时间：" + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(new Date()));
        pw.println("系统：" + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        pw.println("机型：" + Build.MANUFACTURER + " " + Build.MODEL);
        pw.println("版本：" + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")");
        pw.println();
        e.printStackTrace(pw);
        pw.flush();
        Store.writeText(new File(getFilesDir(), CRASH_FILE), sw.toString());
        // 同时放一份到手机存储的 Cosine 目录，界面上打不开也能用文件管理看到
        try {
            File out = Store.activeProjectsDir(App.this);
            File dir = new File(out.getParentFile() == null ? out : out.getParentFile(), "log");
            Store.ensure(dir);
            Store.writeText(new File(dir, "last_crash.txt"), sw.toString());
        } catch (Throwable ignored) { }
    }

    public static String lastCrash(android.content.Context c) {
        try {
            File f = new File(c.getFilesDir(), CRASH_FILE);
            if (!f.isFile()) return null;
            byte[] b = new byte[(int) f.length()];
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            int n = in.read(b);
            in.close();
            return n <= 0 ? null : new String(b, 0, n, "UTF-8");
        } catch (Throwable t) {
            return null;
        }
    }

    public static void clearCrash(android.content.Context c) {
        try {
            new File(c.getFilesDir(), CRASH_FILE).delete();
        } catch (Throwable ignored) {
        }
    }
}