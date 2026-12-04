package top.cosine.editor;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * 工程级的版本更新信息：版本号、公告、下载地址。
 * 每个工程各存一份，保存在工程目录的 remote.json，
 * 每次保存前把旧内容压进 .remote-history.json，可以撤销上一次。
 */
public final class Remote {

    public String versionName = "";
    public int versionCode = 0;
    public String note = "";
    public String url = "";
    public long updatedAt = 0;

    private static final int MAX_HISTORY = 10;

    public static File file(File dir) {
        return new File(dir, "remote.json");
    }

    private static File historyFile(File dir) {
        return new File(dir, ".remote-history.json");
    }

    public static Remote load(File dir) {
        if (dir == null) return null;
        File f = file(dir);
        if (!f.exists()) return null;
        try {
            JSONObject o = new JSONObject(read(f));
            return from(o);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Remote from(JSONObject o) {
        Remote r = new Remote();
        r.versionName = o.optString("versionName", "");
        r.versionCode = o.optInt("versionCode", 0);
        r.note = o.optString("note", "");
        r.url = o.optString("url", "");
        r.updatedAt = o.optLong("updatedAt", 0);
        return r;
    }

    private static JSONObject to(Remote r) {
        JSONObject o = new JSONObject();
        try {
            o.put("versionName", r.versionName == null ? "" : r.versionName);
            o.put("versionCode", r.versionCode);
            o.put("note", r.note == null ? "" : r.note);
            o.put("url", r.url == null ? "" : r.url);
            o.put("updatedAt", System.currentTimeMillis());
        } catch (Throwable ignored) { }
        return o;
    }

    /** 保存新内容，旧内容进历史 */
    public static boolean save(File dir, Remote r) {
        if (dir == null) return false;
        try {
            Remote old = load(dir);
            if (old != null) pushHistory(dir, to(old));
            Store.ensure(dir);
            write(file(dir), to(r).toString());
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void pushHistory(File dir, JSONObject o) {
        try {
            JSONArray arr = readHistory(dir);
            arr.put(o);
            while (arr.length() > MAX_HISTORY) arr.remove(0);
            write(historyFile(dir), arr.toString());
        } catch (Throwable ignored) { }
    }

    private static JSONArray readHistory(File dir) {
        try {
            File f = historyFile(dir);
            if (!f.exists()) return new JSONArray();
            return new JSONArray(read(f));
        } catch (Throwable t) {
            return new JSONArray();
        }
    }

    public static boolean canUndo(File dir) {
        return readHistory(dir).length() > 0;
    }

    /** 撤销上一次更新：把历史里最后一条恢复回来 */
    public static boolean undo(File dir) {
        if (dir == null) return false;
        try {
            JSONArray arr = readHistory(dir);
            if (arr.length() == 0) return false;
            JSONObject last = arr.getJSONObject(arr.length() - 1);
            arr.remove(arr.length() - 1);
            write(historyFile(dir), arr.toString());
            write(file(dir), last.toString());
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void clear(File dir) {
        if (dir == null) return;
        try {
            file(dir).delete();
            historyFile(dir).delete();
        } catch (Throwable ignored) { }
    }

    public String title() {
        if (!versionName.isEmpty() || versionCode > 0) {
            return "发现新版本 " + (versionName.isEmpty() ? String.valueOf(versionCode) : versionName);
        }
        return "开发者公告";
    }

    public boolean isEmpty() {
        return (note == null || note.trim().isEmpty())
                && (url == null || url.trim().isEmpty())
                && versionName.isEmpty()
                && versionCode == 0;
    }

    private static String read(File f) throws Exception {
        byte[] buf = new byte[(int) f.length()];
        InputStream in = new FileInputStream(f);
        int off = 0;
        while (off < buf.length) {
            int r = in.read(buf, off, buf.length - off);
            if (r <= 0) break;
            off += r;
        }
        in.close();
        return new String(buf, "UTF-8");
    }

    private static void write(File f, String text) throws Exception {
        FileOutputStream fo = new FileOutputStream(f);
        fo.write(text.getBytes("UTF-8"));
        fo.close();
    }
}
