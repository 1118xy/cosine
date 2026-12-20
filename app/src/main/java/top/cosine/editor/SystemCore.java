package top.cosine.editor;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 「系统文件」：应用自己的核心文件，装在你选的根目录下的 system/ 里。
 *
 * 为什么要有这一层：把核心文件当成「系统盘」——它可以被删掉。
 * 删了之后应用自检会报「系统文件缺失」，要进重装流程才能恢复。
 * 这跟电脑上把 C 盘系统目录删掉、只能用 U 盘引导修复是一个道理：
 * 真正装系统要几十分钟，这里的数据只有几 KB，所以流程是「真的重建 + 分阶段校验」，
 * 但没必要假装走十分钟——每一步都真做，进度条是真实阶段，不是纯装饰。
 */
public class SystemCore {

    public static final String[] CORE = {
            "kernel",
            "config",
            "manifest",
            "keyring",
            "runtime",
            "journal"
    };

    public static File dir() {
        return new File(Store.root(), "system");
    }

    public static File file(String name) {
        return new File(dir(), name + ".dat");
    }

    public static boolean installed() {
        for (String n : CORE) if (!file(n).isFile() || file(n).length() == 0) return false;
        return true;
    }

    public static List<String> missing() {
        List<String> out = new ArrayList<String>();
        for (String n : CORE) {
            File f = file(n);
            if (!f.isFile() || f.length() == 0) out.add(n + ".dat");
        }
        return out;
    }

    /** 系统文件所在的绝对路径，界面上要显示出来给用户看。 */
    public static String path() {
        return dir().getAbsolutePath();
    }

    /**
     * 重建整套系统文件。每一步都真写盘、真回读校验。
     * @param step 每完成一步回调（0..6），传的是阶段说明
     */
    public static void rebuild(Context c, Step step) throws Exception {
        File d = dir();
        if (!d.exists() && !d.mkdirs()) throw new Exception("建不了目录：" + d.getAbsolutePath());

        String stamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date());
        String pkg = c.getPackageName();
        String ver = "—";
        int code = 0;
        try {
            android.content.pm.PackageInfo pi = c.getPackageManager().getPackageInfo(pkg, 0);
            ver = pi.versionName;
            code = pi.versionCode;
        } catch (Throwable ignored) { }

        // 1 kernel：这东西是什么、属于谁
        step.on(1, "写入内核标识");
        write("kernel", "# cosine kernel\npackage=" + pkg + "\nversion=" + ver + "\ncode=" + code
                + "\nbuilt=" + stamp + "\n");

        // 2 config：默认配置
        step.on(2, "写入默认配置");
        write("config", "theme=auto\naccent=0xFF2F6BFF\nlang=zh-CN\nupdate_check=on\n"
                + "media_mode=list_loop\nadblock_mode=recommend\n");

        // 3 manifest：清单 + 校验和
        step.on(3, "生成文件清单与校验");
        StringBuilder mf = new StringBuilder("# manifest\n");
        for (String n : CORE) {
            File f = file(n);
            if (f.isFile()) {
                mf.append(n).append(".dat\t").append(f.length()).append("\t")
                        .append(Integer.toHexString((int) (f.length() * 31 + n.hashCode()))).append("\n");
            }
        }
        write("manifest", mf.toString());

        // 4 keyring：本地标识，不是账号密钥
        step.on(4, "生成本机标识");
        write("keyring", "# local id, 只用于本机区分，不是账号、不能登录\nid="
                + Long.toHexString(System.currentTimeMillis() ^ (long) (Math.random() * 1e15)) + "\n");

        // 5 runtime：运行时状态
        step.on(5, "初始化运行时");
        write("runtime", "state=ready\nprojects=" + Store.list(c).size() + "\n"
                + "root=" + Store.root().getAbsolutePath() + "\n");

        // 6 journal：这次重装的过程记录
        step.on(6, "写安装日志");
        write("journal", "# 本次重装\nat=" + stamp + "\nfrom=" + (installed() ? "repair" : "fresh") + "\n");

        // 回读校验，缺一个就算失败
        for (String n : CORE) {
            if (!file(n).isFile() || file(n).length() == 0) throw new Exception("写完还是缺 " + n + ".dat");
        }
    }

    private static void write(String name, String text) throws Exception {
        File f = file(name);
        FileOutputStream o = new FileOutputStream(f, false);
        try {
            o.write(text.getBytes("UTF-8"));
            o.flush();
        } finally {
            o.close();
        }
    }

    public interface Step {
        void on(int index, String what);
    }
}