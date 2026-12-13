package top.cosine.editor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 隐私空间 + 隐形盒子。
 *
 * 两个入口共用一个密码：首页标题长按三秒（隐形盒子）、更多 → 隐私空间。
 * 密码和密保答案只存加盐 SHA-256，不存明文；本机没有服务器参与。
 *
 * 说明白的边界：这是本地密码，不是加密保险箱。文件本身没有加密，
 * 别人要是能直接读这个目录（root 或电脑上扒数据），还是看得到。
 * 想要真加密得用密码派生密钥，代价是密码+密保都丢了就彻底打不开。
 */
public class VaultActivity extends Activity {

    private static final String PREF = "vault";
    private static final String P = "p";
    private static final String S = "s";
    private static final String Q = "q";
    private static final String A = "a";

    private SharedPreferences sp;
    private LinearLayout page;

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
        if (sp.getString(P, "").length() == 0) setup();
        else unlock();
    }

    // ---------------- 首次设置 ----------------

    private void setup() {
        page.removeAllViews();
        page.addView(Ui.title(this, "建一个隐私空间"));
        page.addView(note("先设一个密码，再设一个只有你知道答案的问题。\n忘了密码就拿答案重置——但答案也忘了，这里的东西就再也打不开了。"));
        page.addView(space(10));

        final EditText p1 = pwd("设密码（至少 4 位）");
        final EditText p2 = pwd("再输一遍");
        final EditText q = Ui.input(this, "密保问题，比如：我第一次写程序是几岁？");
        final EditText ans = Ui.input(this, "答案（不区分大小写）");
        page.addView(p1); page.addView(space(8));
        page.addView(p2); page.addView(space(8));
        page.addView(q); page.addView(space(8));
        page.addView(ans); page.addView(space(16));

        TextView ok = Ui.button(this, "建好了", true);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String a1 = p1.getText().toString();
                String a2 = p2.getText().toString();
                String qq = q.getText().toString().trim();
                String aa = ans.getText().toString().trim();
                if (a1.length() < 4) { toast("密码至少 4 位"); return; }
                if (!a1.equals(a2)) { toast("两次输入不一样"); return; }
                if (qq.length() == 0 || aa.length() == 0) { toast("密保问题和答案都要填"); return; }
                // 关键：盐必须先定下来再算哈希。以前是先写 sp 再 hash，
                // 而 hash() 从 sp 读盐，那时盐还没落盘，等于用空盐算了一遍，
                // 结果密码设完就再也对不上。这里改成显式传盐。
                String saltNow = salt();
                sp.edit().putString(S, saltNow)
                        .putString(Q, qq)
                        .putString(A, hashWith(aa, saltNow))
                        .putString(P, hashWith(a1, saltNow))
                        .apply();
                getVault().mkdirs();
                toast("建好了，密码自己记牢");
                list();
            }
        });
        page.addView(ok, Ui.lp(-1, -2));
        page.addView(space(10));
        TextView back = Ui.action(this, "不建了", Ui.TEXT3);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        page.addView(back);
    }

    // ---------------- 解锁 ----------------

    private void unlock() {
        page.removeAllViews();
        page.addView(Ui.title(this, "隐私空间"));
        page.addView(note("输入密码进去。密码不对就是不对，没有后门。"));
        page.addView(space(12));

        final EditText p = pwd("密码");
        page.addView(p);
        page.addView(space(14));
        TextView go = Ui.button(this, "打开", true);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (hash(p.getText().toString()).equals(sp.getString(P, ""))) list();
                else toast("密码不对");
            }
        });
        page.addView(go, Ui.lp(-1, -2));
        page.addView(space(12));

        LinearLayout row = Ui.row(this);
        TextView f = Ui.action(this, "忘记密码", Ui.ACCENT);
        f.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { recover(); }
        });
        row.addView(f, Ui.lp(0, -2, 1));
        TextView rs = Ui.action(this, "重设密码", Ui.TEXT2);
        rs.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { forceReset(); }
        });
        row.addView(rs, Ui.lp(0, -2, 0));
        page.addView(row);
        page.addView(space(10));
        page.addView(note("密码输了还是提示不对？那是 1.31.0 以前建库时的老毛病（盐没写进去就算哈希了），"
                + "老库救不回来。点「重设密码」可以换一个能用的密码，里面的文件一个都不删。"));
    }

    /** 老库救不回时用：直接换密码，.vault 里的文件原样保留。 */
    private void forceReset() {
        new AlertDialog.Builder(this)
                .setTitle("重设密码")
                .setMessage("这会换掉密码和密保，已放进来的文件不会删、不会动。\n"
                        + "代价是：谁拿到这台手机都能重设，所以它挡的是随手翻的人。")
                .setPositiveButton("继续", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) { setup(); }
                })
                .setNegativeButton("算了", null)
                .show();
    }

    private void recover() {
        final String q = sp.getString(Q, "");
        if (q.length() == 0) { toast("没有设过密保问题"); return; }
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, q, 15, Ui.TEXT, true));
        box.addView(space(10));
        final EditText ans = Ui.input(this, "答案");
        box.addView(ans);
        box.addView(space(12));
        final EditText np = pwd("新密码（至少 4 位）");
        box.addView(np);
        new AlertDialog.Builder(this)
                .setTitle("用密保重置")
                .setView(box)
                .setPositiveButton("重置", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        String a = ans.getText().toString().trim();
                        String n = np.getText().toString();
                        if (!hash(a).equals(sp.getString(A, ""))) { toast("答案不对"); return; }
                        if (n.length() < 4) { toast("新密码至少 4 位"); return; }
                        String s = salt();
                        sp.edit().putString(S, s).putString(P, hashWith(n, s)).apply();
                        toast("密码改好了");
                        unlock();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ---------------- 里面的东西 ----------------

    private void list() {
        page.removeAllViews();
        File dir = getVault();
        dir.mkdirs();

        LinearLayout head = Ui.row(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.title(this, "隐私空间"), Ui.lp(0, -2, 1));
        TextView lock = Ui.action(this, "锁上", Ui.TEXT3);
        lock.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { unlock(); }
        });
        head.addView(lock);
        page.addView(head);
        page.addView(note("这里的东西不在工程列表里，别人翻不到。压缩包点开要先输密码。"));

        File[] fs = dir.listFiles();
        List<File> files = new ArrayList<File>();
        if (fs != null) {
            Arrays.sort(fs);
            for (File f : fs) {
                if (f.isFile()) files.add(f);
            }
        }
        page.addView(space(10));
        if (files.isEmpty()) {
            page.addView(note("还是空的。点下面「放东西进来」。"));
        }
        for (int i = 0; i < files.size(); i++) {
            final File f = files.get(i);
            LinearLayout r = Ui.row(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            LinearLayout col = Ui.column(this);
            col.addView(Ui.text(this, f.getName(), 14, Ui.TEXT, true));
            col.addView(Ui.text(this, Dl.size(f.length()), 11, Ui.TEXT3, false));
            r.addView(col, Ui.lp(0, -2, 1));
            TextView open = Ui.action(this, "打开", Ui.ACCENT);
            open.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { gate(f); }
            });
            r.addView(open);
            TextView del = Ui.action(this, "删", Ui.DANGER);
            del.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { confirmDelete(f); }
            });
            r.addView(del);
            page.addView(r);
            page.addView(divider());
        }

        page.addView(space(14));
        TextView add = Ui.button(this, "放东西进来", true);
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pick(); }
        });
        page.addView(add, Ui.lp(-1, -2));
        page.addView(space(10));
        TextView ch = Ui.action(this, "改密码 / 改密保问题", Ui.TEXT2);
        ch.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { changePwd(); }
        });
        page.addView(ch);
    }

    /** 点开的门槛：压缩包要再输一次密码，其他文件直接问「用什么打开」 */
    private void gate(final File f) {
        String n = f.getName().toLowerCase(Locale.ROOT);
        if (!n.endsWith(".zip")) { Opener.openWith(this, f); return; }
        final EditText p = pwd("压缩包的密码");
        new AlertDialog.Builder(this)
                .setTitle(f.getName())
                .setMessage("这个包要密码才能打开。\n（这里故意不给「忘记密码」，要重置得去编辑器里改）")
                .setView(p)
                .setPositiveButton("解开", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        if (!hash(p.getText().toString()).equals(sp.getString(P, ""))) {
                            toast("密码不对");
                            return;
                        }
                        unzip(f);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void unzip(File z) {
        File out = new File(getVault(), stripExt(z.getName()));
        out.mkdirs();
        int n = 0;
        try {
            ZipInputStream in = new ZipInputStream(new FileInputStream(z));
            ZipEntry e;
            byte[] buf = new byte[8192];
            while ((e = in.getNextEntry()) != null) {
                File t = new File(out, e.getName());
                String can = t.getCanonicalPath();
                if (!can.startsWith(out.getCanonicalPath())) continue; // 防 ../ 穿越
                if (e.isDirectory()) { t.mkdirs(); continue; }
                File parent = t.getParentFile();
                if (parent != null) parent.mkdirs();
                OutputStream o = new FileOutputStream(t);
                int r;
                while ((r = in.read(buf)) > 0) o.write(buf, 0, r);
                o.close();
                n++;
            }
            in.close();
            toast("解开 " + n + " 个文件，在 " + out.getName() + " 里");
            list();
        } catch (Throwable t) {
            toast("这个包解不开：" + t.getMessage());
        }
    }

    private void changePwd() {
        final EditText oldp = pwd("现在的密码");
        final EditText np = pwd("新密码（至少 4 位）");
        final EditText q = Ui.input(this, "新的密保问题（可留空不改）");
        final EditText ans = Ui.input(this, "新的答案");
        LinearLayout box = Ui.column(this);
        box.addView(oldp); box.addView(space(8));
        box.addView(np); box.addView(space(8));
        box.addView(q); box.addView(space(8));
        box.addView(ans);
        new AlertDialog.Builder(this)
                .setTitle("改密码")
                .setView(box)
                .setPositiveButton("改", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        if (!hash(oldp.getText().toString()).equals(sp.getString(P, ""))) {
                            toast("现在的密码不对");
                            return;
                        }
                        String n = np.getText().toString();
                        if (n.length() < 4) { toast("新密码至少 4 位"); return; }
                        String s = salt();
                        SharedPreferences.Editor e = sp.edit()
                                .putString(S, s).putString(P, hashWith(n, s));
                        String qq = q.getText().toString().trim();
                        String aa = ans.getText().toString().trim();
                        if (qq.length() > 0 && aa.length() > 0) {
                            e.putString(Q, qq).putString(A, hashWith(aa, s));
                        }
                        e.apply();
                        toast("改好了");
                        list();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void pick() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            startActivityForResult(i, 91);
        } catch (Throwable t) {
            toast("打不开文件选择器：" + t.getMessage());
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 91 || res != RESULT_OK || data == null) return;
        List<Uri> uris = new ArrayList<Uri>();
        try {
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                    uris.add(data.getClipData().getItemAt(i).getUri());
                }
            } else if (data.getData() != null) {
                uris.add(data.getData());
            }
        } catch (Throwable ignored) { }
        int ok = 0;
        for (Uri u : uris) {
            try {
                if (copyIn(u)) ok++;
            } catch (Throwable t) {
                toast("有一个没拿进来：" + t.getMessage());
            }
        }
        toast("进来 " + ok + " 个");
        list();
    }

    private boolean copyIn(Uri u) throws Throwable {
        String name = "file";
        try {
            Cursor c = getContentResolver().query(u, null, null, null, null);
            if (c != null) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (c.moveToFirst() && idx >= 0) name = c.getString(idx);
                c.close();
            }
        } catch (Throwable ignored) { }
        if (name == null || name.length() == 0) name = "file";
        File dst = new File(getVault(), name);
        if (dst.exists()) dst = new File(getVault(), System.currentTimeMillis() + "_" + name);
        InputStream in = getContentResolver().openInputStream(u);
        if (in == null) return false;
        OutputStream out = new FileOutputStream(dst);
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        out.close();
        in.close();
        return true;
    }

    private void confirmDelete(final File f) {
        new AlertDialog.Builder(this)
                .setTitle("删掉")
                .setMessage(f.getName() + "\n\n删了就找不回来。")
                .setPositiveButton("删", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        f.delete();
                        list();
                    }
                })
                .setNegativeButton("留着", null)
                .show();
    }

    // ---------------- 工具 ----------------

    public File getVault() {
        File d = new File(Store.root(), ".vault");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private String salt() {
        return Long.toHexString(System.nanoTime() ^ (long) (Math.random() * 1e18));
    }

    private String hash(String raw) {
        return hashWith(raw, sp.getString(S, ""));
    }

    /** 用指定盐算哈希；盐必须由调用方给，不能在这里回头读 sp。 */
    private String hashWith(String raw, String saltStr) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest((raw + "|" + (saltStr == null ? "" : saltStr)).getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte x : d) sb.append(String.format(Locale.ROOT, "%02x", x));
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    private String stripExt(String n) {
        int i = n.lastIndexOf('.');
        return i > 0 ? n.substring(0, i) : n;
    }

    private EditText pwd(String hint) {
        EditText e = Ui.input(this, hint);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return e;
    }

    private TextView note(String s) {
        TextView t = Ui.text(this, s, 12, Ui.TEXT3, false);
        t.setPadding(0, Ui.dp(this, 6), 0, 0);
        t.setLineSpacing(Ui.dp(this, 3), 1f);
        return t;
    }

    private View space(int dp) {
        return Ui.space(this, 0, Ui.dp(this, dp));
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(0xFFEDEFF3);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 1);
        v.setLayoutParams(lp);
        return v;
    }

    private void toast(String s) {
        Ui.toast(this, s);
    }
}