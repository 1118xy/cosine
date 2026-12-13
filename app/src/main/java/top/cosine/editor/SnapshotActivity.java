package top.cosine.editor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 工程快照：动手改之前先存一份，改坏了能整目录退回去。
 *
 * 存在 &lt;根目录&gt;/.snapshots/&lt;工程名&gt;/&lt;时间戳&gt;/，是完整复制，不是差量。
 */
public class SnapshotActivity extends Activity {

    private LinearLayout list;
    private String current;   // 当前展开的工程名

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(build());
        refresh();
    }

    private View build() {
        LinearLayout col = Ui.column(this);
        col.setBackgroundColor(Ui.BG);
        col.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), 0);

        LinearLayout head = Ui.row(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(this, "工程快照", 20, Ui.TEXT, true), Ui.lp(0, -2, 1));
        TextView close = Ui.action(this, "关闭", Ui.TEXT2);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        head.addView(close);
        col.addView(head);
        col.addView(Ui.label(this, "改代码之前点一下「存快照」，出问题能整目录退回去。快照在 "
                + new File(Store.root(), ".snapshots").getAbsolutePath()));

        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        list = Ui.column(this);
        sv.addView(list);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        return col;
    }

    private void refresh() {
        list.removeAllViews();
        File dir = Store.activeProjectsDir(this);
        File[] projects = dir.listFiles();
        if (projects == null || projects.length == 0) {
            list.addView(Ui.label(this, "还没有工程。先去新建一个。"));
            return;
        }
        for (File p : projects) {
            if (!p.isDirectory()) continue;
            list.addView(projectRow(p));
        }
    }

    private View projectRow(final File p) {
        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        row.setBackground(Ui.roundRect(Ui.SURFACE2, 12, Ui.STROKE, this));

        LinearLayout info = Ui.column(this);
        info.addView(Ui.text(this, p.getName(), 15, Ui.TEXT, true));
        info.addView(Ui.text(this, snapshots(p.getName()).size() + " 个快照　" + size(p) + " KB", 11, Ui.TEXT3, false));
        row.addView(info, Ui.lp(0, -2, 1));

        TextView save = Ui.text(this, "存快照", 13, Ui.ACCENT, true);
        save.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { snap(p); }
        });
        row.addView(save);

        TextView more = Ui.text(this, "查看", 13, Ui.TEXT2, true);
        more.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), 0, Ui.dp(this, 6));
        more.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showSnaps(p); }
        });
        row.addView(more);

        LinearLayout wrap = Ui.column(this);
        wrap.addView(row);
        wrap.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        return wrap;
    }

    private List<File> snapshots(String proj) {
        List<File> out = new ArrayList<File>();
        File d = new File(new File(Store.root(), ".snapshots"), proj);
        File[] fs = d.listFiles();
        if (fs == null) return out;
        for (File f : fs) if (f.isDirectory()) out.add(f);
        java.util.Collections.sort(out, new java.util.Comparator<File>() {
            @Override public int compare(File a, File b) { return b.getName().compareTo(a.getName()); }
        });
        return out;
    }

    private void snap(File proj) {
        String ts = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
        File dst = new File(new File(new File(Store.root(), ".snapshots"), proj.getName()), ts);
        int n = copyTree(proj, dst);
        if (n < 0) { Ui.toast(this, "快照失败，检查存储权限"); return; }
        Ui.toast(this, "已存快照 · " + n + " 个文件");
        refresh();
    }

    private void showSnaps(final File proj) {
        final List<File> snaps = snapshots(proj.getName());
        if (snaps.isEmpty()) { Ui.toast(this, "这个工程还没有快照"); return; }
        String[] names = new String[snaps.size()];
        for (int i = 0; i < snaps.size(); i++) {
            File f = snaps.get(i);
            names[i] = f.getName() + "　" + size(f) + " KB";
        }
        new AlertDialog.Builder(this)
                .setTitle(proj.getName() + " 的快照")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        final File s = snaps.get(which);
                        new AlertDialog.Builder(SnapshotActivity.this)
                                .setTitle("恢复到这个快照？")
                                .setMessage("会把工程目录整体替换成这一份。现在的改动会先自动存一份快照。")
                                .setPositiveButton("恢复", new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface dd, int w) {
                                        snap(proj);   // 先自保
                                        int n = copyTree(s, proj);
                                        Ui.toast(SnapshotActivity.this, n < 0 ? "恢复失败" : "已恢复 " + n + " 个文件");
                                    }
                                })
                                .setNeutralButton("删掉这个快照", new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface dd, int w) {
                                        delTree(s);
                                        Ui.toast(SnapshotActivity.this, "已删除");
                                    }
                                })
                                .setNegativeButton("取消", null)
                                .show();
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    /** 复制目录树，返回文件数；失败 -1。 */
    private int copyTree(File src, File dst) {
        try {
            if (src.isDirectory()) {
                if (!dst.exists() && !dst.mkdirs()) return -1;
                File[] fs = src.listFiles();
                int n = 0;
                if (fs != null) for (File f : fs) {
                    int r = copyTree(f, new File(dst, f.getName()));
                    if (r < 0) return -1;
                    n += r;
                }
                return n;
            }
            if (!dst.getParentFile().exists() && !dst.getParentFile().mkdirs()) return -1;
            FileInputStream in = new FileInputStream(src);
            FileOutputStream out = new FileOutputStream(dst);
            byte[] buf = new byte[8192];
            int len;
            while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
            in.close();
            out.close();
            return src.getParentFile() == null ? 1 : 1;
        } catch (IOException e) {
            return -1;
        }
    }

    private void delTree(File f) {
        if (f.isDirectory()) {
            File[] fs = f.listFiles();
            if (fs != null) for (File c : fs) delTree(c);
        }
        f.delete();
    }

    private long size(File f) {
        if (f.isFile()) return f.length() / 1024;
        long n = 0;
        File[] fs = f.listFiles();
        if (fs != null) for (File c : fs) n += size(c);
        return n;
    }
}