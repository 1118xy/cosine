package top.cosine.editor;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 往已编译的 AndroidManifest.xml（二进制 AXML）里加 &lt;uses-permission&gt;。
 *
 * 为什么需要它：打包器不是用 gradle 重编清单，而是拿内置的壳 APK 改字节。
 * 壳里的清单是二进制格式，安卓只认资源 ID，不认名字文本，
 * 所以这里做三件事：
 *   1. 往字符串池尾部追加权限名（只追加，老下标全部不动，别的块不用改）；
 *   2. 找到 android:name 这个属性在资源表里的下标（0x01010003），照抄它，
 *      否则系统会把这个属性当「不认识的属性」直接丢掉；
 *   3. 在 &lt;application&gt; 前面插成对的 StartElement / EndElement。
 */
public final class Axm {

    private static final int RES_XML = 0x0003;
    private static final int RES_STRING_POOL = 0x0001;
    private static final int RES_XML_RESOURCE_MAP = 0x0180;
    private static final int RES_XML_START_NS = 0x0100;
    private static final int RES_XML_START_ELEMENT = 0x0102;
    private static final int RES_XML_END_ELEMENT = 0x0103;
    private static final int ATTR_NAME_RES_ID = 0x01010003;

    private Axm() {
    }

    private static int u8(byte[] b, int o) { return b[o] & 0xFF; }

    private static int i16(byte[] b, int o) { return u8(b, o) | (u8(b, o + 1) << 8); }

    private static int i32(byte[] b, int o) {
        return u8(b, o) | (u8(b, o + 1) << 8) | (u8(b, o + 2) << 16) | (u8(b, o + 3) << 24);
    }

    private static void put16(ByteArrayOutputStream o, int v) {
        o.write(v & 0xFF);
        o.write((v >> 8) & 0xFF);
    }

    private static void put32(ByteArrayOutputStream o, int v) {
        o.write(v & 0xFF);
        o.write((v >> 8) & 0xFF);
        o.write((v >> 16) & 0xFF);
        o.write((v >> 24) & 0xFF);
    }

    /**
     * @param src   壳 APK 里的 AndroidManifest.xml 原始字节
     * @param perms 要加的权限全名，例如 android.permission.CAMERA
     * @return 新的清单字节；清单结构不认识时抛异常，调用方应当当作「加不了」处理
     */
    public static byte[] addPermissions(byte[] src, List<String> perms) throws Exception {
        if (perms == null || perms.isEmpty()) return src;
        if (i16(src, 0) != RES_XML) throw new Exception("不是 AXML 清单");

        int poolStart = 8;
        int poolType = i16(src, poolStart);
        if (poolType != RES_STRING_POOL) throw new Exception("清单里没有字符串池");

        int poolHeaderSize = i16(src, poolStart + 2);
        int poolSize = i32(src, poolStart + 4);
        int strCount = i32(src, poolStart + 8);
        int styleCount = i32(src, poolStart + 12);
        int flags = i32(src, poolStart + 16);
        int stringsStart = i32(src, poolStart + 20);
        if (styleCount != 0) throw new Exception("清单字符串池带样式，暂不支持");
        if (poolHeaderSize < 28) throw new Exception("字符串池头不合法");

        boolean utf8 = (flags & 0x100) != 0;
        int dataStart = poolStart + stringsStart;
        int dataEnd = poolStart + poolSize;

        // 1. 读出已有的全部字符串（只为判重和找 android 命名空间）
        List<Integer> offsets = new ArrayList<Integer>();
        for (int i = 0; i < strCount; i++) offsets.add(i32(src, poolStart + poolHeaderSize + i * 4));
        List<String> strings = new ArrayList<String>();
        for (int i = 0; i < strCount; i++) {
            strings.add(decode(src, dataStart + offsets.get(i), utf8));
        }

        // 2. 资源表 + 命名空间 + application 的位置
        int resourceMapNameIndex = -1;
        int androidNsIndex = -1;
        int applicationOffset = -1;
        int depth = 0;
        int p = poolStart + poolSize;
        int fileSize = i32(src, 4);
        while (p + 8 <= fileSize) {
            int type = i16(src, p);
            int chunkSize = i32(src, p + 4);
            if (chunkSize <= 0) break;
            if (type == RES_XML_RESOURCE_MAP) {
                int n = (chunkSize - 8) / 4;
                for (int i = 0; i < n; i++) {
                    if (i32(src, p + 8 + i * 4) == ATTR_NAME_RES_ID) { resourceMapNameIndex = i; break; }
                }
            } else if (type == RES_XML_START_NS) {
                if (androidNsIndex < 0) androidNsIndex = i32(src, p + 16);
            } else if (type == RES_XML_START_ELEMENT) {
                int nameIdx = i32(src, p + 20);
                if (depth == 1 && applicationOffset < 0 && nameIdx >= 0 && nameIdx < strings.size()
                        && "application".equals(strings.get(nameIdx))) {
                    applicationOffset = p;
                }
                depth++;
            } else if (type == RES_XML_END_ELEMENT) {
                depth--;
            }
            p += chunkSize;
        }
        if (applicationOffset < 0) throw new Exception("清单里找不到 application 节点");

        // android:name 必须复用资源表里 0x01010003 对应的那个下标，否则会被系统忽略
        int nameAttrIndex = -1;
        if (resourceMapNameIndex >= 0 && resourceMapNameIndex < strings.size()
                && "name".equals(strings.get(resourceMapNameIndex))) {
            nameAttrIndex = resourceMapNameIndex;
        }
        if (nameAttrIndex < 0) {
            for (int i = 0; i < strings.size(); i++) if ("name".equals(strings.get(i))) { nameAttrIndex = i; break; }
        }
        if (nameAttrIndex < 0) throw new Exception("清单里没有 name 属性可复用");

        int permElementIndex = strings.indexOf("uses-permission");
        boolean addPermElement = permElementIndex < 0;

        // 3. 组装字符串池：老数据整块照抄，新串接在后面
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        data.write(src, dataStart, dataEnd - dataStart);
        // 老数据块末尾可能有填充，接新串前先补 0 保证解码从串首开始
        while ((data.size() & 3) != 0) data.write(0);

        List<Integer> newOffsets = new ArrayList<Integer>(offsets);
        int usesPermIndex;
        if (permElementIndex >= 0) {
            usesPermIndex = permElementIndex;
        } else {
            usesPermIndex = newOffsets.size();
            newOffsets.add(data.size());
            writeString(data, "uses-permission", utf8);
            strings.add("uses-permission");
        }
        List<Integer> permIndexes = new ArrayList<Integer>();
        for (String perm : perms) {
            int exist = strings.indexOf(perm);
            if (exist >= 0) { permIndexes.add(exist); continue; }
            int idx = newOffsets.size();
            newOffsets.add(data.size());
            writeString(data, perm, utf8);
            strings.add(perm);
            permIndexes.add(idx);
        }
        while ((data.size() & 3) != 0) data.write(0);

        int newCount = newOffsets.size();
        int newStringsStart = 28 + newCount * 4;
        ByteArrayOutputStream pool = new ByteArrayOutputStream();
        put16(pool, RES_STRING_POOL);
        put16(pool, 28);
        put32(pool, newStringsStart + data.size());
        put32(pool, newCount);
        put32(pool, 0);
        put32(pool, flags);
        put32(pool, newStringsStart);
        put32(pool, 0);
        for (int i = 0; i < newCount; i++) put32(pool, newOffsets.get(i));
        pool.write(data.toByteArray(), 0, data.size());
        while ((pool.size() & 3) != 0) pool.write(0);

        // 4. 造 uses-permission 元素
        ByteArrayOutputStream el = new ByteArrayOutputStream();
        for (int i = 0; i < permIndexes.size(); i++) {
            int permIdx = permIndexes.get(i);
            put16(el, RES_XML_START_ELEMENT);
            put16(el, 16);
            put32(el, 56);
            put32(el, 1);          // lineNumber
            put32(el, -1);         // comment
            put32(el, -1);         // ns（无）
            put32(el, usesPermIndex);
            put16(el, 20);         // attributeStart：相对本 chunk 起点
            put16(el, 20);         // attributeSize
            put16(el, 1);          // attributeCount
            put16(el, 0);
            put16(el, 0);
            put16(el, 0);
            put32(el, androidNsIndex < 0 ? -1 : androidNsIndex);  // attr ns
            put32(el, nameAttrIndex);                             // attr name
            put32(el, permIdx);                                   // rawValue
            put16(el, 8);          // typedValue.size
            el.write(0);           // res0
            el.write(0x03);        // TYPE_STRING
            put32(el, permIdx);

            put16(el, RES_XML_END_ELEMENT);
            put16(el, 16);
            put32(el, 24);
            put32(el, 1);
            put32(el, -1);
            put32(el, -1);
            put32(el, usesPermIndex);
        }
        byte[] element = el.toByteArray();

        // 5. 拼回去：头 + 新池 + 中间原样 + 元素 + application 之后原样
        int oldPoolEnd = poolStart + poolSize;
        int delta = pool.size() - poolSize;
        int newFileSize = fileSize + delta + element.length;

        ByteArrayOutputStream out = new ByteArrayOutputStream(newFileSize + 16);
        put16(out, RES_XML);
        put16(out, 8);
        put32(out, newFileSize);
        out.write(pool.toByteArray(), 0, pool.size());
        out.write(src, oldPoolEnd, applicationOffset - oldPoolEnd);
        out.write(element, 0, element.length);
        int tailLen = fileSize - applicationOffset;
        out.write(src, applicationOffset, tailLen);

        byte[] result = out.toByteArray();
        // 保险：头里的总长度必须和真实长度一致，否则系统直接判清单坏了
        result[4] = (byte) (result.length & 0xFF);
        result[5] = (byte) ((result.length >> 8) & 0xFF);
        result[6] = (byte) ((result.length >> 16) & 0xFF);
        result[7] = (byte) ((result.length >> 24) & 0xFF);
        return result;
    }

    private static String decode(byte[] b, int o, boolean utf8) {
        try {
            if (utf8) {
                int len = u8(b, o++);
                if ((len & 0x80) != 0) len = ((len & 0x7F) << 8) | u8(b, o++);
                int blen = u8(b, o++);
                if ((blen & 0x80) != 0) blen = ((blen & 0x7F) << 8) | u8(b, o++);
                return new String(b, o, blen, "UTF-8");
            }
            int len = i16(b, o);
            o += 2;
            if ((len & 0x8000) != 0) {
                len = ((len & 0x7FFF) << 16) | i16(b, o);
                o += 2;
            }
            return new String(b, o, len * 2, "UTF-16LE");
        } catch (Throwable t) {
            return "";
        }
    }

    private static void writeString(ByteArrayOutputStream o, String s, boolean utf8) {
        try {
            if (utf8) {
                byte[] bytes = s.getBytes("UTF-8");
                int n = s.length();
                if (n > 0x7F) { o.write(((n >> 8) & 0x7F) | 0x80); o.write(n & 0xFF); }
                else o.write(n);
                if (bytes.length > 0x7F) { o.write(((bytes.length >> 8) & 0x7F) | 0x80); o.write(bytes.length & 0xFF); }
                else o.write(bytes.length);
                o.write(bytes, 0, bytes.length);
                o.write(0);
            } else {
                int n = s.length();
                if (n > 0x7FFF) {
                    o.write(((n >> 16) & 0x7F) | 0x80);
                    o.write((n >> 8) & 0xFF);
                    o.write(n & 0xFF);
                } else {
                    o.write(n & 0xFF);
                    o.write((n >> 8) & 0xFF);
                }
                byte[] bytes = s.getBytes("UTF-16LE");
                o.write(bytes, 0, bytes.length);
                o.write(0);
                o.write(0);
            }
        } catch (Throwable ignored) { }
    }
}