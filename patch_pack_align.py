p = "app/src/main/java/top/cosine/editor/Pack.java"
s = open(p).read()

# 1) 注入 CountingOutputStream 与统一写入方法
old = '''    private static void putEntry(ZipOutputStream zos, String name, byte[] data, boolean store) throws Exception {
        ZipEntry e = new ZipEntry(name);
        if (store) {
            CRC32 crc = new CRC32();
            crc.update(data);
            e.setMethod(ZipEntry.STORED);
            e.setSize(data.length);
            e.setCrc(crc.getValue());
        } else {
            e.setMethod(ZipEntry.DEFLATED);
        }
        zos.putNextEntry(e);
        zos.write(data);
        zos.closeEntry();
    }'''
new = '''    /** 计数流：用于在写入时算准 ZIP 本地头的偏移，做 4 字节对齐。 */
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
    }'''
assert old in s
s = s.replace(old, new)

# 2) apk() 内改用计数流
old2 = '''        ZipFile zf = new ZipFile(template);
        ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(unsigned));'''
new2 = '''        ZipFile zf = new ZipFile(template);
        CountingOutputStream cos = new CountingOutputStream(new FileOutputStream(unsigned));
        ZipOutputStream zos = new ZipOutputStream(cos);'''
assert old2 in s
s = s.replace(old2, new2)

s = s.replace('putEntry(zos, name, bytes, false);', 'putEntry(zos, cos, name, bytes);')
s = s.replace('putEntry(zos, "assets/www/index.html", index, false);',
              'putEntry(zos, cos, "assets/www/index.html", index);')
s = s.replace('putEntry(zos, "assets/www/" + relLib, libBytes, false);',
              'putEntry(zos, cos, "assets/www/" + relLib, libBytes);')
s = s.replace('putEntry(zos, "assets/www/" + rel, readAll(new FileInputStream(f)), false);',
              'putEntry(zos, cos, "assets/www/" + rel, readAll(new FileInputStream(f)));')
open(p, "w").write(s)
print("putEntry refs:", s.count("putEntry(zos,"), "| cos refs:", s.count("cos.count()"))
