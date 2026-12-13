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
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 作者自创：内置的 HTML 作品（26 款 3D 小游戏）。
 *
 * 点一下直接在应用里打开，是「文件」不是「工程」；
 * 长按可以把它连同引擎一起存进工程目录，存完就能改、能打包成 APK。
 */
public class SelfMadeActivity extends Activity {

    private static final String[] NAMES = {
            "合集首页 · 26 款", "3D 跑酷", "赛车 · 登山赛车 3D", "3D 迷宫探险", "卡丁车对决",
            "3D 贪吃蛇", "坦克对战", "3D 井字棋（可人机）", "台球", "相扑推挤",
            "3D 冰球", "3D 打砖块", "太空射击", "射箭", "点球大战",
            "跳一跳", "平台跳跃", "弹跳球", "靶场射击", "接金币",
            "3D 打地鼠", "迷你高尔夫", "保龄球", "投篮挑战", "躲避陨石", "叠叠塔"
    };
    private static final String[] FILES = {
            "index.html", "games/runner.html", "games/hillclimb.html", "games/maze.html", "games/kart.html",
            "games/snake.html", "games/tank.html", "games/tictactoe.html", "games/pool.html", "games/sumo.html",
            "games/hockey.html", "games/breakout.html", "games/space.html", "games/archery.html", "games/penalty.html",
            "games/hop.html", "games/collect.html", "games/bounce.html", "games/target.html", "games/catch.html",
            "games/whack.html", "games/golf.html", "games/bowling.html", "games/hoop.html", "games/dodge.html",
            "games/stack.html"
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout col = Ui.column(this);
        col.setBackgroundColor(Ui.BG);
        col.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), 0);
        col.setFitsSystemWindows(true);

        LinearLayout head = Ui.row(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(this, "作者自创", 20, Ui.TEXT, true), Ui.lp(0, -2, 1));
        View close = Ui.action(this, "关闭", Ui.TEXT2);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        head.addView(close);
        col.addView(head);
        col.addView(Ui.label(this, "点一下全屏直接打开：它是文件，不是工程。长按可以存进工程目录，存完能改、能打包。"));

        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        LinearLayout box = Ui.column(this);
        box.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 16));
        sv.addView(box);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        for (int i = 0; i < NAMES.length; i++) box.addView(row(NAMES[i], FILES[i]));
        setContentView(col);
    }

    private View row(final String name, final String file) {
        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        row.setBackground(Ui.roundRect(Ui.SURFACE2, 12, Ui.STROKE, this));

        LinearLayout info = Ui.column(this);
        info.addView(Ui.text(this, name, 15, Ui.TEXT, true));
        info.addView(Ui.text(this, "HTML · " + file, 11, Ui.TEXT3, false));
        row.addView(info, Ui.lp(0, -2, 1));
        row.addView(Ui.text(this, "打开", 13, Ui.ACCENT, true));

        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                GameWindowActivity.openFull(SelfMadeActivity.this,
                        "file:///android_asset/selfmade/" + file, name);
            }
        });
        row.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) { askSave(name, file); return true; }
        });

        LinearLayout wrap = Ui.column(this);
        wrap.addView(row);
        wrap.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        return wrap;
    }

    private void askSave(final String name, final String file) {
        new AlertDialog.Builder(this)
                .setTitle("存到工程？")
                .setMessage("会把「" + name + "」连同引擎一起复制到工程目录，存完就能打开、能打包成 APK。")
                .setPositiveButton("存进工程", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { save(name, file); }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void save(String name, String file) {
        String safe = name.replaceAll("[\\\\/:*?\"<>|]", "_");
        File proj = new File(Store.activeProjectsDir(this), safe);
        if (!proj.exists() && !proj.mkdirs()) { Ui.toast(this, "建目录失败"); return; }
        int n = copyAssetDir("selfmade", new File(proj, "selfmade"));
        if (n <= 0) { Ui.toast(this, "复制失败"); return; }
        // 入口页指向选中的那个
        String entry = "<!DOCTYPE html><html><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<style>html,body{margin:0;height:100%;background:#0b0f17}"
                + "iframe{border:0;width:100%;height:100%}</style></head><body>"
                + "<iframe src=\"selfmade/" + file + "\" allowfullscreen></iframe></body></html>";
        write(new File(proj, "cosine02.html"), entry);
        write(new File(proj, "project.json"),
                "{\n  \"name\": \"" + safe + "\",\n  \"pkg\": \"top.cosine.selfmade\",\n"
                        + "  \"framework\": \"html\",\n  \"versionName\": \"1.0.0\",\n  \"versionCode\": 1,\n"
                        + "  \"landscape\": true\n}\n");
        Ui.toast(this, "已存进工程：" + safe + "（" + n + " 个文件）");
    }

    private int copyAssetDir(String assetDir, File dst) {
        int n = 0;
        try {
            String[] list = getAssets().list(assetDir);
            if (list == null || list.length == 0) {
                if (!dst.getParentFile().exists()) dst.getParentFile().mkdirs();
                InputStream in = getAssets().open(assetDir);
                FileOutputStream out = new FileOutputStream(dst);
                byte[] buf = new byte[8192];
                int len;
                while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
                in.close(); out.close();
                return 1;
            }
            if (!dst.exists() && !dst.mkdirs()) return -1;
            for (String c : list) n += copyAssetDir(assetDir + "/" + c, new File(dst, c));
            return n;
        } catch (IOException e) {
            return -1;
        }
    }

    private void write(File f, String s) {
        try {
            FileOutputStream o = new FileOutputStream(f);
            o.write(s.getBytes("UTF-8"));
            o.close();
        } catch (IOException ignored) { }
    }
}