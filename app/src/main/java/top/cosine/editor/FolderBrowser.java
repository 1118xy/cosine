package top.cosine.editor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Build;
import android.os.Environment;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * 在应用里直接翻手机文件夹，挑一个目录出来。
 *
 * 这是给「存储位置」用的：内置存储、SD 卡、U 盘、读卡器，插上就能在这里翻到，
 * 要放进哪个子目录就点进去，点「就选这里」就把这个目录交回去。
 *
 * 边界（界面上也写着）：
 *  · 安卓 11 起，翻别人的目录要先有「所有文件访问」，没有就只能看到自己能读的那几个；
 *  · SD 卡 / U 盘的根目录，安卓 4.4 起第三方应用默认不能写，翻得到、建不了，会如实报错；
 *  · 这里只列文件夹，不列文件，避免一屏几百个文件看不过来。
 */
public final class FolderBrowser {

    public interface OnPick {
        void onPick(String path);
    }

    private FolderBrowser() {}

    public static void open(final Activity a, String start, final OnPick cb) {
        String s = start;
        if (s == null || s.length() == 0) {
            s = Environment.getExternalStorageDirectory().getAbsolutePath();
        }
        File f = new File(s);
        if (!f.isDirectory()) f = Environment.getExternalStorageDirectory();

        final String[] cur = {f.getAbsolutePath()};

        LinearLayout box = Ui.column(a);
        box.setPadding(Ui.dp(a, 14), Ui.dp(a, 12), Ui.dp(a, 14), Ui.dp(a, 8));

        final TextView pathView = Ui.text(a, cur[0], 11, Ui.TEXT2, false);
        pathView.setTextIsSelectable(true);
        box.addView(pathView);

        LinearLayout quick = Ui.row(a);
        TextView up = Ui.action(a, "↑ 上一级", Ui.ACCENT);
        TextView root = Ui.action(a, "内置存储", Ui.TEXT3);
        quick.addView(up);
        quick.addView(Ui.space(a, Ui.dp(a, 12), 0));
        quick.addView(root);
        box.addView(quick);

        final ScrollView sc = new ScrollView(a);
        final LinearLayout listBox = Ui.column(a);
        sc.addView(listBox);
        LinearLayout.LayoutParams scLp = Ui.lp(-1, Ui.dp(a, 300));
        scLp.topMargin = Ui.dp(a, 8);
        box.addView(sc, scLp);

        final TextView empty = Ui.text(a, "", 11, Ui.TEXT3, false);
        box.addView(empty);

        final Runnable[] refresh = new Runnable[1];
        refresh[0] = new Runnable() {
            @Override public void run() {
                pathView.setText(cur[0]);
                listBox.removeAllViews();
                empty.setText("");
                File dir = new File(cur[0]);
                File[] fs = null;
                try {
                    fs = dir.listFiles();
                } catch (Throwable ignored) { }
                if (fs == null) {
                    empty.setText("这个目录读不了。安卓 11 起要先去系统设置给「所有文件访问」，"
                            + "或者换一个目录试试。");
                    return;
                }
                List<File> dirs = new ArrayList<File>();
                for (File f : fs) {
                    if (f == null || !f.isDirectory()) continue;
                    String n = f.getName();
                    if (n.startsWith(".")) continue;
                    dirs.add(f);
                }
                if (dirs.isEmpty()) {
                    empty.setText("这里面没有子文件夹，可以直接点下面的「就选这里」。");
                    return;
                }
                java.util.Collections.sort(dirs, new Comparator<File>() {
                    @Override public int compare(File x, File y) {
                        return x.getName().compareToIgnoreCase(y.getName());
                    }
                });
                for (final File d : dirs) {
                    LinearLayout row = Ui.row(a);
                    row.setPadding(Ui.dp(a, 10), Ui.dp(a, 10), Ui.dp(a, 10), Ui.dp(a, 10));
                    row.setBackground(Ui.roundRect(Ui.SURFACE2, 10, Ui.STROKE, a));
                    TextView name = Ui.text(a, "📁 " + d.getName(), 13, Ui.TEXT, false);
                    row.addView(name, Ui.lp(0, -2, 1));
                    row.addView(Ui.text(a, "›", 16, Ui.TEXT3, false));
                    row.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            cur[0] = d.getAbsolutePath();
                            refresh[0].run();
                        }
                    });
                    LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
                    lp.bottomMargin = Ui.dp(a, 6);
                    listBox.addView(row, lp);
                }
                sc.post(new Runnable() {
                    @Override public void run() { sc.scrollTo(0, 0); }
                });
            }
        };
        refresh[0].run();

        up.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                File d = new File(cur[0]);
                File p = d.getParentFile();
                if (p != null && p.canRead()) {
                    cur[0] = p.getAbsolutePath();
                    refresh[0].run();
                } else {
                    toast(a, "已经到顶了");
                }
            }
        });
        root.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                cur[0] = Environment.getExternalStorageDirectory().getAbsolutePath();
                refresh[0].run();
            }
        });

        final AlertDialog dlg = new AlertDialog.Builder(a)
                .setTitle("翻文件夹")
                .setView(box)
                .setPositiveButton("就选这里", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        if (cb != null) cb.onPick(cur[0]);
                    }
                })
                .setNegativeButton("取消", null)
                .setNeutralButton("去给权限", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int i) {
                        try {
                            if (Build.VERSION.SDK_INT >= 30) {
                                android.content.Intent it = new android.content.Intent(
                                        android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                                it.setData(android.net.Uri.parse("package:" + a.getPackageName()));
                                a.startActivity(it);
                            } else {
                                toast(a, "安卓 10 及以下不需要这个权限");
                            }
                        } catch (Throwable t) {
                            toast(a, "打不开系统设置：" + t.getMessage());
                        }
                    }
                })
                .create();
        dlg.show();
    }

    private static void toast(Activity a, String s) {
        android.widget.Toast.makeText(a, s, android.widget.Toast.LENGTH_SHORT).show();
    }
}