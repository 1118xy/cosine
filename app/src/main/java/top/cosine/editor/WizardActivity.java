package top.cosine.editor;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/**
 * 首次启动向导：五步，每一步都真的动磁盘，不是动画。
 *
 * 1 选根目录　2 建目录骨架　3 选主题色　4 建第一个工程　5 收尾自检
 */
public class WizardActivity extends Activity {

    private static final String PREF = "wizard";
    private static final String KEY_DONE = "done";

    private int step = 1;
    private String dir;
    private int accent = 0;
    private String projectName = "我的第一个工程";

    private LinearLayout body;
    private TextView stepLabel;
    private TextView logView;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        dir = Store.root().getAbsolutePath();
        setContentView(build());
        render();
    }

    private View build() {
        LinearLayout col = Ui.column(this);
        col.setBackgroundColor(Ui.BG);
        col.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 12));

        LinearLayout head = Ui.row(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(this, "建站向导", 20, Ui.TEXT, true), Ui.lp(0, -2, 1));
        stepLabel = Ui.text(this, "", 12, Ui.TEXT3, false);
        head.addView(stepLabel);
        col.addView(head);

        body = Ui.column(this);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, 0, 1f);
        blp.topMargin = Ui.dp(this, 12);
        col.addView(body, blp);

        LinearLayout bar = Ui.row(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, Ui.dp(this, 10), 0, 0);
        TextView back = Ui.action(this, "上一步", Ui.TEXT2);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (step > 1) { step--; render(); }
                else finish();
            }
        });
        bar.addView(back, Ui.lp(0, -2, 1));
        TextView next = Ui.action(this, "下一步 →", Ui.ACCENT);
        next.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { advance(); }
        });
        bar.addView(next);
        col.addView(bar);
        return col;
    }

    private void advance() {
        if (step == 1) {
            String p = ((EditText) body.getTag()).getText().toString().trim();
            if (p.length() == 0) { toast("根目录不能空"); return; }
            dir = p;
            Store.setRoot(p);
            step = 2;
        } else if (step == 2) {
            step = 3;
        } else if (step == 3) {
            Ui.setAccent(Ui.ACCENTS[accent]);
            getSharedPreferences("cosine", MODE_PRIVATE).edit()
                    .putInt("accent", Ui.ACCENTS[accent]).apply();
            step = 4;
        } else if (step == 4) {
            String n = ((EditText) body.getTag()).getText().toString().trim();
            if (n.length() == 0) { toast("工程名不能空"); return; }
            projectName = n;
            step = 5;
        } else {
            getSharedPreferences(PREF, MODE_PRIVATE).edit().putBoolean(KEY_DONE, true).apply();
            finish();
            return;
        }
        render();
    }

    private void render() {
        stepLabel.setText(step + " / 5");
        body.removeAllViews();

        if (step == 1) {
            body.addView(Ui.title(this, "系统文件装在哪"));
            body.addView(Ui.label(this, "所有工程、导出、快照都放在这个文件夹里。换手机、换内存卡都能改。"));
            EditText in = Ui.input(this, "例如 /sdcard/Cosine");
            in.setText(dir);
            body.addView(in);
            body.setTag(in);
            body.addView(Ui.label(this, "现在用的是：" + Store.root().getAbsolutePath()));
        } else if (step == 2) {
            body.addView(Ui.title(this, "建目录骨架"));
            body.addView(Ui.label(this, "真的建，建完就在这里。"));
            String[] made = skeleton();
            logView = Ui.text(this, join(made, "\n"), 12, Ui.TEXT2, false);
            logView.setPadding(0, Ui.dp(this, 8), 0, 0);
            body.addView(logView);
        } else if (step == 3) {
            body.addView(Ui.title(this, "挑一个主色"));
            body.addView(Ui.label(this, "整个 App 的按钮、选中态都跟着变。"));
            LinearLayout row = Ui.row(this);
            for (int i = 0; i < Ui.ACCENTS.length; i++) {
                final int idx = i;
                TextView t = Ui.text(this, Ui.ACCENT_NAMES[i], 14, Ui.BG, true);
                t.setGravity(Gravity.CENTER);
                t.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
                t.setBackground(Ui.roundRect(Ui.ACCENTS[i], 12, accent == i ? Ui.TEXT : Ui.ACCENTS[i], this));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                lp.rightMargin = Ui.dp(this, 8);
                row.addView(t, lp);
                t.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { accent = idx; render(); }
                });
            }
            body.addView(row);
            body.addView(Ui.label(this, "当前：" + Ui.ACCENT_NAMES[accent]));
        } else if (step == 4) {
            body.addView(Ui.title(this, "建第一个工程"));
            EditText in = Ui.input(this, "工程名");
            in.setText(projectName);
            body.addView(in);
            body.setTag(in);
            body.addView(Ui.label(this, "会写一个能直接打包的工程：project.json + cosine02.html"));
        } else {
            body.addView(Ui.title(this, "收尾自检"));
            String[] r = finishUp();
            body.addView(Ui.text(this, join(r, "\n"), 12, Ui.TEXT2, false));
            body.addView(Ui.label(this, "以后要重走一遍：设置 → 更多 → 建站向导"));
        }
    }

    /** 建 projects / output / keys / cache / system / .snapshots，返回实际做了什么。 */
    private String[] skeleton() {
        File[] dirs = {Store.root(), Store.projectsDir(), Store.outputDir(), Store.keysDir(),
                new File(Store.root(), "cache"), new File(Store.root(), "system"),
                new File(Store.root(), ".snapshots")};
        String[] out = new String[dirs.length];
        for (int i = 0; i < dirs.length; i++) {
            boolean ok = dirs[i].exists() || dirs[i].mkdirs();
            out[i] = (ok ? "✓ " : "✗ ") + dirs[i].getAbsolutePath();
        }
        return out;
    }

    private String[] finishUp() {
        File proj = new File(Store.projectsDir(), projectName);
        boolean ok = proj.exists() || proj.mkdirs();
        String html = "<!DOCTYPE html>\n<html lang=\"zh-CN\">\n<head>\n<meta charset=\"utf-8\">\n"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">\n"
                + "<title>" + projectName + "</title>\n<style>\nbody{margin:0;font-family:system-ui;"
                + "background:#0b0f17;color:#eef2fa;display:flex;align-items:center;justify-content:center;"
                + "height:100vh}\nh1{font-size:22px}\n</style>\n</head>\n<body>\n"
                + "<h1>你好，这是 " + projectName + "</h1>\n</body>\n</html>\n";
        String json = "{\n  \"name\": \"" + projectName + "\",\n  \"pkg\": \"top.cosine.demo\",\n"
                + "  \"framework\": \"html\",\n  \"versionName\": \"1.0.0\",\n  \"versionCode\": 1,\n"
                + "  \"landscape\": false\n}\n";
        boolean a = write(new File(proj, "cosine02.html"), html);
        boolean c = write(new File(proj, "project.json"), json);
        return new String[]{
                (ok ? "✓ " : "✗ ") + proj.getAbsolutePath(),
                (a ? "✓ " : "✗ ") + "cosine02.html",
                (c ? "✓ " : "✗ ") + "project.json",
                "✓ 主色：" + Ui.ACCENT_NAMES[accent]
        };
    }

    private boolean write(File f, String s) {
        FileOutputStream o = null;
        try {
            o = new FileOutputStream(f);
            o.write(s.getBytes("UTF-8"));
            return true;
        } catch (IOException e) {
            return false;
        } finally {
            try { if (o != null) o.close(); } catch (IOException ignored) { }
        }
    }

    private String join(String[] a, String sep) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < a.length; i++) {
            if (i > 0) s.append(sep);
            s.append(a[i]);
        }
        return s.toString();
    }

    private void toast(String s) { Ui.toast(this, s); }

    public static boolean done(android.content.Context c) {
        return c.getSharedPreferences(PREF, android.content.Context.MODE_PRIVATE).getBoolean(KEY_DONE, false);
    }
}