package top.cosine.editor;

import com.android.apksig.ApkSigner;

import java.io.File;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.Collections;

/** apksig 封装，单独成类便于按需加载。 */
public final class ApkSignerWrapper {

    private ApkSignerWrapper() {
    }

    public static void sign(File in, File out, String alias, PrivateKey key, X509Certificate cert)
            throws Exception {
        sign(in, out, alias, key, cert, false, true, true);
    }

    /** 指定签名方案，便于打包时逐级降级重试。 */
    public static void sign(File in, File out, String alias, PrivateKey key, X509Certificate cert,
                            boolean v1, boolean v2, boolean v3) throws Exception {
        ApkSigner.SignerConfig config = new ApkSigner.SignerConfig.Builder(
                alias, key, Collections.singletonList(cert)).build();

        ApkSigner signer = new ApkSigner.Builder(Collections.singletonList(config))
                .setInputApk(in)
                .setOutputApk(out)
                .setV1SigningEnabled(v1)
                .setV2SigningEnabled(v2)
                .setV3SigningEnabled(v3)
                .setMinSdkVersion(v1 ? 21 : 24)
                .build();
        signer.sign();
    }
}
