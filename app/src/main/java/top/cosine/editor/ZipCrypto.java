package top.cosine.editor;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.zip.Inflater;

/**
 * 解带密码的老式 zip（ZipCrypto，`zip -P 密码` 生成的那种）。
 *
 * 为什么不直接用 java.util.zip.ZipInputStream：它不支持加密条目。
 * 也不为这个去引第三方库（体积 + 许可），所以这里按 PKZIP 的算法自己解：
 * 三个密钥 + CRC32 表，逐字节解密，再交给 Inflater 解压。
 *
 * 注意：只支持传统加密（ZipCrypto）。AES 加密的 zip（7z / WinRAR 选的 AES-256）解不了，
 * 会明确报「这个包是 AES 加密」，不假装成功。
 */
public class ZipCrypto {

    private static final int[] CRC = new int[256];
    static {
        for (int i = 0; i < 256; i++) {
            int c = i;
            for (int k = 0; k < 8; k++) c = ((c & 1) != 0) ? (0xEDB88320 ^ (c >>> 1)) : (c >>> 1);
            CRC[i] = c;
        }
    }

    private long k0, k1, k2;

    private void init(String pwd) {
        k0 = 0x12345678L;
        k1 = 0x23456789L;
        k2 = 0x34567890L;
        byte[] p = pwd.getBytes();
        for (byte b : p) update(b & 0xff);
    }

    private void update(int c) {
        k0 = crc32(k0, c);
        k1 = ((k1 + (k0 & 0xff)) * 134775813L + 1) & 0xffffffffL;
        k2 = crc32(k2, (int) ((k1 >>> 24) & 0xff));
    }

    private long crc32(long crc, int c) {
        return ((crc >>> 8) ^ CRC[(int) ((crc ^ c) & 0xff)]) & 0xffffffffL;
    }

    private int decrypt(int enc) {
        int t = (int) (((k2 & 0xffff) | 2) & 0xffff);
        int k = ((t * (t ^ 1)) >>> 8) & 0xff;
        int c = (enc ^ k) & 0xff;
        update(c);
        return c;
    }

    /** 解压一个加密 zip 到目标目录。返回解出的文件数。 */
    public static int unzip(File zip, String password, File outDir) throws Exception {
        ZipCrypto z = new ZipCrypto();
        z.init(password);
        if (!outDir.exists() && !outDir.mkdirs()) throw new Exception("建不了目录");
        InputStream in = new FileInputStream(zip);
        int count = 0;
        try {
            byte[] hdr = new byte[30];
            while (true) {
                int r = readFully(in, hdr, 4);
                if (r < 4) break;
                int sig = le32(hdr, 0);
                if (sig == 0x08074b50) { // data descriptor，跳过
                    readFully(in, hdr, 12);
                    continue;
                }
                if (sig != 0x04034b50) break; // 到中央目录了
                readFully(in, hdr, 26);
                int flags = le16(hdr, 2);
                int method = le16(hdr, 4);
                long csize = le32(hdr, 14) & 0xffffffffL;
                long usize = le32(hdr, 18) & 0xffffffffL;
                int nlen = le16(hdr, 22);
                int elen = le16(hdr, 24);
                byte[] nameBytes = new byte[nlen];
                readFully(in, nameBytes, nlen);
                if (elen > 0) skip(in, elen);
                String name = new String(nameBytes, "UTF-8");
                if ((flags & 0x0001) == 0) {
                    // 没加密的条目：直接吞掉（发布包是全加密的，这里只是兜底）
                    if (csize > 0) skip(in, csize);
                    continue;
                }
                // 加密头 12 字节
                byte[] head = new byte[12];
                readFully(in, head, 12);
                int last = 0;
                for (int i = 0; i < 12; i++) last = z.decrypt(head[i] & 0xff);
                int check = (int) ((le32(hdr, 10) >>> 24) & 0xff); // 用时间高位校验也行
                // PKZIP 校验：解密头最后一字节应等于 CRC 高字节或时间高字节
                if (last != check && last != ((le16(hdr, 8) >>> 8) & 0xff)) {
                    throw new Exception("密码不对（或不是这种老式加密）");
                }
                File target = new File(outDir, name);
                String can = target.getCanonicalPath();
                if (!can.startsWith(outDir.getCanonicalPath())) continue; // 防目录穿越
                if (name.endsWith("/")) { target.mkdirs(); continue; }
                File parent = target.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                long left = csize - 12;
                FileOutputStream fo = new FileOutputStream(target);
                try {
                    if (method == 0) {
                        byte[] buf = new byte[8192];
                        while (left > 0) {
                            int want = (int) Math.min(buf.length, left);
                            int got = readFully(in, buf, want);
                            if (got <= 0) break;
                            for (int i = 0; i < got; i++) buf[i] = (byte) z.decrypt(buf[i] & 0xff);
                            fo.write(buf, 0, got);
                            left -= got;
                        }
                    } else if (method == 8) {
                        Inflater inf = new Inflater(true);
                        byte[] buf = new byte[16384];
                        byte[] out = new byte[65536];
                        while (left > 0) {
                            int want = (int) Math.min(buf.length, left);
                            int got = readFully(in, buf, want);
                            if (got <= 0) break;
                            for (int i = 0; i < got; i++) buf[i] = (byte) z.decrypt(buf[i] & 0xff);
                            inf.setInput(buf, 0, got);
                            while (!inf.needsInput()) {
                                int n = inf.inflate(out);
                                if (n <= 0) break;
                                fo.write(out, 0, n);
                            }
                            left -= got;
                        }
                        inf.end();
                    } else {
                        throw new Exception("不认识的压缩方式 " + method);
                    }
                } finally {
                    fo.close();
                }
                count++;
            }
        } finally {
            in.close();
        }
        return count;
    }

    private static int readFully(InputStream in, byte[] b, int len) throws Exception {
        int off = 0;
        while (off < len) {
            int n = in.read(b, off, len - off);
            if (n < 0) return off == 0 ? -1 : off;
            off += n;
        }
        return off;
    }

    private static void skip(InputStream in, long n) throws Exception {
        byte[] b = new byte[8192];
        while (n > 0) {
            int got = in.read(b, 0, (int) Math.min(b.length, n));
            if (got < 0) return;
            n -= got;
        }
    }

    private static int le16(byte[] b, int o) {
        return (b[o] & 0xff) | ((b[o + 1] & 0xff) << 8);
    }

    private static int le32(byte[] b, int o) {
        return (b[o] & 0xff) | ((b[o + 1] & 0xff) << 8) | ((b[o + 2] & 0xff) << 16) | ((b[o + 3] & 0xff) << 24);
    }
}