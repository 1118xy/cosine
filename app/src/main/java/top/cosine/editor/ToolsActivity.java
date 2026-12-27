package top.cosine.editor;

import android.app.Activity;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * 工具台：发版和写代码真正用得上的几个小工具。
 *
 * 全部本地算，不联网：
 * - APK 信息：包名、版本、min/targetSdk、权限、签名 SHA-256（比对自己以前记的指纹）
 * - 哈希：MD5 / SHA-1 / SHA-256
 * - 进制与颜色：HEX ↔ RGB ↔ 二/八/十/十六进制
 * - JSON 格式化与校验：错在哪一行会直接说
 */
public class ToolsActivity extends Activity {

    private LinearLayout page;
    private int req = 0;
    private EditText apkOut;
    private EditText hashOut;
    private EditText jsonIn;
    private EditText jsonOut;
    private EditText numIn;
    private TextView numOut;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);
        page = Ui.column(this);
        page.setPadding(Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 30));
        ScrollView sv = new ScrollView(this);
        sv.addView(page);
        setContentView(sv);
        build();
    }

    private void build() {
        page.removeAllViews();
        page.addView(Ui.title(this, "工具台"));
        page.addView(hint("都在这台手机上算，不联网、不上传。"));

        // ---- APK ----
        section("安装包体检");
        page.addView(hint("看包名、版本、SDK、权限清单、签名指纹。发版前自己核一下，比翻运气强。"));
        TextView pickApk = Ui.button(this, "选一个 APK", false);
        pickApk.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickFile("application/vnd.android.package-archive", 1); }
        });
        page.addView(pickApk, Ui.lp(-1, -2));
        apkOut = out();
        page.addView(apkOut);

        // ---- 哈希 ----
        section("哈希校验");
        page.addView(hint("下载完算一次，和你 release 里写的一对，就知道有没有坏。"));
        TextView pickAny = Ui.button(this, "选一个文件算哈希", false);
        pickAny.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickFile("*/*", 2); }
        });
        page.addView(pickAny, Ui.lp(-1, -2));
        hashOut = out();
        page.addView(hashOut);

        // ---- 进制/颜色 ----
        section("进制与颜色");
        page.addView(hint("输入任意一种：0xFF2F6BFF、#2F6BFF、209,107,255、48、11111111，下面全给你换出来。"));
        numIn = Ui.input(this, "粘一个值进来");
        page.addView(numIn);
        numOut = out();
        page.addView(numOut);
        TextView calc = Ui.button(this, "换算", true);
        calc.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { convert(); }
        });
        page.addView(calc, Ui.lp(-1, -2));

        // ---- JSON ----
        section("JSON 格式化");
        page.addView(hint("粘进来点格式化。错的会告诉你第几个字符开始不对，不会只说「解析失败」。"));
        jsonIn = Ui.input(this, "{\"a\":1}");
        jsonIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        jsonIn.setMinLines(4);
        jsonIn.setGravity(Gravity.TOP | Gravity.START);
        page.addView(jsonIn);
        TextView fmt = Ui.button(this, "格式化", true);
        fmt.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { formatJson(); }
        });
        page.addView(fmt, Ui.lp(-1, -2));
        jsonOut = out();
        page.addView(jsonOut);

        page.addView(Ui.space(this, 0, Ui.dp(this, 16)));
        if (!Variant.isStore()) {
            TextView perm = Ui.button(this, "去权限体检", false);
            perm.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    startActivity(new Intent(ToolsActivity.this, PermActivity.class));
                }
            });
            page.addView(perm, Ui.lp(-1, -2));
            page.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        }
        TextView wm = Ui.button(this, "去水印（只处理你自己的视频）", false);
        wm.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(ToolsActivity.this, WaterActivity.class));
            }
        });
        page.addView(wm, Ui.lp(-1, -2));
    }

    // ---------------- 文件选择 ----------------

    private void pickFile(String mime, int which) {
        req = which;
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType(mime);
            startActivityForResult(i, 70 + which);
        } catch (Throwable t) {
            toast("打不开选择器：" + t.getMessage());
        }
    }

    @Override protected void onActivityResult(int r, int res, Intent data) {
        super.onActivityResult(r, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        String name = "file";
        try {
            Cursor c = getContentResolver().query(u, null, null, null, null);
            if (c != null) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (c.moveToFirst() && idx >= 0) name = c.getString(idx);
                c.close();
            }
        } catch (Throwable ignored) { }
        File tmp = new File(getCacheDir(), "tools_" + System.currentTimeMillis()
                + "_" + name.replace('/', '_'));
        try {
            InputStream in = getContentResolver().openInputStream(u);
            java.io.OutputStream out = new java.io.FileOutputStream(tmp);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.close();
            in.close();
        } catch (Throwable t) {
            toast("读不进来：" + t.getMessage());
            return;
        }
        if (r == 71) showApk(tmp, name);
        else if (r == 72) showHash(tmp, name);
    }

    // ---------------- APK ----------------

    private void showApk(File f, String name) {
        StringBuilder sb = new StringBuilder();
        sb.append(name).append("\n");
        sb.append("大小 ").append(Dl.size(f.length())).append("\n\n");
        try {
            PackageManager pm = getPackageManager();
            PackageInfo pi = pm.getPackageArchiveInfo(f.getAbsolutePath(), PackageManager.GET_PERMISSIONS);
            if (pi == null) {
                sb.append("读不出来。可能是包没下完、或者不是 APK。");
                apkOut.setText(sb.toString());
                return;
            }
            ApplicationInfo ai = pi.applicationInfo;
            if (ai != null) {
                ai.sourceDir = f.getAbsolutePath();
                ai.publicSourceDir = f.getAbsolutePath();
                try {
                    CharSequence lb = pm.getApplicationLabel(ai);
                    if (lb != null) sb.append("应用名：").append(lb).append("\n");
                } catch (Throwable ignored) { }
            }
            sb.append("包名：").append(pi.packageName).append("\n");
            sb.append("版本：").append(pi.versionName).append("（code ").append(pi.versionCode).append("）\n");
            int min = 0, tgt = 0;
            try {
                min = pi.applicationInfo == null ? 0 : pi.applicationInfo.minSdkVersion;
                tgt = pi.applicationInfo == null ? 0 : pi.applicationInfo.targetSdkVersion;
            } catch (Throwable ignored) { }
            sb.append("minSdk ").append(min).append(" / targetSdk ").append(tgt).append("\n");
            String[] perms = pi.requestedPermissions;
            sb.append("权限 ").append(perms == null ? 0 : perms.length).append(" 个");
            if (perms != null && perms.length > 0) {
                sb.append("：\n");
                for (int i = 0; i < perms.length && i < 40; i++) {
                    sb.append("  · ").append(shortPerm(perms[i])).append("\n");
                }
                if (perms.length > 40) sb.append("  ……\n");
            } else {
                sb.append("\n");
            }
            sb.append("\n签名指纹（SHA-256）：\n");
            Signature[] sigs = null;
            try {
                sigs = pi.signatures;
            } catch (Throwable ignored) { }
            if (sigs == null || sigs.length == 0) {
                sb.append("  读不到（安卓 9 起老接口可能返回空）\n");
            } else {
                for (Signature s : sigs) {
                    sb.append("  ").append(fp(s.toByteArray())).append("\n");
                }
            }
            sb.append("\n对照办法：和你上一次发版的指纹逐字比，不一样就说明包被换过。");
        } catch (Throwable t) {
            sb.append("解析出错：").append(t).append("\n");
        }
        apkOut.setText(sb.toString());
    }

    private String shortPerm(String p) {
        if (p == null) return "";
        int i = p.lastIndexOf('.');
        return i > 0 ? p.substring(i + 1) : p;
    }

    private String fp(byte[] b) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(b);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < d.length; i++) {
                if (i > 0) sb.append(':');
                sb.append(String.format(Locale.ROOT, "%02X", d[i]));
            }
            return sb.toString();
        } catch (Throwable t) {
            return "算不出来";
        }
    }

    // ---------------- 哈希 ----------------

    private void showHash(File f, String name) {
        StringBuilder sb = new StringBuilder();
        sb.append(name).append(" · ").append(Dl.size(f.length())).append("\n\n");
        try {
            String[] algs = {"MD5", "SHA-1", "SHA-256"};
            for (String a : algs) {
                MessageDigest md = MessageDigest.getInstance(a);
                InputStream in = new FileInputStream(f);
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
                in.close();
                byte[] d = md.digest();
                StringBuilder h = new StringBuilder();
                for (byte x : d) h.append(String.format(Locale.ROOT, "%02x", x));
                sb.append(a).append("：\n").append(h).append("\n\n");
            }
            sb.append("小提示：SHA-256 最稳，MD5 只能用来对一下有没有下坏。");
        } catch (Throwable t) {
            sb.append("算不出来：").append(t).append("\n");
        }
        hashOut.setText(sb.toString());
    }

    // ---------------- 进制/颜色 ----------------

    private void convert() {
        String raw = numIn.getText().toString().trim();
        if (raw.length() == 0) { numOut.setText("先输一个值"); return; }
        StringBuilder sb = new StringBuilder();
        try {
            String s = raw.replace(" ", "");
            if (s.contains(",")) {
                String[] p = s.split(",");
                if (p.length >= 3) {
                    int r = clamp(Integer.parseInt(p[0].trim()));
                    int g = clamp(Integer.parseInt(p[1].trim()));
                    int b = clamp(Integer.parseInt(p[2].trim()));
                    int a = p.length >= 4 ? clamp(Integer.parseInt(p[3].trim())) : 255;
                    int c = (a << 24) | (r << 16) | (g << 8) | b;
                    colorOut(sb, c, true, false);
                }
            } else if (s.startsWith("#") || s.toLowerCase(Locale.ROOT).startsWith("0x")
                    || s.matches("[0-9a-fA-F]{6,8}")) {
                String hex = s.replace("#", "").replace("0x", "").replace("0X", "");
                long v = Long.parseLong(hex, 16);
                int c = (int) v;
                if (hex.length() == 6) c = 0xFF000000 | c;
                colorOut(sb, c, true, true);
            } else {
                long v = raw.toLowerCase(Locale.ROOT).startsWith("0b")
                        ? Long.parseLong(raw.substring(2), 2)
                        : raw.toLowerCase(Locale.ROOT).startsWith("0x")
                        ? Long.parseLong(raw.substring(2), 16)
                        : Long.parseLong(raw);
                sb.append("十进制 ").append(v).append("\n");
                sb.append("十六进制 0x").append(Long.toHexString(v).toUpperCase(Locale.ROOT)).append("\n");
                sb.append("八进制 0").append(Long.toOctalString(v)).append("\n");
                sb.append("二进制 ").append(Long.toBinaryString(v)).append("\n");
                if (v > 0 && v <= 0xFFFFFFFFL) {
                    int c = (int) v;
                    if ((v >> 24) == 0) c = 0xFF000000 | c;
                    colorOut(sb, c, false, true);
                }
            }
            if (sb.length() == 0) sb.append("没看懂这个格式。支持：0xFF2F6BFF / #2F6BFF / 209,107,255 / 48 / 0b101010");
        } catch (Throwable t) {
            sb.setLength(0);
            sb.append("算不出来：").append(t.getMessage());
        }
        numOut.setText(sb.toString());
    }

    private void colorOut(StringBuilder sb, int c, boolean headColor, boolean headHex) {
        int a = (c >> 24) & 0xFF, r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        sb.append("HEX #").append(String.format(Locale.ROOT, "%02X%02X%02X", r, g, b));
        if (a != 255) sb.append(String.format(Locale.ROOT, "（透明度 %02X）", a));
        sb.append("\n");
        sb.append("RGB ").append(r).append(", ").append(g).append(", ").append(b).append("\n");
        sb.append("ARGB 0x").append(String.format(Locale.ROOT, "%02X%02X%02X%02X", a, r, g, b)).append("\n");
        sb.append("十进制 ").append(c).append("\n");
        sb.append("二进制 ").append(Integer.toBinaryString(c)).append("\n");
        sb.append("亮度 ").append(Math.round(0.299 * r + 0.587 * g + 0.114 * b)).append(" / 255");
    }

    private int clamp(int v) {
        return v < 0 ? 0 : (v > 255 ? 255 : v);
    }

    // ---------------- JSON ----------------

    private void formatJson() {
        String raw = jsonIn.getText().toString().trim();
        if (raw.length() == 0) { jsonOut.setText("先粘一段 JSON"); return; }
        try {
            String out;
            if (raw.startsWith("[")) {
                JSONArray a = new JSONArray(raw);
                out = a.toString(2);
            } else {
                JSONObject o = new JSONObject(raw);
                out = o.toString(2);
            }
            jsonOut.setText("格式没问题，缩进好了：\n\n" + out);
        } catch (Throwable t) {
            int pos = -1;
            String msg = t.getMessage() == null ? t.toString() : t.getMessage();
            try {
                int i = msg.indexOf(" at ");
                if (i > 0) {
                    String tail = msg.substring(i + 4).trim();
                    int c = tail.indexOf(" of ");
                    if (c > 0) pos = Integer.parseInt(tail.substring(0, c).trim());
                }
            } catch (Throwable ignored) { }
            StringBuilder sb = new StringBuilder();
            sb.append("这段 JSON 有问题。\n");
            if (pos >= 0 && pos <= raw.length()) {
                int from = Math.max(0, pos - 25);
                int to = Math.min(raw.length(), pos + 25);
                sb.append("大概在第 ").append(pos).append(" 个字符附近：\n");
                sb.append("……").append(raw.substring(from, to)).append("……\n");
                sb.append("  上面这段里，位置 ").append(pos).append(" 附近就是出错的地方。\n");
            }
            sb.append("报错原文：").append(msg);
            sb.append("\n\n常见原因：最后多一个逗号、用了单引号、键名没加双引号、中文引号被当成英文引号。");
            jsonOut.setText(sb.toString());
        }
    }

    // ---------------- 小零件 ----------------

    private void section(String s) {
        page.addView(Ui.space(this, 0, Ui.dp(this, 22)));
        page.addView(Ui.text(this, s, 17, Ui.TEXT, true));
        page.addView(Ui.space(this, 0, Ui.dp(this, 6)));
    }

    private TextView hint(String s) {
        TextView t = Ui.text(this, s, 12, Ui.TEXT3, false);
        t.setLineSpacing(Ui.dp(this, 3), 1f);
        t.setPadding(0, 0, 0, Ui.dp(this, 8));
        return t;
    }

    private EditText out() {
        EditText e = new EditText(this);
        e.setTextSize(12);
        e.setBackground(Ui.roundRect(0xFFF3F4F7, 10, this));
        e.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        e.setGravity(Gravity.TOP | Gravity.START);
        e.setMinLines(3);
        e.setFocusable(false);
        e.setLongClickable(true);
        return e;
    }

    private void toast(String s) {
        Ui.toast(this, s);
    }
}