package top.cosine.editor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 第一次进应用时选「工程放哪儿」。
 *
 * 为什么要有这一步：
 * 安卓 5~10 直接写 /sdcard/Cosine 是能写的；安卓 11 起要先拿到「所有文件访问」，
 * 拿不到就只能落在应用自己的目录里。与其让用户猜，不如第一次就问清楚。
 *
 * 能选的位置：
 *  · 内置存储（/storage/emulated/0）
 *  · SD 卡、U 盘、读卡器（/storage/XXXX-XXXX），插了几个就列几个
 *  · 应用私有目录（拿不到存储权限时的兜底，卸载会清）
 *
 * 这里做的是「直接建文件夹」，不是 SAF 授权。所以：
 *  · 内置存储：正常都能建；
 *  · SD 卡 / U 盘：安卓 4.4 起第三方应用默认不能往卡根写，建不了会如实告诉你，
 *    并给出这台机器上真能写的位置（应用私有目录），不假装成功。
 */
public final class StoragePicker {

    public static final String KEY_ROOT = "rootPath";
    private static final String PREF = "cosine";

    private StoragePicker() {}

    public static String saved(Context c) {
        try {
            String s = c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_ROOT, "");
            return s == null ? "" : s;
        } catch (Throwable t) {
            return "";
        }
    }

    public static void save(Context c, String path) {
        try {
            SharedPreferences.Editor e = c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit();
            if (path == null || path.length() == 0) e.remove(KEY_ROOT); else e.putString(KEY_ROOT, path);
            e.apply();
        } catch (Throwable ignored) { }
        Store.setRoot(path);
    }

    /** 现在实际用的目录，给设置页显示。 */
    public static String current(Context c) {
        String s = saved(c);
        if (s != null && s.length() > 0) return s;
        return new File(Environment.getExternalStorageDirectory(), Store.ROOT_DIR).getAbsolutePath();
    }

    // ---------------- 位置枚举 ----------------

    static class Place {
        String label;   // 内置存储 / SD 卡 / U 盘
        String path;    // /storage/emulated/0
        boolean writable;
        String note;
    }

    static List<Place> places(Context c) {
        List<Place> out = new ArrayList<Place>();
        LinkedHashSet<String> seen = new LinkedHashSet<String>();

        Place inner = new Place();
        inner.label = "内置存储";
        inner.path = Environment.getExternalStorageDirectory().getAbsolutePath();
        inner.writable = writable(inner.path);
        inner.note = inner.writable ? "最常用" : "系统不让写，需要先给「所有文件访问」";
        out.add(inner);
        seen.add(inner.path);

        // 外置卡：从 getExternalFilesDirs 反推卷根，插几个列几个
        try {
            File[] dirs = c.getExternalFilesDirs(null);
            if (dirs != null) {
                for (File d : dirs) {
                    if (d == null) continue;
                    String p = d.getAbsolutePath();
                    int i = p.indexOf("/Android/");
                    if (i <= 0) continue;
                    String rootPath = p.substring(0, i);
                    if (seen.contains(rootPath)) continue;
                    seen.add(rootPath);
                    Place sd = new Place();
                    sd.label = nameOf(c, rootPath);
                    sd.path = rootPath;
                    sd.writable = writable(rootPath);
                    sd.note = sd.writable ? "可以直接建" : "这张卡不让第三方应用往根目录写";
                    out.add(sd);
                }
            }
        } catch (Throwable ignored) { }

        // 兜底：应用私有目录，任何机器都能写
        Place priv = new Place();
        priv.label = "应用私有目录";
        priv.path = c.getExternalFilesDir(null) == null
                ? c.getFilesDir().getAbsolutePath()
                : c.getExternalFilesDir(null).getAbsolutePath();
        priv.writable = writable(priv.path);
        priv.note = "一定能写，但卸载应用会一起删";
        out.add(priv);
        return out;
    }

    private static String nameOf(Context c, String path) {
        try {
            if (Build.VERSION.SDK_INT >= 24) {
                StorageManager sm = (StorageManager) c.getSystemService(Context.STORAGE_SERVICE);
                for (StorageVolume v : sm.getStorageVolumes()) {
                    if (v == null) continue;
                    String d = null;
                    try {
                        if (Build.VERSION.SDK_INT >= 30) d = v.getDirectory().getAbsolutePath();
                    } catch (Throwable ignored) { }
                    if (d == null) {
                        String desc = v.getDescription(c);
                        if (desc != null && desc.length() > 0 && path.contains("0000-")) return desc;
                        continue;
                    }
                    if (d.equals(path)) {
                        String desc = v.getDescription(c);
                        return desc == null || desc.length() == 0 ? "外置存储" : desc;
                    }
                }
            }
        } catch (Throwable ignored) { }
        return "SD 卡 / U 盘";
    }

    /** 真去建一次再删掉，别只看 canWrite（它在很多机器上骗人）。 */
    static boolean writable(String dir) {
        try {
            File root = new File(dir);
            if (!root.exists()) return false;
            File probe = new File(root, ".cosine_probe_" + System.currentTimeMillis());
            FileOutputStream o = new FileOutputStream(probe);
            o.write(1);
            o.close();
            boolean ok = probe.delete();
            return ok;
        } catch (Throwable t) {
            return false;
        }
    }

    // ---------------- 首次询问 ----------------

    /** 没选过就弹；选过但目录已经不见了，也弹一次让你重绑。 */
    public static void askIfNeeded(final Activity a) {
        String s = saved(a);
        if (s.length() == 0) {
            try {
                ask(a, false);
            } catch (Throwable ignored) { }
            return;
        }
        if (valid(a)) return;
        try {
            broken(a);
        } catch (Throwable ignored) { }
    }

    /**
     * 存的位置还在不在、还能不能写。
     *
     * U 盘拔了、SD 卡换了、手机换过用户，路径都会失效——但**里面的东西不会被删**，
     * 你插回去还能看见。这里只判断，不动文件。
     */
    public static boolean valid(Context c) {
        String s = saved(c);
        if (s == null || s.length() == 0) return false;
        File f = new File(s);
        if (!f.exists() || !f.isDirectory()) return false;
        return writable(s);
    }

    /** 路径失效时的提示：重新选一个，或者先用内置存储顶着。 */
    public static void broken(final Activity a) {
        final String old = saved(a);
        new android.app.AlertDialog.Builder(a)
                .setTitle("原来的位置找不到了")
                .setMessage("上次用的是：\n" + old + "\n\n"
                        + "通常是 U 盘拔了、SD 卡换了，或者被系统清了授权。\n"
                        + "里面的文件**没有被删**，插回去还在原来的地方。\n\n"
                        + "要现在换个位置吗？换了以后旧文件留在原处，不会动。")
                .setPositiveButton("重新选一个", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        save(a, "");
                        ask(a, true);
                    }
                })
                .setNegativeButton("先用内置存储", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        save(a, "");
                        Ui.toast(a, "已切回内置存储，工程在 " + new File(
                                Environment.getExternalStorageDirectory(), Store.ROOT_DIR).getAbsolutePath());
                    }
                })
                .setNeutralButton("先不管", null)
                .show();
    }

    /**
     * @param fromSettings 从设置里点进来的，标题和按钮文案不一样，选完要重建界面
     */
    public static void ask(final Activity a, final boolean fromSettings) {
        final List<Place> list = places(a);
        final int[] pick = {0};

        LinearLayout box = Ui.column(a);
        box.setPadding(Ui.dp(a, 16), Ui.dp(a, 16), Ui.dp(a, 16), Ui.dp(a, 10));

        box.addView(Ui.text(a, fromSettings ? "换一个存储位置" : "先把工程放在哪定下来", 17, Ui.TEXT, true));
        box.addView(Ui.space(a, 0, Ui.dp(a, 4)));
        box.addView(Ui.text(a, "选一个位置，先点「确定」，再点「生成」，文件夹就建在那儿。"
                + "以后在「设置 → 存储位置」里随时能改。", 11, Ui.TEXT3, false));
        box.addView(Ui.space(a, 0, Ui.dp(a, 12)));

        final LinearLayout listBox = Ui.column(a);
        final List<LinearLayout> rows = new ArrayList<LinearLayout>();

        View.OnClickListener click = new View.OnClickListener() {
            @Override public void onClick(View v) {
                int idx = (Integer) v.getTag();
                pick[0] = idx;
                for (int i = 0; i < rows.size(); i++) {
                    LinearLayout r = rows.get(i);
                    boolean on = i == idx;
                    r.setBackground(Ui.roundRect(on ? Ui.ACCENT : Ui.SURFACE2, 12,
                            on ? Ui.ACCENT : Ui.STROKE, a));
                    for (int k = 0; k < r.getChildCount(); k++) {
                        View ch = r.getChildAt(k);
                        if (!(ch instanceof TextView)) continue;
                        TextView tv = (TextView) ch;
                        if (k == 0) tv.setTextColor(on ? 0xFFFFFFFF : Ui.TEXT);
                        else if (k == 1) tv.setTextColor(on ? 0xE6FFFFFF : Ui.TEXT3);
                        else tv.setTextColor(on ? 0xE6FFFFFF : list.get(i).writable ? Ui.TEXT3 : Ui.DANGER);
                    }
                }
            }
        };

        for (int i = 0; i < list.size(); i++) {
            addRow(a, list.get(i), i, rows, listBox, click);
        }
        box.addView(listBox);
        box.addView(Ui.space(a, 0, Ui.dp(a, 6)));


        box.addView(Ui.label(a, "文件夹名字"));
        box.addView(Ui.space(a, 0, Ui.dp(a, 4)));
        final EditText nameInput = Ui.input(a, Store.ROOT_DIR);
        nameInput.setText(Store.ROOT_DIR);
        nameInput.setSingleLine(true);
        box.addView(nameInput);

        box.addView(Ui.space(a, 0, Ui.dp(a, 6)));
        final TextView preview = Ui.text(a, "", 11, Ui.TEXT3, false);
        box.addView(preview);

        final Runnable update = new Runnable() {
            @Override public void run() {
                String n = nameInput.getText().toString().trim();
                if (n.length() == 0) n = Store.ROOT_DIR;
                preview.setText("会建在：" + new File(list.get(pick[0]).path, n).getAbsolutePath());
            }
        };
        update.run();

        // 自己翻文件夹：能进子目录，也能翻到 SD 卡 / U 盘上
        TextView browse = Ui.action(a, "＋ 自己翻文件夹（能进子目录、SD 卡、U 盘）", Ui.ACCENT);
        browse.setPadding(0, Ui.dp(a, 4), 0, Ui.dp(a, 6));
        browse.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                FolderBrowser.open(a, list.get(pick[0]).path, new FolderBrowser.OnPick() {
                    @Override public void onPick(String path) {
                        Place cp = new Place();
                        cp.label = "你自己挑的文件夹";
                        cp.path = path;
                        cp.writable = writable(path);
                        cp.note = cp.writable ? "可以在这里建" : "这里写不进去，建不成";
                        list.add(cp);
                        addRow(a, cp, list.size() - 1, rows, listBox, click);
                        rows.get(rows.size() - 1).performClick();
                        update.run();
                    }
                });
            }
        });
        box.addView(browse);
        box.addView(Ui.space(a, 0, Ui.dp(a, 4)));
        nameInput.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a1, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a1, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable s) { update.run(); }
        });

        box.addView(Ui.space(a, 0, Ui.dp(a, 14)));
        LinearLayout btns = Ui.row(a);
        TextView cancel = Ui.button(a, "以后再说", false);
        TextView ok = Ui.button(a, "确定", true);
        btns.addView(cancel, Ui.lp(0, -2, 1));
        btns.addView(Ui.space(a, Ui.dp(a, 10), 0));
        btns.addView(ok, Ui.lp(0, -2, 1));
        box.addView(btns);

        final AlertDialog dlg = new AlertDialog.Builder(a)
                .setView(box)
                .create();
        dlg.setCancelable(true);

        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                dlg.dismiss();
                if (!fromSettings) {
                    // 不选就先用默认位置，别把人卡在弹窗上
                    save(a, new File(Environment.getExternalStorageDirectory(), Store.ROOT_DIR)
                            .getAbsolutePath());
                }
            }
        });

        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                final Place p = list.get(pick[0]);
                String n = nameInput.getText().toString().trim();
                if (n.length() == 0) n = Store.ROOT_DIR;
                final File target = new File(p.path, n);
                dlg.dismiss();
                confirmAndMake(a, p, target, fromSettings);
            }
        });

        dlg.show();
    }

    /** 一行位置卡片：选中时整块变蓝。 */
    private static void addRow(final Activity a, final Place p, final int idx,
                               final List<LinearLayout> rows, LinearLayout listBox,
                               final View.OnClickListener click) {
        LinearLayout row = Ui.column(a);
        row.setPadding(Ui.dp(a, 12), Ui.dp(a, 10), Ui.dp(a, 12), Ui.dp(a, 10));
        boolean on = idx == 0;
        row.setBackground(Ui.roundRect(on ? Ui.ACCENT : Ui.SURFACE2, 12,
                on ? Ui.ACCENT : Ui.STROKE, a));
        row.setTag(idx);
        row.setOnClickListener(click);

        TextView name = Ui.text(a, p.label, 14, on ? 0xFFFFFFFF : Ui.TEXT, true);
        TextView path = Ui.text(a, p.path, 10, on ? 0xE6FFFFFF : Ui.TEXT3, false);
        TextView note = Ui.text(a, p.note + (p.writable ? "" : "（点这里也只能落到私有目录）"),
                10, on ? 0xE6FFFFFF : (p.writable ? Ui.TEXT3 : Ui.DANGER), false);
        row.addView(name);
        row.addView(path);
        row.addView(note);
        rows.add(row);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.bottomMargin = Ui.dp(a, 8);
        listBox.addView(row, lp);
    }

    /** 第二层：确认 + 生成。 */
    private static void confirmAndMake(final Activity a, final Place p, final File target,
                                       final boolean fromSettings) {
        new AlertDialog.Builder(a)
                .setTitle("生成文件夹")
                .setMessage(p.label + "\n" + target.getAbsolutePath()
                        + "\n\n点「生成」就在这个位置建好，工程的源码、打包结果、密钥以后都放这儿。")
                .setPositiveButton("生成", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        make(a, p, target, fromSettings);
                    }
                })
                .setNegativeButton("返回", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        ask(a, fromSettings);
                    }
                })
                .show();
    }

    private static void make(Activity a, Place p, File target, boolean fromSettings) {
        boolean ok = false;
        String err = "";
        try {
            if (!p.writable) {
                err = "这个位置系统不允许第三方应用写入。";
            } else {
                ok = target.exists() || target.mkdirs();
                if (ok) {
                    ok = writable(target.getAbsolutePath());
                    if (!ok) err = "文件夹建出来了，但写不进去。";
                } else {
                    err = "建不出来，可能是权限不够或者卡是只读的。";
                }
            }
        } catch (Throwable t) {
            err = String.valueOf(t.getMessage());
        }

        if (ok) {
            save(a, target.getAbsolutePath());
            try {
                new File(target, "projects").mkdirs();
                new File(target, "output").mkdirs();
                new File(target, "keys").mkdirs();
            } catch (Throwable ignored) { }
            Toast.makeText(a, "建好了：" + target.getAbsolutePath(), Toast.LENGTH_LONG).show();
            if (fromSettings && a instanceof MainActivity) {
                a.recreate();
            }
            return;
        }

        // 失败：如实说，并给出这台机器上真能写的地方
        final List<Place> list = places(a);
        Place fallback = null;
        for (Place q : list) if (q.writable && !q.path.equals(p.path)) { fallback = q; break; }
        final Place fb = fallback;

        String msg = (err.length() == 0 ? "建不出来。" : err)
                + "\n\n找不到能写的普通文件夹时，安卓会把外置卡锁给系统应用，"
                + "这不是 cosine 的问题，换一台机器也一样。"
                + (fb == null ? "" : "\n\n这台机器上现在能写的是：" + fb.label + "\n" + fb.path);

        new AlertDialog.Builder(a)
                .setTitle("没建成")
                .setMessage(msg)
                .setPositiveButton(fb == null ? "知道了" : "改用能写的位置", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        if (fb == null) return;
                        File t = new File(fb.path, Store.ROOT_DIR);
                        make(a, fb, t, fromSettings);
                    }
                })
                .setNeutralButton("去系统设置给权限", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        openPermission(a);
                    }
                })
                .setNegativeButton("返回", null)
                .show();
    }

    private static void openPermission(Activity a) {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                i.setData(Uri.parse("package:" + a.getPackageName()));
                a.startActivity(i);
            } else {
                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                i.setData(Uri.parse("package:" + a.getPackageName()));
                a.startActivity(i);
            }
        } catch (Throwable t) {
            Toast.makeText(a, "打不开系统设置，手动去：设置 → 应用 → cosine → 权限",
                    Toast.LENGTH_LONG).show();
        }
    }
}