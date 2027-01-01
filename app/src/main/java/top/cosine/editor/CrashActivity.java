package top.cosine.editor;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 崩溃页：把错误原样摆出来，能一键复制。没电脑也能把错误发出去。 */
public class CrashActivity extends Activity {

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        root.setPadding(Ui.dp(this, 16), Ui.dp(this, 28), Ui.dp(this, 16), Ui.dp(this, 16));

        root.addView(Ui.text(this, "cosine 刚刚出错了", 18, Ui.TEXT, true));
        root.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        root.addView(Ui.text(this, "下面是完整的错误信息。点「复制」把它发给我（QQ 1218742069），我能照着修。",
                12, Ui.TEXT2, false));
        root.addView(Ui.space(this, 0, Ui.dp(this, 12)));

        final String log = App.lastCrash(this);
        final TextView body = Ui.text(this, log == null ? "（没读到错误内容）" : log, 11, Ui.TEXT2, false);
        body.setGravity(Gravity.START);
        body.setTextIsSelectable(true);
        body.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        body.setBackground(Ui.roundRect(Ui.SURFACE2, 10, Ui.STROKE, this));

        ScrollView sv = new ScrollView(this);
        sv.addView(body);
        root.addView(sv, Ui.lp(-1, 0, 1));

        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 12), 0, 0);
        TextView copy = Ui.button(this, "复制错误", true);
        copy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("cosine",
                            log == null ? "（无内容）" : log));
                    android.widget.Toast.makeText(CrashActivity.this, "已复制", android.widget.Toast.LENGTH_SHORT).show();
                } catch (Throwable ignored) { }
            }
        });
        row.addView(copy, Ui.lp(0, -2, 1));
        TextView cont = Ui.button(this, "继续使用", false);
        cont.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                App.clearCrash(CrashActivity.this);
                try {
                    android.content.Intent back = new android.content.Intent(CrashActivity.this, MainActivity.class);
                    back.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    finish();
                    startActivity(back);
                } catch (Throwable ignored) { }
            }
        });
        LinearLayout.LayoutParams lp = Ui.lp(0, -2, 1);
        lp.leftMargin = Ui.dp(this, 8);
        row.addView(cont, lp);
        root.addView(row);

        setContentView(root);
    }
}