package top.cosine.editor;

import android.app.Activity;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 教程 · 代码教程页面：上面讲这段代码的作用，下面进代码编辑器看带注释的源码。
 */
public class TutorialCodeActivity extends Activity {

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);

        int idx = getIntent().getIntExtra("index", 0);
        Tutorial.Lesson l = Tutorial.lessons()[idx];

        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        root.setPadding(Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 16));

        root.addView(Ui.text(this, l.title, 19, Ui.TEXT, true));
        TextView intro = Ui.text(this, l.intro, 12, Ui.TEXT2, false);
        intro.setLineSpacing(Ui.dp(this, 3), 1f);
        intro.setPadding(0, Ui.dp(this, 8), 0, 0);
        root.addView(intro);
        TextView note = Ui.text(this, "代码说明：" + l.note, 11, Ui.TEXT3, false);
        note.setPadding(0, Ui.dp(this, 6), 0, 0);
        root.addView(note);
        root.addView(Ui.space(this, 0, Ui.dp(this, 12)));

        CodeEditor editor = new CodeEditor(this);
        editor.setMode("html");
        editor.setText(l.code);
        editor.bindHistory("tutorial-" + idx);
        root.addView(editor, Ui.lp(-1, 0, 1));

        setContentView(root);
    }
}
