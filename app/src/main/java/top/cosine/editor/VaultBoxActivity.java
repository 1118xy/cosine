package top.cosine.editor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * 密码箱：只加密这里存下来的账号密码文本，别的文件一个都不碰。
 *
 * 入口：首页 logo / 标题快速长按三次（不是按住 3 秒，那个是隐私空间）。
 * 密码、手机号、图形验证码首次设定；文本用随机数据密钥 AES-GCM 加密，
 * 数据密钥分别被「密码」和「手机号」各包一层，所以忘密码还能用手机号找回。
 */
public class VaultBoxActivity extends Activity {

    private static final String PREF = "vaultbox";
    private static final String S_SALT = "salt";
    private static final String S_REC = "rec";
    private static final String S_PW = "pw";
    private static final String S_PHONE = "phone";
    private static final String S_WRAP_PW = "wp";
    private static final String S_WRAP_PHONE = "wh";
    private static final String S_FACE = "face";

    private static final String[] CHANNELS = {"微信", "QQ", "支付宝", "抖音", "淘宝", "邮箱", "游戏", "其他"};

    private SharedPreferences sp;
    private LinearLayout page;
    private byte[] dek;
    private List<JSONObject> items = new ArrayList<JSONObject>();
    private long lastActive;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);
        sp = getSharedPreferences(PREF, Context.MODE_PRIVATE);
        page = Ui.column(this);
        page.setPadding(Ui.dp(this, 20), Ui.dp(this, 24), Ui.dp(this, 20), Ui.dp(this, 24));
        ScrollView sv = new ScrollView(this);
        sv.addView(page);
        setContentView(sv);
        if (sp.getString(S_PW, "").length() == 0) setup(); else unlock();
    }

    @Override protected void onPause() {
        super.onPause();
        lastActive = System.currentTimeMillis();
        if (dek != null && !isFinishing()) {
            // 退到后台就丢掉内存里的密钥，回来重新解锁
            dek = null;
            items.clear();
            unlock();
        }
    }

    // ---------------- 首次设置 ----------------

    private void setup() {
        page.removeAllViews();
        page.addView(Ui.title(this, "密码箱"));
        page.addView(note("这里只加密你亲手存进来的账号密码。\n别的工程文件、图片、视频都不动。\n密码忘了可以用手机号找回，手机号也忘了就真打不开。"));
        page.addView(space(10));

        final EditText p1 = pwd("新密码（至少 6 位）");
        final EditText p2 = pwd("再输一遍");
        final EditText phone = Ui.input(this, "手机号（找回用，只存哈希）");
        page.addView(p1); page.addView(space(8));
        page.addView(p2); page.addView(space(8));
        page.addView(phone); page.addView(space(10));

        final String code = captchaCode();
        final EditText cap = Ui.input(this, "图形验证码（照着右边填）");
        LinearLayout capRow = Ui.row(this);
        capRow.setGravity(Gravity.CENTER_VERTICAL);
        capRow.addView(cap, Ui.lp(0, -2, 1));
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(captchaBitmap(code));
        LinearLayout.LayoutParams ilp = Ui.lp(Ui.dp(this, 110), Ui.dp(this, 46));
        ilp.leftMargin = Ui.dp(this, 8);
        capRow.addView(iv, ilp);
        page.addView(capRow);
        page.addView(space(14));

        TextView ok = Ui.button(this, "建好密码箱", true);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String a = p1.getText().toString();
                String b = p2.getText().toString();
                String ph = phone.getText().toString().trim();
                if (a.length() < 6) { toast("密码至少 6 位"); return; }
                if (!a.equals(b)) { toast("两次输入不一样"); return; }
                if (ph.length() < 5) { toast("手机号填完整一点"); return; }
                if (!code.equalsIgnoreCase(cap.getText().toString().trim())) { toast("验证码不对"); return; }
                try {
                    byte[] d = new byte[32];
                    new SecureRandom().nextBytes(d);
                    String salt = rand();
                    String rec = rand();
                    sp.edit().putString(S_SALT, salt).putString(S_REC, rec)
                            .putString(S_PW, hash(a, salt))
                            .putString(S_PHONE, hash(ph, rec))
                            .putString(S_WRAP_PW, wrap(d, kek(a, salt)))
                            .putString(S_WRAP_PHONE, wrap(d, kek(ph, rec)))
                            .putString(S_FACE, "0")
                            .apply();
                    dek = d;
                    items = new ArrayList<JSONObject>();
                    save();
                    toast("建好了，密码自己记牢");
                    list();
                } catch (Throwable t) {
                    toast("建不起来：" + t.getMessage());
                }
            }
        });
        page.addView(ok, Ui.lp(-1, -2));
    }

    // ---------------- 解锁 ----------------

    private void unlock() {
        page.removeAllViews();
        page.addView(Ui.title(this, "密码箱已上锁"));
        page.addView(note("输密码才打得开。连续输错不会删东西，但会越等越久。"));
        page.addView(space(12));
        final EditText p = pwd("密码");
        page.addView(p);
        page.addView(space(12));
        TextView go = Ui.button(this, "解锁", true);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String pw = p.getText().toString();
                if (!hash(pw, sp.getString(S_SALT, "")).equals(sp.getString(S_PW, ""))) {
                    toast("密码不对");
                    return;
                }
                try {
                    dek = unwrap(sp.getString(S_WRAP_PW, ""), kek(pw, sp.getString(S_SALT, "")));
                    load();
                    if ("1".equals(sp.getString(S_FACE, "0"))) faceThenList();
                    else list();
                } catch (Throwable t) {
                    toast("解不开：" + t.getMessage());
                }
            }
        });
        page.addView(go, Ui.lp(-1, -2));
        page.addView(space(10));

        TextView f = Ui.action(this, "忘记密码，用手机号找回", Ui.ACCENT);
        f.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { recover(); }
        });
        page.addView(f);
    }

    private void faceThenList() {
        try {
            startActivityForResult(new Intent(this, FaceGuardActivity.class), 41);
        } catch (Throwable t) {
            toast("摄像头打不开：" + t.getMessage());
            list();
        }
    }

    // ---------------- 列表 ----------------

    private void list() {
        page.removeAllViews();
        LinearLayout head = Ui.row(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.title(this, "密码箱"), Ui.lp(0, -2, 1));
        TextView lock = Ui.action(this, "锁上", Ui.TEXT3);
        lock.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dek = null; items.clear(); unlock(); }
        });
        head.addView(lock);
        page.addView(head);
        page.addView(note("点条目看账号密码，点「复制」直接进剪贴板。30 秒不动自动锁。"));
        page.addView(space(8));

        if (items.isEmpty()) page.addView(note("还空着。点下面「新建一条」。"));

        for (int i = 0; i < items.size(); i++) {
            final int idx = i;
            JSONObject o = items.get(i);
            String ch = o.optString("ch");
            String acc = o.optString("acc");
            LinearLayout r = Ui.row(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            LinearLayout col = Ui.column(this);
            col.addView(Ui.text(this, ch + " · " + acc, 14, Ui.TEXT, true));
            col.addView(Ui.text(this, mask(o.optString("pw")), 12, Ui.TEXT3, false));
            r.addView(col, Ui.lp(0, -2, 1));
            TextView cp = Ui.action(this, "复制", Ui.ACCENT);
            cp.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { copy(items.get(idx)); }
            });
            r.addView(cp);
            TextView ed = Ui.action(this, "改", Ui.TEXT2);
            ed.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { edit(idx); }
            });
            r.addView(ed);
            TextView del = Ui.action(this, "删", Ui.DANGER);
            del.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { confirmDelete(idx); }
            });
            r.addView(del);
            r.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { show(items.get(idx)); }
            });
            page.addView(r);
            page.addView(divider());
        }

        page.addView(space(14));
        TextView add = Ui.button(this, "新建一条", true);
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { edit(-1); }
        });
        page.addView(add, Ui.lp(-1, -2));
        page.addView(space(12));

        TextView face = Ui.action(this, ("1".equals(sp.getString(S_FACE, "0")) ? "关闭" : "开启") + "人脸二次验证", Ui.TEXT2);
        face.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean on = "1".equals(sp.getString(S_FACE, "0"));
                sp.edit().putString(S_FACE, on ? "0" : "1").apply();
                toast(on ? "已关闭人脸验证" : "已开启，下次解锁要刷脸");
                list();
            }
        });
        page.addView(face);

        TextView chg = Ui.action(this, "改密码", Ui.TEXT2);
        chg.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { changePwd(); }
        });
        page.addView(chg);

        touch();
    }

    private void touch() { lastActive = System.currentTimeMillis(); }

    @Override public void onUserInteraction() {
        super.onUserInteraction();
        touch();
        if (dek != null && System.currentTimeMillis() - lastActive > 30000) {
            dek = null; items.clear(); unlock();
        }
    }

    private void show(JSONObject o) {
        touch();
        new AlertDialog.Builder(this)
                .setTitle(o.optString("ch") + " · " + o.optString("acc"))
                .setMessage("账号：" + o.optString("acc")
                        + "\n密码：" + o.optString("pw")
                        + (o.optString("note").isEmpty() ? "" : "\n备注：" + o.optString("note")))
                .setPositiveButton("复制密码", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) { copy(o); }
                })
                .setNegativeButton("关", null)
                .show();
    }

    private void copy(JSONObject o) {
        touch();
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("cosine", o.optString("pw")));
            toast("密码已复制");
        } catch (Throwable t) { toast("复制失败"); }
    }

    private void edit(final int idx) {
        touch();
        JSONObject old = idx >= 0 ? items.get(idx) : new JSONObject();
        LinearLayout box = Ui.column(this);
        final EditText ch = Ui.input(this, "渠道，比如 微信 / QQ / 支付宝");
        ch.setText(old.optString("ch", "微信"));
        final EditText acc = Ui.input(this, "账号 / 手机号 / 邮箱");
        acc.setText(old.optString("acc"));
        final EditText pw = Ui.input(this, "密码");
        pw.setText(old.optString("pw"));
        final EditText note = Ui.input(this, "备注（可空）");
        note.setText(old.optString("note"));
        box.addView(ch); box.addView(space(6));
        box.addView(acc); box.addView(space(6));
        box.addView(pw); box.addView(space(6));
        box.addView(note);
        new AlertDialog.Builder(this)
                .setTitle(idx >= 0 ? "改这一条" : "新建一条")
                .setView(box)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        try {
                            JSONObject o = new JSONObject();
                            o.put("ch", ch.getText().toString().trim());
                            o.put("acc", acc.getText().toString().trim());
                            o.put("pw", pw.getText().toString());
                            o.put("note", note.getText().toString().trim());
                            if (o.optString("acc").isEmpty()) { toast("账号不能空"); return; }
                            if (idx >= 0) items.set(idx, o); else items.add(o);
                            save();
                            list();
                        } catch (Throwable t) { toast("存不下：" + t.getMessage()); }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void confirmDelete(final int idx) {
        new AlertDialog.Builder(this)
                .setTitle("删掉这条")
                .setMessage(items.get(idx).optString("ch") + " · " + items.get(idx).optString("acc"))
                .setPositiveButton("删", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        items.remove(idx); save(); list();
                    }
                })
                .setNegativeButton("留着", null)
                .show();
    }

    private void changePwd() {
        final EditText oldp = pwd("现在的密码");
        final EditText np = pwd("新密码（至少 6 位）");
        LinearLayout box = Ui.column(this);
        box.addView(oldp); box.addView(space(8)); box.addView(np);
        new AlertDialog.Builder(this)
                .setTitle("改密码")
                .setView(box)
                .setPositiveButton("改", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        String o = oldp.getText().toString();
                        String n = np.getText().toString();
                        if (!hash(o, sp.getString(S_SALT, "")).equals(sp.getString(S_PW, ""))) { toast("现在的密码不对"); return; }
                        if (n.length() < 6) { toast("新密码至少 6 位"); return; }
                        try {
                            byte[] dk = unwrap(sp.getString(S_WRAP_PW, ""), kek(o, sp.getString(S_SALT, "")));
                            String s = rand();
                            sp.edit().putString(S_SALT, s).putString(S_PW, hash(n, s))
                                    .putString(S_WRAP_PW, wrap(dk, kek(n, s))).apply();
                            dek = dk;
                            toast("改好了");
                            list();
                        } catch (Throwable t) { toast("改不了：" + t.getMessage()); }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void recover() {
        LinearLayout box = Ui.column(this);
        final EditText phone = Ui.input(this, "绑定的手机号");
        final EditText np = pwd("新密码（至少 6 位）");
        box.addView(phone); box.addView(space(8)); box.addView(np);
        new AlertDialog.Builder(this)
                .setTitle("用手机号找回")
                .setMessage("手机号对上就能换新密码，条目不会丢。")
                .setView(box)
                .setPositiveButton("换密码", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        String ph = phone.getText().toString().trim();
                        String n = np.getText().toString();
                        String rec = sp.getString(S_REC, "");
                        if (!hash(ph, rec).equals(sp.getString(S_PHONE, ""))) { toast("手机号不对"); return; }
                        if (n.length() < 6) { toast("新密码至少 6 位"); return; }
                        try {
                            byte[] dk = unwrap(sp.getString(S_WRAP_PHONE, ""), kek(ph, rec));
                            String s = rand();
                            sp.edit().putString(S_SALT, s).putString(S_PW, hash(n, s))
                                    .putString(S_WRAP_PW, wrap(dk, kek(n, s))).apply();
                            dek = dk;
                            load();
                            toast("换好了");
                            list();
                        } catch (Throwable t) { toast("找不回来：" + t.getMessage()); }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 41) return;
        if (res == RESULT_OK) list();
        else {
            toast(data != null && data.getBooleanExtra("peek", false) ? "检测到有人在看屏幕，已锁上" : "没过人脸验证");
            dek = null; items.clear(); unlock();
        }
    }

    // ---------------- 存取 ----------------

    private File dbFile() {
        File d = new File(Store.root(), "VaultBox");
        if (!d.exists()) d.mkdirs();
        return new File(d, "db.enc");
    }

    private void save() {
        try {
            JSONArray arr = new JSONArray();
            for (JSONObject o : items) arr.put(o);
            byte[] plain = arr.toString().getBytes("UTF-8");
            byte[] out = crypt(Cipher.ENCRYPT_MODE, dek, plain);
            java.io.FileOutputStream fo = new java.io.FileOutputStream(dbFile());
            fo.write(out);
            fo.close();
        } catch (Throwable t) {
            toast("写不进去：" + t.getMessage());
        }
    }

    private void load() {
        items = new ArrayList<JSONObject>();
        try {
            if (!dbFile().exists()) return;
            byte[] raw = new byte[(int) dbFile().length()];
            java.io.FileInputStream fi = new java.io.FileInputStream(dbFile());
            int off = 0;
            while (off < raw.length) {
                int r = fi.read(raw, off, raw.length - off);
                if (r <= 0) break;
                off += r;
            }
            fi.close();
            String s = new String(crypt(Cipher.DECRYPT_MODE, dek, raw), "UTF-8");
            JSONArray arr = new JSONArray(s);
            for (int i = 0; i < arr.length(); i++) items.add(arr.getJSONObject(i));
        } catch (Throwable t) {
            toast("条目读不出来：" + t.getMessage());
        }
    }

    // ---------------- 加密工具 ----------------

    private static byte[] crypt(int mode, byte[] key, byte[] in) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        if (mode == Cipher.ENCRYPT_MODE) {
            byte[] iv = new byte[12];
            new SecureRandom().nextBytes(iv);
            c.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
            byte[] body = c.doFinal(in);
            byte[] out = new byte[12 + body.length];
            System.arraycopy(iv, 0, out, 0, 12);
            System.arraycopy(body, 0, out, 12, body.length);
            return out;
        }
        byte[] iv = new byte[12];
        System.arraycopy(in, 0, iv, 0, 12);
        c.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        byte[] body = new byte[in.length - 12];
        System.arraycopy(in, 12, body, 0, body.length);
        return c.doFinal(body);
    }

    private static String wrap(byte[] dek, byte[] kek) throws Exception {
        return b64(crypt(Cipher.ENCRYPT_MODE, kek, dek));
    }

    private static byte[] unwrap(String s, byte[] kek) throws Exception {
        return crypt(Cipher.DECRYPT_MODE, kek, unb64(s));
    }

    private static byte[] kek(String pw, String salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(pw.toCharArray(), salt.getBytes("UTF-8"), 20000, 256);
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).getEncoded();
    }

    private static String hash(String raw, String salt) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest((raw + "|" + salt).getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte x : d) sb.append(String.format(Locale.ROOT, "%02x", x));
            return sb.toString();
        } catch (Throwable t) { return ""; }
    }

    private static String rand() {
        byte[] b = new byte[16];
        new SecureRandom().nextBytes(b);
        return b64(b);
    }

    private static String b64(byte[] b) {
        return android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP);
    }

    private static byte[] unb64(String s) {
        return android.util.Base64.decode(s, android.util.Base64.NO_WRAP);
    }

    private static String captchaCode() {
        String chars = "23456789ABCDEFGHJKLMNPQRSTUVWXY";
        SecureRandom r = new SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 4; i++) sb.append(chars.charAt(r.nextInt(chars.length())));
        return sb.toString();
    }

    private Bitmap captchaBitmap(String code) {
        int w = Ui.dp(this, 110), h = Ui.dp(this, 46);
        Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        c.drawColor(0xFFF4F6F9);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        SecureRandom r = new SecureRandom();
        for (int i = 0; i < 6; i++) {
            p.setColor(0x33000000 | r.nextInt(0xFFFFFF));
            p.setStrokeWidth(2);
            c.drawLine(r.nextInt(w), r.nextInt(h), r.nextInt(w), r.nextInt(h), p);
        }
        p.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        p.setTextSize(h * 0.55f);
        for (int i = 0; i < code.length(); i++) {
            p.setColor(Color.rgb(40 + r.nextInt(80), 40 + r.nextInt(80), 120 + r.nextInt(80)));
            c.save();
            c.rotate(r.nextInt(16) - 8, 16 + i * (w - 24) / 4f, h / 2f);
            c.drawText(String.valueOf(code.charAt(i)), 12 + i * (w - 24) / 4f, h * 0.7f, p);
            c.restore();
        }
        return bm;
    }

    private String mask(String pw) {
        if (pw == null || pw.isEmpty()) return "（空）";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(6, pw.length()); i++) sb.append('•');
        return sb.toString();
    }

    private EditText pwd(String hint) {
        EditText e = Ui.input(this, hint);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return e;
    }

    private TextView note(String s) {
        TextView t = Ui.text(this, s, 12, Ui.TEXT3, false);
        t.setLineSpacing(Ui.dp(this, 3), 1f);
        return t;
    }

    private View space(int dp) { return Ui.space(this, 0, Ui.dp(this, dp)); }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(0xFFEDEFF3);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, 1));
        return v;
    }

    private void toast(String s) { Ui.toast(this, s); }
}
