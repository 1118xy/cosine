package top.cosine.editor;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 全面版启动时先选版本：五个版本任选一个，点确定，加载一会儿，
 * 进到那个版本的界面。之后可以在设置里随时换。
 */
public class ModePickerActivity extends Activity {

    private int pick;
    private final TextView[] cards = new TextView[5];
    private final Handler h = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);
        pick = Mode.get(this);

        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        root.setPadding(Ui.dp(this, 18), Ui.dp(this, 26), Ui.dp(this, 18), Ui.dp(this, 18));

        root.addView(Ui.text(this, "选择你的版本", 22, Ui.TEXT, true));
        root.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        root.addView(Ui.text(this, "全面版一个包，五个版本都能用。选完点下面的确定，"
                + "加载一会儿就进对应界面。选错了不要紧，设置里随时能换。", 12, Ui.TEXT3, false));
        root.addView(Ui.space(this, 0, Ui.dp(this, 16)));

        ScrollView sv = new ScrollView(this);
        LinearLayout list = Ui.column(this);
        for (int i = 0; i < 5; i++) list.addView(card(i));
        sv.addView(list);
        root.addView(sv, Ui.lp(-1, 0, 1));

        root.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        TextView go = Ui.button(this, "确定", true);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { confirm(); }
        });
        root.addView(go, Ui.lp(-1, -2));

        if (!Mode.chosen(this)) {
            root.addView(Ui.space(this, 0, Ui.dp(this, 8)));
            root.addView(Ui.text(this, "默认选中「主文件」：什么都不裁，所有入口都在。", 11, Ui.TEXT3, false));
        }

        setContentView(root);
        paint();
    }

    private LinearLayout card(final int m) {
        LinearLayout box = Ui.column(this);
        box.setPadding(Ui.dp(this, 14), Ui.dp(this, 13), Ui.dp(this, 14), Ui.dp(this, 13));
        LinearLayout top = Ui.row(this);
        TextView dot = Ui.text(this, "○", 15, Ui.TEXT3, true);
        top.addView(dot);
        TextView name = Ui.text(this, Mode.name(m), 15, Ui.TEXT, true);
        LinearLayout.LayoutParams nlp = Ui.lp(0, -2, 1);
        nlp.leftMargin = Ui.dp(this, 8);
        top.addView(name, nlp);
        TextView tag = Ui.text(this, pkgOf(m), 10, Ui.TEXT3, false);
        top.addView(tag);
        box.addView(top);
        TextView ds = Ui.text(this, Mode.desc(m), 11, Ui.TEXT2, false);
        ds.setLineSpacing(Ui.dp(this, 3), 1f);
        ds.setPadding(Ui.dp(this, 23), Ui.dp(this, 6), 0, 0);
        box.addView(ds);

        final TextView[] dots = new TextView[]{dot};
        box.setTag(dots);
        box.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                pick = m;
                paint();
            }
        });
        cards[m] = dot;
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.bottomMargin = Ui.dp(this, 8);
        box.setLayoutParams(lp);
        return box;
    }

    private String pkgOf(int m) {
        switch (m) {
            case Mode.OPT: return "优化版";
            case Mode.HARD: return "高难版";
            case Mode.WIFI: return "WIFI 版";
            case Mode.NORMAL: return "安卓版";
            default: return "主文件";
        }
    }

    private void paint() {
        for (int i = 0; i < 5; i++) {
            TextView d = cards[i];
            if (d == null) continue;
            boolean on = i == pick;
            d.setText(on ? "●" : "○");
            d.setTextColor(on ? Ui.ACCENT : Ui.TEXT3);
            View parent = (View) d.getParent().getParent();
            parent.setBackground(Ui.roundRect(on ? Ui.SURFACE2 : Ui.SURFACE, 13,
                    on ? Ui.ACCENT : Ui.STROKE, this));
            if (on) {
                View name = ((LinearLayout) d.getParent()).getChildAt(1);
                if (name instanceof TextView) ((TextView) name).setTypeface(null, Typeface.BOLD);
            }
        }
    }

    private void confirm() {
        final int m = pick;
        Mode.set(this, m);

        // 加载动画：换成一张全屏提示
        LinearLayout box = Ui.column(this);
        box.setBackgroundColor(Ui.BG);
        box.setGravity(Gravity.CENTER);
        TextView t = Ui.text(this, "正在加载 " + Mode.name(m), 17, Ui.TEXT, true);
        t.setGravity(Gravity.CENTER);
        box.addView(t);
        TextView s = Ui.text(this, "把界面对成「" + Mode.name(m) + "」…", 12, Ui.TEXT3, false);
        s.setGravity(Gravity.CENTER);
        s.setPadding(0, Ui.dp(this, 8), 0, 0);
        box.addView(s);
        setContentView(box);

        h.postDelayed(new Runnable() {
            @Override public void run() {
                Intent i = new Intent(ModePickerActivity.this, MainActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                i.putExtra("mode_just_set", true);
                startActivity(i);
                finish();
            }
        }, 900);
    }
}