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

    /**
     * 老机型（安卓 5/6）上不一定带 PKCS12 提供者，按顺序试 PKCS12 → BKS → JKS，
     * 用哪种就把类型写进同名 .type 副文件，下次照着读，避免换个库类型打不开。
     */
    private static final String[] TYPES = {"PKCS12", "BKS", "JKS"};

    private static File typeFile(File f) {
        return new File(f.getParentFile(), f.getName() + ".type");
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

        Exception last = null;
        String used = null;
        for (String t : TYPES) {
            FileOutputStream out = null;
            try {
                KeyStore ks = KeyStore.getInstance(t);
                ks.load(null, null);
                ks.setKeyEntry(safe, kp.getPrivate(), PASSWORD, new Certificate[]{cert});
                out = new FileOutputStream(f);
                ks.store(out, PASSWORD);
                used = t;
                break;
            } catch (Exception e) {
                last = e;
            } finally {
                try { if (out != null) out.close(); } catch (Exception ignored) { }
            }
        }
        if (used == null) {
            throw last != null ? last : new Exception("这台手机没有可用的密钥库类型");
        }
        Store.writeText(typeFile(f), used);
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
        String type = null;
        File tf = typeFile(f);
        if (tf.exists()) {
            try { type = Store.readText(tf).trim(); } catch (Throwable ignored) { }
        }
        List<String> tryTypes = new ArrayList<>();
        if (type != null && !type.isEmpty()) tryTypes.add(type);
        for (String t : TYPES) if (!tryTypes.contains(t)) tryTypes.add(t);

        Exception last = null;
        for (String t : tryTypes) {
            FileInputStream in = null;
            try {
                KeyStore ks = KeyStore.getInstance(t);
                in = new FileInputStream(f);
                ks.load(in, PASSWORD);
                return ks;
            } catch (Exception e) {
                last = e;
            } finally {
                try { if (in != null) in.close(); } catch (Exception ignored) { }
            }
        }
        throw last != null ? last : new Exception("签名文件读不出来");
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
