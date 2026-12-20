package top.cosine.editor;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * 模板库：搜索 + 分类筛选，点一个就生成工程并直接进预览。
 *
 * 全部离线，不联网、不下载。搜索同时匹配名称、分类和标签。
 */
public class TplActivity extends Activity {

    private LinearLayout listBox;
    private EditText search;
    private String cat = "全部";
    private int theme = 0;
    private TextView themeBtn;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);

        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);

        LinearLayout head = Ui.row(this);
        head.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 6));
        TextView back = Ui.text(this, "‹ 返回", 14, Ui.TEXT2, true);
        back.setPadding(Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        head.addView(back);
        LinearLayout tt = Ui.column(this);
        tt.addView(Ui.text(this, "模板库", 17, Ui.TEXT, true));
        tt.addView(Ui.text(this, Snippets.all().size() + " 个模板 · 8 套配色 · 全离线", 10, Ui.TEXT3, false));
        LinearLayout.LayoutParams tlp = Ui.lp(0, -2, 1);
        tlp.leftMargin = Ui.dp(this, 8);
        head.addView(tt, tlp);
        themeBtn = Ui.action(this, "配色：" + Snippets.THEMES[0], Ui.ACCENT);
        themeBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickTheme(); }
        });
        head.addView(themeBtn);
        root.addView(head);

        search = Ui.input(this, "搜：登录 / 卡片 / 游戏 / 轮播…");
        LinearLayout.LayoutParams slp = Ui.lp(-1, -2);
        slp.setMargins(Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, 8));
        root.addView(search, slp);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { refresh(); }
            @Override public void afterTextChanged(Editable s) { }
        });

        LinearLayout cats = Ui.row(this);
        cats.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), Ui.dp(this, 8));
        final LinearLayout catRow = cats;
        for (final String c : Snippets.CATS) {
            TextView chip = Ui.text(this, c, 11, c.equals(cat) ? 0xFFFFFFFF : Ui.TEXT2, c.equals(cat));
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(Ui.dp(this, 10), Ui.dp(this, 7), Ui.dp(this, 10), Ui.dp(this, 7));
            chip.setBackground(Ui.roundRect(c.equals(cat) ? Ui.ACCENT : Ui.SURFACE2, 10,
                    c.equals(cat) ? Ui.ACCENT : Ui.STROKE, this));
            LinearLayout.LayoutParams lp = Ui.lp(0, -2, 1);
            lp.rightMargin = Ui.dp(this, 5);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    cat = c;
                    for (int i = 0; i < catRow.getChildCount(); i++) {
                        TextView t = (TextView) catRow.getChildAt(i);
                        boolean on = t.getText().toString().equals(cat);
                        t.setTextColor(on ? 0xFFFFFFFF : Ui.TEXT2);
                        t.setBackground(Ui.roundRect(on ? Ui.ACCENT : Ui.SURFACE2, 10,
                                on ? Ui.ACCENT : Ui.STROKE, TplActivity.this));
                    }
                    refresh();
                }
            });
            catRow.addView(chip, lp);
        }
        ScrollView catScroll = new ScrollView(this);
        catScroll.setHorizontalScrollBarEnabled(false);
        catScroll.addView(cats);
        root.addView(catScroll, Ui.lp(-1, -2));

        ScrollView sv = new ScrollView(this);
        listBox = Ui.column(this);
        listBox.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), Ui.dp(this, 24));
        sv.addView(listBox);
        root.addView(sv, Ui.lp(-1, 0, 1));

        setContentView(root);
        refresh();
    }

    private void refresh() {
        String q = search == null ? "" : search.getText().toString();
        List<Snippets.Tpl> hits = Snippets.search(cat, q);
        listBox.removeAllViews();
        TextView tip = Ui.text(this, hits.size() + " 个结果" + (q.isEmpty() ? "" : "（搜「" + q + "」）"),
                11, Ui.TEXT3, false);
        tip.setPadding(0, 0, 0, Ui.dp(this, 8));
        listBox.addView(tip);
        if (hits.isEmpty()) {
            listBox.addView(Ui.text(this, "没搜到。换个词，比如「列表」「表单」「游戏」。", 13, Ui.TEXT2, false));
            return;
        }
        for (final Snippets.Tpl t : hits) {
            LinearLayout card = Ui.row(this);
            card.setPadding(Ui.dp(this, 14), Ui.dp(this, 13), Ui.dp(this, 14), Ui.dp(this, 13));
            card.setBackground(Ui.roundRect(Ui.SURFACE, 13, Ui.STROKE, this));
            LinearLayout col = Ui.column(this);
            col.addView(Ui.text(this, t.name, 14, Ui.TEXT, true));
            col.addView(Ui.text(this, t.cat + " · " + t.tags, 10, Ui.TEXT3, false));
            card.addView(col, Ui.lp(0, -2, 1));
            TextView go = Ui.text(this, "生成", 12, Ui.ACCENT, true);
            go.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), 0, Ui.dp(this, 6));
            card.addView(go);
            card.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { make(t); }
            });
            LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
            lp.bottomMargin = Ui.dp(this, 8);
            listBox.addView(card, lp);
        }
    }

    private void pickTheme() {
        Ui.choice(this, "配色", Snippets.THEMES, Snippets.THEMES[theme], new Ui.OnPick() {
            @Override public void onPick(String v) {
                for (int i = 0; i < Snippets.THEMES.length; i++) {
                    if (Snippets.THEMES[i].equals(v)) theme = i;
                }
                themeBtn.setText("配色：" + Snippets.THEMES[theme]);
            }
        });
    }

    private void make(Snippets.Tpl t) {
        String name = "模板-" + t.name;
        int n = 2;
        while (Store.find(this, name) != null) {
            name = "模板-" + t.name + n;
            n++;
        }
        String pkg = "top.cosine.t" + (System.currentTimeMillis() % 1000000);
        Store.Project p = Store.create(this, name, pkg, "");
        try {
            Store.writeText(p.mainFile(), Snippets.build(t, theme));
        } catch (Throwable e) {
            toast("写文件失败：" + e.getMessage());
            return;
        }
        toast("已生成工程：" + name);
        try {
            Intent i = new Intent(this, PreviewActivity.class);
            i.putExtra("project", name);
            startActivity(i);
        } catch (Throwable ignored) { }
    }

    private void toast(String s) {
        android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show();
    }
}