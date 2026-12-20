package top.cosine.editor;

import android.content.Context;
import android.os.Build;
import android.os.Environment;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** 工程数据模型与本地存储。工程存放在手机存储的 Cosine 文件夹内。 */
public class Store {

    public static final String ROOT_DIR = "Cosine";

    /** 用户自己选的根目录；null 表示用默认的 /sdcard/Cosine。 */
    private static File customRoot;

    public static void setRoot(String path) {
        if (path == null || path.trim().length() == 0) customRoot = null;
        else customRoot = new File(path.trim());
    }

    public static File root() {
        if (customRoot != null) return customRoot;
        return new File(Environment.getExternalStorageDirectory(), ROOT_DIR);
    }

    public static File projectsDir() {
        return new File(root(), "projects");
    }

    public static File outputDir() {
        return new File(root(), "output");
    }

    public static File keysDir() {
        return new File(root(), "keys");
    }

    public static File fallbackProjectsDir(Context c) {
        return new File(c.getExternalFilesDir(null), "projects");
    }

    public static boolean hasAllFiles() {
        if (Build.VERSION.SDK_INT >= 30) {
            return Environment.isExternalStorageManager();
        }
        return true;
    }

    public static File activeProjectsDir(Context c) {
        return hasAllFiles() ? projectsDir() : fallbackProjectsDir(c);
    }

    public static File activeOutputDir(Context c) {
        File base = hasAllFiles() ? root() : c.getExternalFilesDir(null);
        return new File(base, "output");
    }

    public static File activeKeysDir(Context c) {
        File base = hasAllFiles() ? root() : c.getExternalFilesDir(null);
        return new File(base, "keys");
    }

    /**
     * 重名自动加编号：名字.1.ext → 名字.2.ext → …
     * 工程里、相册里、下载目录里统一用这一套，避免同一个文件出现两种后缀风格。
     */
    public static File uniqueName(File dir, String name) {
        if (dir == null) return null;
        String n = name == null ? "文件" : name.trim();
        if (n.isEmpty()) n = "文件";
        File f = new File(dir, n);
        if (!f.exists()) return f;
        String base = n, ext = "";
        int dot = n.lastIndexOf('.');
        if (dot > 0) { base = n.substring(0, dot); ext = n.substring(dot); }
        for (int i = 1; i < 999; i++) {
            File c = new File(dir, base + "." + i + ext);
            if (!c.exists()) return c;
        }
        return new File(dir, base + "." + System.currentTimeMillis() + ext);
    }

    public static File ensure(File d) {
        if (!d.exists()) d.mkdirs();
        return d;
    }

    // ---------------- Project ----------------

    public static class Project {
        public String name;
        public String pkg;
        public long created;
        public String framework;
        public String versionName = "1.0.0";
        public int versionCode = 1;
        public boolean landscape;
        public boolean topBar = true;
        public int topBarColor = 0xFFFFFFFF;
        public boolean statusBar = true;
        public int statusBarColor = 0xFFF7F8FA;
        public File dir;
        public int iconRes = 0;
        /** 「网页」入口保存的预览地址，空表示用主文件。 */
        public String webUrl = "";

        public File guideFile() {
            return new File(dir, "guide.json");
        }

        public File metaFile() {
            return new File(dir, "project.json");
        }

        public File iconFile() {
            return new File(dir, "cosine01.png");
        }

        public File mainFile() {
            return new File(dir, "cosine02.html");
        }

        /** 导入型工程（压缩包解出来的）：没有 cosine02，入口就是 index.html。 */
        public boolean isImported() {
            return new File(dir, "index.html").isFile() && !mainFile().exists();
        }

        /** 预览该用哪个文件：有主文件用主文件，否则用 index.html，再否则第一个 html。 */
        public File entryFile() {
            if (mainFile().exists() && mainFile().length() > 0) return mainFile();
            File idx = new File(dir, "index.html");
            if (idx.isFile()) return idx;
            File[] fs = dir.listFiles();
            if (fs != null) {
                for (File f : fs) {
                    String n = f.getName().toLowerCase(java.util.Locale.ROOT);
                    if (f.isFile() && n.endsWith(".html")) return f;
                }
            }
            return mainFile();
        }

        public File thirdFile() {
            return new File(dir, "cosine03.html");
        }

        public JSONObject toJson() {
            try {
                JSONObject o = new JSONObject();
                o.put("name", name);
                o.put("pkg", pkg);
                o.put("created", created);
                o.put("framework", framework == null ? "" : framework);
                o.put("versionName", versionName);
                o.put("versionCode", versionCode);
                o.put("landscape", landscape);
                o.put("topBar", topBar);
                o.put("topBarColor", topBarColor);
                o.put("statusBar", statusBar);
                o.put("statusBarColor", statusBarColor);
                o.put("webUrl", webUrl == null ? "" : webUrl);
                return o;
            } catch (Exception e) {
                return new JSONObject();
            }
        }

        public void save() {
            try {
                writeText(metaFile(), toJson().toString(2));
            } catch (Exception ignored) {
            }
        }

        public static Project fromDir(File dir) {
            File meta = new File(dir, "project.json");
            if (!meta.exists()) return null;
            try {
                JSONObject o = new JSONObject(readText(meta));
                Project p = new Project();
                p.name = o.optString("name", dir.getName());
                p.pkg = o.optString("pkg", "top.cosine.00001");
                p.created = o.optLong("created", dir.lastModified());
                p.framework = o.optString("framework", "");
                p.versionName = o.optString("versionName", "1.0.0");
                p.versionCode = o.optInt("versionCode", 1);
                p.landscape = o.optBoolean("landscape", false);
                p.topBar = o.optBoolean("topBar", true);
                p.topBarColor = o.optInt("topBarColor", 0xFFFFFFFF);
                p.statusBar = o.optBoolean("statusBar", true);
                p.statusBarColor = o.optInt("statusBarColor", 0xFFF7F8FA);
                p.webUrl = o.optString("webUrl", "");
                p.dir = dir;
                if (p.pkg == null || !validPackage(p.pkg)) {
                p.pkg = fixPackage(p.pkg);
                p.save();
            }
            return p;
            } catch (Exception e) {
                return null;
            }
        }
    }

    public static List<Project> list(Context c) {
        List<Project> out = new ArrayList<>();
        File dir = activeProjectsDir(c);
        if (!dir.exists()) return out;
        File[] children = dir.listFiles();
        if (children == null) return out;
        for (File f : children) {
            if (f.isDirectory()) {
                Project p = Project.fromDir(f);
                if (p != null) out.add(p);
            }
        }
        Collections.sort(out, new Comparator<Project>() {
            @Override public int compare(Project a, Project b) {
                return Long.compare(b.created, a.created);
            }
        });
        return out;
    }

    /** 授权后把临时目录里的工程迁移到 Cosine/projects。 */
    public static void migrateIfNeeded(Context c) {
        if (!hasAllFiles()) return;
        File from = fallbackProjectsDir(c);
        if (!from.exists()) return;
        File[] cs = from.listFiles();
        if (cs == null || cs.length == 0) return;
        File target = ensure(projectsDir());
        for (File child : cs) {
            if (!child.isDirectory()) continue;
            File dst = new File(target, child.getName());
            if (!dst.exists()) {
                copyRec(child, dst);
            }
        }
        // 迁移完成后清理临时目录内容
        for (File child : cs) {
            if (child.isDirectory()) deleteRec(child);
        }
    }

    /** 工程内的回收站目录（菜单里隐藏）。 */
    public static File trashDir(File projectDir) {
        File t = new File(projectDir, ".trash");
        ensure(t);
        return t;
    }

    /** 删除改为移入回收站：文件仍在磁盘上，可恢复。 */
    public static boolean moveToTrash(File f) {
        if (f == null || !f.exists()) return false;
        try {
            File parent = f.getParentFile();
            if (parent == null) return false;
            File t = trashDir(parent);
            File dest = new File(t, System.currentTimeMillis() + "_" + f.getName());
            if (!f.renameTo(dest)) {
                copyRec(f, dest);
                deleteRec(f);
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static java.util.List<File> trashItems(File projectDir) {
        java.util.List<File> out = new java.util.ArrayList<>();
        File[] fs = trashDir(projectDir).listFiles();
        if (fs != null) {
            for (File f : fs) out.add(f);
            java.util.Collections.sort(out, new java.util.Comparator<File>() {
                @Override public int compare(File a, File b) { return b.getName().compareTo(a.getName()); }
            });
        }
        return out;
    }

    /** 回收站里的名字：时间戳_原名。 */
    public static String trashOriginalName(File t) {
        String n = t.getName();
        int i = n.indexOf('_');
        return i > 0 ? n.substring(i + 1) : n;
    }

    /** 从回收站恢复到工程根目录，重名自动加序号。 */
    public static boolean restore(File projectDir, File trashFile) {
        try {
            String name = trashOriginalName(trashFile);
            File dest = new File(projectDir, name);
            int seq = 1;
            while (dest.exists()) {
                int dot = name.lastIndexOf('.');
                dest = dot > 0
                        ? new File(projectDir, name.substring(0, dot) + "-" + seq + name.substring(dot))
                        : new File(projectDir, name + "-" + seq);
                seq++;
            }
            if (!trashFile.renameTo(dest)) {
                copyRec(trashFile, dest);
                deleteRec(trashFile);
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static void emptyTrash(File projectDir) {
        deleteRec(trashDir(projectDir));
    }

    public static void copyRec(File src, File dst) {
        if (src.isDirectory()) {
            ensure(dst);
            File[] cs = src.listFiles();
            if (cs != null) for (File c : cs) copyRec(c, new File(dst, c.getName()));
        } else {
            try {
                copy(src, dst);
            } catch (Exception ignored) {
            }
        }
    }

    public static Project find(Context c, String name) {
        for (Project p : list(c)) {
            if (p.name.equals(name)) return p;
        }
        return null;
    }

    public static boolean nameExists(Context c, String name, String ignore) {
        String n = name.trim();
        for (Project p : list(c)) {
            if (ignore != null && p.name.equals(ignore)) continue;
            if (p.name.equalsIgnoreCase(n)) return true;
        }
        return false;
    }

    /** 规范化包名：top.cosine 下的数字后缀统一补齐为 5 位。 */
    public static String normalizePackage(String pkg) {
        if (pkg == null) return "";
        String s = pkg.trim();
        if (s.matches("top\\.cosine\\.\\d{1,9}")) {
            String tail = s.substring("top.cosine.".length());
            try {
                return String.format(java.util.Locale.US, "top.cosine.%05d", Integer.parseInt(tail));
            } catch (Exception ignored) {
            }
        }
        return s;
    }

    /** 包名是否可以用于新建工程。 */
    /** 打包时应用名住在 88 字节的模板槽里，这里提前拦住过长名称。 */
    public static boolean nameTooLong(String name) {
        if (name == null) return false;
        try {
            return name.getBytes("UTF-8").length > 84;
        } catch (Exception e) {
            return name.length() > 28;
        }
    }

    public static final int MAX_PACKAGE_LEN = 44;

    public static boolean validPackage(String pkg) {
        if (pkg == null) return false;
        String s = pkg.trim();
        if (s.length() < 3 || s.length() > MAX_PACKAGE_LEN) return false;
        // 安卓安装器的规则比 Java 更严：每一段都必须以字母开头，
        // top.cosine.00001 这种会被系统直接判非法包名、解析失败
        if (!s.matches("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+")) return false;
        if (s.contains("..")) return false;
        return !s.endsWith(".");
    }

    /** 生成下一个可用包名，序号持久化，删除工程后也不会回退。 */
    /** 老版本生成的 top.cosine.00001 段首是数字，系统会判非法，这里补一个字母 */
    public static String fixPackage(String pkg) {
        if (pkg == null) return "top.cosine.p00001";
        String[] seg = pkg.trim().split("\\.");
        StringBuilder sb = new StringBuilder();
        for (String g : seg) {
            if (g.isEmpty()) continue;
            if (!Character.isLetter(g.charAt(0))) g = "p" + g;
            if (sb.length() > 0) sb.append('.');
            sb.append(g);
        }
        String out = sb.toString();
        if (out.length() < 3) out = "top.cosine.p00001";
        return out;
    }

    /** 生成下一个可用包名，序号持久化，删除工程后也不会回退。 */
    public static String nextPackage(Context c) {
        int seq = c.getSharedPreferences("cosine", Context.MODE_PRIVATE).getInt("pkgSeq", 0);
        int max = seq;
        for (Project p : list(c)) {
            if (p.pkg != null && p.pkg.startsWith("top.cosine.")) {
                String tail = p.pkg.substring("top.cosine.".length());
                String digits = tail.startsWith("p") ? tail.substring(1) : tail;
                if (digits.matches("\\d{1,9}")) {
                    try {
                        max = Math.max(max, Integer.parseInt(digits));
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        int next = max + 1;
        return String.format(java.util.Locale.US, "top.cosine.p%05d", next);
    }

    private static void bumpSeq(Context c, String pkg) {
        if (pkg != null && pkg.matches("top\\.cosine\\.\\d{1,9}")) {
            try {
                int n = Integer.parseInt(pkg.substring("top.cosine.".length()));
                int old = c.getSharedPreferences("cosine", Context.MODE_PRIVATE).getInt("pkgSeq", 0);
                if (n > old) {
                    c.getSharedPreferences("cosine", Context.MODE_PRIVATE).edit().putInt("pkgSeq", n).apply();
                }
            } catch (Exception ignored) {
            }
        }
    }

    /**
     * 导入型工程：目录里只有从压缩包解出来的文件，不预置 cosine02/03、guide.json 这些模板。
     * 「体验音乐」走这条，工程页就只显示压缩包里的东西。
     */
    /** 导入型工程目录里不该有模板文件，旧版本留下的清掉。 */
    public static void cleanImported(File dir) {
        if (dir == null) return;
        for (String stale : new String[]{"cosine02.html", "cosine03.html", "使用网页功能.md"}) {
            File f = new File(dir, stale);
            if (f.exists()) f.delete();
        }
    }

    public static Project createImported(Context c, String name) {
        File dir = new File(activeProjectsDir(c), safeName(name));
        ensure(dir);
        cleanImported(dir);
        Project p = new Project();
        p.name = name.trim();
        p.pkg = normalizePackage(nextPackage(c));
        p.created = System.currentTimeMillis();
        p.framework = "导入";
        p.versionName = "1.0.0";
        p.dir = dir;
        p.save();
        Journal.log(c, Journal.ACT_IMPORT, name.trim(), dir.getAbsolutePath(), "导入工程包", null);
        return p;
    }

    public static Project create(Context c, String name, String pkg, String framework) {
        File dir = new File(activeProjectsDir(c), safeName(name));
        ensure(dir);
        Project p = new Project();
        p.name = name.trim();
        p.pkg = normalizePackage(pkg);
        p.created = System.currentTimeMillis();
        bumpSeq(c, p.pkg);
        p.framework = framework == null ? "" : framework;
        p.dir = dir;
        p.save();
        Journal.log(c, Journal.ACT_NEW, name.trim(), dir.getAbsolutePath(), "新建工程，框架：" + (framework == null ? "HTML" : framework), null);
        try {
            writeText(p.mainFile(), Templates.html(p.name, p.pkg, framework, c));
            writeText(p.thirdFile(), Templates.thirdPage(p.name, p.pkg, c));
            writeText(p.guideFile(), Templates.guideJson(framework));
            if ("音乐播放器".equals(p.framework)) Templates.copyMusic(c, dir);
        } catch (Exception ignored) {
        }
        createDefaultIcon(c, p.iconFile());
        return p;
    }

    /** 新工程默认使用当前应用图标，保证 cosine01 文件真实存在。 */
    public static void createDefaultIcon(Context c, File out) {
        android.graphics.Bitmap bm = null;
        try {
            android.graphics.drawable.Drawable d = c.getResources().getDrawable(R.mipmap.ic_launcher);
            int w = Math.max(1, d.getIntrinsicWidth());
            int h = Math.max(1, d.getIntrinsicHeight());
            bm = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas canvas = new android.graphics.Canvas(bm);
            d.setBounds(0, 0, w, h);
            d.draw(canvas);
        } catch (Exception ignored) {
            bm = null;
        }
        if (bm == null) {
            int size = 512;
            bm = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas canvas = new android.graphics.Canvas(bm);
            android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            paint.setColor(0xFF1E222B);
            canvas.drawRoundRect(new android.graphics.RectF(0, 0, size, size), size * 0.22f, size * 0.22f, paint);
            paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeWidth(size * 0.085f);
            paint.setColor(0xFF4C8DFF);
            canvas.drawArc(new android.graphics.RectF(size * 0.26f, size * 0.26f, size * 0.74f, size * 0.74f),
                    40, 280, false, paint);
        }
        try {
            ensure(out.getParentFile());
            java.io.FileOutputStream fos = new java.io.FileOutputStream(out);
            bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, fos);
            fos.close();
        } catch (Exception ignored) {
        }
    }

    /** 由一段现成代码新建工程：写入给定代码，并生成一张和应用默认图标不同的独立图标。 */
    public static Project createFromCode(Context c, String name, String pkg, String framework, String html) {
        File dir = new File(activeProjectsDir(c), safeName(name));
        ensure(dir);
        Project p = new Project();
        p.name = name.trim();
        p.pkg = normalizePackage(pkg);
        p.created = System.currentTimeMillis();
        bumpSeq(c, p.pkg);
        p.framework = framework == null ? "" : framework;
        p.dir = dir;
        p.save();
        try {
            writeText(p.mainFile(), html == null ? "" : html);
        } catch (Exception ignored) { }
        generateIcon(p.iconFile(), p.name);
        Journal.log(c, Journal.ACT_TEMPLATE, name.trim(), dir.getAbsolutePath(), "由片段 / 代码生成工程", null);
        return p;
    }

    /** 按名字哈希出底色和首字母，生成独立方形图标，不套应用自带图标。 */
    public static void generateIcon(File out, String seed) {
        int size = 512;
        android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(
                size, size, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas = new android.graphics.Canvas(bm);
        android.graphics.Paint paint = new android.graphics.Paint(
                android.graphics.Paint.ANTI_ALIAS_FLAG);
        int h = seed == null ? 0 : seed.hashCode();
        int[] palette = {0xFF2F6BFF, 0xFF1F9D63, 0xFF7B5CFF, 0xFFE07B12, 0xFFD64545, 0xFF0EA5A5};
        paint.setColor(palette[Math.abs(h) % palette.length]);
        canvas.drawRoundRect(new android.graphics.RectF(0, 0, size, size),
                size * 0.22f, size * 0.22f, paint);

        String ch = (seed == null || seed.trim().isEmpty()) ? "?" : seed.trim().substring(0, 1);
        android.graphics.Paint tp = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        tp.setColor(0xFFFFFFFF);
        tp.setTextSize(size * 0.42f);
        tp.setTextAlign(android.graphics.Paint.Align.CENTER);
        android.graphics.Paint.FontMetrics fm = tp.getFontMetrics();
        float y = size / 2f - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(ch, size / 2f, y, tp);

        try {
            ensure(out.getParentFile());
            java.io.FileOutputStream fos = new java.io.FileOutputStream(out);
            bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, fos);
            fos.close();
        } catch (Exception ignored) { }
    }

    public static void rename(Context c, Project p, String newName) {
        String old = p.name;
        p.name = newName.trim();
        p.save();
        File target = new File(activeProjectsDir(c), safeName(p.name));
        if (!target.equals(p.dir)) {
            if (p.dir.renameTo(target)) {
                p.dir = target;
                p.save();
            }
        }
        // 名称变化不影响包名，旧名称仅作记录
        if (old.equals(newName)) return;
    }

    public static void delete(Project p) {
        deleteRec(p.dir);
    }

    // ---------------- 工程回收站 ----------------

    public static File trashProjectsDir(Context c) {
        File base = activeProjectsDir(c);
        File t = new File(base.getParentFile(), ".trash_projects");
        return ensure(t);
    }

    /** 删除工程改为移入回收站，可恢复。 */
    public static boolean trashProject(Context c, Project p) {
        try {
            File t = trashProjectsDir(c);
            File dest = new File(t, System.currentTimeMillis() + "_" + p.dir.getName());
            if (p.dir.renameTo(dest)) return true;
            copyRec(p.dir, dest);
            deleteRec(p.dir);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static java.util.List<File> trashedProjects(Context c) {
        java.util.List<File> out = new java.util.ArrayList<>();
        File[] fs = trashProjectsDir(c).listFiles();
        if (fs != null) {
            for (File f : fs) out.add(f);
            java.util.Collections.sort(out, new java.util.Comparator<File>() {
                @Override public int compare(File a, File b) { return b.getName().compareTo(a.getName()); }
            });
        }
        return out;
    }

    public static String trashedProjectName(File t) {
        String n = t.getName();
        int i = n.indexOf('_');
        return i > 0 ? n.substring(i + 1) : n;
    }

    public static boolean restoreProject(Context c, File t) {
        try {
            String name = trashedProjectName(t);
            File dest = new File(activeProjectsDir(c), name);
            int seq = 2;
            while (dest.exists()) {
                dest = new File(activeProjectsDir(c), name + "-" + seq);
                seq++;
            }
            if (!t.renameTo(dest)) {
                copyRec(t, dest);
                deleteRec(t);
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static String safeName(String name) {
        String s = name.trim().replaceAll("[\\\\/:*?\"<>|]", "_");
        if (s.isEmpty()) s = "project";
        return s;
    }

    public static void deleteRec(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] cs = f.listFiles();
            if (cs != null) for (File c : cs) deleteRec(c);
        }
        f.delete();
    }

    // ---------------- IO ----------------

    public static String readText(File f) throws IOException {
        if (!f.exists()) return "";
        InputStream in = new FileInputStream(f);
        try {
            byte[] buf = new byte[(int) Math.max(16, f.length())];
            int len = 0, r;
            while ((r = in.read(buf, len, buf.length - len)) > 0) {
                len += r;
                if (len == buf.length) {
                    byte[] nb = new byte[buf.length * 2];
                    System.arraycopy(buf, 0, nb, 0, len);
                    buf = nb;
                }
            }
            return new String(buf, 0, len, "UTF-8");
        } finally {
            in.close();
        }
    }

    public static void writeText(File f, String text) throws IOException {
        ensure(f.getParentFile());
        OutputStream out = new FileOutputStream(f);
        try {
            out.write(text.getBytes("UTF-8"));
        } finally {
            out.close();
        }
    }

    public static void copy(File src, File dst) throws IOException {
        ensure(dst.getParentFile());
        InputStream in = new FileInputStream(src);
        OutputStream out = new FileOutputStream(dst);
        try {
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
        } finally {
            try { in.close(); } catch (Exception ignored) {}
            try { out.close(); } catch (Exception ignored) {}
        }
    }

    public static long dirSize(File f) {
        if (f == null || !f.exists()) return 0;
        if (f.isFile()) return f.length();
        long s = 0;
        File[] cs = f.listFiles();
        if (cs != null) for (File c : cs) s += dirSize(c);
        return s;
    }
}
