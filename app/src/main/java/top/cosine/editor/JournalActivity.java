package top.cosine.editor;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.List;

/** 操作记录本：时间线、筛选、搜索、成就徽章、导出与清空。 */
public class JournalActivity extends Activity {

    private static final String[] FILTERS = {
            "全部", Journal.ACT_NEW, Journal.ACT_IMPORT, Journal.ACT_TEMPLATE, Journal.ACT_EDIT,
            Journal.ACT_OPEN_PAGE, Journal.ACT_PREVIEW, Journal.ACT_PACK, Journal.ACT_SCORE,
            Journal.ACT_DOWNLOAD, Journal.ACT_SHARE, Journal.ACT_SNAPSHOT
    };

    private String curFilter = "全部";
    private String kw = "";
    private LinearLayout box;
    private LinearLayout chips;
    private TextView countView;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        LinearLayout col = Ui.column(this);
        col.setBackgroundColor(Ui.BG);
        col.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), 0);

        LinearLayout head = Ui.row(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(this, "记录本", 20, Ui.TEXT, true), Ui.lp(0, -2, 1));
        View close = Ui.action(this, "关闭", Ui.TEXT2);
        close.setOnClickListener(v -> finish());
        head.addView(close);
        col.addView(head);

        // 成就条
        List<Achieve.Ach> ach = Achieve.list(this);
        int unlocked = Achieve.unlockedCount(ach);
        TextView achLine = Ui.text(this, "成就徽章  " + unlocked + " / " + ach.size(), 13, Ui.ACCENT_DARK, true);
        col.addView(achLine);

        LinearLayout achRow = Ui.row(this);
        for (Achieve.Ach a : ach) {
            TextView chip = Ui.text(this, (a.unlocked ? "★ " : "☆ ") + a.name, 11,
                    a.unlocked ? Ui.ACCENT : Ui.TEXT3, false);
            chip.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4));
            chip.setBackground(Ui.roundRect(a.unlocked ? Ui.SURFACE2 : Ui.BG, 8, Ui.STROKE, this));
            achRow.addView(chip);
            achRow.addView(Ui.space(this, Ui.dp(this, 8), 0));
        }
        col.addView(achRow);
        col.addView(Ui.space(this, 0, Ui.dp(this, 10)));

        // 搜索
        final EditText search = Ui.input(this, "搜索工程 / 文件 / 网址");
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) {
                kw = s.toString().trim();
                rebuild();
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });
        col.addView(search);

        // 筛选 chips
        chips = Ui.row(this);
        col.addView(chips);
        col.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        rebuildChips();

        countView = Ui.text(this, "", 12, Ui.TEXT3, false);
        col.addView(countView);

        ScrollView sv = new ScrollView(this);
        box = Ui.column(this);
        sv.addView(box);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        // 底部按钮
        LinearLayout btns = Ui.row(this);
        View export = Ui.button(this, "导出文本", false);
        export.setOnClickListener(v -> exportAll());
        View clear = Ui.button(this, "清空记录", false);
        clear.setOnClickListener(v -> confirmClear());
        btns.addView(export, Ui.lp(0, -2, 1));
        btns.addView(Ui.space(this, Ui.dp(this, 10), 0));
        btns.addView(clear, Ui.lp(0, -2, 1));
        col.addView(btns);
        col.addView(Ui.space(this, 0, Ui.dp(this, 14)));

        setContentView(col);
        rebuild();
    }

    private void rebuildChips() {
        chips.removeAllViews();
        for (final String f : FILTERS) {
            TextView c = Ui.text(this, f, 12, f.equals(curFilter) ? 0xFFFFFFFF : Ui.TEXT2, false);
            c.setPadding(Ui.dp(this, 10), Ui.dp(this, 5), Ui.dp(this, 10), Ui.dp(this, 5));
            c.setBackground(Ui.roundRect(f.equals(curFilter) ? Ui.ACCENT : Ui.SURFACE2, 999, Ui.STROKE, this));
            c.setOnClickListener(v -> { curFilter = f; rebuildChips(); rebuild(); });
            chips.addView(c);
            chips.addView(Ui.space(this, Ui.dp(this, 8), 0));
        }
    }

    private void rebuild() {
        box.removeAllViews();
        List<Journal.Entry> all = Journal.list(this);
        int shown = 0;
        for (Journal.Entry e : all) {
            if (!"全部".equals(curFilter) && !curFilter.equals(e.action)) continue;
            if (!kw.isEmpty()) {
                String hay = (e.obj + " " + e.path + " " + e.detail + " " + e.action).toLowerCase();
                if (!hay.contains(kw.toLowerCase())) continue;
            }
            box.addView(entryCard(e));
            shown++;
        }
        countView.setText("共 " + all.size() + " 条，显示 " + shown + " 条");
        if (shown == 0) box.addView(Ui.text(this, "还没有记录，去新建工程或打包试试。", 13, Ui.TEXT3, false));
    }

    private View entryCard(Journal.Entry e) {
        LinearLayout card = Ui.column(this);
        card.setPadding(Ui.dp(this, 13), Ui.dp(this, 12), Ui.dp(this, 13), Ui.dp(this, 12));
        card.setBackground(Ui.roundRect(Ui.SURFACE2, 14, Ui.STROKE, this));

        LinearLayout top = Ui.row(this);
        TextView act = Ui.text(this, e.action, 14, Ui.TEXT, true);
        top.addView(act, Ui.lp(0, -2, 1));
        TextView time = Ui.text(this, e.time, 11, Ui.TEXT3, false);
        top.addView(time);
        card.addView(top);

        if (e.obj != null && !e.obj.isEmpty())
            card.addView(Ui.text(this, e.obj, 13, Ui.ACCENT_DARK, false));
        if (e.path != null && !e.path.isEmpty())
            card.addView(Ui.text(this, "位置：" + e.path, 11, Ui.TEXT3, false));
        if (e.detail != null && !e.detail.isEmpty())
            card.addView(Ui.text(this, e.detail, 12, Ui.TEXT2, false));
        if (e.score != null && !e.score.isEmpty()) {
            card.addView(Ui.space(this, 0, Ui.dp(this, 6)));
            TextView score = Ui.text(this, e.score, 11, Ui.TEXT2, false);
            score.setBackground(Ui.roundRect(Ui.BG, 10, Ui.STROKE, this));
            score.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
            card.addView(score);
        }

        LinearLayout wrap = Ui.column(this);
        wrap.addView(card);
        wrap.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        return wrap;
    }

    private void exportAll() {
        try {
            String text = Journal.exportText(this);
            File dir = Store.ensure(Store.activeOutputDir(this));
            File f = new File(dir, "记录本-导出.txt");
            Store.writeText(f, text);
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("journal", text));
            Ui.toast(this, "已导出：" + f.getName() + "，并复制到剪贴板");
        } catch (Throwable t) {
            Ui.toast(this, "导出失败：" + t.getMessage());
        }
    }

    private void confirmClear() {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "清空全部记录本记录？此操作不可恢复。", 15, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 14)));
        LinearLayout row = Ui.row(this);
        View no = Ui.button(this, "取消", false);
        View yes = Ui.button(this, "清空", true);
        row.addView(no, Ui.lp(0, -2, 1));
        row.addView(Ui.space(this, Ui.dp(this, 10), 0));
        row.addView(yes, Ui.lp(0, -2, 1));
        box.addView(row);
        final Dialog d = Ui.sheet(this, box);
        no.setOnClickListener(v -> d.dismiss());
        yes.setOnClickListener(v -> {
            Journal.clear(this);
            d.dismiss();
            rebuild();
            Ui.toast(this, "记录已清空");
        });
        d.show();
    }
}
