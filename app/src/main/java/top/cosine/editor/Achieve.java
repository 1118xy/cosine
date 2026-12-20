package top.cosine.editor;

import android.content.Context;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** 成就徽章：依据本机记录本里的动作记录计算，离线可用。 */
public final class Achieve {

    public static class Ach {
        public String name;
        public String desc;
        public boolean unlocked;
        public String progress;
    }

    private Achieve() {}

    public static List<Ach> list(Context c) {
        List<Journal.Entry> entries = Journal.list(c);
        int newProjects = 0, packs = 0, edits = 0, scores = 0;
        int bestScore = 0;
        Set<String> days = new HashSet<>();

        for (Journal.Entry e : entries) {
            if (Journal.ACT_NEW.equals(e.action)) newProjects++;
            else if (Journal.ACT_PACK.equals(e.action)) packs++;
            else if (Journal.ACT_EDIT.equals(e.action)) edits++;
            else if (Journal.ACT_SCORE.equals(e.action)) {
                scores++;
                int t = parseScore(e.score);
                if (t > bestScore) bestScore = t;
            }
            if (e.time != null && e.time.length() >= 10) days.add(e.time.substring(0, 10));
        }

        int streak = streak(days);

        List<Ach> out = new java.util.ArrayList<>();
        out.add(mk("初出茅庐", "创建第一个工程", newProjects >= 1, newProjects + " / 1"));
        out.add(mk("工程达人", "累计创建 5 个工程", newProjects >= 5, newProjects + " / 5"));
        out.add(mk("打包能手", "成功打包 3 次应用", packs >= 3, packs + " / 3"));
        out.add(mk("代码工匠", "累计编辑 10 个文件", edits >= 10, edits + " / 10"));
        out.add(mk("精益求精", "体检测评达到 8 星", bestScore >= 8, bestScore + " / 8"));
        out.add(mk("连续打卡", "连续 3 天打开使用", streak >= 3, streak + " / 3 天"));
        return out;
    }

    public static int unlockedCount(List<Ach> list) {
        int n = 0;
        for (Ach a : list) if (a.unlocked) n++;
        return n;
    }

    private static Ach mk(String name, String desc, boolean ok, String progress) {
        Ach a = new Ach();
        a.name = name; a.desc = desc; a.unlocked = ok; a.progress = progress;
        return a;
    }

    private static int parseScore(String score) {
        if (score == null) return 0;
        // 取形如 “8/10” 的数字
        int slash = score.indexOf("/10");
        if (slash <= 0) return 0;
        int start = slash - 1;
        while (start >= 0 && (Character.isDigit(score.charAt(start)) || score.charAt(start) == ' ')) start--;
        try { return Integer.parseInt(score.substring(start + 1, slash).trim()); }
        catch (Throwable t) { return 0; }
    }

    /** 连续天数：从今天或昨天往前数。 */
    private static int streak(Set<String> days) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        java.util.Calendar cal = java.util.Calendar.getInstance();
        String today = f.format(cal.getTime());
        if (!days.contains(today)) cal.add(java.util.Calendar.DAY_OF_MONTH, -1);
        int n = 0;
        while (days.contains(f.format(cal.getTime()))) {
            n++;
            cal.add(java.util.Calendar.DAY_OF_MONTH, -1);
            if (n > 365) break;
        }
        return n;
    }
}
