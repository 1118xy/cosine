package top.cosine.editor;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 本地文件树（1.51.0）
 *
 * 第一次进编辑器时，在手机存储里铺开一套自己的目录：
 *   132 个文件夹（12 个大类 × 11 个主题），每个文件夹 12 个文件
 *   （readme / index.html / config.json / notes.txt / schema.json / styles.css /
 *     script.js / data.csv / license.txt / manifest.ini + 2 个隐藏的 .sys 神秘系统文件），
 *   另有 _高级区/ 放 24 个 .sys 与 .key，
 *   根上再放一份 清单.json，写清每个文件夹里有哪些文件。
 *
 * 这些是真文件，不是界面装饰：文件管理器里能看到，能改、能删、能被备份 zip 打包。
 * 删一个文件夹，它里面的文件跟着没；卸载应用，应用私有目录里的那一份也一起没。
 */
public class FsTree {

    public static final String DIR_NAME = "CosineFiles";
    private static final int FOLDERS = 132;
    private static final int PER = 12;

    private static final String[] BIG = {
            "内核", "编译器", "渲染", "界面", "网络", "存储",
            "安全", "媒体", "游戏", "文档", "插件", "脚本"
    };
    private static final String[] SUB = {
            "引导", "调度", "缓存", "索引", "协议", "通道",
            "权限", "编解码", "物理", "排版", "宿主", "入口",
            "回滚", "快照", "镜像", "代理", "队列", "日志",
            "计量", "审计", "校准", "迁移"
    };
    private static final String[] FILES = {
            "readme.md", "index.html", "config.json", "notes.txt", "schema.json", "styles.css",
            "script.js", "data.csv", "license.txt", "manifest.ini"
    };

    public static File root(Context c) {
        try {
            if (Store.hasAllFiles()) return new File(Store.root(), DIR_NAME);
        } catch (Throwable ignored) { }
        return new File(c.getExternalFilesDir(null), DIR_NAME);
    }

    public static String folderName(int i) {
        String big = BIG[i % BIG.length];
        String sub = SUB[(i / BIG.length + i) % SUB.length];
        return String.format(Locale.CHINA, "%03d_%s-%s", i + 1, big, sub);
    }

    /** 建树；已建过且数量够就跳过。返回建/检查的文件数。 */
    public static synchronized int build(Context c, boolean force) {
        File root = root(c);
        if (!force) {
            int have = dirs(root).size();
            if (have >= 100) return countFiles(root);
        }
        if (!root.exists()) root.mkdirs();
        int n = 0;
        for (int i = 0; i < FOLDERS; i++) {
            File d = new File(root, folderName(i));
            if (!d.exists()) d.mkdirs();
            n += writeSet(c, d, i);
        }
        // 高级区：神秘系统文件集中放
        File adv = new File(root, "_高级区");
        if (!adv.exists()) adv.mkdirs();
        for (int i = 0; i < 24; i++) {
            File f = new File(adv, String.format(Locale.CHINA, ".sys_%02d.sys", i + 1));
            if (!f.exists()) {
                write(f, sysBody(i, "高级区"));
                n++;
            }
        }
        write(new File(adv, "密钥环.key"),
                "# cosine 密钥环（示例占位，真实密钥请在密钥箱里生成）\n"
                        + "指纹：8d00e5f9205273c8227dc093f1be7ef4a47edcaa\n"
                        + "算法：SHA-256 / 本地\n");
        writeManifest(c, root);
        return countFiles(root);
    }

    private static int writeSet(Context c, File d, int idx) {
        int n = 0;
        for (String name : FILES) {
            File f = new File(d, name);
            if (f.exists()) continue;
            write(f, body(name, idx, d.getName()));
            n++;
        }
        // 两个隐藏的神秘系统文件
        for (int k = 1; k <= 2; k++) {
            File f = new File(d, ".sys_" + k + ".sys");
            if (f.exists()) continue;
            write(f, sysBody(idx * 2 + k, d.getName()));
            n++;
        }
        return n;
    }

    private static String body(String name, int idx, String folder) {
        String low = name.toLowerCase(Locale.CHINA);
        if (low.endsWith(".md")) {
            return "# " + folder + "\n\n"
                    + "这是 cosine 本地文件树里的第 " + (idx + 1) + " 个文件夹。\n\n"
                    + "- 用途：给这类功能放说明、脚本、配置和素材\n"
                    + "- 谁建的：cosine 首次进编辑器时自动生成\n"
                    + "- 能不能删：能。删了整个文件夹，里面的文件一起没；应用内「备份与管理 → 清空」会把整棵树清掉\n"
                    + "- 备份：备份与管理 → 导出全部为 ZIP，会连这棵树和使用记录一起打包\n";
        }
        if (low.endsWith(".html")) {
            return "<!doctype html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">"
                    + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                    + "<title>" + folder + "</title><link rel=\"stylesheet\" href=\"styles.css\"></head>"
                    + "<body><h1>" + folder + "</h1><p>本地文件树示例页，可直接在 cosine 浏览器里打开。</p>"
                    + "<ul><li>编号：" + (idx + 1) + "</li><li>文件数：12</li></ul>"
                    + "<script src=\"script.js\"></script></body></html>\n";
        }
        if (low.endsWith(".json")) {
            return "{\n  \"folder\": \"" + folder + "\",\n  \"index\": " + (idx + 1) + ",\n"
                    + "  \"files\": 12,\n  \"engine\": \"cosine-1.51\",\n  \"readonly\": false\n}\n";
        }
        if (low.endsWith(".css")) {
            return "body{margin:0;padding:24px;background:#0b1017;color:#e8eef7;"
                    + "font-family:-apple-system,'Noto Sans CJK SC',sans-serif}"
                    + "h1{font-size:20px}ul{color:#9aa8bb}\n";
        }
        if (low.endsWith(".js")) {
            return "// " + folder + " 示例脚本\nconsole.log('cosine fs: " + folder + "');\n";
        }
        if (low.endsWith(".csv")) {
            return "序号,项目,状态\n1," + folder + ",就绪\n2,文件数,12\n3,可编辑,是\n";
        }
        if (low.endsWith(".txt")) {
            return folder + " 的随手记\n\n"
                    + "1. 这里可以写你自己的笔记，保存后就在手机上。\n"
                    + "2. 隐藏的 .sys_1.sys / .sys_2.sys 是这一格的系统文件，普通文件管理器默认看不见。\n";
        }
        if (low.endsWith(".ini")) {
            return "[folder]\nname=" + folder + "\nindex=" + (idx + 1) + "\nfiles=12\n"
                    + "engine=cosine\nsign=8d00e5f9205273c8227dc093f1be7ef4a47edcaa\n";
        }
        return folder + " / " + name + "\n";
    }

    private static String sysBody(int seed, String where) {
        StringBuilder sb = new StringBuilder();
        sb.append("# cosine 神秘系统文件（").append(where).append("）\n");
        sb.append("# 这一段是给高级区用的占位数据，不是驱动，也不会改系统设置。\n");
        sb.append("sig=").append(String.format(Locale.CHINA, "%08x", seed * 2654435761L)).append("\n");
        sb.append("layer=").append(seed % 7).append("\n");
        for (int i = 0; i < 6; i++) {
            long v = (seed * 1103515245L + i * 12345L) & 0xffffffffL;
            sb.append(String.format(Locale.CHINA, "blk%02d=%08x%08x\n", i, v, (v * 31) & 0xffffffffL));
        }
        return sb.toString();
    }

    private static void writeManifest(Context c, File root) {
        try {
            JSONObject o = new JSONObject();
            o.put("生成时间", UsageLog.fmt(System.currentTimeMillis()));
            o.put("版本", BuildConfig.VERSION_NAME);
            o.put("文件夹数", dirs(root).size());
            o.put("文件数", countFiles(root));
            JSONArray a = new JSONArray();
            for (File d : dirs(root)) {
                JSONObject one = new JSONObject();
                one.put("文件夹", d.getName());
                JSONArray fs = new JSONArray();
                File[] kids = d.listFiles();
                if (kids != null) for (File k : kids) fs.put(k.getName());
                one.put("文件", fs);
                a.put(one);
            }
            o.put("清单", a);
            write(new File(root, "清单.json"), o.toString(2));
        } catch (Throwable ignored) { }
    }

    private static void write(File f, String s) {
        try {
            File p = f.getParentFile();
            if (p != null && !p.exists()) p.mkdirs();
            FileOutputStream fo = new FileOutputStream(f);
            OutputStreamWriter w = new OutputStreamWriter(fo, "UTF-8");
            w.write(s);
            w.flush();
            w.close();
        } catch (Throwable ignored) { }
    }

    public static List<File> dirs(File root) {
        List<File> out = new ArrayList<>();
        File[] fs = root.listFiles();
        if (fs == null) return out;
        for (File f : fs) if (f.isDirectory()) out.add(f);
        java.util.Collections.sort(out);
        return out;
    }

    public static int countFiles(File root) {
        int n = 0;
        File[] fs = root.listFiles();
        if (fs == null) return 0;
        for (File f : fs) {
            if (f.isDirectory()) n += countFiles(f);
            else n++;
        }
        return n;
    }

    public static long size(File root) {
        long s = 0;
        File[] fs = root.listFiles();
        if (fs == null) return 0;
        for (File f : fs) {
            if (f.isDirectory()) s += size(f);
            else s += f.length();
        }
        return s;
    }

    public static String human(long b) {
        if (b > 1024 * 1024) return String.format(Locale.CHINA, "%.1f MB", b / 1048576.0);
        if (b > 1024) return String.format(Locale.CHINA, "%.0f KB", b / 1024.0);
        return b + " B";
    }

    /** 整棵树打包进一个 zip（备份与管理用）。 */
    public static int zipInto(File root, File out) throws Exception {
        return zipInto(root, out, null);
    }

    /** 同上，另把若干文本条目一起写进同一个 zip（只写一次，别拼接两个 zip）。 */
    public static int zipInto(File root, File out, java.util.Map<String, String> extra) throws Exception {
        int n = 0;
        java.util.zip.ZipOutputStream zo = new java.util.zip.ZipOutputStream(
                new java.io.BufferedOutputStream(new FileOutputStream(out)));
        try {
            java.util.List<File> stack = new ArrayList<>();
            stack.add(root);
            while (!stack.isEmpty()) {
                File d = stack.remove(stack.size() - 1);
                File[] fs = d.listFiles();
                if (fs == null) continue;
                for (File f : fs) {
                    if (f.isDirectory()) { stack.add(f); continue; }
                    String rel = f.getAbsolutePath().substring(root.getAbsolutePath().length() + 1);
                    zo.putNextEntry(new java.util.zip.ZipEntry(rel.replace('\\', '/')));
                    java.io.FileInputStream in = new java.io.FileInputStream(f);
                    byte[] buf = new byte[8192];
                    int r;
                    while ((r = in.read(buf)) > 0) zo.write(buf, 0, r);
                    in.close();
                    zo.closeEntry();
                    n++;
                }
            }
            if (extra != null) {
                for (java.util.Map.Entry<String, String> e : extra.entrySet()) {
                    zo.putNextEntry(new java.util.zip.ZipEntry(e.getKey()));
                    zo.write(e.getValue().getBytes("UTF-8"));
                    zo.closeEntry();
                    n++;
                }
            }
        } finally {
            zo.close();
        }
        return n;
    }

    /** 清空：连文件夹带文件一起删。 */
    public static boolean wipe(Context c) {
        return del(root(c));
    }

    private static boolean del(File f) {
        if (f == null || !f.exists()) return true;
        File[] fs = f.listFiles();
        if (fs != null) for (File k : fs) del(k);
        return f.delete();
    }
}
