package top.cosine.editor;

import android.Manifest;
import android.app.Activity;
import java.io.File;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** 主页：工程列表、搜索、新建工程、工程长按菜单。 */
public class MainActivity extends Activity {

    private LinearLayout listBox;
    private TextView counter;
    private EditText search;
    private String query = "";
    private FrameLayout content;
    private View projectRoot;
    private LinearLayout noticeBox;
    private boolean remoteHidden = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.scale = getSharedPreferences("cosine", MODE_PRIVATE).getFloat("uiScale", 1f);
        Ui.loadAccent(this);
        Ui.fullScreen(this);
        if (!Guard.unlocked && !Guard.intact(this)) {
            Guard.showLock(this);
            return;
        }
        setContentView(buildUi());
        Privacy.showIfNeeded(this, new Runnable() {
            @Override public void run() {
                ensurePermission();
                showTutorialIfNeeded();
                refresh();
            }
        });
    }

    @Override
    protected void onPause() {
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Store.migrateIfNeeded(this);
        refresh();
    }

    private View buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        content = new FrameLayout(this);
        content.setPadding(0, 0, 0, 0);
        projectRoot = buildProjectRoot();
        content.addView(projectRoot);
        root.addView(content, new FrameLayout.LayoutParams(-1, -1));
        return root;
    }

    private View buildProjectRoot() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);

        LinearLayout page = Ui.column(this);

        LinearLayout header = Ui.row(this);
        header.setPadding(Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 6));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        LinearLayout.LayoutParams logoLp = Ui.lp(Ui.dp(this, 30), Ui.dp(this, 30));
        logoLp.rightMargin = Ui.dp(this, 10);
        header.addView(logo, logoLp);

        LinearLayout titles = Ui.column(this);
        TextView t = Ui.text(this, "cosine", 26, Ui.TEXT, true);
        t.setLetterSpacing(0.04f);
        titles.addView(t);
        String ver = "";
        try {
            ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable ignored) { }
        TextView sub = Ui.text(this, "工程  v" + ver, 12, Ui.TEXT3, false);
        sub.setLetterSpacing(0.22f);
        sub.setPadding(0, Ui.dp(this, 4), 0, 0);
        titles.addView(sub);
        header.addView(titles, Ui.lp(0, -2, 1));

        TextView studioBtn = Ui.text(this, "创作", 13, 0xFFFFFFFF, true);
        if (BuildConfig.FLAVOR.equals("opt")) studioBtn.setVisibility(View.GONE);
        studioBtn.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        studioBtn.setBackground(Ui.roundRect(Ui.ACCENT, 999, this));
        LinearLayout.LayoutParams studioLp = Ui.lp(-2, -2);
        studioLp.rightMargin = Ui.dp(this, 8);
        studioBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, StudioActivity.class));
            }
        });
        header.addView(studioBtn, studioLp);

        TextView setBtn = Ui.text(this, "设置", 13, Ui.TEXT2, false);
        setBtn.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        setBtn.setBackground(Ui.roundRect(Ui.SURFACE2, 999, Ui.STROKE, this));
        setBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showSettings(); }
        });
        header.addView(setBtn);
        page.addView(header, Ui.lp(-1, -2));

        noticeBox = Ui.column(this);
        LinearLayout.LayoutParams nlp = Ui.lp(-1, -2);
        nlp.setMargins(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 16), 0);
        page.addView(noticeBox, nlp);
        refreshRemote();

        // 搜索工程
        LinearLayout searchBox = Ui.row(this);
        LinearLayout.LayoutParams sbp = Ui.lp(-1, -2);
        sbp.setMargins(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 16), Ui.dp(this, 4));
        searchBox.setBackground(Ui.roundRect(Ui.SURFACE2, 12, Ui.STROKE, this));
        searchBox.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 6), 0);
        TextView magnifier = Ui.text(this, "⌕", 18, Ui.TEXT3, false);
        magnifier.setPadding(0, 0, Ui.dp(this, 6), 0);
        searchBox.addView(magnifier);
        search = new EditText(this);
        search.setHint("搜索工程");
        search.setHintTextColor(Ui.TEXT3);
        search.setTextColor(Ui.TEXT);
        search.setTextSize(14);
        search.setSingleLine(true);
        search.setBackgroundColor(Color.TRANSPARENT);
        search.setPadding(0, Ui.dp(this, 11), 0, Ui.dp(this, 11));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}

            @Override public void afterTextChanged(Editable s) {
                query = s.toString().trim();
                refresh();
            }
        });
        searchBox.addView(search, Ui.lp(0, -2, 1));
        page.addView(searchBox, sbp);

        LinearLayout tip = Ui.row(this);
        tip.setPadding(Ui.dp(this, 20), Ui.dp(this, 6), Ui.dp(this, 20), Ui.dp(this, 8));
        counter = Ui.text(this, "", 12, Ui.TEXT3, false);
        tip.addView(counter, Ui.lp(0, -2, 1));
        TextView importEntry = Ui.action(this, "导入工程", Ui.ACCENT);
        importEntry.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickProjectPackage(); }
        });
        tip.addView(importEntry);
        tip.addView(Ui.space(this, Ui.dp(this, 10), 0));
        TextView trashEntry = Ui.action(this, "回收站", Ui.TEXT3);
        trashEntry.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showProjectTrash(); }
        });
        tip.addView(trashEntry);
        page.addView(tip, Ui.lp(-1, -2));

        Ui.divider(page, this);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setBackgroundColor(Ui.BG);
        listBox = Ui.column(this);
        listBox.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 100));
        scroll.addView(listBox, new FrameLayout.LayoutParams(-1, -2));
        page.addView(scroll, Ui.lp(-1, 0, 1));

        root.addView(page, new FrameLayout.LayoutParams(-1, -1));

        TextView fab = new TextView(this);
        fab.setText("+");
        fab.setTextSize(28);
        fab.setGravity(Gravity.CENTER);
        fab.setTextColor(Color.WHITE);
        fab.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        GradientDrawable fabBg = Ui.circle(Ui.ACCENT, this);
        fab.setBackground(fabBg);
        fab.setElevation(Ui.dp(this, 6));
        fab.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showNewProject();
            }
        });
        FrameLayout.LayoutParams flp = Ui.flp(Ui.dp(this, 58), Ui.dp(this, 58), Gravity.BOTTOM | Gravity.END);
        flp.setMargins(0, 0, Ui.dp(this, 22), Ui.dp(this, 28));
        root.addView(fab, flp);

        return root;
    }

    private void refresh() {
        refreshRemote();
        if (listBox == null) return;
        listBox.removeAllViews();
        List<Store.Project> all = Store.list(this);
        List<Store.Project> shown = new ArrayList<>();
        String q = query == null ? "" : query.toLowerCase();
        for (Store.Project p : all) {
            if (q.isEmpty()
                    || p.name.toLowerCase().contains(q)
                    || (p.pkg != null && p.pkg.toLowerCase().contains(q))) {
                shown.add(p);
            }
        }
        counter.setText(q.isEmpty()
                ? (all.isEmpty() ? "暂无工程" : "共 " + all.size() + " 个工程 · 按创建时间排序")
                : "找到 " + shown.size() + " 个工程");

        if (shown.isEmpty()) {
            LinearLayout empty = Ui.column(this);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, Ui.dp(this, 80), 0, 0);
            TextView title = Ui.text(this, all.isEmpty() ? "还没有工程" : "没有匹配的工程",
                    16, Ui.TEXT2, true);
            title.setGravity(Gravity.CENTER);
            TextView desc = Ui.text(this, all.isEmpty() ? "点击右下角的加号新建工程" : "换个关键词试试",
                    13, Ui.TEXT3, false);
            desc.setGravity(Gravity.CENTER);
            desc.setPadding(0, Ui.dp(this, 8), 0, 0);
            empty.addView(title);
            empty.addView(desc);
            listBox.addView(empty, Ui.lp(-1, -2));
            return;
        }
        for (Store.Project p : shown) {
            listBox.addView(projectCard(p), cardParams());
        }
    }

    private LinearLayout.LayoutParams cardParams() {
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.bottomMargin = Ui.dp(this, 10);
        return lp;
    }

    private View projectCard(final Store.Project p) {
        LinearLayout card = Ui.row(this);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
        card.setBackground(Ui.roundRect(Ui.SURFACE, 14, Ui.STROKE, this));
        card.setClickable(true);
        card.setElevation(Ui.dp(this, 1));

        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
        icon.setBackground(Ui.roundRect(Ui.SURFACE2, 12, this));
        LinearLayout.LayoutParams ip = Ui.lp(Ui.dp(this, 46), Ui.dp(this, 46));
        ip.rightMargin = Ui.dp(this, 13);
        icon.setLayoutParams(ip);
        if (p.iconFile().exists()) {
            Bitmap bm = BitmapFactory.decodeFile(p.iconFile().getAbsolutePath());
            if (bm != null) icon.setImageBitmap(bm);
        } else {
            icon.setImageResource(R.drawable.ic_app_default);
        }
        card.addView(icon);

        LinearLayout texts = Ui.column(this);
        TextView name = Ui.text(this, p.name, 16, Ui.TEXT, true);
        TextView pkg = Ui.text(this, p.pkg, 12, Ui.TEXT3, false);
        pkg.setPadding(0, Ui.dp(this, 4), 0, 0);
        texts.addView(name);
        texts.addView(pkg);
        card.addView(texts, Ui.lp(0, -2, 1));

        TextView arrow = Ui.text(this, "›", 22, Ui.TEXT3, false);
        arrow.setPadding(Ui.dp(this, 6), 0, 0, 0);
        card.addView(arrow);

        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(MainActivity.this, ProjectActivity.class);
                i.putExtra("project", p.name);
                startActivity(i);
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                showProjectMenu(p);
                return true;
            }
        });
        return card;
    }

    // ---------------- 远程管理 ----------------

    private void refreshRemote() {
        if (noticeBox == null) return;
        noticeBox.removeAllViews();
        if (remoteHidden) return;

        Store.Project latestP = null;
        Remote latest = null;
        for (Store.Project p : Store.list(this)) {
            Remote r = Remote.load(p.dir);
            if (r == null || r.isEmpty()) continue;
            if (latest == null || r.updatedAt >= latest.updatedAt) {
                latestP = p;
                latest = r;
            }
        }
        if (latest == null) return;

        boolean hasNote = latest.note != null && !latest.note.trim().isEmpty();
        LinearLayout card = Ui.column(this);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        card.setBackground(Ui.roundRect(0xFFF2F6FF, 14, 0xFFD9E3FF, this));

        LinearLayout head = Ui.row(this);
        head.addView(Ui.text(this, latestP.name + " · " + latest.title(), 13, Ui.ACCENT, true),
                Ui.lp(0, -2, 1));
        TextView close = Ui.text(this, "×", 16, Ui.TEXT3, false);
        close.setPadding(Ui.dp(this, 10), 0, 0, 0);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                remoteHidden = true;
                noticeBox.removeAllViews();
            }
        });
        head.addView(close);
        card.addView(head);

        if (hasNote) {
            LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
            lp.topMargin = Ui.dp(this, 6);
            TextView n = Ui.text(this, latest.note, 12, Ui.TEXT2, false);
            n.setLineSpacing(Ui.dp(this, 3), 1f);
            card.addView(n, lp);
        }

        if (latest.url != null && !latest.url.isEmpty()) {
            final String link = latest.url;
            LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
            lp.topMargin = Ui.dp(this, 8);
            TextView go = Ui.text(this, "立即更新", 13, Ui.ACCENT, true);
            go.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link)));
                    } catch (Throwable t) {
                        toast("打不开这个下载地址");
                    }
                }
            });
            card.addView(go, lp);
        }

        LinearLayout.LayoutParams clp = Ui.lp(-1, -2);
        clp.topMargin = Ui.dp(this, 2);
        noticeBox.addView(card, clp);
    }

    private void showRemoteAdmin(final Store.Project p) {
        final Remote cur = Remote.load(p.dir);
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "版本更新", 17, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 4)));
        box.addView(Ui.text(this, "这里填的是「" + p.name + "」这个工程的更新信息。"
                + "保存后打包出来的应用会带上公告，主页长按这个工程也能看到。",
                12, Ui.TEXT3, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 12)));

        final EditText ver = Ui.input(this, "版本名，例如 1.2.0");
        final EditText code = Ui.input(this, "版本号，例如 12");
        final EditText note = Ui.input(this, "公告内容");
        note.setMinLines(3);
        note.setGravity(Gravity.TOP);
        final EditText url = Ui.input(this, "更新下载地址 https://...");

        if (cur != null) {
            ver.setText(cur.versionName);
            if (cur.versionCode > 0) code.setText(String.valueOf(cur.versionCode));
            note.setText(cur.note);
            url.setText(cur.url);
        }

        EditText[] fields = {ver, code, note, url};
        for (int i = 0; i < fields.length; i++) {
            LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
            lp.topMargin = Ui.dp(this, i == 0 ? 0 : 8);
            box.addView(fields[i], lp);
        }
        box.addView(Ui.space(this, 0, Ui.dp(this, 14)));

        LinearLayout btns = Ui.row(this);
        final TextView save = Ui.button(this, "确定", true);
        TextView undo = Ui.button(this, "取消上次更新", false);
        btns.addView(save, Ui.lp(0, -2, 1));
        btns.addView(Ui.space(this, Ui.dp(this, 10), 0));
        btns.addView(undo, Ui.lp(0, -2, 1));
        box.addView(btns);
        if (!Remote.canUndo(p.dir)) undo.setAlpha(0.4f);

        final android.app.Dialog d = Ui.sheet(this, box);

        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Remote r = new Remote();
                r.versionName = ver.getText().toString().trim();
                try {
                    r.versionCode = Integer.parseInt(code.getText().toString().trim());
                } catch (Throwable t) {
                    r.versionCode = 0;
                }
                r.note = note.getText().toString().trim();
                r.url = url.getText().toString().trim();
                if (r.versionName.isEmpty() && r.versionCode == 0
                        && r.note.isEmpty() && r.url.isEmpty()) {
                    toast("至少填一项");
                    return;
                }
                if (Remote.save(p.dir, r)) {
                    remoteHidden = false;
                    refreshRemote();
                    d.dismiss();
                    toast("已保存，打包时会写进应用");
                } else {
                    toast("保存失败，请检查存储权限");
                }
            }
        });

        undo.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!Remote.canUndo(p.dir)) {
                    toast("没有可撤销的更新");
                    return;
                }
                if (Remote.undo(p.dir)) {
                    remoteHidden = false;
                    refreshRemote();
                    d.dismiss();
                    toast("已取消上一次更新");
                } else {
                    toast("撤销失败");
                }
            }
        });
    }

    private void showProjectMenu(final Store.Project p) {
        LinearLayout box = Ui.column(this);
        TextView title = Ui.text(this, p.name, 16, Ui.TEXT, true);
        title.setPadding(0, 0, 0, Ui.dp(this, 2));
        box.addView(title);
        TextView sub = Ui.text(this, p.pkg, 12, Ui.TEXT3, false);
        sub.setPadding(0, 0, 0, Ui.dp(this, 16));
        box.addView(sub);

        TextView rename = Ui.text(this, "重新命名此项目", 15, Ui.TEXT, false);
        rename.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 14));
        rename.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showRename(p);
            }
        });
        box.addView(rename);
        Ui.divider(box, this);

        TextView remote = Ui.text(this, "版本更新", 15, Ui.TEXT, false);
        remote.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 14));
        remote.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showRemoteAdmin(p);
            }
        });
        box.addView(remote);
        Ui.divider(box, this);

        TextView del = Ui.text(this, "删除此项目", 15, Ui.DANGER, false);
        del.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 14));
        del.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                confirmDelete(p);
            }
        });
        box.addView(del);

        Ui.sheet(this, box);
    }

    private void showRename(final Store.Project p) {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "重新命名此项目", 16, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 14)));
        final EditText input = Ui.input(this, "工程名称");
        input.setText(p.name);
        input.setSelection(p.name.length());
        box.addView(input, Ui.lp(-1, -2));
        box.addView(Ui.space(this, 0, Ui.dp(this, 18)));

        LinearLayout actions = Ui.row(this);
        TextView cancel = Ui.action(this, "取消", Ui.TEXT2);
        TextView ok = Ui.action(this, "确定", Ui.ACCENT);
        actions.addView(cancel, Ui.lp(0, -2, 1));
        actions.addView(ok);
        box.addView(actions);

        final Dialog d = Ui.sheet(this, box);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String name = input.getText().toString().trim();
                if (name.isEmpty()) {
                    toast("工程名称不能为空");
                    return;
                }
                if (Store.nameExists(MainActivity.this, name, p.name)) {
                    toast("该工程名称已存在");
                    return;
                }
                Store.rename(MainActivity.this, p, name);
                d.dismiss();
                refresh();
                toast("已重命名");
            }
        });
    }

    private void confirmDelete(final Store.Project p) {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "删除此项目", 16, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        TextView msg = Ui.text(this, "工程「" + p.name + "」及其全部文件将被删除，此操作不可恢复。", 13, Ui.TEXT2, false);
        msg.setLineSpacing(Ui.dp(this, 3), 1f);
        box.addView(msg);
        box.addView(Ui.space(this, 0, Ui.dp(this, 18)));
        LinearLayout actions = Ui.row(this);
        TextView cancel = Ui.action(this, "取消", Ui.TEXT2);
        TextView ok = Ui.action(this, "删除", Ui.DANGER);
        actions.addView(cancel, Ui.lp(0, -2, 1));
        actions.addView(ok);
        box.addView(actions);

        final Dialog d = Ui.sheet(this, box);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (Store.trashProject(MainActivity.this, p)) toast("已移入回收站，可在工程列表上方恢复");
                else toast("删除失败");
                d.dismiss();
                refresh();
                toast("工程已删除");
            }
        });
    }

    // ---------------- 新建工程 ----------------

    private void showNewProject() {
        if (!Store.hasAllFiles()) {
            ensurePermission();
        }
        final LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "新建工程项目", 17, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 16)));

        box.addView(Ui.label(this, "工程名称"));
        box.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        final EditText nameInput = Ui.input(this, "请输入工程名称");
        box.addView(nameInput, Ui.lp(-1, -2));

        box.addView(Ui.space(this, 0, Ui.dp(this, 14)));
        box.addView(Ui.label(this, "包名"));
        box.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        final EditText pkgInput = Ui.input(this, "top.cosine.00001");
        final String suggested = Store.nextPackage(this);
        pkgInput.setText(suggested);
        pkgInput.setSelection(suggested.length());
        box.addView(pkgInput, Ui.lp(-1, -2));
        TextView pkgHint = Ui.text(this, "默认自动递增，可不修改；如需修改，不能与已有工程重复。", 11, Ui.TEXT3, false);
        pkgHint.setPadding(0, Ui.dp(this, 6), 0, 0);
        box.addView(pkgHint);

        box.addView(Ui.space(this, 0, Ui.dp(this, 14)));
        box.addView(Ui.label(this, "框架"));
        box.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        final TextView fwValue = Ui.text(this, Templates.DEFAULT, 14, Ui.TEXT, false);
        final String[] chosen = new String[]{Templates.DEFAULT};
        LinearLayout fwRow = Ui.row(this);
        fwRow.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        fwRow.setBackground(Ui.roundRect(Ui.SURFACE2, 10, Ui.STROKE, this));
        fwRow.addView(fwValue, Ui.lp(0, -2, 1));
        fwRow.addView(Ui.text(this, "选择", 12, Ui.ACCENT, true));
        fwRow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showFrameworkPicker(fwValue, chosen);
            }
        });
        box.addView(fwRow, Ui.lp(-1, -2));

        TextView hint = Ui.text(this, "不选择框架时使用默认框架。", 11, Ui.TEXT3, false);
        hint.setPadding(0, Ui.dp(this, 8), 0, 0);
        box.addView(hint);

        box.addView(Ui.space(this, 0, Ui.dp(this, 20)));
        LinearLayout actions = Ui.row(this);
        TextView cancel = Ui.action(this, "取消", Ui.TEXT2);
        TextView ok = Ui.action(this, "确定", Ui.ACCENT);
        actions.addView(cancel, Ui.lp(0, -2, 1));
        actions.addView(ok);
        box.addView(actions);

        final Dialog d = Ui.sheet(this, box);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String name = nameInput.getText().toString().trim();
                String pkg = Store.normalizePackage(pkgInput.getText().toString());

                if (name.isEmpty()) {
                    toast("请输入工程名称");
                    return;
                }
                if (Store.nameTooLong(name)) {
                    toast("名称太长了，最多 8 个汉字（或 24 个英文字符）");
                    return;
                }
                if (Store.nameExists(MainActivity.this, name, null)) {
                    toast("工程名称不能重复");
                    return;
                }
                if (!Store.validPackage(pkg)) {
                    toast("包名格式不正确（字母开头，至少两段，不超过 44 字符），例如 top.cosine.00001");
                    return;
                }
                for (Store.Project other : Store.list(MainActivity.this)) {
                    if (other.pkg.equalsIgnoreCase(pkg)) {
                        toast("包名已被「" + other.name + "」使用");
                        return;
                    }
                }
                Store.create(MainActivity.this, name, pkg, chosen[0]);
                d.dismiss();
                refresh();
                toast("工程已创建 · " + pkg);
            }
        });
    }

    // ---------------- 权限 ----------------

    private void ensurePermission() {
        if (Build.VERSION.SDK_INT >= 30) {
            if (Environment.isExternalStorageManager()) return;
            showPermissionDialog();
        } else {
            if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{
                        Manifest.permission.WRITE_EXTERNAL_STORAGE,
                        Manifest.permission.READ_EXTERNAL_STORAGE}, 12);
            }
        }
    }

    private void showPermissionDialog() {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "存储权限", 17, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        TextView msg = Ui.text(this, "cosine 需要存储权限，才能把工程、图标和安装包保存到手机文件夹（Cosine 目录）。", 13, Ui.TEXT2, false);
        msg.setLineSpacing(Ui.dp(this, 3), 1f);
        box.addView(msg);
        box.addView(Ui.space(this, 0, Ui.dp(this, 18)));
        LinearLayout actions = Ui.row(this);
        TextView cancel = Ui.action(this, "稍后", Ui.TEXT2);
        TextView ok = Ui.action(this, "去开启", Ui.ACCENT);
        actions.addView(cancel, Ui.lp(0, -2, 1));
        actions.addView(ok);
        box.addView(actions);
        final Dialog d = Ui.sheet(this, box);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                try {
                    Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                    i.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(i);
                } catch (Exception e) {
                    try {
                        startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                    } catch (Exception ignored) {
                    }
                }
            }
        });
    }

    private static final int REQ_PROJECT_IMPORT = 2001;

    private void pickProjectPackage() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try {
            startActivityForResult(i, REQ_PROJECT_IMPORT);
        } catch (Exception e) {
            toast("没有可用的文件选择器");
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PROJECT_IMPORT || res != RESULT_OK || data == null || data.getData() == null) return;
        importProjectPackage(data.getData());
    }

    /** 解压 .cosine 工程包，作为新工程放进来。 */
    private void importProjectPackage(final Uri uri) {
        final Dialog progress = progressDialog("正在导入工程包");
        new Thread(new Runnable() {
            @Override public void run() {
                File work = new File(getCacheDir(), "import-work");
                String err = null;
                File dest = null;
                try {
                    Store.deleteRec(work);
                    Store.ensure(work);
                    java.util.zip.ZipInputStream zin = new java.util.zip.ZipInputStream(
                            getContentResolver().openInputStream(uri));
                    byte[] buf = new byte[8192];
                    java.util.zip.ZipEntry e;
                    int guard = 0;
                    while ((e = zin.getNextEntry()) != null) {
                        String name = e.getName();
                        if (name.contains("..") || name.startsWith("/") || name.startsWith("\\")) continue;
                        File out = new File(work, name);
                        if (e.isDirectory()) {
                            Store.ensure(out);
                            continue;
                        }
                        Store.ensure(out.getParentFile());
                        java.io.FileOutputStream fos = new java.io.FileOutputStream(out);
                        int r;
                        int count = 0;
                        while ((r = zin.read(buf)) > 0) {
                            fos.write(buf, 0, r);
                            count += r;
                            if (count > 64 * 1024 * 1024) throw new Exception("压缩包过大");
                        }
                        fos.close();
                        if (++guard > 4000) throw new Exception("文件过多");
                    }
                    zin.close();

                    String projectName = "导入工程";
                    File meta = new File(work, "project.json");
                    if (meta.exists()) {
                        org.json.JSONObject o = new org.json.JSONObject(Store.readText(meta));
                        projectName = o.optString("name", projectName);
                    }
                    File projects = Store.activeProjectsDir(MainActivity.this);
                    Store.ensure(projects);
                    String base = Store.safeName(projectName);
                    dest = new File(projects, base);
                    int seq = 2;
                    while (dest.exists()) {
                        dest = new File(projects, base + "-" + seq);
                        seq++;
                    }
                    Store.copyRec(work, dest);

                    Store.Project proj = Store.Project.fromDir(dest);
                    if (proj == null) throw new Exception("不是有效的 cosine 工程包");
                    proj.name = dest.getName();
                    boolean dup = false;
                    for (Store.Project other : Store.list(MainActivity.this)) {
                        if (other.dir.equals(dest)) continue;
                        if (other.pkg != null && other.pkg.equalsIgnoreCase(proj.pkg)) dup = true;
                    }
                    if (dup) proj.pkg = Store.nextPackage(MainActivity.this);
                    proj.save();
                    Store.deleteRec(work);
                } catch (Exception ex) {
                    err = ex.getMessage() == null ? "压缩包无法解析" : ex.getMessage();
                }
                final String fe = err;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        progress.dismiss();
                        if (fe != null) {
                            toast("导入失败：" + fe);
                        } else {
                            refresh();
                            toast("工程已导入");
                        }
                    }
                });
            }
        }).start();
    }

    private Dialog progressDialog(String text) {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, text, 15, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 12)));
        box.addView(new android.widget.ProgressBar(this), Ui.lp(-1, -2));
        Dialog d = Ui.sheet(this, box);
        d.setCancelable(false);
        return d;
    }

    /** 工程回收站：恢复或彻底删除被删掉的工程。 */
    private void showProjectTrash() {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "工程回收站", 16, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        ScrollView sv = new ScrollView(this);
        LinearLayout list = Ui.column(this);
        final java.util.List<File> items = Store.trashedProjects(this);
        if (items.isEmpty()) {
            list.addView(Ui.text(this, "回收站是空的。删除的工程会先放在这里，可以恢复。", 12, Ui.TEXT3, false));
        }
        final Dialog d = Ui.sheet(this, box);
        for (final File t : items) {
            LinearLayout row = Ui.row(this);
            row.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
            final TextView name = Ui.text(this, Store.trashedProjectName(t), 14, Ui.TEXT, false);
            row.addView(name, Ui.lp(0, -2, 1));
            TextView restore = Ui.action(this, "恢复", Ui.ACCENT);
            TextView purge = Ui.action(this, "彻底删除", Ui.DANGER);
            row.addView(restore);
            row.addView(purge);
            restore.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (Store.restoreProject(MainActivity.this, t)) {
                        toast("工程已恢复");
                        d.dismiss();
                        refresh();
                        showProjectTrash();
                    } else {
                        toast("恢复失败");
                    }
                }
            });
            purge.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Store.deleteRec(t);
                    toast("已彻底删除");
                    d.dismiss();
                    showProjectTrash();
                }
            });
            list.addView(row);
            Ui.divider(list, this);
        }
        sv.addView(list);
        box.addView(sv, Ui.lp(-1, Ui.dp(this, 320)));
    }

    private void showTutorialIfNeeded() {
        boolean shown = getSharedPreferences("cosine", MODE_PRIVATE).getBoolean("tutorialShown", false);
        if (shown) return;

        final String[][] steps = {
                {"新建工程", "点右下角的加号，填工程名和包名，选一个框架，工程就建好了。框架库已经内置，没网也能打开。"},
                {"进入工程", "工程卡片点一下就能进。左侧抽屉里有预览、查找替换、回收站、打包说明。"},
                {"编写代码", "代码区从屏幕顶部开始。右下角的 ↶ ↷ 是撤销重做，☰ 里是全部操作，键盘上面是常用符号。"},
                {"预览调试", "预览会真全屏，左上角日志按钮能看到页面报错和行号，右上角显示帧率和温度。"},
                {"打包安装", "工程菜单点打包：名称、包名、版本、图标、签名一屏改完，预检通过后一键出 APK。"}
        };
        final int[] idx = {0};

        final Dialog d = new Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        final LinearLayout card = Ui.column(this);
        card.setPadding(Ui.dp(this, 22), Ui.dp(this, 22), Ui.dp(this, 22), Ui.dp(this, 16));
        card.setBackground(Ui.roundRect(Ui.SURFACE, 20, Ui.STROKE, this));

        TextView stepNo = Ui.text(this, "第 1 步 / 共 5 步", 11, Ui.ACCENT, true);
        final TextView title = Ui.text(this, steps[0][0], 20, Ui.TEXT, true);
        final TextView desc = Ui.text(this, steps[0][1], 13, Ui.TEXT2, false);
        desc.setLineSpacing(Ui.dp(this, 4), 1f);
        title.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 8));
        card.addView(stepNo);
        card.addView(title);
        card.addView(desc);
        card.addView(Ui.space(this, 0, Ui.dp(this, 18)));

        final android.widget.CheckBox never = new android.widget.CheckBox(this);
        never.setText("不再提示");
        never.setTextSize(12);
        never.setTextColor(Ui.TEXT3);
        card.addView(never);

        LinearLayout nav = Ui.row(this);
        nav.setPadding(0, Ui.dp(this, 12), 0, 0);
        final TextView later = Ui.action(this, "稍后再说", Ui.TEXT2);
        final TextView prev = Ui.action(this, "上一步", Ui.TEXT2);
        final TextView next = Ui.action(this, "下一步", Ui.ACCENT);
        nav.addView(later, Ui.lp(0, -2, 1));
        nav.addView(prev);
        nav.addView(next);
        card.addView(nav);

        final Runnable paint = new Runnable() {
            @Override public void run() {
                stepNo.setText("第 " + (idx[0] + 1) + " 步 / 共 " + steps.length + " 步");
                title.setText(steps[idx[0]][0]);
                desc.setText(steps[idx[0]][1]);
                prev.setVisibility(idx[0] == 0 ? View.GONE : View.VISIBLE);
                next.setText(idx[0] == steps.length - 1 ? "开始使用" : "下一步");
            }
        };
        paint.run();

        prev.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (idx[0] > 0) { idx[0]--; paint.run(); }
            }
        });
        next.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (idx[0] < steps.length - 1) {
                    idx[0]++;
                    paint.run();
                    return;
                }
                if (never.isChecked()) markTutorialShown();
                d.dismiss();
                showNewProject();
            }
        });
        later.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (never.isChecked()) markTutorialShown();
                d.dismiss();
            }
        });

        d.setContentView(card);
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            android.view.WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.6f;
            lp.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.88f);
            lp.height = android.view.WindowManager.LayoutParams.WRAP_CONTENT;
            w.setAttributes(lp);
            w.setGravity(Gravity.CENTER);
        }
        d.setCancelable(true);
        d.show();
    }

    private void markTutorialShown() {
        getSharedPreferences("cosine", MODE_PRIVATE).edit().putBoolean("tutorialShown", true).apply();
    }

    // ---------------- 设置 ----------------

    private void showSettings() {
        final android.content.SharedPreferences sp = getSharedPreferences("cosine", MODE_PRIVATE);
        LinearLayout box = Ui.column(this);
        try {
            box.addView(Ui.text(this, "设置", 18, Ui.TEXT, true));
            box.addView(Ui.space(this, 0, Ui.dp(this, 2)));
            box.addView(Ui.text(this, "只影响这台设备，改完立即生效。", 12, Ui.TEXT3, false));
            box.addView(Ui.space(this, 0, Ui.dp(this, 14)));

            // 主题色
            box.addView(Ui.label(this, "主题色"));
            box.addView(Ui.space(this, 0, Ui.dp(this, 6)));
            LinearLayout colors = Ui.row(this);
            final int curAccent = sp.getInt("accentColor", Ui.ACCENTS[0]);
            for (int k = 0; k < Ui.ACCENTS.length; k++) {
                final int color = Ui.ACCENTS[k];
                boolean on = color == curAccent;
                TextView chip = Ui.text(this, Ui.ACCENT_NAMES[k], 12, on ? 0xFFFFFFFF : Ui.TEXT2, on);
                chip.setGravity(Gravity.CENTER);
                chip.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
                chip.setBackground(Ui.roundRect(on ? color : Ui.SURFACE2, 12,
                        on ? color : Ui.STROKE, this));
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        sp.edit().putInt("accentColor", color).apply();
                        Ui.setAccent(color);
                        recreate();
                    }
                });
                LinearLayout.LayoutParams lp = Ui.lp(0, -2, 1);
                lp.rightMargin = Ui.dp(this, 6);
                colors.addView(chip, lp);
            }
            box.addView(colors);
            box.addView(Ui.space(this, 0, Ui.dp(this, 14)));

            // 界面缩放
            box.addView(Ui.label(this, "界面缩放"));
            box.addView(Ui.space(this, 0, Ui.dp(this, 6)));
            LinearLayout sizes = Ui.row(this);
            final float[] vals = {0.85f, 1f, 1.15f, 1.3f};
            String[] sn = {"小", "标准", "大", "特大"};
            final float curScale = sp.getFloat("uiScale", 1f);
            for (int k = 0; k < vals.length; k++) {
                final float v = vals[k];
                boolean on = Math.abs(curScale - v) < 0.01f;
                TextView chip = Ui.text(this, sn[k], 12, on ? 0xFFFFFFFF : Ui.TEXT2, on);
                chip.setGravity(Gravity.CENTER);
                chip.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
                chip.setBackground(Ui.roundRect(on ? Ui.ACCENT : Ui.SURFACE2, 12,
                        on ? Ui.ACCENT : Ui.STROKE, this));
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View view) {
                        sp.edit().putFloat("uiScale", v).apply();
                        Ui.scale = v;
                        recreate();
                    }
                });
                LinearLayout.LayoutParams lp = Ui.lp(0, -2, 1);
                lp.rightMargin = Ui.dp(this, 6);
                sizes.addView(chip, lp);
            }
            box.addView(sizes);
            box.addView(Ui.space(this, 0, Ui.dp(this, 14)));

            // 预览方向
            box.addView(Ui.label(this, "预览方向"));
            box.addView(Ui.space(this, 0, Ui.dp(this, 6)));
            LinearLayout dirs = Ui.row(this);
            final boolean land = sp.getBoolean("previewLandscape", false);
            String[] dn = {"跟随工程", "总是横屏"};
            for (int k = 0; k < 2; k++) {
                final boolean v = k == 1;
                boolean on = land == v;
                TextView chip = Ui.text(this, dn[k], 12, on ? 0xFFFFFFFF : Ui.TEXT2, on);
                chip.setGravity(Gravity.CENTER);
                chip.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
                chip.setBackground(Ui.roundRect(on ? Ui.ACCENT : Ui.SURFACE2, 12,
                        on ? Ui.ACCENT : Ui.STROKE, this));
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View view) {
                        sp.edit().putBoolean("previewLandscape", v).apply();
                        toast(v ? "预览时总是横屏" : "预览时跟随工程设置");
                    }
                });
                LinearLayout.LayoutParams lp = Ui.lp(0, -2, 1);
                lp.rightMargin = Ui.dp(this, 6);
                dirs.addView(chip, lp);
            }
            box.addView(dirs);
            box.addView(Ui.space(this, 0, Ui.dp(this, 14)));

            // 存储
            box.addView(Ui.label(this, "存储与缓存"));
            box.addView(Ui.space(this, 0, Ui.dp(this, 6)));
            LinearLayout info = Ui.column(this);
            info.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
            info.setBackground(Ui.roundRect(Ui.SURFACE2, 12, Ui.STROKE, this));
            final TextView projLine = addInfoRow(info, "工程文件", "计算中…");
            final TextView trashLine = addInfoRow(info, "回收站", "计算中…");
            final TextView cacheLine = addInfoRow(info, "缓存", "计算中…");
            box.addView(info);
            box.addView(Ui.space(this, 0, Ui.dp(this, 8)));

            LinearLayout cleanRow = Ui.row(this);
            TextView clean = Ui.button(this, "清理缓存", true);
            TextView cleanTrash = Ui.button(this, "清空回收站", false);
            cleanRow.addView(clean, Ui.lp(0, -2, 1));
            cleanRow.addView(Ui.space(this, Ui.dp(this, 8), 0));
            cleanRow.addView(cleanTrash, Ui.lp(0, -2, 1));
            box.addView(cleanRow);
            box.addView(Ui.space(this, 0, Ui.dp(this, 6)));
            box.addView(Ui.text(this, "清理缓存不会动工程文件，只删打包临时文件和网页缓存。",
                    11, Ui.TEXT3, false));
            box.addView(Ui.space(this, 0, Ui.dp(this, 14)));

            // 体验音乐（内置 AnySound 三个版本，各自单独加载）；优化版不开放
            if (!BuildConfig.FLAVOR.equals("opt")) {
            box.addView(Ui.label(this, "体验音乐"));
            box.addView(Ui.space(this, 0, Ui.dp(this, 6)));
            box.addView(Ui.text(this, "内置 AnySound 三个版本的完整源码。选一个才会加载那一个，"
                    + "三个版本不会同时运行，也不会预加载，避免卡顿。长按某一条可切成竖屏打开。",
                    11, Ui.TEXT3, false));
            box.addView(Ui.space(this, 0, Ui.dp(this, 8)));
            final String[][] verses = {
                    {"v1", "AnySound 原始版", "26.6.7 · 与副本版内容相同"},
                    {"v2", "AnySound 副本版", "26.6.7 · 与原始版内容相同"},
                    {"v3", "AnySound 1.15.0 版", "最新一版 · 界面与脚本有改动"}
            };
            for (int k = 0; k < verses.length; k++) {
                final String ver = verses[k][0];
                final String vname = verses[k][1];
                LinearLayout item = Ui.row(this);
                item.setGravity(Gravity.CENTER_VERTICAL);
                item.setPadding(Ui.dp(this, 12), Ui.dp(this, 11), Ui.dp(this, 12), Ui.dp(this, 11));
                item.setBackground(Ui.roundRect(Ui.SURFACE2, 12, Ui.STROKE, this));
                LinearLayout col = Ui.column(this);
                final TextView nm = Ui.text(this, vname, 14, Ui.TEXT, true);
                TextView ds = Ui.text(this, verses[k][2], 11, Ui.TEXT3, false);
                ds.setPadding(0, Ui.dp(this, 3), 0, 0);
                col.addView(nm);
                col.addView(ds);
                item.addView(col, Ui.lp(0, -2, 1f));
                TextView arrow = Ui.text(this, "›", 20, Ui.TEXT3, false);
                item.addView(arrow);
                item.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View view) {
                        // 以前这里故意等 420 毫秒才跳，看着像卡了一下；
                        // 现在直接跳，解压界面自己会显示进度。
                        MusicDemoActivity.open(MainActivity.this, ver);
                    }
                });
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, -2);
                ilp.bottomMargin = Ui.dp(this, 8);
                // 长按：切横屏 / 竖屏（默认横屏）
                item.setOnLongClickListener(new View.OnLongClickListener() {
                    @Override public boolean onLongClick(View view) {
                        boolean portrait = sp.getBoolean("musicPortrait_" + ver, false);
                        sp.edit().putBoolean("musicPortrait_" + ver, !portrait).apply();
                        toast(portrait ? vname + "：下次横屏打开" : vname + "：下次竖屏打开");
                        return true;
                    }
                });
                box.addView(item, ilp);
            }
            box.addView(Ui.space(this, 0, Ui.dp(this, 8)));
            }

            // 隐私与关于
            TextView privacy = Ui.action(this, "隐私政策与年龄确认（" + Privacy.VERSION + "）", Ui.ACCENT);
            privacy.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
            privacy.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { Privacy.showInfo(MainActivity.this); }
            });
            box.addView(privacy);
            Ui.divider(box, this);

            String ver = "";
            try {
                ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            } catch (Throwable ignored) { }
            box.addView(Ui.text(this, "cosine " + ver + " · " + getPackageName(), 11, Ui.TEXT3, false));
            box.addView(Ui.space(this, 0, Ui.dp(this, 10)));

            TextView close = Ui.button(this, "关闭", false);
            box.addView(close, Ui.lp(-1, -2));

            android.widget.ScrollView sv = new android.widget.ScrollView(this);
            sv.setVerticalScrollBarEnabled(false);
            sv.addView(box);
            int maxH = (int) (getResources().getDisplayMetrics().heightPixels * 0.78f);
            sv.setLayoutParams(new LinearLayout.LayoutParams(-1, maxH));
            final android.app.Dialog d = Ui.sheet(this, sv);
            close.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { d.dismiss(); }
            });

            clean.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try { clearCache(); } catch (Throwable ignored) { }
                    cacheLine.setText(sizeText(cacheBytes()));
                    toast("缓存已清理");
                }
            });
            cleanTrash.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    int n = 0;
                    try {
                        for (Store.Project sp0 : Store.list(MainActivity.this)) {
                            Store.emptyTrash(sp0.dir);
                            n++;
                        }
                    } catch (Throwable ignored) { }
                    trashLine.setText("0 B");
                    toast(n == 0 ? "还没有回收站" : "已清空 " + n + " 个工程的回收站");
                }
            });

            // 打开后再算大小，慢了也不会卡住界面
            new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
                @Override public void run() {
                    try {
                        java.util.List<Store.Project> ps = Store.list(MainActivity.this);
                        long projectSize = 0, trashSize = 0;
                        for (Store.Project sp0 : ps) {
                            projectSize += sizeOf(sp0.dir);
                            if (sp0.dir != null) trashSize += sizeOf(new File(sp0.dir, ".trash"));
                        }
                        projLine.setText(ps.size() + " 个 · " + sizeText(projectSize));
                        trashLine.setText(sizeText(trashSize));
                        cacheLine.setText(sizeText(cacheBytes()));
                    } catch (Throwable t) {
                        projLine.setText("—");
                        trashLine.setText("—");
                        cacheLine.setText("—");
                    }
                }
            });
        } catch (Throwable t) {
            toast("设置打开失败：" + t.getMessage());
        }
    }

    private long cacheBytes() {
        try {
            long n = sizeOf(getCacheDir());
            File ext = null;
            try { ext = getExternalCacheDir(); } catch (Throwable ignored) { }
            if (ext != null) n += sizeOf(ext);
            return n;
        } catch (Throwable t) {
            return 0;
        }
    }

    private TextView addInfoRow(LinearLayout parent, String k, String v) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        row.addView(Ui.text(this, k, 13, Ui.TEXT2, false), Ui.lp(0, -2, 1));
        TextView val = Ui.text(this, v, 13, Ui.TEXT, true);
        row.addView(val);
        parent.addView(row);
        return val;
    }

    private static String sizeText(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return String.format("%.1f KB", b / 1024.0);
        return String.format("%.1f MB", b / (1024.0 * 1024.0));
    }

    private static long sizeOf(File f) {
        if (f == null || !f.exists()) return 0;
        if (f.isFile()) return f.length();
        long s = 0;
        File[] cs = f.listFiles();
        if (cs != null) for (File c : cs) s += sizeOf(c);
        return s;
    }

    private void clearCache() {
        try {
            File[] cs = getCacheDir().listFiles();
            if (cs != null) for (File c : cs) deleteRec(c);
            File ext = getExternalCacheDir();
            File[] es = ext == null ? null : ext.listFiles();
            if (es != null) for (File c : es) deleteRec(c);
            if (webViewsCache() != null) deleteRec(webViewsCache());
        } catch (Throwable ignored) {
        }
    }

    private File webViewsCache() {
        File d = new File(getFilesDir().getParentFile(), "cache");
        return d.exists() ? d : null;
    }

    private static void deleteRec(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] cs = f.listFiles();
            if (cs != null) for (File c : cs) deleteRec(c);
        }
        f.delete();
    }

    // ---------------- 框架选择 ----------------

    private void showFrameworkPicker(final TextView fwValue, final String[] chosen) {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "选择框架", 17, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 4)));
        box.addView(Ui.text(this, "点一下就能选。娱乐那一组是给你直接玩的，打开预览就能用。",
                12, Ui.TEXT3, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 12)));

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout list = Ui.column(this);

        for (String[] group : Templates.GROUPS) {
            TextView lab = Ui.label(this, group[0]);
            lab.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 6));
            list.addView(lab);

            LinearLayout row = null;
            int inRow = 0;
            for (int i = 1; i < group.length; i++) {
                if (inRow == 0) {
                    row = Ui.row(this);
                    list.addView(row);
                }
                final String fwname = group[i];
                boolean on = fwname.equals(chosen[0]);
                TextView cell = Ui.text(this, fwname, 13, on ? 0xFFFFFFFF : Ui.TEXT, on);
                cell.setGravity(Gravity.CENTER);
                cell.setPadding(Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14));
                cell.setBackground(Ui.roundRect(on ? Ui.ACCENT : Ui.SURFACE2, 12,
                        on ? Ui.ACCENT : Ui.STROKE, this));
                cell.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        chosen[0] = fwname;
                        fwValue.setText(fwname);
                        pDismiss.run();
                    }
                });
                LinearLayout.LayoutParams lp = Ui.lp(0, -2, 1);
                if (inRow == 0) lp.rightMargin = Ui.dp(this, 8);
                row.addView(cell, lp);
                inRow++;
                if (inRow == 2) inRow = 0;
            }
            if (inRow == 1) {
                LinearLayout.LayoutParams pad = Ui.lp(0, -2, 1);
                row.addView(new View(this), pad);
            }
        }
        sv.addView(list);
        box.addView(sv, Ui.lp(-1, Ui.dp(this, 360)));
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));

        TextView cancel = Ui.button(this, "取消", false);
        box.addView(cancel, Ui.lp(-1, -2));

        final android.app.Dialog d = Ui.sheet(this, box);
        pDismiss = new Runnable() {
            @Override public void run() { d.dismiss(); }
        };
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
    }

    private Runnable pDismiss = new Runnable() {
        @Override public void run() { }
    };

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
