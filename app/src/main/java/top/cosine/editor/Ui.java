package top.cosine.editor;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 统一的界面工具类：颜色、尺寸、控件构造。 */
public final class Ui {
    public static final int BG = 0xFFFFFFFF;
    public static final int SURFACE = 0xFFFFFFFF;
    public static final int SURFACE2 = 0xFFF4F6F9;
    public static final int STROKE = 0xFFE4E8EF;
    public static final int TEXT = 0xFF10131A;
    public static final int TEXT2 = 0xFF5B6272;
    public static final int TEXT3 = 0xFF9AA0AE;
    public static int ACCENT = 0xFF2F6BFF;
    public static int ACCENT_DARK = 0xFF1E4FD1;
    public static final int DANGER = 0xFFD64545;

    private Ui() {}

    /** 全局界面缩放，开发者面板可调。 */
    public static float scale = 1f;

    /** 主题色：蓝、绿、紫、橙。 */
    public static final int[] ACCENTS = {0xFF2F6BFF, 0xFF1F9D63, 0xFF7B5CFF, 0xFFE07B12};
    public static final String[] ACCENT_NAMES = {"蓝", "绿", "紫", "橙"};

    /** 一句短提示，给没有 Activity 的静态工具用。 */
    public static void toast(Context c, String s) {
        try {
            android.widget.Toast.makeText(c, s, android.widget.Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) { }
    }

    public static void setAccent(int c) {
        ACCENT = c;
        int r = (int) (((c >> 16) & 0xFF) * 0.78f);
        int g = (int) (((c >> 8) & 0xFF) * 0.78f);
        int b = (int) ((c & 0xFF) * 0.78f);
        ACCENT_DARK = 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    public static void loadAccent(android.content.Context c) {
        setAccent(c.getSharedPreferences("cosine", android.content.Context.MODE_PRIVATE)
                .getInt("accentColor", ACCENT));
    }

    public static int dp(Context c, float v) {
        return (int) (TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v * scale,
                c.getResources().getDisplayMetrics()) + 0.5f);
    }

    public static GradientDrawable roundRect(int color, float radiusDp, Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    public static GradientDrawable roundRect(int color, float radiusDp, int strokeColor, Context c) {
        GradientDrawable d = roundRect(color, radiusDp, c);
        d.setStroke(dp(c, 1), strokeColor);
        return d;
    }

    public static GradientDrawable circle(int color, Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setIncludeFontPadding(false);
        return t;
    }

    public static TextView title(Context c, String s) {
        TextView t = text(c, s, 20, TEXT, true);
        return t;
    }

    public static TextView label(Context c, String s) {
        return text(c, s, 13, TEXT2, false);
    }

    public static Button button(Context c, String s, boolean primary) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTextColor(primary ? 0xFFFFFFFF : TEXT);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(primary ? roundRect(ACCENT, 10, c) : roundRect(SURFACE2, 10, STROKE, c));
        b.setPadding(dp(c, 16), dp(c, 10), dp(c, 16), dp(c, 10));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setStateListAnimator(null);
        return b;
    }

    /** 顶部工具栏式文字按钮。 */
    public static TextView action(Context c, String s, int color) {
        TextView t = text(c, s, 13, color, true);
        int p = dp(c, 10);
        t.setPadding(p, p, p, p);
        return t;
    }

    public static EditText input(Context c, String hint) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setHintTextColor(TEXT3);
        e.setTextColor(TEXT);
        e.setTextSize(14);
        e.setBackground(roundRect(SURFACE2, 10, STROKE, c));
        e.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));
        e.setSingleLine(true);
        return e;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lp(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    public static Space space(Context c, int w, int h) {
        Space s = new Space(c, w, h);
        return s;
    }

    public static void divider(LinearLayout parent, Context c) {
        View v = new View(c);
        v.setBackgroundColor(STROKE);
        LinearLayout.LayoutParams p = lp(-1, Math.max(1, dp(c, 0.6f)));
        parent.addView(v, p);
    }

    public static void fullScreen(Activity a) {
        a.getWindow().setStatusBarColor(BG);
        a.getWindow().setNavigationBarColor(BG);
        int flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        a.getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    public static ImageView icon(Context c, int resId, int sizeDp, int tint) {
        ImageView v = new ImageView(c);
        v.setImageResource(resId);
        if (tint != 0) v.setColorFilter(tint);
        LinearLayout.LayoutParams p = lp(dp(c, sizeDp), dp(c, sizeDp));
        v.setLayoutParams(p);
        return v;
    }

    public static FrameLayout.LayoutParams flp(int w, int h, int gravity) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w, h);
        p.gravity = gravity;
        return p;
    }

    public interface OnPick {
        void onPick(String value);
    }

    /** 底部弹出的圆角面板。内容超过屏幕就自己变可滚动，保证下面的选项够得着。 */
    public static android.app.Dialog sheet(Context c, View content) {
        android.app.Dialog d = new android.app.Dialog(c);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(c);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(c, 20), dp(c, 20), dp(c, 20), dp(c, 20));
        wrap.setBackground(roundRect(SURFACE, 18, STROKE, c));
        // 屏幕高度 72% 封顶，超了就能滑
        android.widget.ScrollView sv = new android.widget.ScrollView(c);
        sv.setVerticalScrollBarEnabled(true);
        sv.setOverScrollMode(View.OVER_SCROLL_ALWAYS);
        sv.addView(content, new android.widget.FrameLayout.LayoutParams(-1, -2));
        int maxH = (int) (c.getResources().getDisplayMetrics().heightPixels * 0.72f);
        wrap.addView(sv, new LinearLayout.LayoutParams(-1, maxH > 0 ? maxH : -2));
        d.setContentView(wrap);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setDimAmount(0.55f);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.gravity = Gravity.BOTTOM;
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            w.setAttributes(lp);
        }
        d.show();
        Window w2 = d.getWindow();
        if (w2 != null) {
            w2.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w2.setGravity(Gravity.BOTTOM);
            View decor = w2.getDecorView();
            decor.setPadding(dp(c, 10), 0, dp(c, 10), dp(c, 14));
        }
        return d;
    }

    /** 单选列表弹窗。 */
    public static android.app.Dialog choice(Context c, String title, String[] items, String current, final OnPick pick) {
        LinearLayout box = column(c);
        box.addView(text(c, title, 16, TEXT, true));
        box.addView(space(c, 0, dp(c, 12)));
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout list = column(c);
        final android.app.Dialog[] holder = new android.app.Dialog[1];
        for (final String item : items) {
            LinearLayout row = row(c);
            row.setPadding(dp(c, 2), dp(c, 13), dp(c, 2), dp(c, 13));
            TextView label = text(c, item, 14, item.equals(current) ? ACCENT : TEXT, item.equals(current));
            row.addView(label, lp(0, -2, 1));
            if (item.equals(current)) row.addView(text(c, "已选", 11, ACCENT, true));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    pick.onPick(item);
                    if (holder[0] != null) holder[0].dismiss();
                }
            });
            list.addView(row, lp(-1, -2));
        }
        sv.addView(list, new android.widget.FrameLayout.LayoutParams(-1, -2));
        box.addView(sv, lp(-1, dp(c, 340)));
        holder[0] = sheet(c, box);
        return holder[0];
    }

    public static int blend(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = (int) (ar + (br - ar) * t);
        int g = (int) (ag + (bg - ag) * t);
        int bl = (int) (ab + (bb - ab) * t);
        return Color.rgb(r, g, bl);
    }

    /** 迷你 Space 控件，避免依赖。 */
    public static class Space extends View {
        public Space(Context c, int w, int h) {
            super(c);
            setLayoutParams(new ViewGroup.LayoutParams(w, h));
        }

        @Override protected void onMeasure(int a, int b) {
            int w = getLayoutParams().width, h = getLayoutParams().height;
            setMeasuredDimension(w > 0 ? w : 0, h > 0 ? h : 0);
        }
    }
}
