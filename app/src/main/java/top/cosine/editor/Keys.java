package top.cosine.editor;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;

/** 签名密钥管理：默认签名 + 用户自建签名，全部存放在手机 Cosine/keys 目录。 */
public final class Keys {

    public static final String DEFAULT_NAME = "cosine-default";
    public static final char[] PASSWORD = "cosine2024".toCharArray();

    private Keys() {
    }

    public static File dir(Context c) {
        File d = Store.activeKeysDir(c);
        Store.ensure(d);
        return d;
    }

    /** 默认签名：第一次用到时在这台手机上现场生成，证书只存在本机，不再随安装包分发。 */
    public static File defaultKey(Context c) {
        File f = new File(dir(c), DEFAULT_NAME + ".p12");
        if (f.exists() && f.length() > 0) return f;
        try {
            return create(c, DEFAULT_NAME);
        } catch (Exception e) {
            return null;
        }
    }

    public static File create(Context c, String name) throws Exception {
        String safe = name.trim().replaceAll("[^a-zA-Z0-9_\\-\\u4e00-\\u9fa5]", "_");
        if (safe.isEmpty()) safe = "key" + System.currentTimeMillis();
        File f = new File(dir(c), safe + ".p12");
        if (f.exists()) throw new Exception("同名签名已存在");

        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair kp = kpg.generateKeyPair();

        long now = System.currentTimeMillis();
        java.util.Date from = new java.util.Date(now - 24L * 3600 * 1000);
        java.util.Date to = new java.util.Date(now + 30L * 365 * 24 * 3600 * 1000);

        // 使用内置 DER 生成自签名证书
        X509Certificate cert = SelfSigned.build(safe, kp, from, to);

        KeyStore ks = KeyStore.getInstance("PKCS12");
        ks.load(null, null);
        ks.setKeyEntry(safe, kp.getPrivate(), PASSWORD, new Certificate[]{cert});
        FileOutputStream out = new FileOutputStream(f);
        try {
            ks.store(out, PASSWORD);
        } finally {
            out.close();
        }
        return f;
    }

    public static List<String> list(Context c) {
        List<String> names = new ArrayList<>();
        File[] fs = dir(c).listFiles();
        if (fs == null) return names;
        for (File f : fs) {
            String n = f.getName();
            if (n.endsWith(".p12")) names.add(n.substring(0, n.length() - 4));
        }
        java.util.Collections.sort(names);
        return names;
    }

    public static KeyStore load(File f) throws Exception {
        KeyStore ks = KeyStore.getInstance("PKCS12");
        FileInputStream in = new FileInputStream(f);
        try {
            ks.load(in, PASSWORD);
        } finally {
            in.close();
        }
        return ks;
    }

    public static String aliasOf(File f) {
        String n = f.getName();
        return n.endsWith(".p12") ? n.substring(0, n.length() - 4) : n;
    }

    public static PrivateKey privateKey(File f) throws Exception {
        KeyStore ks = load(f);
        return (PrivateKey) ks.getKey(aliasOf(f), PASSWORD);
    }

    public static X509Certificate certificate(File f) throws Exception {
        KeyStore ks = load(f);
        return (X509Certificate) ks.getCertificate(aliasOf(f));
    }
}
