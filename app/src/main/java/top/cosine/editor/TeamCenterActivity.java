package top.cosine.editor;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * 团队中心：填 token 和 owner/repo，连 GitHub 读仓库、协作者、最近提交。
 * token 只存在本机 SharedPreferences，不上传别处。
 */
public class TeamCenterActivity extends Activity {

    private WebView web;
    private final Handler h = new Handler(Looper.getMainLooper());
    private SharedPreferences sp;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        sp = getSharedPreferences("cosine", MODE_PRIVATE);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0F1620);

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        web.setBackgroundColor(0xFF0F1620);
        web.addJavascriptInterface(new Bridge(), "CosTeam");
        web.setWebViewClient(new WebViewClient());
        web.loadUrl("file:///android_asset/team.html");
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));

        TextView exit = Ui.text(this, "✕ 关闭", 11, 0xCCFFFFFF, false);
        exit.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        exit.setBackground(Ui.roundRect(0x88000000, 14, this));
        exit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(android.view.View v) { finish(); }
        });
        FrameLayout.LayoutParams elp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
        elp.topMargin = Ui.dp(this, 8); elp.rightMargin = Ui.dp(this, 8);
        exit.setAlpha(0.7f);
        root.addView(exit, elp);

        setContentView(root);
    }

    private void connect(final String token, final String repo, final String branch) {
        new Thread(new Runnable() {
            @Override public void run() {
                JSONObject out = new JSONObject();
                try {
                    JSONObject r = get("https://api.github.com/repos/" + repo, token);
                    if (r == null || r.has("message")) {
                        out.put("err", r == null ? "网络没通" : r.optString("message", "仓库读不到"));
                    } else {
                        out.put("full", r.optString("full_name"));
                        out.put("priv", r.optBoolean("private"));
                        out.put("branch", branch);
                        out.put("stars", r.optInt("stargazers_count"));
                        out.put("size", r.optInt("size"));
                        JSONObject perm = r.optJSONObject("permissions");
                        out.put("perm", perm == null ? "未知" :
                                (perm.optBoolean("admin") ? "管理员" : perm.optBoolean("push") ? "可写" : "只读"));
                        sp.edit().putString("team_token", token)
                                .putString("team_repo", repo).putString("team_branch", branch).apply();

                        JSONArray mem = new JSONArray();
                        JSONArray m = getArray("https://api.github.com/repos/" + repo + "/collaborators?per_page=20", token);
                        if (m != null) {
                            for (int i = 0; i < m.length() && i < 20; i++) {
                                JSONObject c = m.optJSONObject(i);
                                if (c == null) continue;
                                JSONObject mo = new JSONObject();
                                mo.put("login", c.optString("login"));
                                JSONObject p = c.optJSONObject("permissions");
                                mo.put("admin", p != null && p.optBoolean("admin"));
                                mo.put("perm", p == null ? "" : (p.optBoolean("admin") ? "admin" : p.optBoolean("push") ? "push" : "pull"));
                                mem.put(mo);
                            }
                        }
                        out.put("members", mem);

                        JSONArray com = new JSONArray();
                        JSONArray c2 = getArray("https://api.github.com/repos/" + repo + "/commits?per_page=5&sha=" + branch, token);
                        if (c2 != null) {
                            for (int i = 0; i < c2.length() && i < 5; i++) {
                                JSONObject c = c2.optJSONObject(i);
                                if (c == null) continue;
                                JSONObject co = new JSONObject();
                                JSONObject cm = c.optJSONObject("commit");
                                co.put("msg", cm == null ? "" : firstLine(cm.optString("message")));
                                co.put("who", cm == null ? "" : cm.optJSONObject("author") == null ? "" : cm.optJSONObject("author").optString("name"));
                                co.put("when", cm == null ? "" : cm.optJSONObject("author") == null ? "" : cm.optJSONObject("author").optString("date"));
                                com.put(co);
                            }
                        }
                        out.put("commits", com);
                    }
                } catch (Throwable t) {
                    try { out.put("err", t.getMessage() == null ? "连接异常" : t.getMessage()); } catch (Throwable ignored) { }
                }
                final String js = "try{window.onTeam(" + JSONObject.quote(out.toString()) + ")}catch(e){}";
                h.post(new Runnable() { @Override public void run() {
                    try { if (web != null) web.evaluateJavascript(js, null); } catch (Throwable ignored) { }
                } });
            }
        }).start();
    }

    private static String firstLine(String s) {
        if (s == null) return "";
        int i = s.indexOf('\n');
        return i < 0 ? s : s.substring(0, i);
    }

    private String raw(String url, String token) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(9000);
            c.setReadTimeout(12000);
            c.setRequestProperty("Authorization", "token " + token);
            c.setRequestProperty("Accept", "application/vnd.github+json");
            c.setRequestProperty("User-Agent", "cosine-editor");
            int code = c.getResponseCode();
            BufferedReader br = new BufferedReader(new InputStreamReader(
                    code >= 400 ? c.getErrorStream() : c.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            return sb.toString();
        } catch (Throwable t) { return null; }
    }

    private JSONObject get(String url, String token) {
        String s = raw(url, token);
        if (s == null) {
            try { JSONObject o = new JSONObject(); o.put("message", "网络没通"); return o; }
            catch (Throwable e) { return null; }
        }
        try { return new JSONObject(s); }
        catch (Throwable e) {
            try { JSONObject o = new JSONObject(); o.put("message", "返回格式不对"); return o; }
            catch (Throwable x) { return null; }
        }
    }

    private JSONArray getArray(String url, String token) {
        String s = raw(url, token);
        if (s == null) return null;
        s = s.trim();
        if (!s.startsWith("[")) return null;
        try { return new JSONArray(s); } catch (Throwable t) { return null; }
    }

    private class Bridge {
        @JavascriptInterface public void connect(String tk, String rp, String br) {
            TeamCenterActivity.this.connect(tk, rp, br);
        }

        @JavascriptInterface public void disconnect() {
            sp.edit().remove("team_token").apply();
        }
    }

    public static void open(Activity a) {
        try { a.startActivity(new Intent(a, TeamCenterActivity.class)); }
        catch (Throwable t) { Ui.toast(a, "打不开团队中心：" + t.getMessage()); }
    }

    @Override protected void onDestroy() {
        try { if (web != null) { web.loadUrl("about:blank"); web.destroy(); web = null; } } catch (Throwable ignored) { }
        super.onDestroy();
    }
}
