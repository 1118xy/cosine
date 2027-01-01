package top.cosine.editor;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 使用记录本（1.51.0）
 *
 * 干三件事：
 *  1. 每次进前台/退后台记时长，累加进「用了多久」；
 *  2. 每按一个按钮、开一个功能，追加一行到 usage.jsonl（时间 + 动作 + 界面 + 本机）；
 *  3. 备份与管理导出 zip 时，把这里的东西一起打进去。
 * 全部只存本机（应用私有目录用法 + 外部 Cosine 目录），不联网、不上传。
 */
public class UsageLog {

    private static final String PREF = "cosine";
    private static final String K_TOTAL = "usage_total_ms";
    private static final String K_COUNT = "usage_events";
    private static final String K_FIRST = "usage_first_at";
    private static long tick = 0;

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences(PREF, Context.MODE_PRIVATE); }

    /** 记录文件的落点：优先 /sdcard/Cosine/使用记录（看得见），没权限就落应用目录。 */
    public static File dir(Context c) {
        try {
            if (Store.hasAllFiles()) {
                File d = new File(Store.root(), "使用记录");
                if (!d.exists() && !d.mkdirs()) { /* 落不下去就走兜底 */ }
                else return d;
            }
        } catch (Throwable ignored) { }
        File d = new File(c.getExternalFilesDir(null), "使用记录");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static File file(Context c) { return new File(dir(c), "usage.jsonl"); }

    /** 进前台：开始计时。 */
    public static void begin(Context c) {
        tick = System.currentTimeMillis();
        try {
            SharedPreferences p = sp(c);
            if (p.getLong(K_FIRST, 0) == 0) p.edit().putLong(K_FIRST, System.currentTimeMillis()).apply();
        } catch (Throwable ignored) { }
    }

    /** 退后台：结算这一段。 */
    public static void end(Context c) {
        try {
            if (tick > 0) {
                long d = Math.max(0, System.currentTimeMillis() - tick);
                if (d > 1500) {
                    long t = sp(c).getLong(K_TOTAL, 0) + d;
                    sp(c).edit().putLong(K_TOTAL, t).apply();
                }
            }
        } catch (Throwable ignored) { }
        tick = 0;
    }

    /** 记一条动作（顺手把上一段时间结算掉）。 */
    public static void note(Context c, String what) { note(c, what, ""); }

    public static void note(Context c, String what, String where) {
        try {
            if (tick > 0) {
                long d = Math.max(0, System.currentTimeMillis() - tick);
                if (d > 2000) {
                    long t = sp(c).getLong(K_TOTAL, 0) + d;
                    sp(c).edit().putLong(K_TOTAL, t).apply();
                }
                tick = System.currentTimeMillis();
            }
            JSONObject o = new JSONObject();
            long now = System.currentTimeMillis();
            o.put("t", now);
            o.put("ts", fmt(now));
            o.put("what", what == null ? "" : what);
            o.put("where", where == null ? "" : where);
            o.put("sdk", android.os.Build.VERSION.SDK_INT);
            o.put("dev", android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL);
            o.put("ver", BuildConfig.VERSION_NAME);
            o.put("flavor", BuildConfig.FLAVOR);
            FileOutputStream fo = new FileOutputStream(file(c), true);
            fo.write((o.toString() + "\n").getBytes("UTF-8"));
            fo.flush();
            fo.close();
            int n = countCache >= 0 ? countCache + 1 : sp(c).getInt(K_COUNT, 0) + 1;
            countCache = n;
            sp(c).edit().putInt(K_COUNT, n).apply();
        } catch (Throwable ignored) { }
    }

    private static int countCache = -1;

    public static int count(Context c) {
        try {
            if (countCache >= 0) return countCache;
            int n = sp(c).getInt(K_COUNT, 0);
            countCache = n;
            return n;
        } catch (Throwable t) { return 0; }
    }

    public static long totalMs(Context c) {
        try { return sp(c).getLong(K_TOTAL, 0) + (tick > 0 ? Math.max(0, System.currentTimeMillis() - tick) : 0); }
        catch (Throwable t) { return 0; }
    }

    public static long firstAt(Context c) {
        try { return sp(c).getLong(K_FIRST, 0); } catch (Throwable t) { return 0; }
    }

    public static String human(long ms) {
        long s = ms / 1000;
        long h = s / 3600, m = (s % 3600) / 60, ss = s % 60;
        if (h > 0) return h + " 小时 " + m + " 分";
        if (m > 0) return m + " 分 " + ss + " 秒";
        return ss + " 秒";
    }

    public static String fmt(long t) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(new Date(t));
    }

    /** 全部记录（最新在后）。 */
    public static List<JSONObject> all(Context c) {
        List<JSONObject> out = new ArrayList<>();
        File f = file(c);
        if (!f.exists()) return out;
        try {
            RandomAccessFile raf = new RandomAccessFile(f, "r");
            byte[] buf = new byte[(int) raf.length()];
            raf.readFully(buf);
            raf.close();
            String[] lines = new String(buf, "UTF-8").split("\n");
            // 只留最近 5000 条，文件太大时也不会撑爆内存
            int from = Math.max(0, lines.length - 5000);
            for (int i = from; i < lines.length; i++) {
                String s = lines[i].trim();
                if (s.length() == 0) continue;
                try { out.add(new JSONObject(s)); } catch (Throwable ignored) { }
            }
        } catch (Throwable ignored) { }
        return out;
    }

    /** 按钮/功能排行：动作 → 次数，按次数降序。 */
    public static List<Map.Entry<String, Integer>> ranking(Context c) {
        Map<String, Integer> m = new HashMap<>();
        for (JSONObject o : all(c)) {
            String w = o.optString("what", "");
            if (w.length() == 0) continue;
            m.put(w, (m.containsKey(w) ? m.get(w) : 0) + 1);
        }
        List<Map.Entry<String, Integer>> list = new ArrayList<>(m.entrySet());
        list.sort(new java.util.Comparator<Map.Entry<String, Integer>>() {
            @Override public int compare(Map.Entry<String, Integer> a, Map.Entry<String, Integer> b) {
                return b.getValue() - a.getValue();
            }
        });
        return list;
    }

    /** 给备份页、给导出的 txt 用的纯文本汇总。 */
    public static String report(Context c) {
        StringBuilder sb = new StringBuilder();
        long f = firstAt(c);
        sb.append("cosine 使用记录\n");
        sb.append("版本：").append(BuildConfig.VERSION_NAME).append("（").append(BuildConfig.FLAVOR).append("）\n");
        sb.append("设备：").append(android.os.Build.MANUFACTURER).append(" ").append(android.os.Build.MODEL)
                .append(" · Android ").append(android.os.Build.VERSION.RELEASE).append("\n");
        sb.append("首次使用：").append(f > 0 ? fmt(f) : "—").append("\n");
        sb.append("累计使用：").append(human(totalMs(c))).append("\n");
        sb.append("记录条数：").append(all(c).size()).append("\n\n");
        sb.append("按得最多的功能：\n");
        int i = 0;
        for (Map.Entry<String, Integer> e : ranking(c)) {
            if (i++ >= 20) break;
            sb.append("  ").append(i).append(". ").append(e.getKey()).append(" × ").append(e.getValue()).append("\n");
        }
        sb.append("\n最近 200 条：\n");
        List<JSONObject> all = all(c);
        int from = Math.max(0, all.size() - 200);
        for (int k = from; k < all.size(); k++) {
            JSONObject o = all.get(k);
            sb.append(o.optString("ts", "")).append("  ").append(o.optString("what", ""));
            String w = o.optString("where", "");
            if (w.length() > 0) sb.append("  ").append(w);
            sb.append("\n");
        }
        return sb.toString();
    }

    public static JSONArray toJson(Context c) {
        JSONArray a = new JSONArray();
        for (JSONObject o : all(c)) a.put(o);
        return a;
    }

    public static void clear(Context c) {
        try { file(c).delete(); } catch (Throwable ignored) { }
        try {
            sp(c).edit().remove(K_TOTAL).remove(K_COUNT).remove(K_FIRST).apply();
            countCache = -1;
            tick = 0;
        } catch (Throwable ignored) { }
    }
}
