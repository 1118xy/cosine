package top.cosine.editor;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 操作记录本：把新建工程、导入、编辑、打开网页、预览、打包、体检打分、下载分享等动作
 * 自动记进本机 journal.json。每条带精确到秒的时间、文件/工程路径、对象名、详细说明，
 * 打包/体检条目可以关联十星评分。记录只存在本机，不上传。
 */
public final class Journal {

    public static final String ACT_NEW      = "新建工程";
    public static final String ACT_IMPORT   = "导入工程";
    public static final String ACT_TEMPLATE  = "选用模板";
    public static final String ACT_EDIT     = "编辑文件";
    public static final String ACT_OPEN_PAGE = "打开网页";
    public static final String ACT_PREVIEW   = "预览";
    public static final String ACT_PACK     = "打包";
    public static final String ACT_SCORE    = "体检打分";
    public static final String ACT_DOWNLOAD = "下载";
    public static final String ACT_SHARE    = "分享";
    public static final String ACT_SNAPSHOT = "快照";
    public static final String ACT_VIDEO    = "浏览视频";
    public static final String ACT_LIKE     = "点赞";
    public static final String ACT_FAV      = "收藏";
    public static final String ACT_DRAMA    = "看短剧";

    private Journal() {}

    public static class Entry {
        public long ts;
        public String time;
        public String action;
        public String obj;
        public String path;
        public String detail;
        public String score; // 可空：星级与详细理由

        JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("ts", ts);
                o.put("time", time);
                o.put("action", action);
                o.put("obj", obj == null ? "" : obj);
                o.put("path", path == null ? "" : path);
                o.put("detail", detail == null ? "" : detail);
                o.put("score", score == null ? "" : score);
            } catch (Throwable ignored) {}
            return o;
        }

        static Entry fromJson(JSONObject o) {
            Entry e = new Entry();
            e.ts = o.optLong("ts", 0);
            e.time = o.optString("time");
            e.action = o.optString("action");
            e.obj = o.optString("obj");
            e.path = o.optString("path");
            e.detail = o.optString("detail");
            e.score = o.optString("score");
            return e;
        }
    }

    public static File dataDir(Context c) {
        if (Store.hasAllFiles()) return Store.root();
        return c.getExternalFilesDir(null);
    }

    private static File file(Context c) {
        return new File(dataDir(c), "journal.json");
    }

    public static void log(Context c, String action, String obj, String path, String detail, String score) {
        try {
            List<Entry> list = list(c);
            Entry e = new Entry();
            e.ts = System.currentTimeMillis();
            e.time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date(e.ts));
            e.action = action;
            e.obj = obj == null ? "" : obj;
            e.path = path == null ? "" : path;
            e.detail = detail == null ? "" : detail;
            e.score = score == null ? "" : score;
            list.add(0, e);
            // 最多留 500 条，避免老手机上文件越攒越大
            while (list.size() > 500) list.remove(list.size() - 1);
            write(c, list);
        } catch (Throwable ignored) {}
    }

    public static List<Entry> list(Context c) {
        List<Entry> out = new ArrayList<>();
        try {
            File f = file(c);
            if (!f.exists()) return out;
            JSONArray arr = new JSONArray(Store.readText(f));
            for (int i = 0; i < arr.length(); i++) out.add(Entry.fromJson(arr.getJSONObject(i)));
        } catch (Throwable ignored) {}
        return out;
    }

    public static void clear(Context c) {
        try { write(c, new ArrayList<Entry>()); } catch (Throwable ignored) {}
    }

    private static void write(Context c, List<Entry> list) throws Exception {
        JSONArray arr = new JSONArray();
        for (Entry e : list) arr.put(e.toJson());
        Store.writeText(file(c), arr.toString(2));
    }

    public static String exportText(Context c) {
        StringBuilder sb = new StringBuilder();
        sb.append("cosine 操作记录本\n");
        List<Entry> list = list(c);
        sb.append("共 ").append(list.size()).append(" 条\n\n");
        for (Entry e : list) {
            sb.append("[").append(e.time).append("] ").append(e.action).append(" · ").append(e.obj).append("\n");
            if (e.path != null && !e.path.isEmpty()) sb.append("位置：").append(e.path).append("\n");
            if (e.detail != null && !e.detail.isEmpty()) sb.append("说明：").append(e.detail).append("\n");
            if (e.score != null && !e.score.isEmpty()) sb.append(e.score).append("\n");
            sb.append("\n");
        }
        return sb.toString();
    }
}
