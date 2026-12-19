package top.cosine.editor;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 教程 · 预览教程页面：上面讲功能和用处，下面直接打开演示页面。
 */
public class TutorialPreviewActivity extends Activity {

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
        TextView note = Ui.text(this, "提示：" + l.note, 11, Ui.TEXT3, false);
        note.setPadding(0, Ui.dp(this, 6), 0, 0);
        root.addView(note);
        root.addView(Ui.space(this, 0, Ui.dp(this, 12)));

        WebView wv = new WebView(this);
        wv.setBackgroundColor(0xFFFFFFFF);
        wv.getSettings().setJavaScriptEnabled(true);
        wv.setWebViewClient(new WebViewClient());
        wv.loadDataWithBaseURL(null, l.html, "text/html", "UTF-8", null);
        root.addView(wv, Ui.lp(-1, 0, 1));

        setContentView(root);
    }
}
