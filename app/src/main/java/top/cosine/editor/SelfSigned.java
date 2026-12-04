package top.cosine.editor;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** 生成自签名 X.509 v3 证书（纯 DER 构造，不依赖第三方库）。 */
final class SelfSigned {

    private SelfSigned() {
    }

    static X509Certificate build(String cn, KeyPair kp, Date from, Date to) throws Exception {
        byte[] algorithm = seq(oid("1.2.840.113549.1.1.11"), nul());

        byte[] name = seq(set(seq(oid("2.5.4.3"), utf8(cn))));

        byte[] validity = seq(utc(from), utc(to));

        byte[] serial = integer(new BigInteger(63, new SecureRandom()).add(BigInteger.ONE));

        byte[] version = tlv(0xA0, integer(BigInteger.valueOf(2)));

        byte[] spki = kp.getPublic().getEncoded();

        byte[] tbs = seq(version, serial, algorithm, name, validity, name, spki);

        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(kp.getPrivate());
        signer.update(tbs);
        byte[] signature = signer.sign();

        byte[] bitString = tlv(0x03, concat(new byte[]{0x00}, signature));

        byte[] cert = seq(tbs, algorithm, bitString);

        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        return (X509Certificate) cf.generateCertificate(new ByteArrayInputStream(cert));
    }

    // ------------- DER -------------

    private static byte[] seq(byte[]... parts) {
        return tlv(0x30, concat(parts));
    }

    private static byte[] set(byte[]... parts) {
        return tlv(0x31, concat(parts));
    }

    private static byte[] nul() {
        return new byte[]{0x05, 0x00};
    }

    private static byte[] integer(BigInteger v) {
        byte[] b = v.toByteArray();
        return tlv(0x02, b);
    }

    private static byte[] utf8(String s) throws Exception {
        return tlv(0x0C, s.getBytes("UTF-8"));
    }

    private static byte[] utc(Date d) throws Exception {
        SimpleDateFormat f = new SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return tlv(0x17, f.format(d).getBytes("US-ASCII"));
    }

    private static byte[] oid(String dotted) {
        String[] parts = dotted.split("\\.");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(Integer.parseInt(parts[0]) * 40 + Integer.parseInt(parts[1]));
        for (int i = 2; i < parts.length; i++) {
            long v = Long.parseLong(parts[i]);
            byte[] tmp = new byte[8];
            int n = 0;
            do {
                tmp[n++] = (byte) (v & 0x7F);
                v >>= 7;
            } while (v > 0);
            for (int j = n - 1; j >= 0; j--) {
                out.write(tmp[j] | (j == 0 ? 0 : 0x80));
            }
        }
        return tlv(0x06, out.toByteArray());
    }

    private static byte[] tlv(int tag, byte[] content) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(tag);
        int len = content.length;
        if (len < 0x80) {
            out.write(len);
        } else if (len < 0x100) {
            out.write(0x81);
            out.write(len);
        } else if (len < 0x10000) {
            out.write(0x82);
            out.write(len >> 8);
            out.write(len & 0xFF);
        } else {
            out.write(0x83);
            out.write(len >> 16);
            out.write((len >> 8) & 0xFF);
            out.write(len & 0xFF);
        }
        out.write(content, 0, len);
        return out.toByteArray();
    }

    private static byte[] concat(byte[]... arrays) {
        int total = 0;
        for (byte[] a : arrays) total += a.length;
        byte[] out = new byte[total];
        int p = 0;
        for (byte[] a : arrays) {
            System.arraycopy(a, 0, out, p, a.length);
            p += a.length;
        }
        return out;
    }
}
