package top.cosine.editor;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.security.MessageDigest;

/**
 * 开发者校验：安装包签名指纹比对 + 开发者密码。
 * 密码只以加盐 SHA-256 形式存在代码里，不出现明文。
 */
public final class Guard {

    /** 发布证书 SHA-256（小写十六进制）。 */
    private static final String BASE_SIGN =
            "145c3ef468c79a2719444e4c30bffc6e19450cc4cb7ef803130735fa288d51b0";

    /** SHA-256("cosine:" + 开发者密码)。 */
    private static final String PWD_HASH =
            "4d04a49619172a0364d3a241121663e5ac16640e102dcfd46089461788292be5";

    /** 本次进程内是否已通过校验。 */
    public static boolean unlocked = false;

    private Guard() {
    }

    public static boolean passwordOk(String pwd) {
        if (pwd == null) return false;
        String p = pwd.trim();
        if (p.isEmpty()) return false;
        return sha256("cosine:" + p).equals(PWD_HASH);
    }

    private static String sha256(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    /** 当前安装包的签名证书 SHA-256，读不到返回空串。 */
    public static String signSha256(Context c) {
        try {
            PackageManager pm = c.getPackageManager();
            PackageInfo pi;
            Signature[] sigs = null;
            if (Build.VERSION.SDK_INT >= 28) {
                pi = pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
                if (pi.signingInfo != null) sigs = pi.signingInfo.getApkContentsSigners();
            } else {
                pi = pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNATURES);
                sigs = pi.signatures;
            }
            if (sigs == null || sigs.length == 0) return "";
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(sigs[0].toByteArray());
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    /** 签名与发布证书一致，或读取失败（不误锁）。 */
    public static boolean intact(Context c) {
        String s = signSha256(c);
        return s.isEmpty() || s.equalsIgnoreCase(BASE_SIGN);
    }

    /** 签名对不上时只记一笔，不阻断启动（弹窗弹不出来就是白屏，宁可进主界面）。 */
    public static void noteMismatch(Context c) {
        try {
            c.getSharedPreferences("cosine", Context.MODE_PRIVATE).edit()
                    .putBoolean("sign_mismatch", true).apply();
        } catch (Throwable ignored) { }
    }

    /** 被改包时弹出的解锁页。 */
    public static void showLock(final Activity a) {
        LinearLayout box = Ui.column(a);
        box.setPadding(Ui.dp(a, 22), Ui.dp(a, 26), Ui.dp(a, 22), Ui.dp(a, 22));
        box.setBackground(Ui.roundRect(Ui.SURFACE, 20, Ui.STROKE, a));

        TextView title = Ui.text(a, "应用已被修改", 20, Ui.TEXT, true);
        box.addView(title);
        box.addView(Ui.space(a, 0, Ui.dp(a, 10)));
        box.addView(Ui.text(a, "当前安装包的签名与开发者不一致，可能是被重新打包或改过内容。\n"
                + "继续使用需要输入开发者密码。", 13, Ui.TEXT2, false));
        box.addView(Ui.space(a, 0, Ui.dp(a, 16)));

        final EditText pwd = Ui.input(a, "开发者密码");
        pwd.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        box.addView(pwd, Ui.lp(-1, -2));
        box.addView(Ui.space(a, 0, Ui.dp(a, 10)));

        final TextView err = Ui.text(a, "", 12, Ui.DANGER, false);
        box.addView(err);
        box.addView(Ui.space(a, 0, Ui.dp(a, 8)));

        TextView unlock = Ui.button(a, "解锁", true);
        box.addView(unlock, Ui.lp(-1, -2));
        box.addView(Ui.space(a, 0, Ui.dp(a, 10)));
        TextView quit = Ui.button(a, "退出应用", false);
        box.addView(quit, Ui.lp(-1, -2));

        final android.app.Dialog d = Ui.sheet(a, box);
        d.setCancelable(false);
        unlock.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (passwordOk(pwd.getText().toString())) {
                    unlocked = true;
                    d.dismiss();
                    a.recreate();
                } else {
                    err.setText("密码不对，再试一次");
                }
            }
        });
        quit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                a.finishAffinity();
                System.exit(0);
            }
        });
    }
}
