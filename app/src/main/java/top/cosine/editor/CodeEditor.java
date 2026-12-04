package top.cosine.editor;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;
import android.text.Editable;
import android.text.Spannable;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.ArrayDeque;
import java.util.Deque;

/** 带行号、撤销重做和轻量语法着色的代码编辑器。 */
public class CodeEditor extends FrameLayout {

    public interface Listener {
        void onStats(int lines, int chars, int line, int column);
    }

    private final EditText code;
    private final TextView gutter;
    private final Deque<Snapshot> undo = new ArrayDeque<>();
    private final Deque<Snapshot> redo = new ArrayDeque<>();
    private Listener listener;
    private Runnable dirtyListener;
    private boolean autoPair = true;
    private boolean autoIndent = true;
    private boolean highlightEnabled = true;
    private String historyKey;
    private String mode = "html";
    private float fontSizeSp = 13.5f;
    private boolean dark = false;
    private static final java.util.HashMap<String, java.util.ArrayList<String>> UNDO_MEM = new java.util.HashMap<>();
    private static final java.util.HashMap<String, java.util.ArrayList<String>> REDO_MEM = new java.util.HashMap<>();
    private String lastSnapshot = "";
    private boolean applying = false;

    private static class Snapshot {
        String text;
        int start, end;

        Snapshot(String t, int s, int e) {
            text = t;
            start = s;
            end = e;
        }
    }

    public CodeEditor(Context c) {
        super(c);
        setBackgroundColor(0xFFFFFFFF);

        gutter = new TextView(c);
        gutter.setTextColor(0xFFA7AEBC);
        gutter.setTextSize(13.5f);
        gutter.setTypeface(Typeface.MONOSPACE);
        gutter.setGravity(Gravity.TOP | Gravity.END);
        gutter.setPadding(0, Ui.dp(c, 14), Ui.dp(c, 8), 0);
        gutter.setLineSpacing(0, 1f);
        gutter.setIncludeFontPadding(false);

        code = new EditText(c);
        code.setBackgroundColor(0x00000000);
        code.setTextColor(0xFF1B1F27);
        code.setTextSize(13.5f);
        code.setTypeface(Typeface.MONOSPACE);
        code.setGravity(Gravity.TOP | Gravity.START);
        code.setPadding(Ui.dp(c, 54), Ui.dp(c, 14), Ui.dp(c, 14), Ui.dp(c, 40));
        code.setLineSpacing(0, 1f);
        code.setIncludeFontPadding(false);
        code.setHorizontallyScrolling(true);
        code.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        code.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        code.setVerticalScrollBarEnabled(true);
        code.setHorizontalScrollBarEnabled(true);
        code.setOverScrollMode(View.OVER_SCROLL_NEVER);
        code.setHighlightColor(0x332F6BFF);

        addView(code, new FrameLayout.LayoutParams(-1, -1));
        gutter.setClickable(false);
        gutter.setFocusable(false);
        addView(gutter, new FrameLayout.LayoutParams(Ui.dp(c, 46), -1));

        code.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (applying || !autoPair || count != 1 || before != 0) return;
                if (start < 0 || start >= s.length()) return;
                char ch = s.charAt(start);
                try {
                    if (ch == '\n' && autoIndent) {
                        int lineStart = start - 1;
                        while (lineStart >= 0 && s.charAt(lineStart) != '\n') lineStart--;
                        lineStart++;
                        StringBuilder indent = new StringBuilder();
                        int i = lineStart;
                        while (i <= start - 1 && (s.charAt(i) == ' ' || s.charAt(i) == '\t')) {
                            indent.append(s.charAt(i));
                            i++;
                        }
                        if (indent.length() > 0) insertAt(start + 1, indent.toString());
                    } else if (ch == '{' || ch == '(' || ch == '[' || ch == '"' || ch == '\'') {
                        char close = ch == '{' ? '}' : ch == '(' ? ')' : ch == '[' ? ']' : ch;
                        CharSequence after = s.subSequence(start + 1, s.length());
                        if (after.length() == 0 || after.charAt(0) != close) {
                            insertAt(start + 1, String.valueOf(close));
                            code.setSelection(start + 1);
                        }
                    }
                } catch (Exception ignored) {
                }
            }

            @Override public void afterTextChanged(Editable s) {
                updateGutter();
                notifyStats();
                if (applying) return;
                if (dirtyListener != null) dirtyListener.run();
                scheduleSnapshot();
                scheduleHighlight();
            }
        });

        if (Build.VERSION.SDK_INT >= 23) {
            code.setOnScrollChangeListener(new View.OnScrollChangeListener() {
                @Override public void onScrollChange(View v, int x, int y, int ox, int oy) {
                    gutter.setTranslationY(-y);
                }
            });
        }
        code.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                notifyStats();
            }
        });
    }

    public EditText input() {
        return code;
    }

    private void insertAt(int pos, String text) {
        Editable e = code.getText();
        if (pos < 0 || pos > e.length()) return;
        applying = true;
        e.insert(pos, text);
        applying = false;
    }

    public void setAutoPair(boolean on) {
        autoPair = on;
    }

    public boolean isAutoPair() {
        return autoPair;
    }

    /** 自动缩进开关：回车后跟随上一行缩进。 */
    public void setAutoIndent(boolean on) {
        autoIndent = on;
    }

    public boolean isAutoIndent() {
        return autoIndent;
    }

    /** 语法高亮开关。 */
    public void setHighlight(boolean on) {
        highlightEnabled = on;
        if (!on) {
            Editable e = code.getText();
            ForegroundColorSpan[] old = e.getSpans(0, e.length(), ForegroundColorSpan.class);
            for (ForegroundColorSpan o : old) e.removeSpan(o);
        } else {
            highlightNow();
        }
    }

    public boolean isHighlight() {
        return highlightEnabled;
    }

    /** 文本有改动时回调，用于自动保存。 */
    public void setDirtyListener(Runnable r) {
        dirtyListener = r;
    }

    /** 从 from 开始查找，找不到则从头再找；返回命中起点，-1 表示没有。 */
    public int findNext(String q, int from) {
        if (q == null || q.length() == 0) return -1;
        String t = code.getText().toString();
        int at = t.indexOf(q, Math.max(0, from));
        if (at < 0) at = t.indexOf(q);
        if (at < 0) return -1;
        code.requestFocus();
        code.setSelection(at, Math.min(at + q.length(), t.length()));
        return at;
    }

    /** 全部替换，返回替换次数。 */
    public int replaceAll(String q, String r) {
        if (q == null || q.length() == 0) return 0;
        String t = code.getText().toString();
        if (t.indexOf(q) < 0) return 0;
        int n = 0;
        String out = t;
        while (out.contains(q) && n < 10000) {
            out = out.replace(q, r == null ? "" : r);
            n++;
            break;
        }
        int hits = 0, idx = 0;
        while ((idx = t.indexOf(q, idx)) >= 0) {
            hits++;
            idx += q.length();
        }
        setText(out);
        return hits;
    }

    public void setListener(Listener l) {
        listener = l;
        notifyStats();
    }

    public void setText(String text) {
        applying = true;
        code.setText(text == null ? "" : text);
        code.setSelection(0);
        applying = false;
        lastSnapshot = code.getText().toString();
        undo.clear();
        redo.clear();
        updateGutter();
        highlightNow();
        notifyStats();
    }

    public String getText() {
        return code.getText().toString();
    }

    private void updateGutter() {
        int lines = countLines(code.getText());
        StringBuilder sb = new StringBuilder(lines * 3);
        for (int i = 1; i <= lines; i++) {
            sb.append(i);
            if (i < lines) sb.append('\n');
        }
        gutter.setText(sb.toString());
    }

    private int countLines(CharSequence s) {
        int n = 1;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == '\n') n++;
        return n;
    }

    private void notifyStats() {
        if (listener == null) return;
        Editable e = code.getText();
        int lines = countLines(e);
        int sel = code.getSelectionStart();
        int line = 1, col = 1;
        int max = Math.min(Math.max(sel, 0), e.length());
        for (int i = 0; i < max; i++) {
            if (e.charAt(i) == '\n') {
                line++;
                col = 1;
            } else {
                col++;
            }
        }
        listener.onStats(lines, e.length(), line, col);
    }

    /** 绑定文件路径：撤销记录在进程内跨文件保留，切文件再回来还能撤销。 */
    public void bindHistory(String key) {
        historyKey = key;
        java.util.ArrayList<String> u = UNDO_MEM.get(key);
        java.util.ArrayList<String> r = REDO_MEM.get(key);
        if (u != null) {
            undo.clear();
            for (String t : u) undo.push(new Snapshot(t, 0, 0));
            redo.clear();
            if (r != null) for (String t : r) redo.push(new Snapshot(t, 0, 0));
        }
    }

    private void persistHistory() {
        if (historyKey == null) return;
        java.util.ArrayList<String> u = new java.util.ArrayList<>();
        for (Snapshot s : undo) {
            u.add(0, s.text);
            if (u.size() >= 60) break;
        }
        java.util.ArrayList<String> r = new java.util.ArrayList<>();
        for (Snapshot s : redo) {
            r.add(0, s.text);
            if (r.size() >= 60) break;
        }
        UNDO_MEM.put(historyKey, u);
        REDO_MEM.put(historyKey, r);
    }

    private void scheduleSnapshot() {
        code.removeCallbacks(snapTask);
        code.postDelayed(snapTask, 450);
    }

    private final Runnable snapTask = new Runnable() {
        @Override public void run() {
            String now = code.getText().toString();
            if (now.equals(lastSnapshot)) return;
            undo.push(new Snapshot(lastSnapshot, 0, 0));
            if (undo.size() > 120) undo.removeLast();
            lastSnapshot = now;
            redo.clear();
            persistHistory();
        }
    };

    private void scheduleHighlight() {
        code.removeCallbacks(hlTask);
        code.postDelayed(hlTask, 180);
    }

    private final Runnable hlTask = new Runnable() {
        @Override public void run() {
            highlightNow();
        }
    };

    public void undo() {
        if (undo.isEmpty()) return;
        Snapshot s = undo.pop();
        redo.push(new Snapshot(code.getText().toString(), code.getSelectionStart(), code.getSelectionEnd()));
        apply(s);
        persistHistory();
    }

    public void redo() {
        if (redo.isEmpty()) return;
        Snapshot s = redo.pop();
        undo.push(new Snapshot(code.getText().toString(), code.getSelectionStart(), code.getSelectionEnd()));
        apply(s);
        persistHistory();
    }

    public boolean canUndo() { return !undo.isEmpty(); }

    public boolean canRedo() { return !redo.isEmpty(); }

    private void apply(Snapshot s) {
        applying = true;
        code.setText(s.text);
        int len = code.getText().length();
        int st = Math.min(s.start, len);
        int en = Math.min(s.end, len);
        if (st < 0) st = len;
        if (en < st) en = st;
        code.setSelection(st, en);
        applying = false;
        lastSnapshot = code.getText().toString();
        updateGutter();
        highlightNow();
        notifyStats();
    }

    /** 按扩展名切换高亮规则：html 走标签着色，js/css 走关键字着色。 */
    public void setMode(String m) {
        mode = m == null ? "html" : m;
        highlightNow();
    }

    public void setFontSize(float sp) {
        fontSizeSp = Math.max(10f, Math.min(24f, sp));
        code.setTextSize(fontSizeSp);
        gutter.setTextSize(fontSizeSp);
        gutter.setPadding(0, Ui.dp(getContext(), 14), Ui.dp(getContext(), 8), 0);
    }

    public float getFontSize() {
        return fontSizeSp;
    }

    public void setDark(boolean on) {
        dark = on;
        setBackgroundColor(on ? 0xFF15181F : 0xFFFFFFFF);
        code.setTextColor(on ? 0xFFE6E9F0 : 0xFF1B1F27);
        gutter.setTextColor(on ? 0xFF6E7788 : 0xFFA7AEBC);
        code.setHighlightColor(on ? 0x553B6BFF : 0x332F6BFF);
        highlightNow();
    }

    public boolean isDark() {
        return dark;
    }

    private void highlightNow() {
        if (!highlightEnabled) return;
        Editable e = code.getText();
        if (e.length() > 30000) return;
        if ("js".equals(mode) || "css".equals(mode)) {
            highlightCode(e, "css".equals(mode));
            return;
        }
        ForegroundColorSpan[] old = e.getSpans(0, e.length(), ForegroundColorSpan.class);
        for (ForegroundColorSpan o : old) e.removeSpan(o);
        String s = e.toString();
        int n = s.length();
        int i = 0;
        int STR = 0xFF1F7A45, TAG = 0xFF1E63D6, ATTR = 0xFFB26A00, COMMENT = 0xFF9AA0AE, NUM = 0xFFB7591B;
        while (i < n) {
            char ch = s.charAt(i);
            if (ch == '<' && i + 3 < n && s.startsWith("<!--", i)) {
                int end = s.indexOf("-->", i);
                end = end < 0 ? n : end + 3;
                e.setSpan(new ForegroundColorSpan(COMMENT), i, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                i = end;
            } else if (ch == '<') {
                int end = s.indexOf('>', i);
                end = end < 0 ? n : end + 1;
                int j = i + 1;
                while (j < end && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '/' || s.charAt(j) == '!' || s.charAt(j) == '-')) j++;
                e.setSpan(new ForegroundColorSpan(TAG), i, j, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                // 属性名
                int k = j;
                while (k < end) {
                    char c2 = s.charAt(k);
                    if (Character.isLetter(c2) || c2 == '-' || c2 == '_') {
                        int st = k;
                        while (k < end && (Character.isLetterOrDigit(s.charAt(k)) || s.charAt(k) == '-' || s.charAt(k) == '_' || s.charAt(k) == ':')) k++;
                        e.setSpan(new ForegroundColorSpan(ATTR), st, k, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                    } else {
                        k++;
                    }
                }
                i = end;
            } else if (ch == '"' || ch == '\'') {
                int end = i + 1;
                while (end < n && s.charAt(end) != ch) {
                    if (s.charAt(end) == '\n') break;
                    end++;
                }
                end = Math.min(end + 1, n);
                e.setSpan(new ForegroundColorSpan(STR), i, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                i = end;
            } else {
                i++;
            }
        }
    }

    /** JS / CSS 关键字着色。 */
    private void highlightCode(Editable e, boolean css) {
        ForegroundColorSpan[] old = e.getSpans(0, e.length(), ForegroundColorSpan.class);
        for (ForegroundColorSpan o : old) e.removeSpan(o);
        String s = e.toString();
        int n = s.length();
        int STR = 0xFF1F7A45, KEY = 0xFF1E63D6, COM = 0xFF9AA0AE, NUM = 0xFFB7591B;
        String[] kw = css
                ? new String[]{"color", "background", "display", "margin", "padding", "font",
                        "border", "flex", "grid", "position", "width", "height", "top", "left",
                        "right", "bottom", "transform", "transition", "opacity", "z-index"}
                : new String[]{"function", "return", "var", "let", "const", "if", "else", "for",
                        "while", "class", "new", "this", "import", "export", "async", "await",
                        "try", "catch", "throw", "typeof", "instanceof", "null", "undefined",
                        "true", "false", "switch", "case", "break", "continue", "document", "window"};
        int i = 0;
        while (i < n) {
            char ch = s.charAt(i);
            if (ch == '/' && i + 1 < n && s.charAt(i + 1) == '/') {
                int end = s.indexOf('\n', i);
                end = end < 0 ? n : end;
                e.setSpan(new ForegroundColorSpan(COM), i, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                i = end;
            } else if (ch == '/' && i + 1 < n && s.charAt(i + 1) == '*') {
                int end = s.indexOf("*/", i);
                end = end < 0 ? n : end + 2;
                e.setSpan(new ForegroundColorSpan(COM), i, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                i = end;
            } else if (ch == '"' || ch == '\'' || ch == '`') {
                int end = i + 1;
                while (end < n && s.charAt(end) != ch) {
                    if (s.charAt(end) == '\n') break;
                    end++;
                }
                end = Math.min(end + 1, n);
                e.setSpan(new ForegroundColorSpan(STR), i, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                i = end;
            } else if (Character.isLetter(ch) || ch == '_' || ch == '-') {
                int st = i;
                while (i < n && (Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i) == '_' || s.charAt(i) == '-')) i++;
                String w = s.substring(st, i);
                for (String k : kw) {
                    if (k.equals(w)) {
                        e.setSpan(new ForegroundColorSpan(KEY), st, i, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                        break;
                    }
                }
            } else if (Character.isDigit(ch)) {
                int st = i;
                while (i < n && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++;
                e.setSpan(new ForegroundColorSpan(NUM), st, i, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else {
                i++;
            }
        }
    }
}
