package top.cosine.editor;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 高级色盘：多色相、多明度，支持自定义十六进制颜色。 */
public final class Palette {

    public interface OnColor {
        void onColor(int color);
    }

    private Palette() {
    }

    /** 生成色盘：12 组色相，每组 6 档明度。 */
    private static int[] build() {
        int[] hues = {0, 20, 40, 60, 90, 160, 175, 190, 215, 250, 275, 310};
        float[] lights = {0.22f, 0.34f, 0.46f, 0.58f, 0.72f, 0.86f};
        int[] out = new int[hues.length * lights.length];
        int k = 0;
        for (int h : hues) {
            for (float l : lights) {
                out[k++] = hsl(h, 0.62f, l);
            }
        }
        return out;
    }

    private static int hsl(int h, float s, float l) {
        float c = (1 - Math.abs(2 * l - 1)) * s;
        float x = c * (1 - Math.abs((h / 60f) % 2 - 1));
        float m = l - c / 2f;
        float r, g, b;
        if (h < 60) { r = c; g = x; b = 0; }
        else if (h < 120) { r = x; g = c; b = 0; }
        else if (h < 180) { r = 0; g = c; b = x; }
        else if (h < 240) { r = 0; g = x; b = c; }
        else if (h < 300) { r = x; g = 0; b = c; }
        else { r = c; g = 0; b = x; }
        return Color.rgb((int) ((r + m) * 255), (int) ((g + m) * 255), (int) ((b + m) * 255));
    }

    public static Dialog show(Context c, String title, int current, final OnColor pick) {
        LinearLayout box = Ui.column(c);
        box.addView(Ui.text(c, title, 16, Ui.TEXT, true));
        box.addView(Ui.space(c, 0, Ui.dp(c, 12)));

        LinearLayout previewRow = Ui.row(c);
        final View preview = new View(c);
        LinearLayout.LayoutParams pp = Ui.lp(Ui.dp(c, 40), Ui.dp(c, 40));
        pp.rightMargin = Ui.dp(c, 12);
        preview.setLayoutParams(pp);
        preview.setBackground(Ui.roundRect(current, 10, Ui.STROKE, c));
        previewRow.addView(preview);
        final EditText hex = Ui.input(c, "#RRGGBB");
        hex.setText(String.format("#%06X", 0xFFFFFF & current));
        previewRow.addView(hex, Ui.lp(0, -2, 1));
        box.addView(previewRow);

        box.addView(Ui.space(c, 0, Ui.dp(c, 14)));

        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        GridLayout grid = new GridLayout(c);
        grid.setColumnCount(6);
        int size = Ui.dp(c, 40);
        int gap = Ui.dp(c, 8);
        int[] colors = build();
        final int[] chosen = new int[]{current};
        for (final int color : colors) {
            View sw = new View(c);
            GradientDrawable bg = Ui.roundRect(color, 9, c);
            if (color == current) bg.setStroke(Ui.dp(c, 2), 0xFFFFFFFF);
            sw.setBackground(bg);
            GridLayout.LayoutParams gp = new GridLayout.LayoutParams();
            gp.width = size;
            gp.height = size;
            gp.setMargins(0, 0, gap, gap);
            sw.setLayoutParams(gp);
            sw.setTag(color);
            sw.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    chosen[0] = color;
                    preview.setBackground(Ui.roundRect(color, 10, Ui.STROKE, c));
                    hex.setText(String.format("#%06X", 0xFFFFFF & color));
                    for (int i = 0; i < grid.getChildCount(); i++) {
                        View child = grid.getChildAt(i);
                        Object tag = child.getTag();
                        if (!(tag instanceof Integer)) continue;
                        GradientDrawable b = Ui.roundRect((Integer) tag, 9, c);
                        if ((Integer) tag == color) b.setStroke(Ui.dp(c, 2), 0xFFFFFFFF);
                        child.setBackground(b);
                    }
                    GradientDrawable sel = Ui.roundRect(color, 9, c);
                    sel.setStroke(Ui.dp(c, 2), 0xFFFFFFFF);
                    v.setBackground(sel);
                }
            });
            grid.addView(sw);
        }
        sv.addView(grid);
        LinearLayout.LayoutParams sp = Ui.lp(-1, Ui.dp(c, 240));
        box.addView(sv, sp);

        box.addView(Ui.space(c, 0, Ui.dp(c, 16)));
        LinearLayout actions = Ui.row(c);
        TextView cancel = Ui.action(c, "取消", Ui.TEXT2);
        TextView ok = Ui.action(c, "使用此颜色", Ui.ACCENT);
        actions.addView(cancel, Ui.lp(0, -2, 1));
        actions.addView(ok);
        box.addView(actions);

        final Dialog d = Ui.sheet(c, box);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int color = chosen[0];
                String text = hex.getText().toString().trim();
                if (text.matches("#?[0-9a-fA-F]{6}")) {
                    if (!text.startsWith("#")) text = "#" + text;
                    color = Color.parseColor(text);
                }
                pick.onColor(color);
                d.dismiss();
            }
        });
        return d;
    }
}
