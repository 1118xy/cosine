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
import android.widget.HorizontalScrollView;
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
        // 整段兜住：任何一步出错都要能看见原因，绝不交给系统白屏
        try {
            Ui.scale = getSharedPreferences("cosine", MODE_PRIVATE).getFloat("uiScale", 1f);
            Ui.loadAccent(this);
            Skill.get(this);
            Ui.fullScreen(this);
            if (!Guard.unlocked && !Guard.intact(this)) {
                // 之前这里直接 return，Dialog 一旦弹不出来就是白屏。
                // 现在只在真的被改包时提示，且不阻断启动。
                Guard.noteMismatch(this);
            }
            // 安装包版本：它只是个下载器，直接进安装包页面，不进编辑器
            if ("setup".equals(BuildConfig.FLAVOR)) {
                startActivity(new Intent(this, SetupActivity.class));
                finish();
                return;
            }
            setContentView(buildUi());
            Privacy.showIfNeeded(this, new Runnable() {
                @Override public void run() {
                    // 合集包：工具箱直接进工具箱；编程版直接进版本选择（不用选新手/老手）
                    String fl = top.cosine.editor.BuildConfig.FLAVOR;
                    if ("toolbox".equals(fl)) {
                        try { startActivity(new Intent(MainActivity.this, ToolboxActivity.class)); } catch (Throwable ignored) { }
                        return;
                    }
                    if ("prog".equals(fl)) {
                        try { startActivity(new Intent(MainActivity.this, ModePickerActivity.class)); } catch (Throwable ignored) { }
                        return;
                    }
                    // 1.52.2：直接进入，不再问「新手 / 老手」、不再问「工程放哪儿」、不再走「系统文件向导」。
                    // 默认给老手（完整界面）；权限一给，系统文件自动静默装好，用户什么都不用点。
                    try {
                        if (!Skill.chosen(MainActivity.this)) Skill.set(MainActivity.this, Skill.VETERAN);
                    } catch (Throwable ignored) { }
                    try {
                        ensurePermission();
                    } catch (Throwable ignored) { }
                    try {
                        showTutorialIfNeeded();
                    } catch (Throwable ignored) { }
                    try {
                        checkSystemFiles();
                    } catch (Throwable ignored) { }
                    try {
                        refresh();
                    } catch (Throwable t) {
                        toast("读取工程出错：" + t);
                    }
                    try { autoOpenOwnCenter(); } catch (Throwable ignored) { }
                    try {
                        String act = getIntent() == null ? null : getIntent().getAction();
                        if ("open_settings".equals(act)) showSettings();
                    } catch (Throwable ignored) { }
                    // 全面版第一次启动：先让用户选版本
                    try {
                        if (Variant.isFull() && !Mode.chosen(MainActivity.this)
                                && (getIntent() == null || !getIntent().getBooleanExtra("mode_just_set", false))) {
                            startActivity(new Intent(MainActivity.this, ModePickerActivity.class));
                        }
                    } catch (Throwable ignored) { }
                }
            });
        } catch (Throwable t) {
            showStartupError(t);
        }
    }

    /** 启动失败时的兜底页：白底黑字写清原因，能复制。 */
    private void showStartupError(Throwable t) {
        try {
            java.io.StringWriter sw = new java.io.StringWriter();
            java.io.PrintWriter pw = new java.io.PrintWriter(sw);
            pw.println("cosine 启动失败");
            pw.println("系统：Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
            pw.println("版本：" + BuildConfig.VERSION_NAME);
            pw.println();
            t.printStackTrace(pw);
            pw.flush();
            final String txt = sw.toString();

            LinearLayout box = Ui.column(this);
            box.setBackgroundColor(0xFFFFFFFF);
            box.setPadding(Ui.dp(this, 16), Ui.dp(this, 30), Ui.dp(this, 16), Ui.dp(this, 16));
            box.addView(Ui.text(this, "cosine 启动失败", 18, Ui.TEXT, true));
            box.addView(Ui.space(this, 0, Ui.dp(this, 8)));
            box.addView(Ui.text(this, "把下面这段发我（QQ 1218742069），照这个就能修。", 12, Ui.TEXT2, false));
            box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
            TextView body = Ui.text(this, txt, 10, Ui.TEXT2, false);
            body.setTextIsSelectable(true);
            ScrollView sv = new ScrollView(this);
            sv.addView(body);
            box.addView(sv, Ui.lp(-1, 0, 1));
            TextView copy = Ui.button(this, "复制", true);
            copy.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try {
                        android.content.ClipboardManager cm = (android.content.ClipboardManager)
                                getSystemService(CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("cosine", txt));
                        toast("已复制");
                    } catch (Throwable ignored) { }
                }
            });
            box.addView(copy, Ui.lp(-1, -2));
            setContentView(box);
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onPause() {
        UsageLog.end(this);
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
        UsageLog.begin(this);
        // 1.51.0：本地文件树只铺一次，后台悄悄铺，不挡界面
        try { ensureFsTree(); } catch (Throwable ignored) { }
    }

    /** 本地 132 个文件夹 / 1500+ 文件与神秘系统文件：第一次进来后台铺开。 */
    private void ensureFsTree() {
        final android.content.SharedPreferences sp = getSharedPreferences("cosine", MODE_PRIVATE);
        if (sp.getBoolean("fsTreeBuilt_v151", false)) return;
        if (FsTree.dirs(FsTree.root(this)).size() >= 100) {
            sp.edit().putBoolean("fsTreeBuilt_v151", true).apply();
            return;
        }
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    FsTree.build(MainActivity.this, false);
                    sp.edit().putBoolean("fsTreeBuilt_v151", true).apply();
                    UsageLog.note(MainActivity.this, "铺开本地文件树");
                } catch (Throwable ignored) { }
            }
        }).start();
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

        // ---------- 顶栏：logo + 名字 + 设置 / 更多 ----------
        // 原来五个胶囊硬塞一行，1080 宽的小屏会把标题整个压扁，所以改成
        // 一行只留两个动作，其余入口放到下面那条可横滑的胶囊里。
        LinearLayout header = Ui.row(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.dp(this, 18), Ui.dp(this, 14), Ui.dp(this, 18), Ui.dp(this, 10));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        logo.setBackground(Ui.roundRect(Ui.SURFACE2, 10, this));
        logo.setPadding(Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3));
        LinearLayout.LayoutParams logoLp = Ui.lp(Ui.dp(this, 36), Ui.dp(this, 36));
        logoLp.rightMargin = Ui.dp(this, 11);
        header.addView(logo, logoLp);

        LinearLayout titles = Ui.column(this);
        TextView t = Ui.text(this, "cosine", 23, Ui.TEXT, true);
        t.setLetterSpacing(0.02f);
        titles.addView(t);
        String ver = "";
        try {
            ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable ignored) { }
        TextView sub = Ui.text(this, "工程列表 · v" + ver, 11, Ui.TEXT3, false);
        sub.setLetterSpacing(0.08f);
        sub.setPadding(0, Ui.dp(this, 3), 0, 0);
        titles.addView(sub);
        header.addView(titles, Ui.lp(0, -2, 1));

        // 小头像：连点三下弹「隐私与账号」面板（密码箱 / 隐私空间 / 隐私政策 / 账号）
        final TextView avatar = Ui.text(this, "谢", 13, 0xFFFFFFFF, true);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(Ui.roundRect(Ui.ACCENT, 99, this));
        LinearLayout.LayoutParams avLp = Ui.lp(Ui.dp(this, 32), Ui.dp(this, 32));
        avLp.rightMargin = Ui.dp(this, 8);
        header.addView(avatar, avLp);
        final int[] avTaps = {0};
        final long[] avLast = {0};
        avatar.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                long now = System.currentTimeMillis();
                if (now - avLast[0] > 1200) avTaps[0] = 0;
                avTaps[0]++;
                avLast[0] = now;
                if (avTaps[0] >= 3) {
                    avTaps[0] = 0;
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                    showPrivacySheet();
                }
            }
        });

        TextView setBtn = pill("设置", Ui.TEXT2, Ui.SURFACE2, Ui.STROKE, 0);
        setBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showSettings(); }
        });
        header.addView(setBtn);

        TextView moreBtn = pill("更多", 0xFFFFFFFF, Ui.ACCENT, 0, 0);
        moreBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showMore(); }
        });
        LinearLayout.LayoutParams moreLp = Ui.lp(-2, -2);
        moreLp.leftMargin = Ui.dp(this, 8);
        header.addView(moreBtn, moreLp);

        // 隐形盒子：按住标题 3 秒，输密码才开。界面上没有任何「隐私空间」字样。
        // 长按一次 = 隐私空间；快速长按三次 = 密码箱（有独立密码 + 手机号 + 人脸二次验证）。
        final int[] taps = {0};
        final long[] lastTap = {0};
        final android.os.Handler h = new android.os.Handler();
        final Runnable act = new Runnable() {
            @Override public void run() {
                int n = taps[0];
                taps[0] = 0;
                try {
                    startActivity(new Intent(MainActivity.this,
                            n >= 3 ? VaultBoxActivity.class : VaultActivity.class));
                } catch (Throwable t) {
                    toast("打不开：" + t.getMessage());
                }
            }
        };
        View.OnLongClickListener hidden = new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                long now = System.currentTimeMillis();
                if (now - lastTap[0] > 1500) taps[0] = 0;
                taps[0]++;
                lastTap[0] = now;
                h.removeCallbacks(act);
                h.postDelayed(act, taps[0] >= 3 ? 200 : 750);
                return true;
            }
        };
        titles.setOnLongClickListener(hidden);
        logo.setOnLongClickListener(hidden);
        page.addView(header, Ui.lp(-1, -2));

        // ---------- 快捷入口：一条可横滑的胶囊，装不下就左右滑，不会挤坏排版 ----------
        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout chipRow = Ui.row(this);
        chipRow.setGravity(Gravity.CENTER_VERTICAL);
        chipRow.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 18), Ui.dp(this, 12));
        if (!Skill.newbie()) {
            if (Mode.studio()) addChip(chipRow, "创作台", StudioActivity.class);
            if (!Mode.isOpt()) addChip(chipRow, "浏览器", BrowserActivity.class);
            if (!Mode.isOpt()) addChip(chipRow, "记录本", JournalActivity.class);
            // Christian 3D：优化版和商店精简版没有，其余版本都在第一排
            if (!Mode.isOpt() && !Variant.isOpt() && !Variant.isStore())
                addChip(chipRow, "Christian 3D", ChristianActivity.class);
        }
        // 1.52.2：图标旁边就是「Cosine 工具箱」入口，点一下直接进工具箱；
        // 长按可以下载独立安装包（工具箱本来就是另一个 App）。
        addToolboxChip(chipRow);
        addChip(chipRow, "工具台", ToolsActivity.class);
        addChip(chipRow, "电脑", Win10Activity.class);
        if (!Mode.isOpt() && !Variant.isStore()) addChip(chipRow, "视频流", FeedActivity.class);
        chipScroll.addView(chipRow, new android.widget.FrameLayout.LayoutParams(-2, -2));
        page.addView(chipScroll, Ui.lp(-1, -2));

        if (Skill.newbie()) addChip(chipRow, "新手教程", TutorialActivity.class);

        noticeBox = Ui.column(this);
        LinearLayout.LayoutParams nlp = Ui.lp(-1, -2);
        nlp.setMargins(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 16), 0);
        page.addView(noticeBox, nlp);
        refreshRemote();

        // 搜索工程
        LinearLayout searchBox = Ui.row(this);
        LinearLayout.LayoutParams sbp = Ui.lp(-1, -2);
        sbp.setMargins(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 2));
        searchBox.setGravity(Gravity.CENTER_VERTICAL);
        searchBox.setBackground(Ui.roundRect(Ui.SURFACE2, 999, this));
        searchBox.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 14), 0);
        TextView magnifier = Ui.text(this, "⌕", 17, Ui.TEXT3, false);
        magnifier.setPadding(0, 0, Ui.dp(this, 6), 0);
        searchBox.addView(magnifier);
        search = new EditText(this);
        search.setHint("搜索工程名或包名");
        search.setHintTextColor(Ui.TEXT3);
        search.setTextColor(Ui.TEXT);
        search.setTextSize(14);
        search.setSingleLine(true);
        search.setBackgroundColor(Color.TRANSPARENT);
        search.setPadding(0, Ui.dp(this, 13), 0, Ui.dp(this, 13));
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
        tip.setGravity(Gravity.CENTER_VERTICAL);
        tip.setPadding(Ui.dp(this, 20), Ui.dp(this, 6), Ui.dp(this, 16), Ui.dp(this, 4));
        counter = Ui.text(this, "", 12, Ui.TEXT3, false);
        tip.addView(counter, Ui.lp(0, -2, 1));
        TextView importEntry = pill("导入", Ui.ACCENT, 0xFFF2F6FF, 0, 10);
        importEntry.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickProjectPackage(); }
        });
        tip.addView(importEntry);
        tip.addView(Ui.space(this, Ui.dp(this, 8), 0));
        TextView trashEntry = pill("回收站", Ui.TEXT2, Ui.SURFACE2, Ui.STROKE, 10);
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
        // 列表渲染整段兜住：某个工程的图标或目录读不出来时，只坏这一张卡，不整页白屏
        try {
            refreshInner();
        } catch (Throwable t) {
            try {
                if (listBox == null) return;
                listBox.removeAllViews();
                TextView err = Ui.text(this, "工程列表读取出错：" + t, 12, Ui.TEXT3, false);
                listBox.addView(err);
                TextView again = Ui.button(this, "重新读取", false);
                again.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { try { refreshInner(); } catch (Throwable ignored) { } }
                });
                listBox.addView(again, Ui.lp(-1, -2));
            } catch (Throwable ignored) { }
        }
    }

    private void refreshInner() {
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
            // 空状态也做成一张卡，别再让整页只剩两行灰字
            LinearLayout empty = Ui.column(this);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setPadding(Ui.dp(this, 18), Ui.dp(this, 34), Ui.dp(this, 18), Ui.dp(this, 34));
            empty.setBackground(Ui.roundRect(Ui.SURFACE, 18, Ui.STROKE, this));

            TextView mark = Ui.text(this, all.isEmpty() ? "＋" : "⌕", 30,
                    all.isEmpty() ? Ui.ACCENT : Ui.TEXT3, true);
            mark.setGravity(Gravity.CENTER);
            mark.setBackground(Ui.circle(all.isEmpty() ? 0xFFEAF0FF : Ui.SURFACE2, this));
            mark.setLayoutParams(Ui.lp(Ui.dp(this, 64), Ui.dp(this, 64)));
            empty.addView(mark);

            TextView title = Ui.text(this, all.isEmpty() ? "还没有工程" : "没有匹配的工程",
                    17, Ui.TEXT, true);
            title.setGravity(Gravity.CENTER);
            title.setPadding(0, Ui.dp(this, 14), 0, 0);
            empty.addView(title);

            TextView desc = Ui.text(this, all.isEmpty()
                            ? "新建一个工程就能开始写页面：\n选目录、起名字、挑主色，三步就好。"
                            : "换个关键词试试，工程名和包名都能搜。",
                    12, Ui.TEXT3, false);
            desc.setGravity(Gravity.CENTER);
            desc.setLineSpacing(Ui.dp(this, 4), 1f);
            desc.setPadding(0, Ui.dp(this, 7), 0, 0);
            empty.addView(desc);

            if (all.isEmpty()) {
                Button make = Ui.button(this, "新建工程", true);
                LinearLayout.LayoutParams blp = Ui.lp(-2, -2);
                blp.topMargin = Ui.dp(this, 16);
                empty.addView(make, blp);
                make.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { showNewProject(); }
                });
            }
            LinearLayout.LayoutParams elp = Ui.lp(-1, -2);
            elp.topMargin = Ui.dp(this, 16);
            listBox.addView(empty, elp);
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

    /** 小胶囊：首页顶栏与快捷入口共用一套样式。 */
    private TextView pill(String label, int textColor, int bg, int stroke, int padH) {
        TextView v = Ui.text(this, label, 13, textColor, textColor == 0xFFFFFFFF);
        int px = Ui.dp(this, padH > 0 ? padH : 13);
        v.setPadding(px, Ui.dp(this, 8), px, Ui.dp(this, 8));
        v.setBackground(stroke == 0 ? Ui.roundRect(bg, 999, this) : Ui.roundRect(bg, 999, stroke, this));
        v.setClickable(true);
        return v;
    }

    /** 快捷入口：点一下直接进对应页面。 */
    /** 工具箱入口：点一下进工具箱，长按下载独立的工具箱 APK。 */
    private void addToolboxChip(LinearLayout row) {
        TextView c = pill("Cosine 工具箱", Ui.TEXT2, Ui.SURFACE, Ui.STROKE, 0);
        LinearLayout.LayoutParams lp = Ui.lp(-2, -2);
        lp.rightMargin = Ui.dp(this, 8);
        c.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                // 点进去是一个「工具箱」选项页：既能下 APK，也能直接打开已经内置的那一个
                try {
                    new android.app.AlertDialog.Builder(MainActivity.this)
                            .setTitle("Cosine 工具箱")
                            .setItems(new String[]{"下载工具箱 APK（37MB，装完独立使用）", "直接打开工具箱（已内置，不用装）"},
                                    new android.content.DialogInterface.OnClickListener() {
                                        @Override public void onClick(android.content.DialogInterface d, int which) {
                                            if (which == 0) {
                                                ToolboxActivity.downloadToolboxApk(MainActivity.this, false);
                                                toast("开始下载工具箱 APK，下完点一下就能装");
                                            } else {
                                                try { startActivity(new Intent(MainActivity.this, ToolboxActivity.class)); }
                                                catch (Throwable t) { toast("工具箱打不开：" + t.getMessage()); }
                                            }
                                        }
                                    })
                            .show();
                } catch (Throwable t) { toast("打不开：" + t.getMessage()); }
            }
        });
        c.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                ToolboxActivity.downloadToolboxApk(MainActivity.this, false);
                toast("开始下载 Cosine 工具箱 APK，下完点一下就能装");
                return true;
            }
        });
        row.addView(c, lp);
    }

    private void addChip(LinearLayout row, String label, final Class<?> target) {
        TextView c = pill(label, Ui.TEXT2, Ui.SURFACE, Ui.STROKE, 0);
        LinearLayout.LayoutParams lp = Ui.lp(-2, -2);
        lp.rightMargin = Ui.dp(this, 8);
        c.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    startActivity(new Intent(MainActivity.this, target));
                } catch (Throwable t) {
                    toast("打不开：" + t.getMessage());
                }
            }
        });
        row.addView(c, lp);
    }

    private View projectCard(final Store.Project p) {
        // 卡片分两层：上层是图标 + 名字 + 包名，下层是版本和时间。
        // 原来只有 46dp 图标加两行字，一个工程时整页看着空，所以放大到 56dp 并把信息补齐。
        LinearLayout card = Ui.column(this);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 12));
        card.setBackground(Ui.roundRect(Ui.SURFACE, 16, Ui.STROKE, this));
        card.setClickable(true);
        card.setElevation(Ui.dp(this, 2));

        LinearLayout top = Ui.row(this);
        top.setGravity(Gravity.CENTER_VERTICAL);

        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
        icon.setBackground(Ui.roundRect(Ui.SURFACE2, 14, this));
        LinearLayout.LayoutParams ip = Ui.lp(Ui.dp(this, 56), Ui.dp(this, 56));
        ip.rightMargin = Ui.dp(this, 13);
        icon.setLayoutParams(ip);
        boolean hasIcon = false;
        if (p.iconFile().exists()) {
            Bitmap bm = BitmapFactory.decodeFile(p.iconFile().getAbsolutePath());
            if (bm != null) {
                icon.setImageBitmap(bm);
                hasIcon = true;
            }
        }
        if (!hasIcon) icon.setImageResource(R.drawable.ic_app_default);
        top.addView(icon);

        LinearLayout texts = Ui.column(this);
        TextView name = Ui.text(this, p.name, 17, Ui.TEXT, true);
        name.setMaxLines(1);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView pkg = Ui.text(this, p.pkg == null ? "" : p.pkg, 11, Ui.TEXT3, false);
        pkg.setMaxLines(1);
        pkg.setEllipsize(android.text.TextUtils.TruncateAt.END);
        pkg.setPadding(0, Ui.dp(this, 4), 0, 0);
        texts.addView(name);
        texts.addView(pkg);
        top.addView(texts, Ui.lp(0, -2, 1));

        LinearLayout openCol = Ui.column(this);
        openCol.setGravity(Gravity.CENTER);
        TextView openTxt = Ui.text(this, "打开", 12, Ui.ACCENT, true);
        openTxt.setGravity(Gravity.CENTER);
        TextView arrow = Ui.text(this, "›", 20, Ui.ACCENT, true);
        arrow.setGravity(Gravity.CENTER);
        openCol.addView(openTxt);
        openCol.addView(arrow);
        LinearLayout.LayoutParams openLp = Ui.lp(-2, -2);
        openLp.leftMargin = Ui.dp(this, 8);
        top.addView(openCol, openLp);
        card.addView(top, Ui.lp(-1, -2));

        // 下层信息：版本 · 页面数 · 建的时间
        LinearLayout meta = Ui.row(this);
        meta.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams mlp = Ui.lp(-1, -2);
        mlp.topMargin = Ui.dp(this, 10);
        String when = "";
        try {
            when = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.CHINA)
                    .format(new java.util.Date(p.created));
        } catch (Throwable ignored) { }
        int pages = 0;
        try {
            File[] fs = p.dir == null ? null : p.dir.listFiles();
            if (fs != null) {
                for (File f : fs) {
                    if (f.isFile() && f.getName().toLowerCase().endsWith(".html")) pages++;
                }
            }
        } catch (Throwable ignored) { }
        String metaTxt = "v" + p.versionName
                + (pages > 0 ? "  ·  " + pages + " 个页面" : "")
                + (when.isEmpty() ? "" : "  ·  " + when);
        meta.addView(Ui.text(this, metaTxt, 11, Ui.TEXT3, false), Ui.lp(0, -2, 1));
        if (p.isImported()) {
            TextView flag = Ui.text(this, "导入包", 10, Ui.ACCENT, true);
            flag.setPadding(Ui.dp(this, 7), Ui.dp(this, 3), Ui.dp(this, 7), Ui.dp(this, 3));
            flag.setBackground(Ui.roundRect(0xFFF2F6FF, 999, 0xFFD9E3FF, this));
            meta.addView(flag);
        }
        card.addView(meta, mlp);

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
        } else if (Build.VERSION.SDK_INT < 23) {
            // 安卓 5.0 / 5.1 是安装时授权，没有运行时权限，也没有 requestPermissions
            return;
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

    /** 头像点三下：隐私与账号面板。 */
    private void showPrivacySheet() {
        final String[] items = new String[]{
                "密码箱（独立密码 + 手机号 + 人脸二次验证）",
                "隐私空间（老入口，长按标题也能进）",
                "隐私政策全文",
                "账号与登录状态",
                "关闭"
        };
        new android.app.AlertDialog.Builder(this)
                .setTitle("隐私与账号")
                .setItems(items, new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int which) {
                        try {
                            if (which == 0) startActivity(new Intent(MainActivity.this, VaultBoxActivity.class));
                            else if (which == 1) startActivity(new Intent(MainActivity.this, VaultActivity.class));
                            else if (which == 2) Privacy.show(MainActivity.this, null);
                            else if (which == 3) {
                                String u = ChristianCore.loggedIn(MainActivity.this)
                                        ? "已登录：" + ChristianCore.user(MainActivity.this)
                                        : "还没注册。引擎不登录也能直接用，账号只用来记昵称和横竖屏偏好。";
                                toast(u);
                            }
                        } catch (Throwable t) {
                            toast("打不开：" + t.getMessage());
                        }
                    }
                })
                .show();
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
        final Uri zipUri = data.getData();
        android.app.AlertDialog.Builder ab = new android.app.AlertDialog.Builder(this);
        ab.setTitle("压缩包怎么打开？");
        ab.setItems(new String[]{"解压后导入工程（可继续编辑、打包）", "不解压直接打开（临时查看，不进工程目录）"},
                new android.content.DialogInterface.OnClickListener() {
            @Override public void onClick(android.content.DialogInterface d, int which) {
                if (which == 0) importProjectPackage(zipUri);
                else openZipReadOnly(zipUri);
            }
        });
        ab.setNegativeButton("取消", null);
        ab.show();
    }

    /** 不解压直接打开：只解到缓存里临时看，不写进工程目录，退出也不留工程。 */
    private void openZipReadOnly(final Uri uri) {
        final Dialog progress = progressDialog("正在打开压缩包");
        new Thread(new Runnable() {
            @Override public void run() {
                String err = null;
                String entry = null;
                File work = new File(getCacheDir(), "zip-peek");
                try {
                    Store.deleteRec(work);
                    Store.ensure(work);
                    extractZip(uri, work);
                    File best = new File(work, "index.html");
                    if (!best.exists()) {
                        java.util.ArrayList<File> htmls = new java.util.ArrayList<File>();
                        collectHtml(work, htmls, 0);
                        if (!htmls.isEmpty()) best = htmls.get(0);
                    }
                    if (!best.exists()) throw new Exception("包里没有 HTML 页面");
                    entry = best.getAbsolutePath();
                } catch (Exception ex) {
                    err = ex.getMessage() == null ? "压缩包无法解析" : ex.getMessage();
                }
                final String fe = err, feEntry = entry;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        progress.dismiss();
                        if (fe != null) { toast("打不开：" + fe); return; }
                        WebViewActivity.open(MainActivity.this, "压缩包预览（临时）", "file://" + feEntry);
                    }
                });
            }
        }).start();
    }

    private void collectHtml(File dir, java.util.ArrayList<File> out, int depth) {
        if (depth > 4) return;
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (f.isDirectory()) collectHtml(f, out, depth + 1);
            else if (f.getName().toLowerCase().endsWith(".html")) out.add(f);
        }
    }

    /** 把 zip 解到目标目录，防目录穿越、限大小与文件数。 */
    private void extractZip(Uri uri, File work) throws Exception {
        java.util.zip.ZipInputStream zin = new java.util.zip.ZipInputStream(
                getContentResolver().openInputStream(uri));
        byte[] buf = new byte[8192];
        java.util.zip.ZipEntry e;
        int guard = 0;
        while ((e = zin.getNextEntry()) != null) {
            String name = e.getName();
            if (name.contains("..") || name.startsWith("/") || name.startsWith("\\")) continue;
            File out = new File(work, name);
            if (e.isDirectory()) { Store.ensure(out); continue; }
            Store.ensure(out.getParentFile());
            java.io.FileOutputStream fos = new java.io.FileOutputStream(out);
            int r, count = 0;
            while ((r = zin.read(buf)) > 0) {
                fos.write(buf, 0, r);
                count += r;
                if (count > 64 * 1024 * 1024) { fos.close(); throw new Exception("压缩包过大"); }
            }
            fos.close();
            if (++guard > 4000) throw new Exception("文件过多");
        }
        zin.close();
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
                    extractZip(uri, work);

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

    /** OTAV 面板：三档 + 名单 + 日志。 */
    private void showOtav() {
        final String[] items = {
                "标准（推荐）",
                "严格（只走 https，禁第三方 Cookie）",
                "关闭",
                "去浏览器里改黑名单 / 白名单",
                "看拦截日志"
        };
        new android.app.AlertDialog.Builder(this)
                .setTitle("OTAV 防护 · " + Otav.levelName(Otav.level(this)))
                .setItems(items, new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int which) {
                        if (which == 0) {
                            Otav.setLevel(MainActivity.this, Otav.NORMAL);
                            toast("OTAV：标准");
                            showSettings();
                        } else if (which == 1) {
                            Otav.setLevel(MainActivity.this, Otav.STRICT);
                            toast("OTAV：严格");
                            showSettings();
                        } else if (which == 2) {
                            new android.app.AlertDialog.Builder(MainActivity.this)
                                    .setTitle("真关掉？")
                                    .setMessage("关掉之后危险下载、钓鱼地址、挖矿脚本都不拦了。")
                                    .setPositiveButton("确定关", new android.content.DialogInterface.OnClickListener() {
                                        @Override public void onClick(android.content.DialogInterface dd, int i) {
                                            Otav.setLevel(MainActivity.this, Otav.OFF);
                                            showSettings();
                                        }
                                    })
                                    .setNegativeButton("还是开着", null)
                                    .show();
                        } else if (which == 3) {
                            try {
                                startActivity(new Intent(MainActivity.this, BrowserActivity.class));
                            } catch (Throwable t) {
                                toast("打不开：" + t.getMessage());
                            }
                        } else {
                            showOtavLog();
                        }
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    private void showOtavLog() {
        String text = "";
        try {
            File f = Otav.logFile();
            if (f.exists()) {
                byte[] buf = new byte[(int) Math.min(f.length(), 40000)];
                java.io.FileInputStream in = new java.io.FileInputStream(f);
                int n = in.read(buf);
                in.close();
                text = new String(buf, 0, Math.max(n, 0), "UTF-8");
            }
        } catch (Throwable t) {
            text = "读日志失败：" + t.getMessage();
        }
        if (text.length() == 0) text = "还没有记录。拦到东西才写这里。";
        if (text.length() > 4000) text = text.substring(text.length() - 4000);
        new android.app.AlertDialog.Builder(this)
                .setTitle("OTAV 日志")
                .setMessage(text)
                .setPositiveButton("好", null)
                .show();
    }

    /** 「更多」：工具台、引擎、小游戏、音乐、隐私空间、权限体检。 */
    private void showMore() {
        LinearLayout box = Ui.column(this);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 18), Ui.dp(this, 20), Ui.dp(this, 16));
        box.addView(Ui.text(this, "更多", 20, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 4)));
        box.addView(Ui.text(this, Mode.name(Mode.get(this)), 11, Ui.TEXT3, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));

        final android.app.Dialog d = Ui.sheet(this, box);

        String[] names = {"工具台", "小游戏", "应用管理", "广告拦截", "隐私空间", "权限体检",
                "代码片段", "作者自创", "工程快照", "建站向导", "HTML Windows 10", "终端命令符",
                "竖屏视频流", "短剧架", "Christian 3D"};
        String[] descs = {
                "装包体检 / 哈希 / 进制颜色 / JSON",
                "13 个自研小游戏，含 3 个 3D，离线能玩",
                "手机里装了什么：图标、包名、版本，能打开、卸载、省流量",
                "只接管 DNS：推荐 / 严厉 / 严肃，难度低 / 中 / 高 / 自动",
                "藏文件，密码 + 密保找回",
                "谁在偷偷要权限，一键去关",
                "16 段手写 HTML/CSS/JS，点一下复制",
                "26 款 3D 小游戏，点开就玩，长按能存进工程",
                "改之前存一份，改坏了整目录退回去",
                "五步真建目录、选主色、建第一个工程",
                "网页画出来的 Win10 桌面，桌面上就是电脑版编辑器",
                "跑 .sh 脚本、管文件、起小服务；可以 root 执行",
                "本地视频上下滑连播，赞 / 藏 / 备注 / 倍速 / 静音，离线续播",
                "按文件夹分集，续播 + 自动下一集，只播本机已存视频",
                "在手机上搭 3D 场景，导成 HTML / 安卓包 / 电脑包"
        };
        final Class<?>[] targets = {ToolsActivity.class, GamesActivity.class,
                AppManagerActivity.class, AdBlockActivity.class, VaultActivity.class, PermActivity.class,
                SnippetActivity.class, SelfMadeActivity.class, SnapshotActivity.class, WizardActivity.class,
                Win10Activity.class, TerminalActivity.class,
                FeedActivity.class, DramaActivity.class, ChristianActivity.class};

        // 商店版不放 Christian（3D 模块体积大、和「低风险本地工具」的定位也不搭）；
        // 优化版只留最稳的基础功能，同样不放
        java.util.Set<Integer> storeOff = Variant.isStore()
                ? new java.util.HashSet<>(java.util.Arrays.asList(2, 3, 4, 5, 7, 10, 11, 14))
                : null;
        for (int i = 0; i < names.length; i++) {
            if (storeOff != null && storeOff.contains(i)) continue;
            if (i == 14 && (Mode.isOpt() || Variant.isOpt())) continue;
            LinearLayout row = Ui.row(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
            row.setBackground(Ui.roundRect(Ui.SURFACE2, 12, Ui.STROKE, this));
            LinearLayout col = Ui.column(this);
            col.addView(Ui.text(this, names[i], 14, Ui.TEXT, true));
            TextView ds = Ui.text(this, descs[i], 11, Ui.TEXT3, false);
            ds.setPadding(0, Ui.dp(this, 3), 0, 0);
            col.addView(ds);
            row.addView(col, Ui.lp(0, -2, 1f));
            row.addView(Ui.text(this, "›", 20, Ui.TEXT3, false));
            final int idx = i;
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    d.dismiss();
                    try {
                        startActivity(new Intent(MainActivity.this, targets[idx]));
                    } catch (Throwable t) {
                        toast("打不开：" + t.getMessage());
                    }
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = Ui.dp(this, 8);
            box.addView(row, lp);
        }
    }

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

            // 高级功能入口：ADB、无障碍、自动操作、代码助手
            // 优化版去掉这些吃内存的东西，只留最稳的基础功能
            box.addView(Ui.space(this, 0, Ui.dp(this, 4)));
            LinearLayout adv = Ui.row(this);
            adv.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
            LinearLayout advText = Ui.column(this);
            advText.addView(Ui.text(this, "高级功能", 14, Ui.TEXT, true));
            advText.addView(Ui.text(this, "ADB 无线调试 · 无障碍 · 自动操作 · 代码助手", 11, Ui.TEXT3, false));
            adv.addView(advText, Ui.lp(0, -2, 1));
            adv.addView(Ui.text(this, "›", 20, Ui.TEXT3, false));
            adv.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View view) {
                    try {
                        startActivity(new android.content.Intent(MainActivity.this, DevActivity.class));
                    } catch (Throwable t) {
                        toast("打开失败：" + t.getMessage());
                    }
                }
            });
            if (Mode.advanced()) box.addView(adv);

            // WIFI 版专属：网络与蓝牙
            if (Mode.network()) {
                LinearLayout wf = Ui.row(this);
                wf.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
                LinearLayout wfText = Ui.column(this);
                wfText.addView(Ui.text(this, "网络与蓝牙", 14, Ui.TEXT, true));
                wfText.addView(Ui.text(this, "WiFi 扫描连接 · 热点 · 测速 · 局域网上传 · 蓝牙 · 卫星",
                        11, Ui.TEXT3, false));
                wf.addView(wfText, Ui.lp(0, -2, 1));
                wf.addView(Ui.text(this, "›", 20, Ui.TEXT3, false));
                wf.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View view) {
                        try {
                            startActivity(new android.content.Intent().setClassName(
                                    MainActivity.this, "top.cosine.editor.WifiActivity"));
                        } catch (Throwable t) {
                            toast("打不开：" + t.getMessage());
                        }
                    }
                });
                box.addView(wf);

                // 防护中心：只有 WIFI 版 / 全面版带
                if (Variant.isWifi() || Variant.isFull()) {
                LinearLayout sh = Ui.row(this);
                sh.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
                LinearLayout shText = Ui.column(this);
                shText.addView(Ui.text(this, "防护中心", 14, Ui.TEXT, true));
                boolean tcg = Shield.on(this, Shield.TCG);
                boolean avd = Shield.on(this, Shield.AVD);
                boolean ocdt = Shield.on(this, Shield.OCDT);
                shText.addView(Ui.text(this,
                        (tcg ? "TCG 开 · " : "TCG 关 · ") + (avd ? "AVD 开 · " : "AVD 关 · ")
                                + (ocdt ? "OCDT 开" : "OCDT 关")
                                + "　环境体检 · 代码审查 · 最高防护", 11, Ui.TEXT3, false));
                sh.addView(shText, Ui.lp(0, -2, 1));
                sh.addView(Ui.text(this, "›", 20, Ui.TEXT3, false));
                sh.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View view) {
                        try {
                            startActivity(new android.content.Intent(MainActivity.this, ShieldActivity.class));
                        } catch (Throwable t) {
                            toast("打不开：" + t.getMessage());
                        }
                    }
                });
                box.addView(sh);
                }
                box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
            }

            // 高难版专属：语音圆钮
            if (Mode.orb()) {
                LinearLayout orbRow = Ui.row(this);
                orbRow.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
                LinearLayout orbText = Ui.column(this);
                orbText.addView(Ui.text(this, "语音圆钮", 14, Ui.TEXT, true));
                final boolean on = sp.getBoolean("orbOn", false);
                orbText.addView(Ui.text(this, on ? "已开启：屏幕下方圆点，点一下说话就跳页面" :
                        "屏幕下方浮一个圆点，点一下说话，按意思打开功能", 11, Ui.TEXT3, false));
                orbRow.addView(orbText, Ui.lp(0, -2, 1));
                final TextView sw = Ui.text(this, on ? "关" : "开", 13, Ui.ACCENT, true);
                orbRow.addView(sw);
                orbRow.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View view) {
                        boolean now = !sp.getBoolean("orbOn", false);
                        sp.edit().putBoolean("orbOn", now).apply();
                        sw.setText(now ? "关" : "开");
                        if (now) startOrb(); else stopOrb();
                        showSettings();
                    }
                });
                box.addView(orbRow);
                box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
            }

            // 界面模式：新手简化首页 / 老手完整编辑器
            LinearLayout sk = Ui.row(this);
            sk.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
            LinearLayout skText = Ui.column(this);
            skText.addView(Ui.text(this, "界面模式：" + Skill.name(Skill.get(this)), 14, Ui.TEXT, true));
            skText.addView(Ui.text(this, "新手用简化首页，老手用完整编辑器；点这里切换", 11, Ui.TEXT3, false));
            sk.addView(skText, Ui.lp(0, -2, 1));
            sk.addView(Ui.text(this, "›", 20, Ui.TEXT3, false));
            sk.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Ui.choice(MainActivity.this, "选择界面模式", new String[]{"新手", "老手"},
                            Skill.name(Skill.get(MainActivity.this)), new Ui.OnPick() {
                        @Override public void onPick(String item) {
                            Skill.set(MainActivity.this, "老手".equals(item) ? Skill.VETERAN : Skill.NEWBIE);
                            recreate();
                        }
                    });
                }
            });
            box.addView(sk);
            box.addView(Ui.space(this, 0, Ui.dp(this, 10)));

            box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
            Ui.divider(box, this);
            box.addView(Ui.space(this, 0, Ui.dp(this, 12)));

            // 全面版：随时切换版本模式
            if (Variant.isFull()) {
                LinearLayout md = Ui.row(this);
                md.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
                LinearLayout mdText = Ui.column(this);
                mdText.addView(Ui.text(this, "当前版本：" + Mode.name(Mode.get(this)), 14, Ui.TEXT, true));
                mdText.addView(Ui.text(this, "点这里换成别的版本（安卓版 / 优化版 / 高难版 / WIFI 版 / 主文件）",
                        11, Ui.TEXT3, false));
                md.addView(mdText, Ui.lp(0, -2, 1));
                md.addView(Ui.text(this, "›", 20, Ui.TEXT3, false));
                md.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        try {
                            startActivity(new android.content.Intent(MainActivity.this, ModePickerActivity.class));
                        } catch (Throwable t) {
                            toast("打不开：" + t.getMessage());
                        }
                    }
                });
                box.addView(md);
                box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
            }

            // 浏览器与 OTAV：优化版整块不给
            if (!Mode.isOpt()) {
                box.addView(Ui.label(this, "浏览器与防护"));
                box.addView(Ui.space(this, 0, Ui.dp(this, 6)));

                LinearLayout br = Ui.row(this);
                br.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
                br.setBackground(Ui.roundRect(Ui.SURFACE2, 12, Ui.STROKE, this));
                LinearLayout brt = Ui.column(this);
                brt.addView(Ui.text(this, "cosine 浏览器", 14, Ui.TEXT, true));
                brt.addView(Ui.text(this, "系统 WebView 内核 · 看源码 · 下载工程 · 多标签", 11, Ui.TEXT3, false));
                br.addView(brt, Ui.lp(0, -2, 1));
                br.addView(Ui.text(this, "›", 20, Ui.TEXT3, false));
                br.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        try {
                            startActivity(new Intent(MainActivity.this, BrowserActivity.class));
                        } catch (Throwable t) {
                            toast("打不开：" + t.getMessage());
                        }
                    }
                });
                box.addView(br);
                box.addView(Ui.space(this, 0, Ui.dp(this, 8)));

                LinearLayout ov = Ui.row(this);
                ov.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
                ov.setBackground(Ui.roundRect(Ui.SURFACE2, 12, Ui.STROKE, this));
                LinearLayout ovt = Ui.column(this);
                ovt.addView(Ui.text(this, "OTAV 防护：" + Otav.levelName(Otav.level(this)),
                        14, Ui.TEXT, true));
                ovt.addView(Ui.text(this, "拦可疑地址、拦可执行下载、扫挖矿脚本、记日志", 11, Ui.TEXT3, false));
                ov.addView(ovt, Ui.lp(0, -2, 1));
                ov.addView(Ui.text(this, "›", 20, Ui.TEXT3, false));
                ov.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        showOtav();
                    }
                });
                box.addView(ov);
                box.addView(Ui.space(this, 0, Ui.dp(this, 8)));
            }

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

            // 存储位置（随时能换）
            box.addView(Ui.label(this, "存储位置"));
            box.addView(Ui.space(this, 0, Ui.dp(this, 6)));
            LinearLayout spRow = Ui.row(this);
            spRow.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
            spRow.setBackground(Ui.roundRect(Ui.SURFACE2, 12, Ui.STROKE, this));
            LinearLayout spText = Ui.column(this);
            spText.addView(Ui.text(this, "工程放在哪", 14, Ui.TEXT, true));
            spText.addView(Ui.text(this, StoragePicker.current(this), 10, Ui.TEXT3, false));
            spRow.addView(spText, Ui.lp(0, -2, 1));
            spRow.addView(Ui.text(this, "换", 13, Ui.ACCENT, false));
            spRow.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try {
                        StoragePicker.ask(MainActivity.this, true);
                    } catch (Throwable t) {
                        toast("打不开：" + t.getMessage());
                    }
                }
            });
            box.addView(spRow);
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

            // 全能工具箱：应用管理、广告拦截、官方源码、系统文件
            addFlavorRow(box);
            box.addView(Ui.label(this, "工具与系统"));
            box.addView(Ui.space(this, 0, Ui.dp(this, 6)));
            addToolRow(box, "应用管理",
                    "看手机上装了什么：图标、包名、版本，能打开、卸载、跳应用信息、省流量",
                    AppManagerActivity.class);
            addToolRow(box, "广告拦截",
                    "只接管 DNS。模式：推荐 / 严厉 / 严肃；难度：低 / 中 / 高 / 自动",
                    AdBlockActivity.class);
            addToolRow(box, "作者自创",
                    "26 款 3D 小游戏 HTML，点开就玩，长按存进工程",
                    SelfMadeActivity.class);
            addToolRow(box, "cosine 电脑（Windows 10）",
                    "全屏横屏的 Win10 桌面：此电脑、回收站、Edge、设置、控制面板、导入 EXE，桌面上还有电脑版编辑器",
                    Win10Activity.class);
            addToolRow(box, "安全法规 · 210 条",
                    "账号密码 / 隐私 / 网络 / 文件 / 设备 / 支付 / 权限 / 校园 / 出行 / 应急维权，每类 21 条，能搜",
                    new Runnable() { @Override public void run() { LawsActivity.open(MainActivity.this, "laws"); } });
            addToolRow(box, "娱乐 · 这台机子能玩什么",
                    "视频、图片、画图、计算器、记事、RTX 面板、任务管理器、壁纸、时钟",
                    new Runnable() { @Override public void run() { LawsActivity.open(MainActivity.this, "fun"); } });
            addToolRow(box, "生活用处 · 真能用上的场景",
                    "写作业、查资料、整理照片、打印前预览、记账、清单、离线看视频、给家人演示",
                    new Runnable() { @Override public void run() { LawsActivity.open(MainActivity.this, "life"); } });
            addToolRow(box, "使用说明 · 电脑怎么用",
                    "12 步：全屏横屏、窗口、读手机文件、开图放视频、导入 EXE、真假说明",
                    new Runnable() { @Override public void run() { LawsActivity.open(MainActivity.this, "help"); } });
            addToolRow(box, "官方完整包（点这里下载）",
                    "全部版本 + 电脑 + 引擎包 + 文档 + 打印图，一个压缩包；下载完在这里直接打开",
                    new Runnable() { @Override public void run() { openPack(); } });
            if (Feat.showSecurity()) addToolRow(box, "安全中心 · 所有问题归档",
                    "打包失败、安装未安装、权限被拒、预览空白……每条都有原因和一步步解法；AI 离线包后台自动下载，断网能查",
                    new Runnable() { @Override public void run() { SecurityCenterActivity.open(MainActivity.this); } });
            if (Feat.showStyle()) addToolRow(box, "多样式 · 六种屏幕形态",
                    "电脑 / 手表 / 平板 / 手机 / 电视 / 三折屏，点一下就换；型号、系统版本、屏幕、电池都能改，切换前下系统文件",
                    new Runnable() { @Override public void run() { StyleCenterActivity.open(MainActivity.this); } });
            if (Feat.showTeam()) addToolRow(box, "团队中心 · 连 GitHub 仓库",
                    "填 token 和 owner/repo，读仓库、协作者、最近提交；token 只存本机，不上传别处",
                    new Runnable() { @Override public void run() { TeamCenterActivity.open(MainActivity.this); } });
            if (Feat.showModel()) addToolRow(box, "Christian 建模工具",
                    "立方体 / 平面 / 圆柱 / 拉伸，改尺寸和材质，转视角，导出场景 JSON 直接进 Christian",
                    new Runnable() { @Override public void run() { ModelToolsActivity.open(MainActivity.this); } });
            addToolRow(box, "终端命令符",
                    "跑 .sh 脚本、敲命令、起手机小服务；能切 root，用之前会先提醒风险",
                    TerminalActivity.class);
            addToolRow(box, "官方源码（完整包）",
                    "安装包里不带完整包，这里放入口：点了才下载，下完当场解压到工程目录旁",
                    SourceCenterActivity.class);
            addToolRow(box, "系统文件（重装系统）",
                    SystemCore.installed() ? "系统文件完整 · " + SystemCore.path()
                            : "缺 " + SystemCore.missing().size() + " 个 · 点进去重装",
                    RepairActivity.class);
            box.addView(Ui.space(this, 0, Ui.dp(this, 14)));

            addToolRow(box, "投屏到电视 / 电脑",
                    "整个手机的实时画面，电视和电脑浏览器打开地址就能看，只走局域网",
                    CastActivity.class);

            // 备份与管理（1.51.0）：全部文件 + 使用记录一次打包
            LinearLayout bk = Ui.row(this);
            bk.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
            LinearLayout bkText = Ui.column(this);
            bkText.addView(Ui.text(this, "备份与管理", 14, Ui.TEXT, true));
            int dcount = 0, fcount = 0;
            try {
                dcount = FsTree.dirs(FsTree.root(this)).size();
                fcount = FsTree.countFiles(FsTree.root(this));
            } catch (Throwable ignored) { }
            bkText.addView(Ui.text(this, dcount + " 个文件夹 · " + fcount + " 个文件 · 用了 "
                    + UsageLog.human(UsageLog.totalMs(this)) + "　导出 zip / 看记录 / 清空",
                    11, Ui.TEXT3, false));
            bk.addView(bkText, Ui.lp(0, -2, 1));
            bk.addView(Ui.text(this, "›", 20, Ui.TEXT3, false));
            bk.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    UsageLog.note(MainActivity.this, "打开备份与管理");
                    try { startActivity(new android.content.Intent(MainActivity.this, BackupActivity.class)); }
                    catch (Throwable t) { toast("打不开：" + t.getMessage()); }
                }
            });
            box.addView(bk);
            box.addView(Ui.space(this, 0, Ui.dp(this, 6)));

            // 隐私与关于
            TextView privacy = Ui.action(this, "隐私政策与年龄确认（" + Privacy.VERSION + "）", Ui.ACCENT);
            privacy.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
            privacy.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { Privacy.showInfo(MainActivity.this); }
            });
            box.addView(privacy);
            TextView slogan = Ui.text(this, "科技不是高高在上的，要靠努力。", 12, 0xFF7A2BE2, true);
            slogan.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 8));
            box.addView(slogan);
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


    /** 设置里的一个「点进去」行：标题 + 一句说明 + 箭头。 */
    /** 同一个样式，但点下去跑自己的动作（法规页 / 娱乐页 / 完整包下载）。 */
    /** 官方完整包：给下载页 + 直链，点了用浏览器下，下完能从「导入工程」直接打开。 */

    /** 1.50.0 七个新包各自的「本版主功能」入口，放在工具区最上面。 */
    private void addFlavorRow(LinearLayout box) {
        String fl = BuildConfig.FLAVOR;
        String name = null, desc = null;
        Runnable act = null;
        if ("sec".equals(fl)) {
            name = "★ 本版主功能：安全中心";
            desc = "这个包装好就先进安全中心，问题归档 + 解法 + AI 离线包";
            act = new Runnable() { @Override public void run() { SecurityCenterActivity.open(MainActivity.this); } };
        } else if ("team".equals(fl)) {
            name = "★ 本版主功能：团队中心";
            desc = "连 GitHub 仓库：成员、权限、最近提交，工程共享给同学一起改";
            act = new Runnable() { @Override public void run() { TeamCenterActivity.open(MainActivity.this); } };
        } else if ("style".equals(fl)) {
            name = "★ 本版主功能：多样式";
            desc = "电脑 / 手表 / 平板 / 手机 / 电视 / 三折屏，六种形态随便换，硬件参数自己改";
            act = new Runnable() { @Override public void run() { StyleCenterActivity.open(MainActivity.this); } };
        } else if ("laptop".equals(fl)) {
            name = "★ 本版主功能：64 位笔记本电脑";
            desc = "笔记本形态的 Win10 桌面：任务栏更矮、窗口更紧凑、触控板式操作";
            act = new Runnable() { @Override public void run() {
                Intent i = new Intent(MainActivity.this, Win10Activity.class);
                i.putExtra("device", "laptop");
                try { startActivity(i); } catch (Throwable t) { Ui.toast(MainActivity.this, "" + t.getMessage()); }
            } };
        } else if ("smart".equals(fl)) {
            name = "★ 本版主功能：32 位智能电脑";
            desc = "一体机形态：大图标、单栏布局，老设备也能跑得动";
            act = new Runnable() { @Override public void run() {
                Intent i = new Intent(MainActivity.this, Win10Activity.class);
                i.putExtra("device", "smart");
                try { startActivity(i); } catch (Throwable t) { Ui.toast(MainActivity.this, "" + t.getMessage()); }
            } };
        } else if ("model".equals(fl)) {
            name = "★ 本版主功能：Christian 建模";
            desc = "网格、立方体、平面、圆柱、拉伸、材质，导出场景直接进 Christian";
            act = new Runnable() { @Override public void run() { ModelToolsActivity.open(MainActivity.this); } };
        } else if ("enh".equals(fl)) {
            name = "★ 增强版：所有入口都开着";
            desc = "团队 + 安全中心 + 多样式 + 建模 + 七版能力，一个不裁";
            act = new Runnable() { @Override public void run() { SecurityCenterActivity.open(MainActivity.this); } };
        }
        if (name == null) return;
        addToolRow(box, name, desc, act);
        box.addView(Ui.space(this, 0, Ui.dp(this, 4)));
    }
    private void openPack() {
        final String page = "https://1118xy.github.io/cosine/pc/";
        final String zip = "https://aka.doubaocdn.com/s/UkucX2Ar7h";
        String[] items = { "打开下载页（浏览器）", "直接下完整包（" + zip + "）", "复制完整包链接" };
        new android.app.AlertDialog.Builder(this)
                .setTitle("官方完整包")
                .setMessage("完整包里是七版 APK、cosine 电脑、引擎包、说明文档和两张打印图。\n"
                        + "下完在「导入工程」里选这个 zip 就能当场打开看到目录。")
                .setItems(items, new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        if (w == 0) { openUrl(page); }
                        else if (w == 1) { openUrl(zip); }
                        else {
                            try {
                                android.content.ClipboardManager cm = (android.content.ClipboardManager)
                                        getSystemService(CLIPBOARD_SERVICE);
                                cm.setPrimaryClip(android.content.ClipData.newPlainText("cosine 完整包", zip));
                                Ui.toast(MainActivity.this, "链接已复制");
                            } catch (Throwable t) { Ui.toast(MainActivity.this, "复制失败"); }
                        }
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    private void openUrl(String u) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u)));
        } catch (Throwable t) {
            Ui.toast(this, "没有可用的浏览器：" + t.getMessage());
        }
    }

    private void addToolRow(LinearLayout box, String name, String desc, final Runnable action) {
        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 12), Ui.dp(this, 11), Ui.dp(this, 12), Ui.dp(this, 11));
        row.setBackground(Ui.roundRect(Ui.SURFACE2, 12, Ui.STROKE, this));
        LinearLayout col = Ui.column(this);
        col.addView(Ui.text(this, name, 14, Ui.TEXT, true));
        TextView ds = Ui.text(this, desc, 10, Ui.TEXT3, false);
        ds.setPadding(0, Ui.dp(this, 3), 0, 0);
        col.addView(ds);
        row.addView(col, Ui.lp(0, -2, 1f));
        row.addView(Ui.text(this, "›", 20, Ui.TEXT3, false));
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try { action.run(); } catch (Throwable t) { Ui.toast(MainActivity.this, "打不开：" + t.getMessage()); }
            }
        });
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.bottomMargin = Ui.dp(this, 8);
        box.addView(row, lp);
    }

    private void addToolRow(LinearLayout box, String name, String desc, final Class<?> target) {
        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 12), Ui.dp(this, 11), Ui.dp(this, 12), Ui.dp(this, 11));
        row.setBackground(Ui.roundRect(Ui.SURFACE2, 12, Ui.STROKE, this));
        LinearLayout col = Ui.column(this);
        col.addView(Ui.text(this, name, 14, Ui.TEXT, true));
        TextView ds = Ui.text(this, desc, 10, Ui.TEXT3, false);
        ds.setPadding(0, Ui.dp(this, 3), 0, 0);
        col.addView(ds);
        row.addView(col, Ui.lp(0, -2, 1f));
        row.addView(Ui.text(this, "›", 20, Ui.TEXT3, false));
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    startActivity(new Intent(MainActivity.this, target));
                } catch (Throwable t) {
                    toast("打不开：" + t.getMessage());
                }
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(this, 8);
        box.addView(row, lp);
    }


    /**
     * 系统文件：第一次启动静默写进 你选的根目录/system。
     * 之后如果用户把整个目录删了，这里会发现缺失并给一个「重装系统」入口——
     * 跟电脑删了系统盘要重装是一个道理。
     */
    private void checkSystemFiles() {
        if (!SystemCore.installed()) {
            final boolean ever = getSharedPreferences("cosine", MODE_PRIVATE).getBoolean("system_ever", false);
            new Thread(new Runnable() {
                @Override public void run() {
                    try {
                        SystemCore.rebuild(MainActivity.this, new SystemCore.Step() {
                            @Override public void on(int i, String what) { }
                        });
                        getSharedPreferences("cosine", MODE_PRIVATE).edit().putBoolean("system_ever", true).apply();
                    } catch (Throwable ignored) { }
                }
            }).start();
            if (ever) {
                // 装过又被删了：不静默重建，明确让用户走重装流程
                new android.app.AlertDialog.Builder(this)
                        .setTitle("系统文件不见了")
                        .setMessage("检测到 " + SystemCore.path() + " 里的系统文件缺失。\n\n"
                                + "这就像电脑上把系统盘删了：得重装一次才能恢复。")
                        .setPositiveButton("去重装", new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface d, int i) {
                                startActivity(new Intent(MainActivity.this, RepairActivity.class));
                            }
                        })
                        .setNegativeButton("先放着", null)
                        .show();
            }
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

    private void startOrb() {
        if (Build.VERSION.SDK_INT >= 23) {
            try {
                if (!Settings.canDrawOverlays(this)) {
                    toast("先给「显示在其他应用上层」权限，给完再点一次开");
                    startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName())));
                    return;
                }
            } catch (Throwable ignored) { }
            try {
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 37);
                }
            } catch (Throwable ignored) { }
        }
        try {
            Class<?> c = Class.forName("top.cosine.editor.OrbService");
            startService(new Intent(this, c));
            toast("语音圆钮开了，屏幕下方应该有个圆点");
        } catch (Throwable t) {
            toast("开不了：" + t.getMessage());
        }
    }

    private void stopOrb() {
        try {
            Class<?> c = Class.forName("top.cosine.editor.OrbService");
            stopService(new Intent(this, c));
            toast("语音圆钮关了");
        } catch (Throwable t) {
            toast("关不了：" + t.getMessage());
        }
    }


    /** 1.50.0：七个新版本各自的产品定位（不是同一个编辑器塞满，每版只干自己那件事）。 */
    static class Feat {
        static final String FL = top.cosine.editor.BuildConfig.FLAVOR;
        static boolean is(String f) { return f.equals(FL); }
        /** 安全中心版：只做排错台 */
        static boolean showSecurity() { return !(is("team") || is("style") || is("model") || is("laptop") || is("smart")); }
        static boolean showTeam() { return !(is("sec") || is("style") || is("model") || is("laptop") || is("smart")); }
        static boolean showStyle() { return !(is("sec") || is("team") || is("model") || is("laptop") || is("smart")); }
        static boolean showModel() { return !(is("sec") || is("team") || is("style") || is("laptop") || is("smart")); }
    }

    /** 打开新版本时，先把它自己的主场推到前面：安全中心版先给排错台，团队版先给仓库，多样式版先给形态，建模版先给画布，两台电脑直接进桌面。 */
    private void autoOpenOwnCenter() {
        String fl = top.cosine.editor.BuildConfig.FLAVOR;
        String key = "autoMain_" + fl;
        android.content.SharedPreferences sp = getSharedPreferences("cosine", MODE_PRIVATE);
        if (sp.getBoolean(key, false)) return;
        sp.edit().putBoolean(key, true).apply();
        Intent i = null;
        if ("sec".equals(fl)) i = new Intent(this, SecurityCenterActivity.class);
        else if ("team".equals(fl)) i = new Intent(this, TeamCenterActivity.class);
        else if ("style".equals(fl)) i = new Intent(this, StyleCenterActivity.class);
        else if ("model".equals(fl)) i = new Intent(this, ModelToolsActivity.class);
        else if ("laptop".equals(fl) || "smart".equals(fl)) {
            i = new Intent(this, Win10Activity.class);
            i.putExtra("device", fl);
        }
        if (i == null) return;
        try { startActivity(i); } catch (Throwable t) { toast("打不开本版主功能：" + t.getMessage()); }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
