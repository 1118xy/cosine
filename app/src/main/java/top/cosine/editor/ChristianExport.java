package top.cosine.editor;

import android.app.Activity;
import android.app.ProgressDialog;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;

/**
 * 把「点一下导出」这件事集中在一个地方：两个页面（总入口、编辑器）都调它，
 * 免得同一套导出逻辑写两遍、后面改一处忘另一处。
 */
public final class ChristianExport {

    public static final int HTML = 0;
    public static final int APK = 1;
    public static final int WINDOWS = 2;
    public static final int UNIX = 3;
    public static final int IOS = 4;

    private ChristianExport() {}

    public static String nameOf(int idx) {
        switch (idx) {
            case APK: return "安卓 APK";
            case WINDOWS: return "Windows 包";
            case UNIX: return "Linux·macOS 包";
            case IOS: return "iOS 说明";
            default: return "单文件 HTML";
        }
    }

    public static void run(final Activity a, final int idx, final String sceneName, final TextView status) {
        String json = ChristianCore.readScene(a, sceneName);
        if (json == null || json.trim().isEmpty()) {
            json = ChristianCore.blankScene();
        }
        if (idx != IOS && ChristianCore.countItems(json) <= 0) {
            Ui.toast(a, "这个场景还没有物件，先在编辑器里放几个再导出");
            return;
        }

        final ProgressDialog pd = new ProgressDialog(a);
        pd.setMessage("正在导出" + nameOf(idx));
        pd.setCancelable(false);
        pd.show();

        final String scene = json;
        new Thread(new Runnable() {
            @Override public void run() {
                File out = null;
                String err = null;
                try {
                    switch (idx) {
                        case APK:
                            out = ChristianCore.exportApk(a, sceneName, scene, "1.0.0", 1,
                                    new Pack.Progress() {
                                        @Override public void onProgress(final int pct, final String msg) {
                                            a.runOnUiThread(new Runnable() {
                                                @Override public void run() {
                                                    pd.setMessage(msg + " " + pct + "%");
                                                    if (status != null) status.setText(msg);
                                                }
                                            });
                                        }
                                    });
                            break;
                        case WINDOWS:
                            out = ChristianCore.exportWindows(a, sceneName, scene);
                            break;
                        case UNIX:
                            out = ChristianCore.exportUnix(a, sceneName, scene);
                            break;
                        case IOS:
                            out = ChristianCore.exportIosNote(a, sceneName);
                            break;
                        default:
                            out = ChristianCore.exportHtml(a, sceneName, scene);
                    }
                } catch (final Throwable t) {
                    err = t.getClass().getSimpleName()
                            + (t.getMessage() == null ? "" : "：" + t.getMessage());
                }
                final File f = out;
                final String e = err;
                a.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try { pd.dismiss(); } catch (Throwable ignored) { }
                        if (f == null) {
                            showFail(a, e);
                            return;
                        }
                        if (status != null) status.setText("已导出 " + f.getName());
                        showDone(a, f, idx);
                    }
                });
            }
        }).start();
    }

    private static void showFail(Activity a, String err) {
        LinearLayout box = Ui.column(a);
        box.addView(Ui.text(a, "导出没成功", 17, Ui.TEXT, true));
        box.addView(Ui.space(a, 0, Ui.dp(a, 8)));
        box.addView(Ui.text(a, err == null ? "未知原因" : err, 12, Ui.TEXT2, false));
        box.addView(Ui.space(a, 0, Ui.dp(a, 6)));
        box.addView(Ui.text(a, "常见原因：存储权限没给、工程名里有特殊字符、手机上空间不够。", 11, Ui.TEXT3, false));
        Ui.sheet(a, box);
    }

    private static void showDone(final Activity a, final File f, final int idx) {
        LinearLayout box = Ui.column(a);
        box.addView(Ui.text(a, "导出好了", 17, Ui.TEXT, true));
        box.addView(Ui.space(a, 0, Ui.dp(a, 6)));
        box.addView(Ui.text(a, f.getName(), 13, Ui.TEXT, true));
        box.addView(Ui.text(a, ChristianCore.sizeText(f.length()) + " · " + f.getParent(), 11, Ui.TEXT3, false));
        box.addView(Ui.space(a, 0, Ui.dp(a, 12)));

        LinearLayout row = Ui.row(a);
        TextView open = Ui.button(a, idx == APK ? "安装" : "打开", true);
        open.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Intent i = new Intent(Intent.ACTION_VIEW);
                    i.setDataAndType(FileProviderX.uriFor(f), mimeOf(f));
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                    a.startActivity(i);
                } catch (Throwable t) {
                    Ui.toast(a, "这台手机上打不开这种文件，把它拷到电脑上再开");
                }
            }
        });
        row.addView(open, Ui.lp(0, -2, 1f));
        TextView share = Ui.button(a, "发出去", false);
        share.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Intent i = new Intent(Intent.ACTION_SEND);
                    i.setType(mimeOf(f));
                    i.putExtra(Intent.EXTRA_STREAM, FileProviderX.uriFor(f));
                    i.putExtra(Intent.EXTRA_SUBJECT, f.getName());
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    a.startActivity(Intent.createChooser(i, "发送 " + f.getName()));
                } catch (Throwable t) {
                    Ui.toast(a, "分享失败：" + t.getMessage());
                }
            }
        });
        row.addView(share, Ui.lp(0, -2, 1f));
        LinearLayout.LayoutParams rlp = Ui.lp(-1, -2);
        rlp.topMargin = 0;
        box.addView(row, rlp);

        if (idx == IOS) {
            box.addView(Ui.space(a, 0, Ui.dp(a, 10)));
            box.addView(Ui.text(a, "iOS 不能在这里出包：签名必须用 Mac 上的 Xcode。说明文件里写了三条可行路线。",
                    11, Ui.TEXT3, false));
        }
        Ui.sheet(a, box);
    }

    static String mimeOf(File f) {
        String n = f.getName().toLowerCase(java.util.Locale.ROOT);
        if (n.endsWith(".apk")) return "application/vnd.android.package-archive";
        if (n.endsWith(".html")) return "text/html";
        if (n.endsWith(".zip")) return "application/zip";
        if (n.endsWith(".json")) return "application/json";
        return "text/plain";
    }

    /** 取一个 Uri 字符串（给需要显式传 uri 的地方用）。 */
    public static String uriText(File f) {
        Uri u = FileProviderX.uriFor(f);
        return u == null ? "" : u.toString();
    }
}
