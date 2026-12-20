package top.cosine.editor;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 打包前本地静态体检 + 十星评分。
 *
 * 说明：这是规则匹配，不是杀毒引擎，查不出未知病毒、不联网查黑名单；评分是启发式建议，
 * 不等于应用商店审核结论。工程文件和源码目录都可以过一遍。
 */
public final class Scan {

    private static final Set<String> TEXT_EXT = new HashSet<>(Arrays.asList(
            "html", "htm", "js", "css", "json", "txt", "sh", "bash", "bat", "cmd",
            "ps1", "py", "md", "lrc", "xml", "vue", "scss"));

    /** 高危：直接破坏系统 / 提权 / 格机类写法。 */
    private static final String[] DANGER = {
            "rm -rf", "rm -rf /", "mkfs", "dd if=", "mount -o rw", "mount -o remount",
            "settings put", "pm clear", "pm uninstall", "curl ", "wget ", "| sh", "| bash",
            "chmod 777 /", "/dev/sda", "fork bomb", ":(){", "format ", "del /f",
            "reg delete", "system(\"", "Runtime.getRuntime"
    };

    /** 风险：动态执行 / 混淆 / 可执行下载，需要人再看一眼。 */
    private static final String[] RISK = {
            "eval(", "new Function", "document.write(", "atob(", "fromCharCode",
            ".apk\"", ".exe\"", ".bat\"", ".cmd\"", ".ps1\"", ".msi\"", ".sh\"",
            "innerHTML", "setTimeout(\"", "setInterval(\""
    };

    public static class Result {
        public String level = "安全";
        public List<String> findings = new ArrayList<>();
        public String[] dimNames = {"功能完整度", "实用价值", "代码规范", "安全卫生", "资源体积"};
        public int[] stars = new int[5];
        public String[] reasons = new String[5];
        public int total = 0;

        public String starsLine() {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 10; i++) sb.append(i < total ? "★" : "☆");
            sb.append("  ").append(total).append("/10");
            return sb.toString();
        }

        /** 拼成记录本里可存的一段文字。 */
        public String toJournalText() {
            StringBuilder sb = new StringBuilder();
            sb.append("体检结果：").append(level).append(" ｜ ").append(starsLine()).append("\n");
            for (int i = 0; i < 5; i++) {
                sb.append("· ").append(dimNames[i]).append("：")
                  .append(stars[i]).append("/2 星 — ").append(reasons[i]).append("\n");
            }
            if (!findings.isEmpty()) {
                sb.append("问题项：\n");
                for (String f : findings) sb.append("  - ").append(f).append("\n");
            }
            return sb.toString().trim();
        }
    }

    private Scan() {}

    public static Result scoreProject(File dir) {
        return compute(dir, false);
    }

    public static Result scoreSource(File dir) {
        return compute(dir, true);
    }

    private static Result compute(File dir, boolean source) {
        Result r = new Result();
        List<File> files = new ArrayList<>();
        collect(dir, files, 0);

        long size = Store.dirSize(dir);
        long textLen = 0;
        int clickable = 0;
        boolean hasHtml = false, hasCss = false, hasJs = false;
        int high = 0, risk = 0;

        for (File f : files) {
            String ext = ext(f.getName());
            if (TEXT_EXT.contains(ext)) {
                String t = safeRead(f);
                textLen += t.length();
                String lower = t.toLowerCase(Locale.ROOT);
                if (lower.contains(".html") || f.getName().toLowerCase(Locale.ROOT).endsWith(".html")) hasHtml = true;
                if (ext.equals("css")) hasCss = true;
                if (ext.equals("js")) hasJs = true;
                if (lower.contains("onclick") || lower.contains("<a ") || lower.contains("<button") || lower.contains("<form")) clickable++;
                for (String p : DANGER) if (lower.contains(p.toLowerCase(Locale.ROOT))) { high++; r.findings.add("高危：命中危险写法「" + p.trim() + "」（" + f.getName() + "）"); }
                for (String p : RISK) if (lower.contains(p.toLowerCase(Locale.ROOT))) { risk++; r.findings.add("风险：动态执行 / 可执行下载「" + p.trim() + "」（" + f.getName() + "）"); }
            }
        }

        // 1. 功能完整度
        if (files.size() >= 3 && hasHtml) { r.stars[0] = 2; r.reasons[0] = "页面与配套文件齐全，结构完整。"; }
        else if (hasHtml) { r.stars[0] = 1; r.reasons[0] = "有主页面，但配套文件偏少。"; }
        else { r.stars[0] = 0; r.reasons[0] = "没找到主页面文件，功能可能不完整。"; }

        // 2. 实用价值
        if (textLen > 800 && clickable > 0) { r.stars[1] = 2; r.reasons[1] = "内容充实，有可交互元素，用途明确。"; }
        else if (textLen > 200) { r.stars[1] = 1; r.reasons[1] = "有一定内容，交互或用途还可以再补。"; }
        else { r.stars[1] = 0; r.reasons[1] = "内容偏少，实际用途不明显。"; }

        // 3. 代码规范
        if (hasHtml && hasCss && hasJs) { r.stars[2] = 2; r.reasons[2] = "HTML / CSS / JS 分开，分工清晰。"; }
        else if (hasHtml) { r.stars[2] = 1; r.reasons[2] = "单文件结构尚可，建议拆分样式与脚本。"; }
        else { r.stars[2] = 0; r.reasons[2] = "文件分工看不出，建议按类型整理。"; }

        // 4. 安全卫生
        if (high > 0) { r.stars[3] = 0; r.level = "高危"; }
        else if (risk > 0) { r.stars[3] = 1; r.level = "风险"; }
        else { r.stars[3] = 2; r.level = "安全"; }
        if (high > 0) r.reasons[3] = "命中高危写法，打包前务必删改。";
        else if (risk > 0) r.reasons[3] = "有动态执行或可执行下载，建议人工确认。";
        else r.reasons[3] = "未发现危险写法。";

        // 5. 资源体积
        if (size < 1024L * 1024) { r.stars[4] = 2; r.reasons[4] = "体积小巧（" + sizeKb(size) + "）。"; }
        else if (size < 5L * 1024 * 1024) { r.stars[4] = 1; r.reasons[4] = "体积中等（" + sizeKb(size) + "），可再压缩素材。"; }
        else { r.stars[4] = 0; r.reasons[4] = "体积偏大（" + sizeKb(size) + "），老手机解析可能吃力。"; }

        for (int s : r.stars) r.total += s;
        if (source) r.dimNames[0] = "源码完整度";
        return r;
    }

    private static void collect(File dir, List<File> out, int depth) {
        if (dir == null || depth > 4) return;
        File[] cs = dir.listFiles();
        if (cs == null) return;
        for (File f : cs) {
            if (f.isDirectory()) collect(f, out, depth + 1);
            else out.add(f);
        }
    }

    private static String ext(String name) {
        int i = name.lastIndexOf('.');
        return i < 0 ? "" : name.substring(i + 1).toLowerCase(Locale.ROOT);
    }

    private static String safeRead(File f) {
        try {
            if (f.length() > 256 * 1024) return "";
            return Store.readText(f);
        } catch (Throwable t) {
            return "";
        }
    }

    private static String sizeKb(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024L * 1024) return (b / 1024) + " KB";
        return String.format(Locale.ROOT, "%.1f MB", b / 1024.0 / 1024.0);
    }
}
