package top.cosine.editor;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 本地短剧架：把手机里已存的短剧按「文件夹 = 一部剧」整理，分集观看、续播、自动连播。
 *
 * 完全离线：不连外网、不内置在线片源、不拉取剧集信息。
 * 用法：把短剧视频放进  Cosine/drama/剧名/  文件夹，一集一个视频文件即可。
 * 点某一集直接进竖屏播放器（FeedActivity），上一集 / 下一集自动切换，进度本机记忆。
 */
public class DramaActivity extends Activity {

    private LinearLayout page;
    private final List<File> series = new ArrayList<File>();
    private JSONObject feedState;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);
        page = Ui.column(this);
        page.setPadding(Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 30));
        ScrollView sv = new ScrollView(this);
        sv.addView(page);
        setContentView(sv);
        build();
    }

    private File dramaRoot() {
        return new File(Store.root(), "drama");
    }

    private void build() {
        page.removeAllViews();
        page.addView(Ui.title(this, "短剧架"));
        page.addView(Ui.space(this, 0, Ui.dp(this, 4)));
        TextView hint = Ui.text(this, "只播手机里已存的视频，离线可用。把短剧放进 Cosine/drama/剧名 文件夹，一集一个视频。",
                12, Ui.TEXT3, false);
        hint.setLineSpacing(Ui.dp(this, 3), 1f);
        hint.setPadding(0, 0, 0, Ui.dp(this, 12));
        page.addView(hint);

        loadFeedState();
        new Thread(new Runnable() {
            @Override public void run() {
                final List<File> found = new ArrayList<File>();
                File root = dramaRoot();
                Store.ensure(root);
                File[] fs = root.listFiles();
                if (fs != null) {
                    for (File f : fs) if (f.isDirectory()) found.add(f);
                }
                Collections.sort(found, new Comparator<File>() {
                    @Override public int compare(File a, File b) { return a.getName().compareToIgnoreCase(b.getName()); }
                });
                runOnUiThread(new Runnable() {
                    @Override public void run() { render(found); }
                });
            }
        }).start();
    }

    private void loadFeedState() {
        try {
            File f = new File(Journal.dataDir(this), "feed/feed.json");
            if (f.exists()) feedState = new JSONObject(Store.readText(f));
            else feedState = new JSONObject();
        } catch (Throwable t) { feedState = new JSONObject(); }
    }

    private List<File> episodes(File dir) {
        List<File> out = new ArrayList<File>();
        File[] fs = dir.listFiles();
        if (fs != null) {
            for (File f : fs) if (f.isFile() && isVideo(f.getName())) out.add(f);
        }
        Collections.sort(out, new Comparator<File>() {
            @Override public int compare(File a, File b) {
                int na = epNo(a.getName()), nb = epNo(b.getName());
                if (na != nb) return Integer.compare(na, nb);
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        return out;
    }

    private boolean isVideo(String n) {
        String s = n.toLowerCase(Locale.ROOT);
        return s.endsWith(".mp4") || s.endsWith(".mkv") || s.endsWith(".webm") || s.endsWith(".3gp")
                || s.endsWith(".mov") || s.endsWith(".ts") || s.endsWith(".flv");
    }

    /** 文件名开头的集数：第 3 集 / 3.mp4 / 03-xxx 都能识别；识别不到给 999 排后面。 */
    private int epNo(String name) {
        String s = name.toLowerCase(Locale.ROOT);
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)").matcher(s);
        if (m.find()) { try { return Integer.parseInt(m.group(1)); } catch (Throwable t) { } }
        return 999;
    }

    private long savedPos(String path) {
        try { return feedState.optJSONObject("pos").optLong(path, 0); } catch (Throwable t) { return 0; }
    }

    private void render(List<File> found) {
        series.clear();
        series.addAll(found);
        if (series.isEmpty()) {
            TextView empty = Ui.text(this, "还没有短剧。\n在文件管理器里新建 Cosine/drama/我的剧 文件夹，把视频放进去，回到这里就能看到。",
                    13, Ui.TEXT3, false);
            empty.setGravity(Gravity.CENTER);
            empty.setLineSpacing(Ui.dp(this, 4), 1f);
            page.addView(empty);
            return;
        }

        // 继续看：找一部有播放进度的剧，定位到看到的那一集
        File resumeSeries = null;
        int resumeEp = 0;
        long resumePos = 0;
        for (File s : series) {
            List<File> eps = episodes(s);
            for (int i = 0; i < eps.size(); i++) {
                long pos = savedPos(eps.get(i).getAbsolutePath());
                if (pos > resumePos) { resumeSeries = s; resumeEp = i; resumePos = pos; }
            }
        }
        if (resumeSeries != null) {
            LinearLayout card = Ui.column(this);
            card.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
            card.setBackground(Ui.roundRect(Ui.ACCENT, 14, this));
            TextView ct = Ui.text(this, "继续看", 16, 0xFFFFFFFF, true);
            TextView cd = Ui.text(this, resumeSeries.getName() + " · 第 " + (resumeEp + 1) + " 集",
                    12, 0xFFE8ECF4, false);
            cd.setPadding(0, Ui.dp(this, 4), 0, 0);
            card.addView(ct);
            card.addView(cd);
            final File rs = resumeSeries;
            final int re = resumeEp;
            card.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openPlayer(rs, re); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = Ui.dp(this, 12);
            page.addView(card, lp);
        }

        for (final File dir : series) {
            final List<File> eps = episodes(dir);
            int watched = 0;
            int lastEp = -1;
            long lastPos = 0;
            for (int i = 0; i < eps.size(); i++) {
                long pos = savedPos(eps.get(i).getAbsolutePath());
                if (pos > 0) { watched++; if (pos > lastPos) { lastPos = pos; lastEp = i; } }
            }
            LinearLayout row = Ui.row(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
            row.setBackground(Ui.roundRect(Ui.SURFACE2, 12, Ui.STROKE, this));
            LinearLayout col = Ui.column(this);
            col.addView(Ui.text(this, dir.getName(), 14, Ui.TEXT, true));
            String dsText = "共 " + eps.size() + " 集 · 已看 " + watched + " 集";
            if (lastEp >= 0) dsText += " · 看到第 " + (lastEp + 1) + " 集";
            TextView ds = Ui.text(this, dsText, 11, Ui.TEXT3, false);
            ds.setPadding(0, Ui.dp(this, 3), 0, 0);
            col.addView(ds);
            row.addView(col, Ui.lp(0, -2, 1f));
            row.addView(Ui.text(this, "›", 20, Ui.TEXT3, false));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { pickEpisode(dir, eps); }
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.bottomMargin = Ui.dp(this, 8);
            page.addView(row, rlp);
        }
    }

    private void pickEpisode(File dir, List<File> eps) {
        if (eps.isEmpty()) { Ui.toast(this, "这个文件夹里没有视频"); return; }
        String[] names = new String[eps.size()];
        for (int i = 0; i < eps.size(); i++) {
            names[i] = "第 " + (i + 1) + " 集　" + eps.get(i).getName();
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle(dir.getName())
                .setItems(names, new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int i) {
                        openPlayer(dir, i);
                    }
                })
                .setNegativeButton("关上", null)
                .show();
    }

    private void openPlayer(File dir, int ep) {
        try {
            Intent i = new Intent(this, FeedActivity.class);
            i.putExtra(FeedActivity.EXTRA_DIR, dir.getAbsolutePath());
            i.putExtra(FeedActivity.EXTRA_INDEX, ep);
            startActivity(i);
            Journal.log(this, Journal.ACT_DRAMA, dir.getName(), dir.getAbsolutePath(),
                    "打开短剧第 " + (ep + 1) + " 集（离线本地视频）", null);
        } catch (Throwable t) {
            Ui.toast(this, "播放器打不开：" + t.getMessage());
        }
    }
}
