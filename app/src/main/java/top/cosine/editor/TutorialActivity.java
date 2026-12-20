package top.cosine.editor;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 新手教程目录。先选看法：
 *  - 预览教程页面：看功能演示和用处；
 *  - 代码教程页面：进代码编辑器，看带注释的代码。
 * 再点具体课程。
 */
public class TutorialActivity extends Activity {

    /** 0 = 预览教程页面，1 = 代码教程页面。 */
    private int mode = 0;
    private TextView[] chips;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);

        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        root.setPadding(Ui.dp(this, 18), Ui.dp(this, 22), Ui.dp(this, 18), Ui.dp(this, 18));

        root.addView(Ui.text(this, "新手教程", 22, Ui.TEXT, true));
        root.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        root.addView(Ui.text(this, "先选一种看法，再点课程。看不懂代码就先用预览教程页面。", 12, Ui.TEXT3, false));
        root.addView(Ui.space(this, 0, Ui.dp(this, 14)));

        // 看法切换
        LinearLayout modes = Ui.row(this);
        chips = new TextView[2];
        String[] names = {"预览教程页面", "代码教程页面"};
        for (int i = 0; i < 2; i++) {
            final int m = i;
            TextView chip = Ui.text(this, names[i], 13, Ui.TEXT2, true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
            LinearLayout.LayoutParams lp = Ui.lp(0, -2, 1);
            lp.rightMargin = Ui.dp(this, 8);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    mode = m;
                    paint();
                }
            });
            modes.addView(chip);
            chips[i] = chip;
        }
        root.addView(modes);
        root.addView(Ui.space(this, 0, Ui.dp(this, 14)));

        ScrollView sv = new ScrollView(this);
        LinearLayout list = Ui.column(this);
        Tutorial.Lesson[] lessons = Tutorial.lessons();
        for (int i = 0; i < lessons.length; i++) {
            list.addView(lessonCard(lessons[i], i));
        }
        sv.addView(list);
        root.addView(sv, Ui.lp(-1, 0, 1));

        setContentView(root);
        paint();
    }

    private LinearLayout lessonCard(Tutorial.Lesson l, final int index) {
        LinearLayout box = Ui.column(this);
        box.setPadding(Ui.dp(this, 14), Ui.dp(this, 13), Ui.dp(this, 14), Ui.dp(this, 13));
        box.setBackground(Ui.roundRect(Ui.SURFACE, 14, Ui.STROKE, this));
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.bottomMargin = Ui.dp(this, 10);
        box.setLayoutParams(lp);

        LinearLayout top = Ui.row(this);
        TextView name = Ui.text(this, l.title, 15, Ui.TEXT, true);
        top.addView(name, Ui.lp(0, -2, 1));
        TextView arrow = Ui.text(this, "›", 20, Ui.TEXT3, false);
        top.addView(arrow);
        box.addView(top);

        TextView ds = Ui.text(this, l.intro, 11, Ui.TEXT2, false);
        ds.setLineSpacing(Ui.dp(this, 3), 1f);
        ds.setPadding(0, Ui.dp(this, 6), 0, 0);
        box.addView(ds);

        box.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i;
                if (mode == 0) i = new Intent(TutorialActivity.this, TutorialPreviewActivity.class);
                else i = new Intent(TutorialActivity.this, TutorialCodeActivity.class);
                i.putExtra("index", index);
                startActivity(i);
            }
        });
        return box;
    }

    private void paint() {
        for (int i = 0; i < 2; i++) {
            TextView c = chips[i];
            if (c == null) continue;
            boolean on = i == mode;
            c.setTextColor(on ? 0xFFFFFFFF : Ui.TEXT2);
            c.setTypeface(null, on ? Typeface.BOLD : Typeface.NORMAL);
            c.setBackground(Ui.roundRect(on ? Ui.ACCENT : Ui.SURFACE2, 12,
                    on ? Ui.ACCENT : Ui.STROKE, this));
        }
    }
}
