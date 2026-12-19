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
 * 选完版本之后，再选自己是新手还是老手：
 * 新手进简化首页，老手进原本的完整编辑器。选完点确定，加载一会儿进主界面。
 */
public class SkillPickerActivity extends Activity {

    private int pick;
    private final TextView[] cards = new TextView[2];
    private final Handler h = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);
        pick = Skill.get(this);

        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        root.setPadding(Ui.dp(this, 18), Ui.dp(this, 26), Ui.dp(this, 18), Ui.dp(this, 18));

        root.addView(Ui.text(this, "你是新手还是老手？", 22, Ui.TEXT, true));
        root.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        root.addView(Ui.text(this, "这一步只决定首页繁简：新手界面大按钮、少入口；"
                + "老手保留全部功能。选错了不要紧，设置里随时能换。", 12, Ui.TEXT3, false));
        root.addView(Ui.space(this, 0, Ui.dp(this, 16)));

        ScrollView sv = new ScrollView(this);
        LinearLayout list = Ui.column(this);
        for (int i = 0; i < 2; i++) list.addView(card(i));
        sv.addView(list);
        root.addView(sv, Ui.lp(-1, 0, 1));

        root.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        TextView go = Ui.button(this, "确定", true);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { confirm(); }
        });
        root.addView(go, Ui.lp(-1, -2));

        setContentView(root);
        paint();
    }

    private LinearLayout card(final int m) {
        LinearLayout box = Ui.column(this);
        box.setPadding(Ui.dp(this, 14), Ui.dp(this, 13), Ui.dp(this, 14), Ui.dp(this, 13));
        LinearLayout top = Ui.row(this);
        TextView dot = Ui.text(this, "○", 15, Ui.TEXT3, true);
        top.addView(dot);
        TextView name = Ui.text(this, Skill.name(m), 15, Ui.TEXT, true);
        LinearLayout.LayoutParams nlp = Ui.lp(0, -2, 1);
        nlp.leftMargin = Ui.dp(this, 8);
        top.addView(name, nlp);
        box.addView(top);
        TextView ds = Ui.text(this, Skill.desc(m), 11, Ui.TEXT2, false);
        ds.setLineSpacing(Ui.dp(this, 3), 1f);
        ds.setPadding(Ui.dp(this, 23), Ui.dp(this, 6), 0, 0);
        box.addView(ds);

        box.setTag(new TextView[]{dot});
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

    private void paint() {
        for (int i = 0; i < 2; i++) {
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
        final int s = pick;
        Skill.set(this, s);

        LinearLayout box = Ui.column(this);
        box.setBackgroundColor(Ui.BG);
        box.setGravity(Gravity.CENTER);
        TextView t = Ui.text(this, "正在加载 " + Skill.name(s) + " 界面", 17, Ui.TEXT, true);
        t.setGravity(Gravity.CENTER);
        box.addView(t);
        TextView st = Ui.text(this, "把首页调成「" + Skill.name(s) + "」…", 12, Ui.TEXT3, false);
        st.setGravity(Gravity.CENTER);
        st.setPadding(0, Ui.dp(this, 8), 0, 0);
        box.addView(st);
        setContentView(box);

        h.postDelayed(new Runnable() {
            @Override public void run() {
                Intent i = new Intent(SkillPickerActivity.this, MainActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                finish();
            }
        }, 900);
    }
}
