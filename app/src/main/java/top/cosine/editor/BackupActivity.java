package top.cosine.editor;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.util.List;
import java.util.Map;

/**
 * 备份与管理（1.51.0）
 *
 * 一句话：把手机上 cosine 的全部文件（132 个文件夹 / 1500+ 文件 / 神秘系统文件）
 * 加上使用记录（按了哪些按钮、用了多久）打成一个 zip，一次导出来。
 *
 * 也有反面：清空。清空会连文件夹带文件一起删，删完就没了。
 */
public class BackupActivity extends Activity {

    private LinearLayout box;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);
        UsageLog.note(this, "打开备份与管理");

        ScrollView sc = new ScrollView(this);
        sc.setBackgroundColor(Ui.BG);
        box = Ui.column(this);
        box.setPadding(Ui.dp(this, 16), Ui.dp(this, 22), Ui.dp(this, 16), Ui.dp(this, 28));
        sc.addView(box);
        setContentView(sc);
        render();
    }

    @Override protected void onResume() { super.onResume(); UsageLog.begin(this); }

    @Override protected void onPause() { UsageLog.end(this); super.onPause(); }

    private void render() {
        box.removeAllViews();
        box.addView(Ui.text(this, "备份与管理", 22, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 4)));
        box.addView(Ui.text(this, "手机上的全部文件 + 你的使用记录，一键打成 zip。"
                + "导出后到「文件管理 → 内部存储 → Cosine → 备份」拿。", 12, Ui.TEXT3, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 14)));

        File root = FsTree.root(this);
        int dirs = FsTree.dirs(root).size();
        int files = FsTree.countFiles(root);
        long size = FsTree.size(root);

        // —— 文件树 ——
        LinearLayout card = Ui.column(this);
        card.setBackground(Ui.roundRect(Ui.SURFACE2, 14, Ui.STROKE, this));
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
        card.addView(Ui.text(this, dirs >= 100 ? "本地文件树：已铺好" : "本地文件树：还没铺开",
                14, Ui.TEXT, true));
        card.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        card.addView(Ui.text(this, dirs + " 个文件夹 · " + files + " 个文件 · " + FsTree.human(size),
                12, Ui.TEXT2, false));
        card.addView(Ui.space(this, 0, Ui.dp(this, 4)));
        card.addView(Ui.text(this, "位置：" + root.getAbsolutePath(), 10, Ui.TEXT3, false));
        card.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        LinearLayout row1 = Ui.row(this);
        TextView rebuild = Ui.button(this, dirs >= 100 ? "检查 / 补齐文件" : "现在铺开文件树", false);
        rebuild.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { doBuild(); }
        });
        row1.addView(rebuild, Ui.lp(0, -2, 1));
        row1.addView(Ui.space(this, Ui.dp(this, 8), 0));
        TextView open = Ui.button(this, "打开文件夹", false);
        open.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openFolder(); }
        });
        row1.addView(open, Ui.lp(0, -2, 1));
        card.addView(row1);
        box.addView(card);
        box.addView(Ui.space(this, 0, Ui.dp(this, 12)));

        // —— 使用记录 ——
        LinearLayout use = Ui.column(this);
        use.setBackground(Ui.roundRect(Ui.SURFACE2, 14, Ui.STROKE, this));
        use.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
        use.addView(Ui.text(this, "使用记录：实时在记", 14, Ui.TEXT, true));
        use.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        long first = UsageLog.firstAt(this);
        use.addView(Ui.text(this, "累计用了 " + UsageLog.human(UsageLog.totalMs(this))
                + " · 记了 " + UsageLog.all(this).size() + " 条动作", 12, Ui.TEXT2, false));
        use.addView(Ui.space(this, 0, Ui.dp(this, 3)));
        use.addView(Ui.text(this, "第一次打开：" + (first > 0 ? UsageLog.fmt(first) : "—"),
                10, Ui.TEXT3, false));
        List<Map.Entry<String, Integer>> rank = UsageLog.ranking(this);
        if (!rank.isEmpty()) {
            StringBuilder sb = new StringBuilder("按得最多：");
            for (int i = 0; i < Math.min(3, rank.size()); i++) {
                if (i > 0) sb.append(" · ");
                sb.append(rank.get(i).getKey()).append(" ").append(rank.get(i).getValue()).append(" 次");
            }
            use.addView(Ui.space(this, 0, Ui.dp(this, 6)));
            use.addView(Ui.text(this, sb.toString(), 11, Ui.TEXT3, false));
        }
        use.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        LinearLayout row2 = Ui.row(this);
        TextView look = Ui.button(this, "看完整记录", false);
        look.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showRecords(); }
        });
        row2.addView(look, Ui.lp(0, -2, 1));
        row2.addView(Ui.space(this, Ui.dp(this, 8), 0));
        TextView exp = Ui.button(this, "导出源文件", false);
        exp.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { exportTxt(); }
        });
        row2.addView(exp, Ui.lp(0, -2, 1));
        use.addView(row2);
        box.addView(use);
        box.addView(Ui.space(this, 0, Ui.dp(this, 14)));

        // —— 导出 zip ——
        TextView zip = Ui.button(this, "导出全部为 ZIP（文件 + 使用记录）", true);
        zip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { exportZip(); }
        });
        box.addView(zip);
        box.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        box.addView(Ui.text(this, "zip 里有：132 个文件夹与全部文件、神秘系统文件、清单.json、"
                + "使用记录.json（每条动作的时间与界面）、使用记录.txt（人看的版本）、备份说明.txt。",
                11, Ui.TEXT3, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 18)));

        // —— 清空 ——
        TextView clear = Ui.action(this, "清空全部文件与记录（删了就没了）", Ui.DANGER);
        clear.setPadding(Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 12));
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { confirmClear(); }
        });
        box.addView(clear);
    }

    private void doBuild() {
        final Dialog d = Ui.sheet(this, Ui.text(this, "正在铺开文件树…", 14, Ui.TEXT, false));
        d.show();
        new Thread(new Runnable() {
            @Override public void run() {
                final int n;
                try {
                    n = FsTree.build(BackupActivity.this, true);
                } catch (Throwable t) {
                    ui.post(new Runnable() { @Override public void run() {
                        if (d.isShowing()) d.dismiss();
                        Ui.toast(BackupActivity.this, "铺开失败：" + t);
                    }});
                    return;
                }
                UsageLog.note(BackupActivity.this, "铺开文件树");
                ui.post(new Runnable() { @Override public void run() {
                    if (d.isShowing()) d.dismiss();
                    Ui.toast(BackupActivity.this, "已就绪：共 " + n + " 个文件");
                    render();
                }});
            }
        }).start();
    }

    private void openFolder() {
        try {
            File root = FsTree.root(this);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(Uri.fromFile(root), "resource/folder");
            startActivity(i);
        } catch (Throwable t) {
            Ui.toast(this, "这台手机没有文件夹浏览器，用「文件管理」进 "
                    + FsTree.root(this).getAbsolutePath());
        }
    }

    private void showRecords() {
        final Dialog d = new Dialog(this);
        ScrollView sc = new ScrollView(this);
        LinearLayout c = Ui.column(this);
        c.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16));
        c.setBackgroundColor(Ui.BG);
        String rep = UsageLog.report(this);
        TextView t = Ui.text(this, rep, 11, Ui.TEXT, false);
        t.setTextIsSelectable(true);
        c.addView(t);
        sc.addView(c);
        d.setContentView(sc);
        d.show();
    }

    private void exportTxt() {
        try {
            File d = backupDir();
            File f = new File(d, "使用记录-" + UsageLog.fmt(System.currentTimeMillis())
                    .replace(':', '-').replace(' ', '_') + ".txt");
            FileOutputStream fo = new FileOutputStream(f);
            OutputStreamWriter w = new OutputStreamWriter(fo, "UTF-8");
            w.write(UsageLog.report(this));
            w.flush();
            w.close();
            UsageLog.note(this, "导出使用记录 txt");
            Ui.toast(this, "已导出：" + f.getAbsolutePath());
        } catch (Throwable t) {
            Ui.toast(this, "导出失败：" + t);
        }
    }

    private File backupDir() {
        File base = Store.hasAllFiles() ? Store.root() : getExternalFilesDir(null);
        File d = new File(base, "备份");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private void exportZip() {
        final Dialog d = Ui.sheet(this, Ui.text(this, "正在打包…（1500 多个文件）", 14, Ui.TEXT, false));
        d.show();
        new Thread(new Runnable() {
            @Override public void run() {
                String msg;
                boolean ok = true;
                File out = null;
                try {
                    FsTree.build(BackupActivity.this, false);
                    File dir = backupDir();
                    String stamp = UsageLog.fmt(System.currentTimeMillis())
                            .replace(':', '-').replace(' ', '_');
                    out = new File(dir, "cosine-备份-" + stamp + ".zip");
                    java.util.Map<String, String> extra = new java.util.LinkedHashMap<>();
                    extra.put("使用记录/使用记录.json", UsageLog.toJson(BackupActivity.this).toString(2));
                    extra.put("使用记录/使用记录.txt", UsageLog.report(BackupActivity.this));
                    JSONObject meta = new JSONObject();
                    meta.put("版本", BuildConfig.VERSION_NAME);
                    meta.put("包名", getPackageName());
                    meta.put("导出时间", UsageLog.fmt(System.currentTimeMillis()));
                    meta.put("文件树", FsTree.root(BackupActivity.this).getAbsolutePath());
                    meta.put("累计使用", UsageLog.human(UsageLog.totalMs(BackupActivity.this)));
                    extra.put("备份说明.txt",
                            "这是 cosine 的全量备份。\n\n"
                                    + "包含：132 个本地文件夹与全部文件、_高级区 的神秘系统文件、清单.json、"
                                    + "使用记录（每条动作的时间、界面、设备、版本）。\n\n"
                                    + "恢复方法：解压后把 CosineFiles 整个放回 "
                                    + "内部存储/Cosine/CosineFiles（没有就新建）。\n\n"
                                    + meta.toString(2) + "\n");
                    int n = FsTree.zipInto(FsTree.root(BackupActivity.this), out, extra);
                    UsageLog.note(BackupActivity.this, "导出全部 zip");
                    msg = "已导出：" + FsTree.human(out.length()) + "\n" + out.getAbsolutePath();
                } catch (Throwable t) {
                    ok = false;
                    msg = "打包失败：" + t;
                }
                final String m = msg;
                final boolean good = ok;
                final File f = out;
                ui.post(new Runnable() { @Override public void run() {
                    if (d.isShowing()) d.dismiss();
                    AlertDialog.Builder ab = new AlertDialog.Builder(BackupActivity.this);
                    ab.setTitle(good ? "备份好了" : "备份失败");
                    ab.setMessage(m);
                    if (good && f != null) {
                        ab.setPositiveButton("发出去", new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface di, int w) { share(f); }
                        });
                        ab.setNegativeButton("知道了", null);
                    } else ab.setPositiveButton("知道了", null);
                    ab.show();
                    render();
                }});
            }
        }).start();
    }

    private void addText(java.util.zip.ZipOutputStream zo, String name, String text) {
        try {
            zo.putNextEntry(new java.util.zip.ZipEntry(name));
            zo.write(text.getBytes("UTF-8"));
            zo.closeEntry();
        } catch (Throwable ignored) { }
    }

    private void share(File f) {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("application/zip");
            Uri u = FileProviderX.uriFor(f);
            i.putExtra(Intent.EXTRA_STREAM, u);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "把备份发到"));
        } catch (Throwable t) {
            Ui.toast(this, "分享失败：文件在 " + f.getAbsolutePath());
        }
    }

    private void confirmClear() {
        AlertDialog.Builder ab = new AlertDialog.Builder(this);
        ab.setTitle("清空全部？");
        ab.setMessage("会删掉 " + FsTree.dirs(FsTree.root(this)).size() + " 个文件夹、"
                + FsTree.countFiles(FsTree.root(this)) + " 个文件和使用记录。删了就没了，"
                + "建议先导出一份 zip。");
        ab.setPositiveButton("先导出再清空", new android.content.DialogInterface.OnClickListener() {
            @Override public void onClick(android.content.DialogInterface d, int w) { exportZip(); }
        });
        ab.setNeutralButton("直接清空", new android.content.DialogInterface.OnClickListener() {
            @Override public void onClick(android.content.DialogInterface d, int w) {
                FsTree.wipe(BackupActivity.this);
                UsageLog.clear(BackupActivity.this);
                Ui.toast(BackupActivity.this, "已清空");
                render();
            }
        });
        ab.setNegativeButton("算了", null);
        ab.show();
    }
}
