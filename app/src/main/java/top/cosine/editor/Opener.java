package top.cosine.editor;

import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;

/**
 * 打开文件的统一出口。
 *
 * 应用自己能看的（音视频、图片、html、md、txt、js、css、json、csv、xml、log）就地打开；
 * apk 走系统安装器；其余一律给一句「当前应用不支持，请用其他应用打开」，
 * 点确认再交给系统 chooser，而不是闷声失败。
 */
public class Opener {

    public static final String[] TEXT_EXT = {
            "html", "htm", "xhtml", "md", "markdown", "txt", "log", "text", "csv", "tsv",
            "js", "mjs", "cjs", "css", "scss", "less", "json", "json5", "xml", "svg", "yml",
            "yaml", "toml", "ini", "conf", "cfg", "properties", "env", "gitignore",
            "ts", "tsx", "jsx", "vue", "svelte", "py", "java", "kt", "kts", "gradle",
            "go", "rs", "c", "h", "cpp", "hpp", "cc", "m", "mm", "swift", "cs", "php",
            "rb", "lua", "pl", "r", "dart", "sql", "sh", "bash", "zsh", "bat", "cmd",
            "ps1", "makefile", "dockerfile", "pro", "srt", "vtt", "lrc"
    };

    /**
     * 认不出来的后缀：看内容像不像文本。
     * 没有 NUL 字节、大部分是合法 UTF-8，就当文本打开；否则才判成不支持。
     */
    public static boolean looksLikeText(File f) {
        if (f == null || !f.isFile()) return false;
        if (f.length() > 8L * 1024 * 1024) return false;
        java.io.FileInputStream in = null;
        try {
            in = new java.io.FileInputStream(f);
            byte[] buf = new byte[4096];
            int n = in.read(buf);
            if (n <= 0) return true;
            int bad = 0;
            int ctrl = 0;
            for (int i = 0; i < n; i++) {
                int b = buf[i] & 0xFF;
                if (b == 0) return false;
                if (b < 9) ctrl++;
                if (b > 127) bad++;
            }
            // 控制字符多、二进制味重，就不当文本
            return ctrl == 0 || bad < n * 0.9;
        } catch (Throwable t) {
            return false;
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ignored) { }
        }
    }

    public static boolean isText(String name) {
        String e = MediaCore.extOf(name == null ? "" : name);
        for (String t : TEXT_EXT) if (t.equals(e)) return true;
        return false;
    }

    public static boolean isApk(String name) {
        return "apk".equals(MediaCore.extOf(name == null ? "" : name));
    }

    /** apk：先给个菜单，安装或者交给别的应用。 */
    public static void askApk(final Activity a, final File f) {
        if (f == null || !f.isFile()) return;
        LinearLayout box = Ui.column(a);
        box.addView(Ui.text(a, "安装包", 16, Ui.TEXT, true));
        box.addView(Ui.space(a, 0, Ui.dp(a, 6)));
        box.addView(Ui.text(a, f.getName() + " · " + MediaCore.humanSize(f.length()),
                12, Ui.TEXT2, false));
        box.addView(Ui.space(a, 0, Ui.dp(a, 12)));
        TextView install = Ui.button(a, "安装到这台手机", true);
        box.addView(install, Ui.lp(-1, -2));
        box.addView(Ui.space(a, 0, Ui.dp(a, 8)));
        TextView other = Ui.button(a, "用其他应用打开", false);
        box.addView(other, Ui.lp(-1, -2));
        box.addView(Ui.space(a, 0, Ui.dp(a, 10)));
        TextView cancel = Ui.action(a, "取消", Ui.TEXT2);
        box.addView(cancel);
        final Dialog dlg = Ui.sheet(a, box);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dlg.dismiss(); }
        });
        install.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                dlg.dismiss();
                install(a, f);
            }
        });
        other.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                dlg.dismiss();
                openWith(a, f);
            }
        });
    }

    /** apk：交给系统安装器。 */
    public static void install(Activity a, File f) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(FileProviderX.uriFor(f), "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            a.startActivity(i);
        } catch (ActivityNotFoundException e) {
            toast(a, "系统没有安装器接这个包");
        } catch (Throwable t) {
            toast(a, "打不开安装包：" + t.getMessage());
        }
    }

    /** 应用内不支持的格式：先说清楚，再交给其他应用。 */
    public static void askOther(final Activity a, final File f) {
        if (f == null || !f.isFile()) return;
        LinearLayout box = Ui.column(a);
        box.addView(Ui.text(a, "当前应用不支持打开这个文件", 16, Ui.TEXT, true));
        box.addView(Ui.space(a, 0, Ui.dp(a, 6)));
        box.addView(Ui.text(a, f.getName(), 12, Ui.TEXT2, false));
        box.addView(Ui.space(a, 0, Ui.dp(a, 4)));
        box.addView(Ui.text(a,
                "可以交给系统里能打开它的应用，选一个就行。", 11, Ui.TEXT3, false));
        box.addView(Ui.space(a, 0, Ui.dp(a, 14)));

        TextView go = Ui.button(a, "用其他应用打开", true);
        box.addView(go, Ui.lp(-1, -2));
        box.addView(Ui.space(a, 0, Ui.dp(a, 10)));
        TextView cancel = Ui.action(a, "取消", Ui.TEXT2);
        box.addView(cancel);

        final Dialog dlg = Ui.sheet(a, box);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dlg.dismiss(); }
        });
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                dlg.dismiss();
                openWith(a, f);
            }
        });
    }

    /** 直接丢给系统 chooser。 */
    public static boolean openWith(Activity a, File f) {
        try {
            String mime = Saver.mimeOf(f.getName());
            Uri uri = FileProviderX.uriFor(f);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, mime);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(i, "选择打开方式");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            a.startActivity(chooser);
            return true;
        } catch (ActivityNotFoundException e) {
            toast(a, "这台设备没有能打开它的应用");
        } catch (Throwable t) {
            toast(a, "跳转失败：" + t.getMessage());
        }
        return false;
    }

    private static void toast(Activity a, String m) {
        Toast.makeText(a, m, Toast.LENGTH_SHORT).show();
    }
}
