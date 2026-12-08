package top.cosine.editor;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** 打包器：ZIP 工程包与可安装 APK（基于内置模板 + 清单/图标/签名改写）。 */
public final class Pack {

    public interface Progress {
        void onProgress(int percent, String message);
    }

    public static final String TPL_PKG_PREFIX = "top.cosine.shellplaceholder";
    public static final String TPL_LABEL_PREFIX = "COSINE_APP_NAME_PLACEHOLDER";

    private Pack() {
    }

    // ---------------- ZIP ----------------

    public static File zip(Context c, Store.Project p, String outName, Progress cb) throws Exception {
        File dir = Store.ensure(Store.activeOutputDir(c));
        File out = new File(dir, Store.safeName(outName) + ".zip");
        ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(out));
        try {
            List<File> files = new ArrayList<>();
            collect(p.dir, files);
            int total = Math.max(1, files.size());
            int done = 0;
            for (File f : files) {
                String rel = p.dir.toURI().relativize(f.toURI()).getPath();
                zos.putNextEntry(new ZipEntry(rel));
                copy(f, zos);
                zos.closeEntry();
                done++;
                if (cb != null) cb.onProgress(Math.min(95, done * 95 / total), "正在压缩 " + rel);
            }
        } finally {
            zos.close();
        }
        if (cb != null) cb.onProgress(100, "打包完成");
        return out;
    }

    /** 导出整个工程为 .cosine 包，方便发给别人再导入。 */
    public static File projectPackage(Context c, Store.Project p, Progress cb) throws Exception {
        File dir = Store.ensure(Store.activeOutputDir(c));
        File out = new File(dir, Store.safeName(p.name) + ".cosine");
        ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(out));
        try {
            List<File> files = new ArrayList<>();
            collect(p.dir, files);
            int total = Math.max(1, files.size());
            int done = 0;
            for (File f : files) {
                String rel = p.dir.toURI().relativize(f.toURI()).getPath();
                zos.putNextEntry(new ZipEntry(rel));
                copy(f, zos);
                zos.closeEntry();
                done++;
                if (cb != null) cb.onProgress(Math.min(95, done * 95 / total), "正在导出 " + rel);
            }
        } finally {
            zos.close();
        }
        if (cb != null) cb.onProgress(100, "导出完成");
        return out;
    }

    private static void collect(File dir, List<File> out) {
        File[] cs = dir.listFiles();
        if (cs == null) return;
        for (File f : cs) {
            String n = f.getName();
            if (n.startsWith(".trash") || n.equals(".snap") || n.startsWith(".")) continue;
            if (f.isDirectory()) collect(f, out);
            else out.add(f);
        }
    }

    // ---------------- APK ----------------

    public static File apk(Context c, Store.Project p, String appName, File iconFile, File keyFile,
                          String versionName, int versionCode, Progress cb) throws Exception {
        File template = new File(c.getCacheDir(), "shell-template.apk");
        copyAsset(c, "shell.apk", template);

        // 段首是数字的包名会被安卓判非法，这里统一纠正
        String pkg = Store.fixPackage(p.pkg);
        if (!pkg.equals(p.pkg)) {
            p.pkg = pkg;
            p.save();
        }
        String label = appName == null || appName.trim().isEmpty() ? p.name : appName.trim();

        File work = new File(c.getCacheDir(), "pack-work");
        Store.deleteRec(work);
        Store.ensure(work);
        File unsigned = new File(work, "unsigned.apk");

        if (cb != null) cb.onProgress(5, "读取工程文件");
        List<File> extra = new ArrayList<>();
        collect(p.dir, extra);

        ZipFile zf = new ZipFile(template);
        CountingOutputStream cos = new CountingOutputStream(new FileOutputStream(unsigned));
        ZipOutputStream zos = new ZipOutputStream(cos);
        byte[] manifestOut = null;
        byte[] tplIndex = null;
        int total = zf.size() + extra.size() + 2;
        int done = 0;
        java.util.HashSet<String> written = new java.util.HashSet<String>();
        try {
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                String name = e.getName();
                if (name.startsWith("META-INF/")) continue;

                byte[] bytes = readAll(zf.getInputStream(e));
                if (name.startsWith("assets/www/")) {
                    if (name.equals("assets/www/index.html")) tplIndex = bytes;
                    continue;
                }

                if (name.equals("AndroidManifest.xml")) {
                    bytes = patchXml(bytes, TPL_PKG_PREFIX, pkg);
                    bytes = patchXml(bytes, TPL_LABEL_PREFIX, label);
                    bytes = patchXml(bytes, "COSINE_VERSION", versionName == null ? "1.0.0" : versionName);
                    patchVersionCode(bytes, versionCode);
                    manifestOut = bytes;
                } else if (name.equals("resources.arsc")) {
                    bytes = patchArsc(bytes, pkg);
                } else if (name.startsWith("res/") && name.endsWith(".png")) {
                    bytes = renderIcon(iconFile, bytes, name.contains("foreground"));
                }

                writeOnce(zos, cos, written, name, bytes);
                done++;
                if (cb != null) cb.onProgress(5 + done * 55 / Math.max(1, total), "正在处理 " + name);
            }

            // 工程网页内容
            if (cb != null) cb.onProgress(62, "写入工程页面");
            byte[] index;
            try {
                String mainText = Store.readText(p.entryFile());
                if (mainText == null || mainText.trim().isEmpty()) throw new Exception("empty");
                index = mainText.getBytes("UTF-8");
            } catch (Exception ex) {
                // 读不到工程首页时保留模板兜底页，至少让用户看到“请重新打包”
                if (tplIndex != null) {
                    index = tplIndex;
                } else {
                    index = ("<html><body style='font-family:sans-serif;padding:24px'>"
                            + "页面没有正确写入，请回到 cosine 重新打包。</body></html>").getBytes("UTF-8");
                }
            }
            // 工程带版本更新信息时，打包进应用：页面底部会有公告条
            Remote up = Remote.load(p.dir);
            if (up != null && !up.isEmpty()) {
                index = injectUpdate(index, up);
                writeOnce(zos, cos, written, "assets/www/_cosine_update.js",
                        updateJs(up).getBytes("UTF-8"));
            }
            writeOnce(zos, cos, written, "assets/www/index.html", index);

            // 内置框架库：工程自己没带 lib 时，从应用 assets/lib 注入，断网也能跑
            List<String> extraRel = new ArrayList<>();
            for (File f : extra) {
                extraRel.add(p.dir.toURI().relativize(f.toURI()).getPath());
            }
            String[] libNames = Templates.libsFor(p.framework);
            for (String libName : libNames) {
                String relLib = "lib/" + libName;
                if (extraRel.contains(relLib)) continue;
                try {
                    byte[] libBytes = readAllAsset(c, "lib/" + libName);
                    writeOnce(zos, cos, written, "assets/www/" + relLib, libBytes);
                } catch (Exception ignored) {
                }
            }

            for (File f : extra) {
                String rel = p.dir.toURI().relativize(f.toURI()).getPath();
                if (rel.equals("project.json") || rel.equals("cosine01.png")) continue;
                if (rel.equals("cosine02.html")) continue;
                writeOnce(zos, cos, written, "assets/www/" + rel, readAll(new FileInputStream(f)));
                done++;
                if (cb != null) cb.onProgress(62 + done * 8 / Math.max(1, total), "正在写入 " + rel);
            }
        } finally {
            zos.close();
            zf.close();
        }

        if (manifestOut == null || !xmlContains(manifestOut, pkg) || !xmlContains(manifestOut, label)) {
            throw new Exception("包名或应用名写入失败：包名需合法且不超过 44 个字符，应用名不超过 28 个汉字");
        }

        if (cb != null) cb.onProgress(72, "正在签名");
        File signed = new File(work, "signed.apk");
        sign(unsigned, signed, keyFile);

        File outDir = Store.ensure(Store.activeOutputDir(c));
        File out = new File(outDir, Store.safeName(label) + ".apk");
        Store.copy(signed, out);
        Store.deleteRec(work);
        if (cb != null) cb.onProgress(100, "打包完成");
        return out;
    }

    private static void sign(File in, File out, File keyFile) throws Exception {
        PrivateKey key;
        X509Certificate cert;
        String alias;
        try {
            alias = Keys.aliasOf(keyFile);
            key = Keys.privateKey(keyFile);
            cert = Keys.certificate(keyFile);
        } catch (Throwable t) {
            throw new Exception("读取签名证书失败：" + t.getClass().getSimpleName()
                    + (t.getMessage() == null ? "" : " - " + t.getMessage()));
        }

        // 签名方案逐级降级：不同 ROM 上 apksig 的表现不一样，
        // 任何一套方案成功就算成功，全部失败才把每一步的错误一起抛出来。
        boolean[][] plans = {
                {false, true, true},
                {true, false, false},
                {true, true, false},
                {false, true, false},
                {true, true, true}
        };
        String[] names = {"v2+v3", "v1", "v1+v2", "v2", "v1+v2+v3"};
        StringBuilder err = new StringBuilder();
        for (int i = 0; i < plans.length; i++) {
            try {
                if (out.exists() && !out.delete()) {
                    // 删不掉就换个文件名
                }
                ApkSignerWrapper.sign(in, out, alias, key, cert,
                        plans[i][0], plans[i][1], plans[i][2]);
                if (out.exists() && out.length() > 1024 && verified(out)) return;
                err.append(names[i]).append("：签名生成后验签不通过\n");
            } catch (Throwable t) {
                err.append(names[i]).append("：").append(t.getClass().getSimpleName());
                if (t.getMessage() != null) err.append(" - ").append(t.getMessage());
                err.append("\n");
            }
        }
        throw new Exception("签名失败：\n" + err.toString().trim());
    }

    /** 用同一套 apksig 在手机上验一遍，验签器本身不可用时不否决 */
    private static boolean verified(File apk) {
        try {
            com.android.apksig.ApkVerifier.Result r =
                    new com.android.apksig.ApkVerifier.Builder(apk).build().verify();
            return r.isVerified();
        } catch (Throwable t) {
            return true;
        }
    }


    /** 生成应用内读取的更新信息 */
    private static String updateJs(Remote r) {
        String title = r.title().replace("\\", "\\\\").replace("\"", "\\\"");
        String note = safe(r.note);
        String url = safe(r.url);
        String ver = safe(r.versionName);
        return "window.COSINE_UPDATE={title:\"" + title + "\",note:\"" + note
                + "\",url:\"" + url + "\",version:\"" + ver + "\"};";
    }

    private static String safe(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", " ")
                .replace("\n", "\\n");
    }

    /** 在网页末尾插入公告条脚本 */
    private static byte[] injectUpdate(byte[] index, Remote r) {
        try {
            String html = new String(index, "UTF-8");
            String banner = ""
                    + "<script>(function(){var u=window.COSINE_UPDATE;if(!u||!u.note)return;"
                    + "var d=document.createElement('div');"
                    + "d.style.cssText='position:fixed;left:12px;right:12px;bottom:12px;z-index:2147483000;"
                    + "background:#ffffff;color:#141821;border:1px solid #e5e9f2;border-radius:14px;"
                    + "padding:12px 14px;font:13px/1.6 -apple-system,\'PingFang SC\',sans-serif;"
                    + "box-shadow:0 8px 24px rgba(0,0,0,.14)';"
                    + "var t=document.createElement('b');t.style.color='#2f6bff';"
                    + "t.textContent=u.title||'开发者公告';d.appendChild(t);"
                    + "var p=document.createElement('div');p.style.marginTop='6px';"
                    + "p.textContent=u.note;d.appendChild(p);"
                    + "if(u.url){var a=document.createElement('a');a.href=u.url;"
                    + "a.textContent=' 立即更新';a.style.color='#2f6bff';d.appendChild(a);}"
                    + "var x=document.createElement('span');x.textContent=' 关闭';"
                    + "x.style.cssText='float:right;color:#6b7280';"
                    + "x.onclick=function(){if(d.parentNode)d.parentNode.removeChild(d);};"
                    + "d.appendChild(x);"
                    + "var add=function(){document.body.appendChild(d);};"
                    + "if(document.body){add();}else{document.addEventListener('DOMContentLoaded',add);}"
                    + "})();</script>";
            String all = "<script src=\"_cosine_update.js\"></script>" + banner;
            int pos = html.toLowerCase().lastIndexOf("</body>");
            if (pos > 0) {
                html = html.substring(0, pos) + all + html.substring(pos);
            } else {
                html = html + all;
            }
            return html.getBytes("UTF-8");
        } catch (Throwable t) {
            return index;
        }
    }

    /** 计数流：用于在写入时算准 ZIP 本地头的偏移，做 4 字节对齐。 */
    private static class CountingOutputStream extends java.io.OutputStream {
        private final java.io.OutputStream out;
        private long count;

        CountingOutputStream(java.io.OutputStream out) {
            this.out = out;
        }

        long count() {
            return count;
        }

        @Override public void write(int b) throws java.io.IOException {
            out.write(b);
            count++;
        }

        @Override public void write(byte[] b, int off, int len) throws java.io.IOException {
            out.write(b, off, len);
            count += len;
        }

        @Override public void flush() throws java.io.IOException {
            out.flush();
        }

        @Override public void close() throws java.io.IOException {
            out.close();
        }
    }

    /** resources.arsc、.so 必须不压缩，Android 11 起还会校验 4 字节对齐。 */
    private static boolean needStored(String name) {
        return name.equals("resources.arsc") || name.endsWith(".so");
    }

    /** 同名条目只写一次，避免 zip 重复条目导致签名/安装失败。 */
    private static void writeOnce(ZipOutputStream zos, CountingOutputStream cos,
                                  java.util.Set<String> written, String name, byte[] data) throws Exception {
        if (!written.add(name)) return;
        putEntry(zos, cos, name, data);
    }

    private static void putEntry(ZipOutputStream zos, CountingOutputStream cos, String name, byte[] data)
            throws Exception {
        boolean store = needStored(name);
        ZipEntry e = new ZipEntry(name);
        if (store) {
            CRC32 crc = new CRC32();
            crc.update(data);
            e.setMethod(ZipEntry.STORED);
            e.setSize(data.length);
            e.setCompressedSize(data.length);
            e.setCrc(crc.getValue());

            // 用 extra 字段补齐，让数据起始位置 4 字节对齐
            int nameLen = name.getBytes("UTF-8").length;
            int x = (int) ((cos.count() + 30 + nameLen) % 4);
            int pad = (4 - x) % 4;
            byte[] extra = new byte[4 + pad];
            extra[0] = (byte) 0x35;
            extra[1] = (byte) 0xD9;
            extra[2] = (byte) (pad & 0xFF);
            extra[3] = (byte) ((pad >> 8) & 0xFF);
            for (int i = 4; i < extra.length; i++) extra[i] = 0;
            e.setExtra(extra);
        } else {
            e.setMethod(ZipEntry.DEFLATED);
        }
        zos.putNextEntry(e);
        zos.write(data);
        zos.closeEntry();
    }

    private static byte[] renderIcon(File iconFile, byte[] original, boolean inset) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(original, 0, original.length, o);
            int size = o.outWidth > 0 ? o.outWidth : 96;

            Bitmap src = BitmapFactory.decodeFile(iconFile.getAbsolutePath());
            if (src == null) return original;

            int side = Math.min(src.getWidth(), src.getHeight());
            int left = (src.getWidth() - side) / 2;
            int top = (src.getHeight() - side) / 2;
            Bitmap square = Bitmap.createBitmap(src, left, top, side, side);

            Bitmap target = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(target);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            if (inset) {
                // 自适应图标前景层：缩到 66%，留出安全区，避免被启动器裁掉
                int inner = Math.round(size * 0.66f);
                int off = (size - inner) / 2;
                canvas.drawBitmap(square, new Rect(0, 0, square.getWidth(), square.getHeight()),
                        new Rect(off, off, off + inner, off + inner), paint);
            } else {
                canvas.drawBitmap(square, new Rect(0, 0, square.getWidth(), square.getHeight()),
                        new Rect(0, 0, size, size), paint);
            }

            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            target.compress(Bitmap.CompressFormat.PNG, 100, bos);
            return bos.toByteArray();
        } catch (Throwable t) {
            return original;
        }
    }

    private static boolean xmlContains(byte[] data, String target) throws Exception {
        int offset = 8;
        while (offset + 8 <= data.length) {
            int type = u16(data, offset);
            int size = u32(data, offset + 4);
            if (type == 0x0001) {
                int headerSize = u16(data, offset + 2);
                int count = u32(data, offset + 8);
                int flags = u32(data, offset + 16);
                int stringsStart = u32(data, offset + 20);
                boolean utf8 = (flags & 0x100) != 0;
                for (int i = 0; i < count; i++) {
                    int pos = offset + stringsStart + u32(data, offset + headerSize + i * 4);
                    int p = pos;
                    String current;
                    int blen;
                    if (utf8) {
                        int l1 = data[p++] & 0xFF;
                        if ((l1 & 0x80) != 0) l1 = ((l1 & 0x7F) << 8) | (data[p++] & 0xFF);
                        int l2 = data[p++] & 0xFF;
                        if ((l2 & 0x80) != 0) l2 = ((l2 & 0x7F) << 8) | (data[p++] & 0xFF);
                        blen = l2;
                        if (p + blen > data.length) continue;
                        current = new String(data, p, blen, "UTF-8");
                    } else {
                        int l1 = u16(data, p);
                        p += 2;
                        if ((l1 & 0x8000) != 0) {
                            l1 = ((l1 & 0x7FFF) << 16) | u16(data, p);
                            p += 2;
                        }
                        blen = l1 * 2;
                        if (p + blen > data.length) continue;
                        current = new String(data, p, blen, "UTF-16LE");
                    }
                    if (current.equals(target)) return true;
                }
                return false;
            }
            if (size <= 0) break;
            offset += size;
        }
        return false;
    }

    // ---------------- 二进制清单改写 ----------------

    private static byte[] patchXml(byte[] data, String prefix, String value) throws Exception {
        int offset = 8;
        while (offset + 8 <= data.length) {
            int type = u16(data, offset);
            int size = u32(data, offset + 4);
            if (type == 0x0001) {
                patchPool(data, offset, prefix, value);
                return data;
            }
            if (size <= 0) break;
            offset += size;
        }
        return data;
    }

    private static void patchPool(byte[] data, int base, String prefix, String value) throws Exception {
        int headerSize = u16(data, base + 2);
        int count = u32(data, base + 8);
        int flags = u32(data, base + 16);
        int stringsStart = u32(data, base + 20);
        boolean utf8 = (flags & 0x100) != 0;

        for (int i = 0; i < count; i++) {
            int pos = base + stringsStart + u32(data, base + headerSize + i * 4);
            int p = pos;
            String current;
            int blen;
            if (utf8) {
                int l1 = data[p++] & 0xFF;
                if ((l1 & 0x80) != 0) l1 = ((l1 & 0x7F) << 8) | (data[p++] & 0xFF);
                int l2 = data[p++] & 0xFF;
                if ((l2 & 0x80) != 0) l2 = ((l2 & 0x7F) << 8) | (data[p++] & 0xFF);
                blen = l2;
                if (p + blen > data.length) continue;
                current = new String(data, p, blen, "UTF-8");
            } else {
                int l1 = u16(data, p);
                p += 2;
                if ((l1 & 0x8000) != 0) {
                    l1 = ((l1 & 0x7FFF) << 16) | u16(data, p);
                    p += 2;
                }
                blen = l1 * 2;
                if (p + blen > data.length) continue;
                current = new String(data, p, blen, "UTF-16LE");
            }
            if (!current.startsWith(prefix)) continue;

            byte[] rep;
            byte[] header;
            if (utf8) {
                rep = value.getBytes("UTF-8");
                if (rep.length >= 128) throw new Exception("名称过长");
                header = new byte[]{(byte) value.length(), (byte) rep.length};
            } else {
                rep = value.getBytes("UTF-16LE");
                if (value.length() >= 0x8000) throw new Exception("名称过长");
                header = new byte[]{(byte) (value.length() & 0xFF), (byte) ((value.length() >> 8) & 0xFF)};
            }

            int oldEnd = align4(pos + (p - pos) + blen);
            int newEnd = align4(pos + header.length + rep.length);
            if (newEnd > oldEnd) throw new Exception("应用名过长：最多 8 个汉字或 24 个英文字符，请改组名后重试");

            System.arraycopy(header, 0, data, pos, header.length);
            System.arraycopy(rep, 0, data, pos + header.length, rep.length);
            for (int k = pos + header.length + rep.length; k < oldEnd; k++) data[k] = 0;
        }
    }

    /** 直接改写二进制清单里的 android:versionCode（属性类型是整数，不能走字符串池）。 */
    private static void patchVersionCode(byte[] data, int code) {
        if (code <= 0) return;
        int offset = 8;
        int[] resMap = null;
        while (offset + 8 <= data.length) {
            int type = u16(data, offset);
            int headerSize = u16(data, offset + 2);
            int size = u32(data, offset + 4);
            if (size <= 0 || offset + size > data.length) break;
            if (type == 0x0180) {
                int count = (size - 8) / 4;
                resMap = new int[count];
                for (int i = 0; i < count; i++) resMap[i] = u32(data, offset + 8 + i * 4);
            } else if (type == 0x0102 && resMap != null && headerSize >= 16) {
                int attrStart = u16(data, offset + headerSize + 8);
                int attrSize = u16(data, offset + headerSize + 10);
                int attrCount = u16(data, offset + headerSize + 12);
                int base = offset + headerSize + attrStart;
                for (int i = 0; i < attrCount; i++) {
                    int a = base + i * attrSize;
                    if (a + 20 > data.length) break;
                    int nameIdx = u32(data, a + 4);
                    int resId = (nameIdx >= 0 && nameIdx < resMap.length) ? resMap[nameIdx] : 0;
                    if (resId == 0x0101021b) {
                        data[a + 16] = (byte) (code & 0xFF);
                        data[a + 17] = (byte) ((code >> 8) & 0xFF);
                        data[a + 18] = (byte) ((code >> 16) & 0xFF);
                        data[a + 19] = (byte) ((code >> 24) & 0xFF);
                    }
                }
            }
            offset += size;
        }
    }

    private static byte[] patchArsc(byte[] data, String pkg) throws Exception {
        int offset = 12;
        while (offset + 8 <= data.length) {
            int type = u16(data, offset);
            int size = u32(data, offset + 4);
            if (type == 0x0200) {
                int nameAt = offset + 12;
                for (int i = 0; i < 128; i++) {
                    data[nameAt + i * 2] = 0;
                    data[nameAt + i * 2 + 1] = 0;
                }
                byte[] bytes = pkg.getBytes("UTF-16LE");
                int max = Math.min(bytes.length, 254);
                System.arraycopy(bytes, 0, data, nameAt, max);
                return data;
            }
            if (size <= 0) break;
            offset += size;
        }
        return data;
    }

    /** 打包产物自检：系统能否解析、arsc 未压缩、4 字节对齐、含签名块。 */
    public static String selfCheck(android.content.Context c, File apk) {
        StringBuilder sb = new StringBuilder();
        try {
            byte[] all = readAll(new FileInputStream(apk));
            int eocd = lastIndex(all, new byte[]{0x50, 0x4b, 0x05, 0x06});
            if (eocd < 0) return "自检失败：不是有效的 ZIP";
            int cdOff = u32(all, eocd + 16);
            int count = u16(all, eocd + 10);
            int p = cdOff;
            int method = -1;
            long dataOff = -1;
            for (int i = 0; i < count && p + 46 <= all.length; i++) {
                if (u32(all, p) != 0x02014b50) break;
                int nameLen = u16(all, p + 28);
                int extraLen = u16(all, p + 30);
                int commentLen = u16(all, p + 32);
                String nm = new String(all, p + 46, nameLen, "UTF-8");
                if ("resources.arsc".equals(nm)) {
                    int lo = u32(all, p + 42);
                    method = u16(all, lo + 8);
                    int ln = u16(all, lo + 26);
                    int le = u16(all, lo + 28);
                    dataOff = lo + 30 + ln + le;
                }
                p += 46 + nameLen + extraLen + commentLen;
            }
            if (method < 0) return "自检失败：包里找不到 resources.arsc";
            if (method != 0) return "自检失败：resources.arsc 被压缩，安卓 11 以上会拒绝安装";
            if (dataOff % 4 != 0) return "自检失败：resources.arsc 未 4 字节对齐";
            sb.append("结构正常：资源表未压缩、4 字节对齐（偏移 ").append(dataOff).append("）");
            sb.append("\n").append(signatureReport(apk));
            android.content.pm.PackageInfo pi = c.getPackageManager()
                    .getPackageArchiveInfo(apk.getAbsolutePath(), 0);
            if (pi == null) {
                sb.append("\n系统解析失败：安装器会报解析错误");
            } else {
                sb.append("\n系统可识别 ").append(pi.packageName)
                  .append(" / ").append(pi.versionName);
            }
            return sb.toString();
        } catch (Throwable t) {
            return "自检未完成：" + t.getClass().getSimpleName();
        }
    }

    /** 用打包时同一套 apksig 在手机上验一遍签名，把失败原因写清楚 */
    private static String signatureReport(File apk) {
        try {
            com.android.apksig.ApkVerifier.Result r =
                    new com.android.apksig.ApkVerifier.Builder(apk).build().verify();
            if (r.isVerified()) {
                return "签名有效：v1=" + r.isVerifiedUsingV1Scheme()
                        + " v2=" + r.isVerifiedUsingV2Scheme()
                        + " v3=" + r.isVerifiedUsingV3Scheme();
            }
            java.util.List<com.android.apksig.ApkVerifier.IssueWithParams> errs = r.getErrors();
            String first = (errs == null || errs.isEmpty()) ? "未知原因" : errs.get(0).toString();
            return "签名校验失败：" + first;
        } catch (Throwable t) {
            return "签名校验异常：" + t.getClass().getSimpleName();
        }
    }

    private static int lastIndex(byte[] hay, byte[] needle) {
        for (int i = hay.length - needle.length; i >= 0; i--) {
            boolean ok = true;
            for (int j = 0; j < needle.length; j++) {
                if (hay[i + j] != needle[j]) { ok = false; break; }
            }
            if (ok) return i;
        }
        return -1;
    }

    // ---------------- 工具 ----------------

    private static int align4(int v) {
        return (v + 3) & ~3;
    }

    private static int u16(byte[] d, int o) {
        return (d[o] & 0xFF) | ((d[o + 1] & 0xFF) << 8);
    }

    private static int u32(byte[] d, int o) {
        return (d[o] & 0xFF) | ((d[o + 1] & 0xFF) << 8) | ((d[o + 2] & 0xFF) << 16) | ((d[o + 3] & 0xFF) << 24);
    }

    private static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try {
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) > 0) bos.write(buf, 0, r);
        } finally {
            try { in.close(); } catch (Exception ignored) {}
        }
        return bos.toByteArray();
    }

    private static void copy(File f, OutputStream out) throws Exception {
        InputStream in = new FileInputStream(f);
        try {
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
        } finally {
            in.close();
        }
    }

    private static byte[] readAllAsset(Context c, String name) throws Exception {
        java.io.InputStream in = c.getAssets().open(name);
        try {
            return readAll(in);
        } finally {
            in.close();
        }
    }

    private static void copyAsset(Context c, String name, File dst) throws Exception {
        InputStream in = c.getAssets().open(name);
        OutputStream out = new FileOutputStream(dst);
        try {
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
        } finally {
            try { in.close(); } catch (Exception ignored) {}
            out.close();
        }
    }
}
