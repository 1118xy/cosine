package top.cosine.editor;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.widget.EditText;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** 工程页：文件列表、代码编辑、导入导出、配置与打包。 */
public class ProjectActivity extends Activity {

    private static final int REQ_IMPORT = 1001;
    private static final int REQ_ICON = 1002;
    private static final int REQ_PACK_ICON = 1003;

    /** 工程自带的说明文件，每个新建工程都会写一份。 */
    static final String WEB_FEATURE_MD =
            "# 网页功能怎么用\n\n"
            + "这个工程有六个入口：图标、主文件、网页配置、预览、新手指引、本说明。\n\n"
            + "## 1. 保存\n\n"
            + "网页里出现「保存」，点一下会弹窗，系统直接给两个选项：\n\n"
            + "- 保存到本地相册：写进手机相册 / 下载目录，退出应用也还在。\n"
            + "- 保存到工程菜单：不写手机存储，只出现在这个工程的文件列表里，之后长按它才有「下载」。\n\n"
            + "## 2. 上传\n\n"
            + "网页里的选择文件、拍照、录音入口都能用。选完的文件会被复制进工程目录，不改你的原文件。\n\n"
            + "## 3. 工程列表里的三下手感\n\n"
            + "- 点一下：预览。视频和音频用原生播放器（默认横屏），图片直接看。\n"
            + "- 点两下：立刻下载到手机的 下载/cosine/ 里，第二下就触发，不等。\n"
            + "- 长按：弹出菜单，可重命名、移动、删除。\n\n"
            + "## 4. 预览页\n\n"
            + "右上角 ⋮ 里有退出观看、全屏、亮度、音量、音频播放器、投屏提示、横竖屏。\n"
            + "左右滑动是 ±10 秒，长按是 2 倍速，松手恢复。\n"
            + "预览只读文件，不复制、不写相册；真要留一份必须下载。\n\n"
            + "## 5. 投屏\n\n"
            + "投屏必须手机和电视连同一个 WiFi。cosine 不做私有投屏协议，"
            + "用系统下拉里的「投屏」把画面送出去。\n\n"
            + "## 6. 长按不出文字菜单\n\n"
            + "预览页里长按不会弹出系统的复制/选择菜单，这是故意的：长按留给倍速和菜单。\n";

    private Store.Project p;
    private FrameLayout root;
    private LinearLayout content;
    private View strip;
    private View scrim;
    private LinearLayout drawer;
    private int drawerWidth;

    private boolean editorMode = false;
    private CodeEditor editor;
    private File editingFile;
    private File navDir;
    private TextView statLeft;

    private File packIcon;
    private String packKeyName;

    /** 打包时勾选的权限，默认只给联网 */
    private final java.util.List<String> packPerms = new java.util.ArrayList<String>();
    private static final String[][] PERM_TABLE = {
            {"android.permission.INTERNET", "联网", "打开网页 / 用接口都靠它，几乎都要勾"},
            {"android.permission.CAMERA", "相机", "扫码、拍照、扫脸"},
            {"android.permission.RECORD_AUDIO", "录音", "录音、语音输入"},
            {"android.permission.ACCESS_FINE_LOCATION", "定位", "地图、附近、签到"},
            {"android.permission.CALL_PHONE", "打电话", "一点就拨号"},
            {"android.permission.SEND_SMS", "发短信", "自动发验证码之类"},
            {"android.permission.READ_CONTACTS", "通讯录", "读联系人"},
            {"android.permission.VIBRATE", "振动", "点一下震一下"},
            {"android.permission.WAKE_LOCK", "后台不休眠", "长时间跑任务时别被系统掐掉"},
            {"android.permission.WRITE_EXTERNAL_STORAGE", "读写存储", "存文件到手机（老系统要）"},
            {"android.permission.READ_MEDIA_IMAGES", "读相册", "选图、上传图"},
            {"android.permission.POST_NOTIFICATIONS", "发通知", "后台提醒"},
            {"android.permission.BLUETOOTH", "蓝牙", "连蓝牙设备"}
    };
    private final android.os.Handler autoSaveHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean autoSaveTask = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String name = getIntent().getStringExtra("project");
        p = Store.find(this, name);
        if (p == null) {
            Toast.makeText(this, "工程不存在", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        Ui.loadAccent(this);
        Ui.scale = getSharedPreferences("cosine", MODE_PRIVATE).getFloat("uiScale", 1f);
        Ui.fullScreen(this);
        drawerWidth = Ui.dp(this, 232);
        packIcon = p.iconFile();
        packKeyName = Keys.DEFAULT_NAME;
        packPerms.clear();
        packPerms.add("android.permission.INTERNET");

        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        content = Ui.column(this);
        root.addView(content, new FrameLayout.LayoutParams(-1, -1));

        scrim = new View(this);
        scrim.setBackgroundColor(0x99000000);
        scrim.setVisibility(View.GONE);
        scrim.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeDrawer(); }
        });
        root.addView(scrim, new FrameLayout.LayoutParams(-1, -1));

        drawer = buildDrawer();
        drawer.setVisibility(View.GONE);
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(drawerWidth, -1);
        dlp.gravity = Gravity.END;
        root.addView(drawer, dlp);

        strip = buildStrip();
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(Ui.dp(this, 14), -1);
        slp.gravity = Gravity.END;
        root.addView(strip, slp);

        setContentView(root);
        showMenu();
    }

    // ---------------- 右侧抽屉 ----------------

    private View buildStrip() {
        FrameLayout f = new FrameLayout(this);
        View line = new View(this);
        line.setBackground(Ui.roundRect(0xFFC9CFDA, 2, this));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Ui.dp(this, 3), Ui.dp(this, 44));
        lp.gravity = Gravity.CENTER_VERTICAL | Gravity.RIGHT;
        lp.rightMargin = Ui.dp(this, 3);
        f.addView(line, lp);
        f.setOnTouchListener(new View.OnTouchListener() {
            float downX;

            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (downX - e.getRawX() > Ui.dp(ProjectActivity.this, 18)) {
                            openDrawer();
                            return true;
                        }
                        break;
                    case MotionEvent.ACTION_UP:
                        if (Math.abs(downX - e.getRawX()) < Ui.dp(ProjectActivity.this, 8)) openDrawer();
                        return true;
                }
                return false;
            }
        });
        return f;
    }

    private LinearLayout buildDrawer() {
        LinearLayout d = Ui.column(this);
        d.setBackgroundColor(Ui.SURFACE);
        d.setPadding(Ui.dp(this, 18), Ui.dp(this, 28), Ui.dp(this, 18), Ui.dp(this, 28));
        d.setElevation(Ui.dp(this, 16));

        TextView header = Ui.text(this, p.name, 15, Ui.TEXT, true);
        d.addView(header);
        TextView sub = Ui.text(this, p.pkg, 11, Ui.TEXT3, false);
        sub.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 14));
        d.addView(sub);
        Ui.divider(d, this);
        d.addView(Ui.space(this, 0, Ui.dp(this, 10)));

        d.addView(drawerItem("返回主页", new Runnable() {
            @Override public void run() {
                closeDrawer();
                Intent i = new Intent(ProjectActivity.this, MainActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
                startActivity(i);
                finish();
            }
        }));
        d.addView(drawerItem("退出工程", new Runnable() {
            @Override public void run() {
                closeDrawer();
                finish();
            }
        }));
        d.addView(drawerItem("预览", new Runnable() {
            @Override public void run() {
                closeDrawer();
                preview(editingFile != null ? editingFile : p.entryFile());
            }
        }));
        d.addView(drawerItem("查找替换", new Runnable() {
            @Override public void run() {
                closeDrawer();
                if (editorMode) showFindReplace();
                else toast("先打开一个文件");
            }
        }));
        d.addView(drawerItem("回收站", new Runnable() {
            @Override public void run() {
                closeDrawer();
                saveEditor();
                showTrash();
            }
        }));
        d.addView(drawerItem("导出工程包", new Runnable() {
            @Override public void run() {
                closeDrawer();
                exportProject();
            }
        }));
        d.addView(drawerItem("关于打包与签名", new Runnable() {
            @Override public void run() {
                closeDrawer();
                showPackInfo();
            }
        }));
        return d;
    }

    private View drawerItem(String title, final Runnable action) {
        TextView t = Ui.text(this, title, 14, Ui.TEXT, false);
        t.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 14));
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { action.run(); }
        });
        return t;
    }

    private void openDrawer() {
        if (drawer.getVisibility() == View.VISIBLE) return;
        scrim.setVisibility(View.VISIBLE);
        drawer.setVisibility(View.VISIBLE);
        drawer.setTranslationX(drawerWidth);
        drawer.animate().translationX(0).setDuration(180).start();
    }

    private void closeDrawer() {
        if (drawer.getVisibility() != View.VISIBLE) return;
        drawer.animate().translationX(drawerWidth).setDuration(160).withEndAction(new Runnable() {
            @Override public void run() {
                drawer.setVisibility(View.GONE);
                scrim.setVisibility(View.GONE);
            }
        }).start();
    }

    // ---------------- 工程菜单 ----------------

    private void showMenu() {
        showMenu(p.dir);
    }

    private void showMenu(File dir) {
        saveEditor();
        editorMode = false;
        editingFile = null;
        content.removeAllViews();
        navDir = dir == null ? p.dir : dir;
        final boolean atRoot = navDir.equals(p.dir);

        content.addView(toolbar(p.name, atRoot ? "工程" : navDir.getName(), null));

        // 这排按钮放在横向滚动里，手机、平板都不会被挤掉
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout actions = Ui.row(this);
        actions.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 12));
        actions.addView(pill("创建文件", new View.OnClickListener() {
            @Override public void onClick(View v) { showCreate(); }
        }), hpillParams(true));
        actions.addView(pill("导入文件", new View.OnClickListener() {
            @Override public void onClick(View v) { pickFiles(); }
        }), hpillParams(true));
        actions.addView(pill("预览", new View.OnClickListener() {
            @Override public void onClick(View v) {
                saveEditor();
                preview(editingFile != null ? editingFile : p.entryFile());
            }
        }), hpillParams(true));
        actions.addView(pill("立即保存", new View.OnClickListener() {
            @Override public void onClick(View v) { quickSave(); }
        }), hpillParams(true));
        actions.addView(pill("打包", new View.OnClickListener() {
            @Override public void onClick(View v) { showPack(); }
        }), hpillParams(false));
        hs.addView(actions);
        content.addView(hs);

        Ui.divider(content, this);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout list = Ui.column(this);
        list.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 40));

        TextView tip = Ui.text(this, atRoot ? "工程文件" : "文件夹 / " + navDir.getName(), 11, Ui.TEXT3, true);
        tip.setLetterSpacing(0.15f);
        list.addView(tip, rowParams(Ui.dp(this, 4)));

        if (!atRoot) {
            list.addView(fileRow("..", "返回上级文件夹", "‹", 0xFF5B6272, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    File parent = navDir.getParentFile();
                    showMenu(parent == null ? p.dir : parent);
                }
            }, null), rowParams(Ui.dp(this, 10)));
        }

        final boolean imported = atRoot && p.isImported();

        if (atRoot && !imported) {
            list.addView(fileRow("cosine01", "图标 · 长按可更换", "图", 0xFFB7791F, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (p.iconFile().exists()) openImageDialog(p.iconFile());
                    else toast("暂无图标");
                }
            }, new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    pickImage(REQ_ICON);
                    return true;
                }
            }), rowParams(Ui.dp(this, 10)));

            list.addView(fileRow("cosine02", "HTML · 主文件", "H", 0xFF2F6BFF, new View.OnClickListener() {
                @Override public void onClick(View v) { openEditor(p.mainFile()); }
            }, new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    showFileMenu(p.mainFile());
                    return true;
                }
            }), rowParams(Ui.dp(this, 8)));

            list.addView(fileRow("cosine03", "网页 · 长按修改配置", "网", 0xFF2F855A, new View.OnClickListener() {
                @Override public void onClick(View v) { openEditor(p.thirdFile()); }
            }, new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    showConfig();
                    return true;
                }
            }), rowParams(Ui.dp(this, 8)));
        }

        if (atRoot && !imported) {
            String webSub = (p.webUrl == null || p.webUrl.trim().isEmpty())
                    ? "网页 · 默认主文件，长按改网址"
                    : "网页 · " + shortUrl(p.webUrl);
            list.addView(fileRow("cosine04", webSub, "网", 0xFF2F6BFF, new View.OnClickListener() {
                @Override public void onClick(View v) { preview(p.mainFile()); }
            }, new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    editWebUrl();
                    return true;
                }
            }), rowParams(Ui.dp(this, 8)));

            list.addView(fileRow("cosine05", "新手指引 · 点一次看说明，长按管理", "指",
                    0xFF7B5CFF, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    ensureGuide();
                    previewWithGuide();
                }
            }, new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    guideMenu();
                    return true;
                }
            }), rowParams(Ui.dp(this, 8)));

            // 第六个文件：网页功能说明
            list.addView(fileRow("cosine06", "说明 · 网页功能怎么用（.md）", "文",
                    0xFF2F6BFF, new View.OnClickListener() {
                @Override public void onClick(View v) { openEditor(webFeatureMd()); }
            }, new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    showFileMenu(webFeatureMd());
                    return true;
                }
            }), rowParams(Ui.dp(this, 8)));
        }

        File[] others = navDir.listFiles();
        List<File> extra = new ArrayList<>();
        if (others != null) {
            for (File f : others) {
                String n = f.getName();
                if (n.equals(".trash") || n.equals("lib")) continue;
                if (n.equals("project.json") || n.equals("icon.png")) continue;
                if (atRoot && !imported && (n.equals("cosine01.png") || n.equals("cosine02.html")
                        || n.equals("cosine03.html"))) continue;
                extra.add(f);
            }
        }
        if (!extra.isEmpty()) {
            TextView more = Ui.text(this, atRoot ? "其他文件" : "文件夹内容", 11, Ui.TEXT3, true);
            more.setLetterSpacing(0.15f);
            list.addView(more, rowParams(Ui.dp(this, 18)));
            for (final File f : extra) {
                String badge = f.isDirectory() ? "夹" : "文";
                String sub = f.isDirectory()
                        ? "文件夹 · " + stamp(f) + " · 点开"
                        : sizeText(f.length()) + " · " + stamp(f)
                        + (isEditable(f) ? " · 点开编辑 · 长按预览" : " · 点开预览") + " · 双击下载";
                View row = fileRow(f.getName(), sub, badge, 0xFF8A90A0, null,
                        new View.OnLongClickListener() {
                            @Override public boolean onLongClick(View v) {
                                showFileMenu(f);
                                return true;
                            }
                        });
                if (f.isDirectory()) {
                    row.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) { showMenu(f); }
                    });
                } else {
                    clickOrDouble(row,
                            new Runnable() { @Override public void run() { openByType(f); } },
                            new Runnable() { @Override public void run() { downloadToLocal(f); } });
                }
                list.addView(row, rowParams(Ui.dp(this, 8)));
            }
        }

        sv.addView(list, new FrameLayout.LayoutParams(-1, -2));
        content.addView(sv, Ui.lp(-1, 0, 1));
    }

    private String sizeText(long size) {
        if (size < 1024) return size + " B";
        if (size < 1024 * 1024) return String.format("%.1f KB", size / 1024f);
        return String.format("%.1f MB", size / 1048576f);
    }

    private LinearLayout.LayoutParams rowParams(int topMargin) {
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = topMargin;
        return lp;
    }

    private TextView pill(String text, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setTextColor(Ui.TEXT);
        t.setBackground(Ui.roundRect(Ui.SURFACE2, 10, Ui.STROKE, this));
        t.setPadding(0, Ui.dp(this, 11), 0, Ui.dp(this, 11));
        t.setOnClickListener(l);
        return t;
    }

    /** 横向滚动条里的按钮：固定宽度，不抢权重 */
    private LinearLayout.LayoutParams hpillParams(boolean marginRight) {
        LinearLayout.LayoutParams lp = Ui.lp(Ui.dp(this, 82), -2);
        if (marginRight) lp.rightMargin = Ui.dp(this, 8);
        return lp;
    }

    private LinearLayout.LayoutParams pillParams(boolean marginRight) {
        LinearLayout.LayoutParams lp = Ui.lp(0, -2, 1);
        if (marginRight) lp.rightMargin = Ui.dp(this, 8);
        return lp;
    }

    private View toolbar(String title, String subtitle, View right) {
        LinearLayout bar = Ui.row(this);
        bar.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 10));
        TextView back = Ui.text(this, "‹", 26, Ui.TEXT, false);
        back.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 10), 0);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onBackPressed(); }
        });
        bar.addView(back);
        LinearLayout texts = Ui.column(this);
        texts.addView(Ui.text(this, title, 16, Ui.TEXT, true));
        if (subtitle != null) {
            TextView s = Ui.text(this, subtitle, 11, Ui.TEXT3, false);
            s.setPadding(0, Ui.dp(this, 3), 0, 0);
            texts.addView(s);
        }
        bar.addView(texts, Ui.lp(0, -2, 1));
        if (right != null) bar.addView(right);
        return bar;
    }

    private View fileRow(String name, String subtitle, String badgeText, int badgeColor,
                         View.OnClickListener click, View.OnLongClickListener longClick) {
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        row.setBackground(Ui.roundRect(Ui.SURFACE, 12, Ui.STROKE, this));

        TextView badge = new TextView(this);
        badge.setText(badgeText);
        badge.setTextSize(14);
        badge.setGravity(Gravity.CENTER);
        badge.setTextColor(badgeColor);
        badge.setBackground(Ui.roundRect(0xFFF1F4F9, 9, this));
        LinearLayout.LayoutParams bp = Ui.lp(Ui.dp(this, 38), Ui.dp(this, 38));
        bp.rightMargin = Ui.dp(this, 12);
        row.addView(badge, bp);

        LinearLayout texts = Ui.column(this);
        texts.addView(Ui.text(this, name, 15, Ui.TEXT, true));
        TextView s = Ui.text(this, subtitle, 11, Ui.TEXT3, false);
        s.setPadding(0, Ui.dp(this, 3), 0, 0);
        texts.addView(s);
        row.addView(texts, Ui.lp(0, -2, 1));

        row.addView(Ui.text(this, "›", 20, Ui.TEXT3, false));
        row.setOnClickListener(click);
        row.setOnLongClickListener(longClick);
        return row;
    }

    // ---------------- 编辑器 ----------------

    private void openEditor(File f) {
        if (f == null || !f.exists()) {
            toast("文件不存在");
            return;
        }
        editorMode = true;
        editingFile = f;
        Journal.log(this, Journal.ACT_EDIT, f.getName(), f.getAbsolutePath(), "打开编辑文件", null);
        content.removeAllViews();

        // 顶部不再留工具栏：代码区从屏幕最上方开始，操作全部收进右下悬浮按钮
        FrameLayout stage = new FrameLayout(this);
        editor = new CodeEditor(this);
        editor.setListener(new CodeEditor.Listener() {
            @Override public void onStats(int lines, int chars, int line, int column) {
                if (statLeft != null) statLeft.setText("字符 " + chars + " · 行 " + lines);
            }
        });
        editor.setDirtyListener(new Runnable() {
            @Override public void run() { scheduleAutoSave(); }
        });
        android.content.SharedPreferences prefs = getSharedPreferences("cosine", MODE_PRIVATE);
        editor.setFontSize(prefs.getInt("editorFontSp", 14));
        editor.setDark(prefs.getBoolean("editorDark", false));
        String lowerName = f.getName().toLowerCase(java.util.Locale.ROOT);
        editor.setMode(lowerName.endsWith(".js") ? "js" : (lowerName.endsWith(".css") ? "css" : "html"));
        editor.setHighlight(prefs.getBoolean("editorHighlight", true));
        editor.setAutoIndent(prefs.getBoolean("editorIndent", true));
        editor.setAutoPair(prefs.getBoolean("editorPair", true));
        stage.addView(editor, new FrameLayout.LayoutParams(-1, -1));

        TextView backBtn = floatingBtn("‹", 18);
        FrameLayout.LayoutParams backLp = Ui.flp(Ui.dp(this, 38), Ui.dp(this, 38),
                android.view.Gravity.TOP | android.view.Gravity.START);
        backLp.setMargins(Ui.dp(this, 10), Ui.dp(this, 8), 0, 0);
        stage.addView(backBtn, backLp);
        backBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                saveEditor();
                showMenu();
            }
        });

        LinearLayout fabs = Ui.row(this);
        TextView undoFab = floatingBtn("↶", 16);
        TextView redoFab = floatingBtn("↷", 16);
        TextView menuFab = floatingBtn("☰", 16);
        LinearLayout.LayoutParams f1 = Ui.lp(Ui.dp(this, 42), Ui.dp(this, 42));
        f1.rightMargin = Ui.dp(this, 8);
        fabs.addView(undoFab, f1);
        fabs.addView(redoFab, f1);
        fabs.addView(menuFab, Ui.lp(Ui.dp(this, 42), Ui.dp(this, 42)));
        FrameLayout.LayoutParams fabLp = Ui.flp(-2, -2, android.view.Gravity.BOTTOM | android.view.Gravity.END);
        fabLp.setMargins(0, 0, Ui.dp(this, 14), Ui.dp(this, 76));
        stage.addView(fabs, fabLp);

        content.addView(stage, Ui.lp(-1, 0, 1));

        // 键盘上方常用符号条
        android.widget.HorizontalScrollView symScroll = new android.widget.HorizontalScrollView(this);
        symScroll.setHorizontalScrollBarEnabled(false);
        symScroll.setBackgroundColor(0xFFF4F6F9);
        LinearLayout symRow = Ui.row(this);
        symRow.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4));
        String[] symbols = {"<", ">", "/", "{", "}", "(", ")", "\"", "'", ";", "=", ":", "-", "+", "*", "&", "|", "!", "?"};
        for (final String sym : symbols) {
            TextView b = Ui.text(this, sym, 15, Ui.TEXT, false);
            b.setTypeface(android.graphics.Typeface.MONOSPACE);
            b.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
            b.setBackground(Ui.roundRect(0xFFFFFFFF, 8, Ui.STROKE, this));
            LinearLayout.LayoutParams blp = Ui.lp(Ui.dp(this, 38), -2);
            blp.rightMargin = Ui.dp(this, 6);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try {
                        android.widget.EditText in = editor.input();
                        int s = Math.max(in.getSelectionStart(), 0);
                        int e = Math.max(in.getSelectionEnd(), 0);
                        in.getText().replace(Math.min(s, e), Math.max(s, e), sym);
                    } catch (Exception ignored) {
                    }
                }
            });
            symRow.addView(b, blp);
        }
        symScroll.addView(symRow);
        content.addView(symScroll, Ui.lp(-1, -2));

        LinearLayout status = Ui.row(this);
        status.setPadding(Ui.dp(this, 14), Ui.dp(this, 5), Ui.dp(this, 14), Ui.dp(this, 5));
        status.setBackgroundColor(0xFFF4F6F9);
        statLeft = Ui.text(this, "字符 0 · 行 1", 11, Ui.TEXT3, false);
        status.addView(statLeft, Ui.lp(0, -2, 1));
        TextView autoLabel = Ui.text(this, "自动保存 开", 11, Ui.TEXT3, false);
        status.addView(autoLabel);
        content.addView(status, Ui.lp(-1, -2));

        try {
            editor.setText(Store.readText(f));
            editor.bindHistory(f.getAbsolutePath());
        } catch (Exception e) {
            editor.setText("");
        }

        undoFab.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { editor.undo(); }
        });
        redoFab.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { editor.redo(); }
        });
        menuFab.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showEditorTools(); }
        });
    }

    private void changeFontSize(int delta) {
        if (editor == null) return;
        float next = editor.getFontSize() + delta;
        if (next < 10) next = 10;
        if (next > 24) next = 24;
        editor.setFontSize(next);
        getSharedPreferences("cosine", MODE_PRIVATE).edit()
                .putInt("editorFontSp", (int) next).apply();
        toast("字号 " + (int) next);
    }

    private void toggleEditorTheme() {
        if (editor == null) return;
        boolean dark = !editor.isDark();
        editor.setDark(dark);
        getSharedPreferences("cosine", MODE_PRIVATE).edit()
                .putBoolean("editorDark", dark).apply();
        toast(dark ? "已切换深色" : "已切换浅色");
    }

    private TextView floatingBtn(String label, float size) {
        TextView t = Ui.text(this, label, size, Ui.TEXT, false);
        t.setGravity(android.view.Gravity.CENTER);
        t.setBackground(Ui.circle(0xF2FFFFFF, this));
        t.setElevation(Ui.dp(this, 4));
        return t;
    }

    /** 右下角菜单：编辑器里所有操作都收在这里。 */
    private void showEditorTools() {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "编辑工具", 16, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 6)));
        box.addView(Ui.text(this, editingFile == null ? "" : displayName(editingFile), 11, Ui.TEXT3, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 12)));

        String[] items = {"撤销", "重做", "查找替换", "切换文件", "字号增大", "字号减小",
                "切换主题", "语法高亮", "自动缩进", "括号补全", "预览", "新手测试", "新手教程", "立即保存", "退出编辑"};
        final Dialog d = Ui.sheet(this, box);
        for (final String label : items) {
            TextView t = Ui.text(this, label, 14,
                    "退出编辑".equals(label) ? Ui.DANGER : Ui.TEXT, false);
            t.setPadding(0, Ui.dp(this, 13), 0, Ui.dp(this, 13));
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    d.dismiss();
                    if ("撤销".equals(label)) editor.undo();
                    else if ("重做".equals(label)) editor.redo();
                    else if ("查找替换".equals(label)) showFindReplace();
                    else if ("切换文件".equals(label)) pickFileToEdit();
                    else if ("字号增大".equals(label)) changeFontSize(+1);
                    else if ("字号减小".equals(label)) changeFontSize(-1);
                    else if ("切换主题".equals(label)) toggleEditorTheme();
                    else if ("语法高亮".equals(label)) {
                        boolean on = !editor.isHighlight();
                        editor.setHighlight(on);
                        getSharedPreferences("cosine", MODE_PRIVATE).edit().putBoolean("editorHighlight", on).apply();
                        toast(on ? "语法高亮 已开" : "语法高亮 已关");
                    } else if ("自动缩进".equals(label)) {
                        boolean on = !editor.isAutoIndent();
                        editor.setAutoIndent(on);
                        getSharedPreferences("cosine", MODE_PRIVATE).edit().putBoolean("editorIndent", on).apply();
                        toast(on ? "自动缩进 已开" : "自动缩进 已关");
                    } else if ("括号补全".equals(label)) {
                        boolean on = !editor.isAutoPair();
                        editor.setAutoPair(on);
                        getSharedPreferences("cosine", MODE_PRIVATE).edit().putBoolean("editorPair", on).apply();
                        toast(on ? "括号补全 已开" : "括号补全 已关");
                    }
                    else if ("预览".equals(label)) { saveEditor(); preview(editingFile); }
                    else if ("新手测试".equals(label)) showTestDialog();
                    else if ("新手教程".equals(label))
                        startActivity(new Intent(ProjectActivity.this, TutorialActivity.class));
                    else if ("立即保存".equals(label)) {
                        autoSaveHandler.removeCallbacks(autoSave_run);
                        autoSave_run.run();
                        toast("已保存");
                    } else if ("退出编辑".equals(label)) {
                        saveEditor();
                        showMenu();
                    }
                }
            });
            box.addView(t);
            Ui.divider(box, this);
        }
    }



    /** 点悬浮菜单里的切换文件：直接列工程里的可编辑文件。 */
    private void pickFileToEdit() {
        final java.util.List<File> items = new java.util.ArrayList<>();
        collectEditable(p.dir, items, 0);
        if (items.isEmpty()) {
            toast("工程里还没有可编辑的文件");
            return;
        }
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "切换文件", 16, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        ScrollView sv = new ScrollView(this);
        LinearLayout list = Ui.column(this);
        for (final File f : items) {
            TextView t = Ui.text(this, displayName(f), 14,
                    editingFile != null && editingFile.equals(f) ? Ui.ACCENT : Ui.TEXT, false);
            t.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    dismissSheet();
                    saveEditor();
                    openEditor(f);
                }
            });
            list.addView(t);
            Ui.divider(list, this);
        }
        sv.addView(list);
        box.addView(sv, Ui.lp(-1, Ui.dp(this, 300)));
        sheetRef = Ui.sheet(this, box);
    }

    private Dialog sheetRef;

    private void dismissSheet() {
        if (sheetRef != null) {
            sheetRef.dismiss();
            sheetRef = null;
        }
    }

    private void collectEditable(File dir, java.util.List<File> out, int depth) {
        if (depth > 2) return;
        File[] fs = dir.listFiles();
        if (fs == null) return;
        java.util.Arrays.sort(fs);
        for (File f : fs) {
            String n = f.getName();
            if (f.isDirectory()) {
                if (n.equals(".trash") || n.equals("lib")) continue;
                collectEditable(f, out, depth + 1);
            } else {
                String lower = n.toLowerCase(java.util.Locale.ROOT);
                if (lower.endsWith(".html") || lower.endsWith(".htm") || lower.endsWith(".js")
                        || lower.endsWith(".css") || lower.endsWith(".json") || lower.endsWith(".txt")
                        || lower.endsWith(".md") || lower.endsWith(".xml")) {
                    out.add(f);
                }
            }
        }
    }

    private String displayName(File f) {
        String n = f.getName();
        if (n.equals("cosine02.html")) return "cosine02";
        if (n.equals("cosine03.html")) return "cosine03";
        return n;
    }

    private void scheduleAutoSave() {
        if (statLeft != null) statLeft.setText("编辑中…");
        autoSaveHandler.removeCallbacks(autoSave_run);
        autoSaveHandler.postDelayed(autoSave_run, 1200);
    }

    private final Runnable autoSave_run = new Runnable() {
        @Override public void run() {
            if (editor == null || editingFile == null) return;
            try {
                Store.writeText(editingFile, editor.getText());
                if (statLeft != null) {
                    java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("HH:mm:ss",
                            java.util.Locale.CHINA);
                    statLeft.setText("已自动保存 " + f.format(new java.util.Date()));
                }
            } catch (Exception e) {
                if (statLeft != null) statLeft.setText("自动保存失败");
            }
        }
    };

    private void showFindReplace() {
        if (editor == null) {
            toast("先打开一个文件");
            return;
        }
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "查找替换", 16, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 12)));
        final android.widget.EditText q = Ui.input(this, "查找内容");
        final android.widget.EditText r = Ui.input(this, "替换为（留空即删除）");
        box.addView(q, Ui.lp(-1, -2));
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        box.addView(r, Ui.lp(-1, -2));
        box.addView(Ui.space(this, 0, Ui.dp(this, 16)));
        LinearLayout acts = Ui.row(this);
        TextView next = Ui.action(this, "下一个", Ui.ACCENT);
        TextView all = Ui.action(this, "全部替换", Ui.ACCENT);
        TextView close = Ui.action(this, "关闭", Ui.TEXT2);
        acts.addView(close, Ui.lp(0, -2, 1));
        acts.addView(next);
        acts.addView(all);
        box.addView(acts);
        final Dialog d = Ui.sheet(this, box);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        next.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String key = q.getText().toString();
                if (key.length() == 0) { toast("请输入查找内容"); return; }
                int at = editor.findNext(key, editor.input().getSelectionEnd());
                toast(at < 0 ? "没有找到" : "已定位到第 " + (at + 1) + " 个字符");
            }
        });
        all.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String key = q.getText().toString();
                if (key.length() == 0) { toast("请输入查找内容"); return; }
                int n = editor.replaceAll(key, r.getText().toString());
                d.dismiss();
                toast(n == 0 ? "没有可替换的内容" : "已替换 " + n + " 处");
            }
        });
    }

    private void showTrash() {
        editorMode = false;
        editingFile = null;
        content.removeAllViews();
        content.addView(toolbar("回收站", p.name, null));

        LinearLayout acts = Ui.row(this);
        acts.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 12));
        acts.addView(pill("返回文件", new View.OnClickListener() {
            @Override public void onClick(View v) { showMenu(); }
        }), pillParams(true));
        acts.addView(pill("清空回收站", new View.OnClickListener() {
            @Override public void onClick(View v) { confirmEmptyTrash(); }
        }), pillParams(false));
        content.addView(acts);
        Ui.divider(content, this);

        ScrollView sv = new ScrollView(this);
        LinearLayout list = Ui.column(this);
        list.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 40));
        java.util.List<File> items = Store.trashItems(p.dir);
        if (items.isEmpty()) {
            list.addView(Ui.text(this, "回收站是空的。删除的文件会先放在这里，随时可以恢复。", 12, Ui.TEXT3, false));
        }
        for (final File t : items) {
            list.addView(fileRow(Store.trashOriginalName(t), "点击恢复 · 长按彻底删除", "回",
                    0xFFB7791F, new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            if (Store.restore(p.dir, t)) {
                                toast("已恢复到工程根目录");
                                showMenu();
                            } else {
                                toast("恢复失败");
                            }
                        }
                    }, new View.OnLongClickListener() {
                        @Override public boolean onLongClick(View v) {
                            Store.deleteRec(t);
                            toast("已彻底删除");
                            showTrash();
                            return true;
                        }
                    }), rowParams(Ui.dp(this, 8)));
        }
        sv.addView(list);
        content.addView(sv, Ui.lp(-1, 0, 1));
    }

    private void confirmEmptyTrash() {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "清空回收站", 16, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        box.addView(Ui.text(this, "回收站里的文件将被彻底删除，无法恢复。", 12, Ui.TEXT2, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 18)));
        LinearLayout acts = Ui.row(this);
        final Dialog d = Ui.sheet(this, box);
        TextView cancel = Ui.action(this, "取消", Ui.TEXT2);
        TextView ok = Ui.action(this, "确定清空", Ui.DANGER);
        acts.addView(cancel, Ui.lp(0, -2, 1));
        acts.addView(ok);
        box.addView(acts);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                Store.emptyTrash(p.dir);
                showTrash();
                toast("已清空");
            }
        });
    }

    /** 把整个工程压成 .cosine 包，发给别人可直接导入。 */
    private void exportProject() {
        final ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        final TextView message = Ui.text(this, "准备导出", 12, Ui.TEXT3, false);
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "正在导出工程包", 16, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 14)));
        box.addView(bar, Ui.lp(-1, Ui.dp(this, 6)));
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        box.addView(message);
        final Dialog d = Ui.sheet(this, box);
        d.setCancelable(false);
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final File out = Pack.projectPackage(ProjectActivity.this, p, progress(bar, message));
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            d.dismiss();
                            LinearLayout res = Ui.column(ProjectActivity.this);
                            res.addView(Ui.text(ProjectActivity.this, "导出完成", 16, Ui.TEXT, true));
                            res.addView(Ui.space(ProjectActivity.this, 0, Ui.dp(ProjectActivity.this, 8)));
                            res.addView(Ui.text(ProjectActivity.this, out.getAbsolutePath(), 11, Ui.TEXT3, false));
                            res.addView(Ui.space(ProjectActivity.this, 0, Ui.dp(ProjectActivity.this, 16)));
                            LinearLayout acts = Ui.row(ProjectActivity.this);
                            TextView shareBtn = Ui.action(ProjectActivity.this, "分享给别人", Ui.ACCENT);
                            TextView ok = Ui.action(ProjectActivity.this, "完成", Ui.TEXT2);
                            acts.addView(ok, Ui.lp(0, -2, 1));
                            acts.addView(shareBtn);
                            res.addView(acts);
                            final Dialog rd = Ui.sheet(ProjectActivity.this, res);
                            ok.setOnClickListener(new View.OnClickListener() {
                                @Override public void onClick(View v) { rd.dismiss(); }
                            });
                            shareBtn.setOnClickListener(new View.OnClickListener() {
                                @Override public void onClick(View v) { rd.dismiss(); share(out); }
                            });
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            d.dismiss();
                            toast("导出失败：" + e.getMessage());
                        }
                    });
                }
            }
        }).start();
    }

    private void showPackInfo() {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "打包与签名说明", 16, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 12)));
        String info = "1. 打包产物是 APK，放在 Cosine/输出 目录，可直接安装。\n\n"
                + "2. 默认使用 cosine 内置签名证书，方便同学直接安装；如果要上架应用商店，"
                + "请在打包弹窗里改成自己的签名。\n\n"
                + "3. 安装时如果系统提示\"禁止安装未知应用\"，需要在系统设置里为 cosine 打开"
                + "\"允许安装未知应用\"。\n\n"
                + "4. 部分品牌手机有纯净模式，安装前会做安全检测，选择继续安装即可。\n\n"
                + "5. 页面用到的框架库已经内置进工程，断网也能正常打开。";
        box.addView(Ui.text(this, info, 12, Ui.TEXT2, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 18)));
        TextView ok = Ui.action(this, "知道了", Ui.ACCENT);
        box.addView(ok);
        final Dialog d = Ui.sheet(this, box);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
    }

    private void saveEditor() {
        if (editor == null || editingFile == null) return;
        try {
            Store.writeText(editingFile, editor.getText());
        } catch (Exception e) {
            toast("保存失败");
        }
    }

    /** 单击=预览，双击=立刻下载到本地（第二下立刻触发，不等待第一下）。 */
    private void clickOrDouble(final View row, final Runnable single, final Runnable dbl) {
        final long[] last = new long[]{0};
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                long now = System.currentTimeMillis();
                if (last[0] != 0 && now - last[0] < 500) {
                    last[0] = 0;
                    dbl.run();
                } else {
                    last[0] = now;
                    v.postDelayed(new Runnable() {
                        @Override public void run() {
                            if (last[0] != 0) { last[0] = 0; single.run(); }
                        }
                    }, 430);
                }
            }
        });
    }

    private boolean isVideoOrAudio(String name) {
        String n = name == null ? "" : name.toLowerCase(java.util.Locale.ROOT);
        return n.endsWith(".mp4") || n.endsWith(".mkv") || n.endsWith(".webm") || n.endsWith(".mov")
                || n.endsWith(".3gp") || n.endsWith(".m4v")
                || n.endsWith(".mp3") || n.endsWith(".wav") || n.endsWith(".m4a")
                || n.endsWith(".aac") || n.endsWith(".flac") || n.endsWith(".ogg");
    }

    /** 哪些文件点开直接进代码编辑器（而不是先预览）。 */
    private boolean isEditable(File f) {
        if (f == null || f.isDirectory()) return false;
        String n = f.getName().toLowerCase(java.util.Locale.ROOT);
        if (n.endsWith(".sh")) return false;
        return n.endsWith(".html") || n.endsWith(".htm") || n.endsWith(".js") || n.endsWith(".css")
                || n.endsWith(".json") || n.endsWith(".txt") || n.endsWith(".md") || n.endsWith(".xml")
                || n.endsWith(".java") || n.endsWith(".kt") || n.endsWith(".sql") || n.endsWith(".yml")
                || n.endsWith(".yaml") || n.endsWith(".ini") || n.endsWith(".cfg") || n.endsWith(".log")
                || n.endsWith(".csv") || n.endsWith(".svg") || n.endsWith(".vue") || n.endsWith(".ts")
                || n.endsWith(".py") || n.endsWith(".c") || n.endsWith(".cpp") || n.endsWith(".h");
    }

    /**
     * 点一个文件到底干什么：
     *  - 音视频 → 工程播放器（横屏、四种模式）
     *  - 图片 → 直接看大图
     *  - apk → 问要不要装
     *  - .sh → 终端命令符（能看内容、能执行）
     *  - 代码/网页/文本 → 直接进编辑器改代码
     *  - 其它 → 按原样预览或交给别的应用
     */
    private void openByType(File f) {
        if (f == null || !f.exists()) { toast("文件不存在"); return; }
        String n = f.getName().toLowerCase(java.util.Locale.ROOT);
        if (isVideoOrAudio(n)) { MediaPlayerActivity.open(this, f); return; }
        if (isImage(n)) { openImageDialog(f); return; }
        if (Opener.isApk(f.getName())) { Opener.askApk(this, f); return; }
        if (n.endsWith(".sh")) {
            if (Variant.isStore()) { openEditor(f); return; }
            new android.app.AlertDialog.Builder(this)
                    .setTitle(f.getName())
                    .setMessage("这是个 shell 脚本。\n\n「进终端」会把它载进终端命令符，"
                            + "可以看内容、也可以执行（执行有风险，里面写什么就做什么）。")
                    .setPositiveButton("进终端", new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(android.content.DialogInterface d, int w) {
                            TerminalActivity.open(ProjectActivity.this, f.getAbsolutePath());
                        }
                    })
                    .setNeutralButton("看代码", new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(android.content.DialogInterface d, int w) { openEditor(f); }
                    })
                    .setNegativeButton("算了", null)
                    .show();
            return;
        }
        if (isEditable(f)) { openEditor(f); return; }
        previewAny(f);
    }

    /** 点开预览：视频/音频走原生播放器，图片看图，其它按网页打开。 */
    private void previewAny(File f) {
        if (f == null || !f.exists()) { toast("文件不存在"); return; }
        String n = f.getName().toLowerCase(java.util.Locale.ROOT);
        // 音频/视频都进工程播放器：横屏、四种播放模式、带上一曲下一曲和列表
        if (isVideoOrAudio(n)) { MediaPlayerActivity.open(this, f); return; }
        if (isImage(n)) { openImageDialog(f); return; }
        if (Opener.isApk(f.getName())) { Opener.askApk(this, f); return; }
        // html 单击就是真预览（本机 HTTP 挂出来跑），不是打开源码
        if (n.endsWith(".html") || n.endsWith(".htm")) { preview(f); return; }
        if (Opener.isText(f.getName()) || Opener.looksLikeText(f)) { openEditor(f); return; }
        // 其余格式：明说应用不支持，再给一条去其他应用的路
        Opener.askOther(this, f);
    }

    /** 文件列表里的时间要写具体，别只写「刚刚」。 */
    private String stamp(File f) {
        try {
            java.text.SimpleDateFormat sdf =
                    new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA);
            return sdf.format(new java.util.Date(f.lastModified()));
        } catch (Throwable t) {
            return "";
        }
    }

    /** 双击：把工程里的文件真正写到手机的下载目录。 */
    private void downloadToLocal(File f) {
        if (f == null || !f.exists()) { toast("文件不存在"); return; }
        try {
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                android.content.ContentValues cv = new android.content.ContentValues();
                cv.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, f.getName());
                cv.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mimeOf(f.getName()));
                cv.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH,
                        android.os.Environment.DIRECTORY_DOWNLOADS + "/cosine");
                android.net.Uri uri = getContentResolver().insert(
                        android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri != null) {
                    java.io.InputStream in = new java.io.FileInputStream(f);
                    java.io.OutputStream out = getContentResolver().openOutputStream(uri);
                    byte[] buf = new byte[8192];
                    int r;
                    while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
                    in.close();
                    out.close();
                    toast("已下载到 下载/cosine/" + f.getName());
                    return;
                }
            }
            File dst = new File(android.os.Environment.getExternalStoragePublicDirectory(
                    android.os.Environment.DIRECTORY_DOWNLOADS), "cosine/" + f.getName());
            File parent = dst.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            java.io.InputStream in = new java.io.FileInputStream(f);
            java.io.OutputStream out = new java.io.FileOutputStream(dst);
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
            in.close();
            out.close();
            toast("已下载到 " + dst.getAbsolutePath());
        } catch (Throwable t) {
            toast("下载失败：" + t.getMessage());
        }
    }

    private String mimeOf(String name) {
        String n = name == null ? "" : name.toLowerCase(java.util.Locale.ROOT);
        if (n.endsWith(".mp4")) return "video/mp4";
        if (n.endsWith(".mp3")) return "audio/mpeg";
        if (n.endsWith(".wav")) return "audio/wav";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".gif")) return "image/gif";
        if (n.endsWith(".md")) return "text/markdown";
        if (n.endsWith(".txt")) return "text/plain";
        return "application/octet-stream";
    }

    /** 工程里的「使用网页功能.md」，没有就写一份。 */
    private File webFeatureMd() {
        File f = new File(p.dir, "使用网页功能.md");
        if (!f.exists()) {
            try { Store.writeText(f, WEB_FEATURE_MD); } catch (Throwable ignored) { }
        }
        return f;
    }

    private void preview(File f) {
        Journal.log(this, Journal.ACT_PREVIEW, p.name, f == null ? p.entryFile().getAbsolutePath() : f.getAbsolutePath(), "预览工程页面", null);
        Intent i = new Intent(this, PreviewActivity.class);
        i.putExtra("project", p.name);
        i.putExtra("file", f == null ? p.entryFile().getAbsolutePath() : f.getAbsolutePath());
        String u = p.webUrl == null ? "" : p.webUrl.trim();
        if (u.startsWith("http://") || u.startsWith("https://")) i.putExtra("url", u);
        startActivity(i);
    }

    private void previewWithGuide() {
        Intent i = new Intent(this, PreviewActivity.class);
        i.putExtra("project", p.name);
        i.putExtra("file", p.entryFile().getAbsolutePath());
        i.putExtra("guide", true);
        startActivity(i);
    }

    private File testFile() {
        return new File(p.dir, "新手测试.html");
    }

    private void showTestDialog() {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "新手测试", 16, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        TextView msg = Ui.text(this, "之前的代码会全部清空，是否清除？", 13, Ui.TEXT2, false);
        msg.setLineSpacing(Ui.dp(this, 3), 1f);
        box.addView(msg);
        box.addView(Ui.space(this, 0, Ui.dp(this, 18)));
        LinearLayout actions = Ui.row(this);
        TextView cancel = Ui.action(this, "取消", Ui.TEXT2);
        TextView ok = Ui.action(this, "确定", Ui.ACCENT);
        TextView split = Ui.action(this, "分档", Ui.ACCENT);
        actions.addView(cancel, Ui.lp(0, -2, 1));
        actions.addView(ok);
        actions.addView(Ui.space(this, 0, Ui.dp(this, 12)));
        actions.addView(split);
        final Dialog d = Ui.sheet(this, box);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                loadBeginnerSample();
            }
        });
        split.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                splitToCategories();
            }
        });
    }

    private void loadBeginnerSample() {
        if (editingFile == null) { toast("请先打开一个文件"); return; }
        try {
            Store.writeText(editingFile, Templates.beginnerSample());
            editor.setText(Templates.beginnerSample());
            toast("已载入新手测试示例");
        } catch (Exception e) {
            toast("载入失败");
        }
    }

    private void splitToCategories() {
        final File tf = testFile();
        if (!tf.exists()) {
            try { Store.writeText(tf, ""); } catch (Exception ignored) {}
        }
        openEditor(tf);
        Ui.choice(this, "选择分类", Templates.testCategories(), "", new Ui.OnPick() {
            @Override public void onPick(String value) {
                pickExample(value);
            }
        });
    }

    private void pickExample(final String category) {
        Ui.choice(this, category + " · 选择示例", Templates.testExamples(category), "", new Ui.OnPick() {
            @Override public void onPick(String value) {
                try {
                    Store.writeText(testFile(), Templates.testExampleHtml(category, value));
                    openEditor(testFile());
                    toast("已载入：" + category + " / " + value);
                } catch (Exception e) {
                    toast("载入失败");
                }
            }
        });
    }

    private boolean isImage(String name) {
        String n = name.toLowerCase();
        return n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg")
                || n.endsWith(".webp") || n.endsWith(".gif") || n.endsWith(".bmp");
    }

    private void openImageDialog(File f) {
        Bitmap bm = BitmapFactory.decodeFile(f.getAbsolutePath());
        if (bm == null) { toast("图片无法读取"); return; }
        Dialog d = new Dialog(this);
        FrameLayout holder = new FrameLayout(this);
        holder.setBackgroundColor(0xFF0F1115);
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(bm);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        holder.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        holder.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        d.setContentView(holder);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.BLACK));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }
        d.show();
    }

    // ---------------- 新建/导入 ----------------

    private void showCreate() {
        Ui.choice(this, "创建文件", new String[]{"创建文件夹", "创建文件"}, "创建文件", new Ui.OnPick() {
            @Override public void onPick(String value) {
                final boolean dir = "创建文件夹".equals(value);
                LinearLayout box = Ui.column(ProjectActivity.this);
                box.addView(Ui.text(ProjectActivity.this, dir ? "创建文件夹" : "创建文件", 16, Ui.TEXT, true));
                box.addView(Ui.space(ProjectActivity.this, 0, Ui.dp(ProjectActivity.this, 14)));
                final android.widget.EditText input = Ui.input(ProjectActivity.this,
                        dir ? "文件夹名称" : "文件名称，例如 style.css");
                box.addView(input, Ui.lp(-1, -2));
                box.addView(Ui.space(ProjectActivity.this, 0, Ui.dp(ProjectActivity.this, 18)));
                LinearLayout actions = Ui.row(ProjectActivity.this);
                TextView cancel = Ui.action(ProjectActivity.this, "取消", Ui.TEXT2);
                TextView ok = Ui.action(ProjectActivity.this, "创建", Ui.ACCENT);
                actions.addView(cancel, Ui.lp(0, -2, 1));
                actions.addView(ok);
                box.addView(actions);
                final Dialog d = Ui.sheet(ProjectActivity.this, box);
                cancel.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { d.dismiss(); }
                });
                ok.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String name = input.getText().toString().trim();
                        if (name.isEmpty()) {
                            toast("请输入名称");
                            return;
                        }
                        File f = new File(p.dir, name);
                        if (f.exists()) {
                            toast("同名文件已存在");
                            return;
                        }
                        try {
                            if (dir) {
                                f.mkdirs();
                            } else {
                                Store.writeText(f, "");
                                d.dismiss();
                                showMenu();
                                openEditor(f);
                                return;
                            }
                        } catch (Exception e) {
                            toast("创建失败");
                            return;
                        }
                        d.dismiss();
                        showMenu();
                    }
                });
            }
        });
    }

    private void pickFiles() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try {
            startActivityForResult(i, REQ_IMPORT);
        } catch (Exception e) {
            toast("没有可用的文件选择器");
        }
    }

    private void pickImage(int request) {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        try {
            startActivityForResult(i, request);
        } catch (Exception e) {
            toast("没有可用的图片选择器");
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        if (req == REQ_IMPORT) {
            List<Uri> uris = new ArrayList<>();
            ClipData clip = data.getClipData();
            if (clip != null) {
                for (int i = 0; i < clip.getItemCount(); i++) uris.add(clip.getItemAt(i).getUri());
            } else if (data.getData() != null) {
                uris.add(data.getData());
            }
            int ok = 0;
            for (Uri u : uris) {
                try {
                    String name = queryName(u);
                    File target = new File(p.dir, name);
                    int idx = 1;
                    String base = name, ext = "";
                    int dot = name.lastIndexOf('.');
                    if (dot > 0) {
                        base = name.substring(0, dot);
                        ext = name.substring(dot);
                    }
                    while (target.exists()) {
                        target = new File(p.dir, base + "_" + idx++ + ext);
                    }
                    InputStream in = getContentResolver().openInputStream(u);
                    FileOutputStream out = new FileOutputStream(target);
                    byte[] buf = new byte[8192];
                    int r;
                    while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
                    in.close();
                    out.close();
                    ok++;
                } catch (Exception ignored) {
                }
            }
            toast("已导入 " + ok + " 个文件");
            showMenu();
        } else if (req == REQ_ICON) {
            applyIcon(data.getData(), true);
        } else if (req == REQ_SAVE_COPY) {
            if (data != null && data.getData() != null && pendingSaveFile != null && pendingSaveFile.exists()) {
                try {
                    java.io.InputStream in = new java.io.FileInputStream(pendingSaveFile);
                    java.io.OutputStream os = getContentResolver().openOutputStream(data.getData());
                    byte[] buf = new byte[8192];
                    int r;
                    while ((r = in.read(buf)) > 0) os.write(buf, 0, r);
                    in.close();
                    os.close();
                    toast("已保存到所选位置");
                } catch (Exception e) {
                    toast("保存失败：" + e.getMessage());
                }
            }
        } else if (req == REQ_PACK_ICON) {
            applyIcon(data.getData(), false);
        }
    }

    private void applyIcon(Uri uri, boolean projectIcon) {
        try {
            InputStream in = getContentResolver().openInputStream(uri);
            Bitmap src = BitmapFactory.decodeStream(in);
            in.close();
            if (src == null) {
                toast("图片无法读取");
                return;
            }
            int side = Math.min(src.getWidth(), src.getHeight());
            Bitmap square = Bitmap.createBitmap(src, (src.getWidth() - side) / 2, (src.getHeight() - side) / 2, side, side);
            int target = Math.min(512, Math.max(144, side));
            Bitmap scaled = Bitmap.createScaledBitmap(square, target, target, true);
            FileOutputStream out = new FileOutputStream(p.iconFile());
            scaled.compress(Bitmap.CompressFormat.PNG, 100, out);
            out.close();
            if (projectIcon) {
                packIcon = p.iconFile();
                toast("图标已更换");
                showMenu();
            } else {
                toast("打包图标已更换");
            }
        } catch (Exception e) {
            toast("更换图标失败");
        }
    }

    private String queryName(Uri uri) {
        String name = null;
        try {
            android.database.Cursor c = getContentResolver().query(uri, null, null, null, null);
            if (c != null) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (c.moveToFirst() && idx >= 0) name = c.getString(idx);
                c.close();
            }
        } catch (Exception ignored) {
        }
        if (name == null) {
            String last = uri.getLastPathSegment();
            name = last == null ? "import_" + System.currentTimeMillis() : last;
        }
        return name.replaceAll("[\\\\/:*?\"<>|]", "_");
    }

    // ---------------- 文件长按 ----------------

    // ---------------- 网页地址 ----------------

    private String shortUrl(String u) {
        if (u == null) return "";
        String t = u.replace("https://", "").replace("http://", "");
        return t.length() > 24 ? t.substring(0, 24) + "…" : t;
    }

    private void editWebUrl() {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "网页", 17, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 4)));
        box.addView(Ui.text(this, "这里填预览时要打开的地址。留空就是预览主 HTML 文件。",
                12, Ui.TEXT3, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 12)));
        final EditText input = Ui.input(this, "https:// 或留空");
        input.setText(p.webUrl == null ? "" : p.webUrl);
        box.addView(input, Ui.lp(-1, -2));
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));

        TextView local = Ui.action(this, "改回预览主文件", Ui.ACCENT);
        local.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        box.addView(local);
        box.addView(Ui.space(this, 0, Ui.dp(this, 12)));

        LinearLayout acts = Ui.row(this);
        TextView cancel = Ui.button(this, "取消", false);
        TextView ok = Ui.button(this, "保存并预览", true);
        acts.addView(cancel, Ui.lp(0, -2, 1));
        acts.addView(Ui.space(this, Ui.dp(this, 8), 0));
        acts.addView(ok, Ui.lp(0, -2, 1));
        box.addView(acts);

        final Dialog d = Ui.sheet(this, box);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        local.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                p.webUrl = "";
                p.save();
                d.dismiss();
                toast("已改回预览主文件");
                showMenu();
            }
        });
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String u = input.getText().toString().trim();
                if (!u.isEmpty() && !u.startsWith("http://") && !u.startsWith("https://")) {
                    u = "https://" + u;
                }
                p.webUrl = u;
                p.save();
                d.dismiss();
                preview(p.mainFile());
            }
        });
    }

    // ---------------- 新手指引 ----------------

    private void ensureGuide() {
        try {
            if (!p.guideFile().exists() || Store.readText(p.guideFile()).trim().isEmpty()) {
                Store.writeText(p.guideFile(), Templates.guideJson(p.framework));
            }
        } catch (Throwable ignored) {
        }
    }

    private void guideMenu() {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "新手指引", 17, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 4)));
        box.addView(Ui.text(this, "点一下工程里的「新手指引」就能在预览页看到说明，点说明会关掉那一条。",
                12, Ui.TEXT3, false));
        box.addView(Ui.space(this, 0, Ui.dp(this, 12)));

        TextView see = Ui.text(this, "看一下现在的指引", 15, Ui.TEXT, false);
        see.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        box.addView(see);
        Ui.divider(box, this);

        TextView regen = Ui.text(this, "按当前框架重新生成", 15, Ui.TEXT, false);
        regen.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        box.addView(regen);
        Ui.divider(box, this);

        TextView rename = Ui.text(this, "重命名这个指引文件", 15, Ui.TEXT, false);
        rename.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        box.addView(rename);
        Ui.divider(box, this);

        TextView del = Ui.text(this, "删除新手指引", 15, Ui.DANGER, false);
        del.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        box.addView(del);

        final Dialog d = Ui.sheet(this, box);
        see.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                ensureGuide();
                previewWithGuide();
            }
        });
        regen.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Store.writeText(p.guideFile(), Templates.guideJson(p.framework));
                } catch (Throwable ignored) {
                }
                d.dismiss();
                toast("已按当前框架重新生成");
                showMenu();
            }
        });
        rename.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                showFileMenu(p.guideFile());
            }
        });
        del.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (p.guideFile().exists()) Store.moveToTrash(p.guideFile());
                d.dismiss();
                toast("已移到回收站");
                showMenu();
            }
        });
    }

    private void showFileMenu(final File f) {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, f.getName(), 16, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 12)));
        TextView previewItem = Ui.text(this, f.isDirectory() ? "打开这个文件夹" : "预览（不改内容，只看）",
                15, Ui.TEXT, false);
        previewItem.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 14));
        box.addView(previewItem);
        Ui.divider(box, this);
        TextView rename = Ui.text(this, "重新命名此文件", 15, Ui.TEXT, false);
        rename.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 14));
        box.addView(rename);
        Ui.divider(box, this);
        TextView move = Ui.text(this, "移动到文件夹", 15, Ui.TEXT, false);
        move.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 14));
        box.addView(move);
        Ui.divider(box, this);
        TextView del = Ui.text(this, "删除此文件", 15, Ui.DANGER, false);
        del.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 14));
        box.addView(del);
        final Dialog d = Ui.sheet(this, box);
        previewItem.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                if (f.isDirectory()) showMenu(f); else previewAny(f);
            }
        });
        rename.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                showRenameFile(f);
            }
        });
        move.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                moveToFolder(f);
            }
        });
        del.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                if (Store.moveToTrash(f)) toast("已移入回收站，可在抽屉里恢复");
                else toast("删除失败");
                showMenu();
            }
        });
    }

    private void showRenameFile(final File f) {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "重新命名此文件", 16, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 14)));
        final android.widget.EditText input = Ui.input(this, "文件名称");
        input.setText(f.getName());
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
                if (name.isEmpty()) return;
                final File parentDir = f.getParentFile() == null ? p.dir : f.getParentFile();
                File target = new File(parentDir, name);
                if (target.exists() && !target.getAbsolutePath().equals(f.getAbsolutePath())) {
                    toast("同名文件已存在");
                    return;
                }
                if (f.renameTo(target)) {
                    d.dismiss();
                    showMenu(parentDir);
                    toast("已重命名：" + name);
                } else {
                    toast("重命名失败");
                }
            }
        });
    }

    private void moveToFolder(final File f) {
        List<File> dirs = new ArrayList<>();
        dirs.add(p.dir);
        collectDirs(p.dir, dirs);
        final List<String> names = new ArrayList<>();
        names.add("根目录");
        for (int i = 1; i < dirs.size(); i++) names.add(dirs.get(i).getName());
        Ui.choice(this, "移动到文件夹", names.toArray(new String[0]), "根目录", new Ui.OnPick() {
            @Override public void onPick(String value) {
                int idx = "根目录".equals(value) ? 0 : names.indexOf(value);
                if (idx < 0) return;
                File targetDir = dirs.get(idx);
                File target = new File(targetDir, f.getName());
                if (target.exists()) { toast("目标位置已有同名文件"); return; }
                if (f.renameTo(target)) {
                    showMenu(targetDir);
                    toast("已移动到 " + targetDir.getName());
                } else {
                    toast("移动失败");
                }
            }
        });
    }

    private void collectDirs(File dir, List<File> out) {
        File[] cs = dir.listFiles();
        if (cs == null) return;
        for (File c : cs) {
            if (c.isDirectory()) {
                out.add(c);
                collectDirs(c, out);
            }
        }
    }

    // ---------------- 配置 ----------------

    private void showConfig() {
        final LinearLayout box = Ui.column(this);

        LinearLayout titleRow = Ui.row(this);
        titleRow.addView(Ui.text(this, "修改配置", 16, Ui.TEXT, true), Ui.lp(0, -2, 1));
        titleRow.addView(Ui.text(this, "cosine03", 11, Ui.TEXT3, false));
        box.addView(titleRow);
        box.addView(Ui.space(this, 0, Ui.dp(this, 6)));

        final boolean[] landscape = {p.landscape};
        final boolean[] topBar = {p.topBar};
        final boolean[] statusBar = {p.statusBar};
        final int[] topColor = {p.topBarColor};
        final int[] statusColor = {p.statusBarColor};

        box.addView(switchRow("横屏预览", landscape[0], new SwitchCb() {
            @Override public void onChanged(boolean value) { landscape[0] = value; }
        }));
        box.addView(switchRow("顶栏", topBar[0], new SwitchCb() {
            @Override public void onChanged(boolean value) { topBar[0] = value; }
        }));

        final LinearLayout topColorRow = colorRow("顶栏颜色", topColor[0], new Palette.OnColor() {
            @Override public void onColor(int color) { topColor[0] = color; }
        });
        box.addView(topColorRow);

        box.addView(switchRow("状态栏", statusBar[0], new SwitchCb() {
            @Override public void onChanged(boolean value) { statusBar[0] = value; }
        }));

        final LinearLayout statusColorRow = colorRow("状态栏颜色", statusColor[0], new Palette.OnColor() {
            @Override public void onColor(int color) { statusColor[0] = color; }
        });
        box.addView(statusColorRow);

        box.addView(Ui.space(this, 0, Ui.dp(this, 18)));
        LinearLayout actions = Ui.row(this);
        TextView cancel = Ui.action(this, "取消", Ui.TEXT2);
        TextView ok = Ui.action(this, "修改", Ui.ACCENT);
        actions.addView(cancel, Ui.lp(0, -2, 1));
        actions.addView(ok);
        box.addView(actions);

        final Dialog d = Ui.sheet(this, box);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                p.landscape = landscape[0];
                p.topBar = topBar[0];
                p.statusBar = statusBar[0];
                p.topBarColor = topColor[0];
                p.statusBarColor = statusColor[0];
                p.save();
                d.dismiss();
                toast("配置已保存，正在加载编辑器");
                if (editorMode) openEditor(editingFile != null ? editingFile : p.entryFile());
                else showMenu();
            }
        });
    }

    private interface SwitchCb {
        void onChanged(boolean value);
    }

    private View switchRow(String title, boolean checked, final SwitchCb cb) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        row.addView(Ui.text(this, title, 14, Ui.TEXT, false), Ui.lp(0, -2, 1));
        final android.widget.Switch sw = new android.widget.Switch(this);
        sw.setChecked(checked);
        // setThumbTintList / setTrackTintList 是 API 23 才有，安卓 5 上调了直接崩
        if (Build.VERSION.SDK_INT >= 23) {
            sw.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
            sw.setTrackTintList(android.content.res.ColorStateList.valueOf(0xFFCBD2DE));
        }
        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean v) {
                cb.onChanged(v);
            }
        });
        row.addView(sw);
        return row;
    }

    private LinearLayout colorRow(final String title, final int color, final Palette.OnColor cb) {
        final LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        row.addView(Ui.text(this, title, 14, Ui.TEXT, false), Ui.lp(0, -2, 1));
        final View swatch = new View(this);
        LinearLayout.LayoutParams sp = Ui.lp(Ui.dp(this, 26), Ui.dp(this, 26));
        sp.rightMargin = Ui.dp(this, 10);
        swatch.setBackground(Ui.roundRect(color, 7, Ui.STROKE, this));
        row.addView(swatch, sp);
        TextView pick = Ui.text(this, "选择", 12, Ui.ACCENT, true);
        row.addView(pick);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Palette.show(ProjectActivity.this, title, color, new Palette.OnColor() {
                    @Override public void onColor(int c) {
                        swatch.setBackground(Ui.roundRect(c, 7, Ui.STROKE, ProjectActivity.this));
                        cb.onColor(c);
                    }
                });
            }
        });
        return row;
    }


    /** 立即保存：先看完 5 秒用法，再勾文件，复制到 输出/<工程>/，文件管理里立刻能看到。 */
    private void quickSave() {
        LinearLayout box = Ui.column(this);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 18), Ui.dp(this, 20), Ui.dp(this, 10));
        box.addView(Ui.text(this, "立即保存怎么用", 17, Ui.TEXT, true));
        TextView guide = Ui.text(this,
                "1. 先勾要保存的文件（工程里的源码、图片、视频都行）。\n"
              + "2. 点「保存」，会复制到 Cosine/输出/<工程名>/ 下面。\n"
              + "3. 保存完在文件管理里就能看到，打开、分享、打包都不受影响。\n"
              + "4. 只复制，不删除工程里的原文件。", 13, Ui.TEXT2, false);
        guide.setLineSpacing(Ui.dp(this, 4), 1f);
        box.addView(guide);
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        final TextView count = Ui.text(this, "用法还有 5 秒", 12, Ui.TEXT3, false);
        box.addView(count);
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        final TextView go = Ui.button(this, "看完了，选文件", false);
        go.setEnabled(false);
        go.setAlpha(0.5f);
        box.addView(go, Ui.lp(-1, -2));
        final Dialog d = Ui.sheet(this, box);

        final android.os.Handler h = new android.os.Handler();
        final int[] left = {5};
        h.postDelayed(new Runnable() {
            @Override public void run() {
                left[0]--;
                if (left[0] > 0) {
                    count.setText("用法还有 " + left[0] + " 秒");
                    h.postDelayed(this, 1000);
                } else {
                    count.setText("可以选了");
                    go.setEnabled(true);
                    go.setAlpha(1f);
                    go.setText("看完了，选文件");
                }
            }
        }, 1000);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                pickForSave();
            }
        });
    }

    private void pickForSave() {
        final java.util.List<File> files = new java.util.ArrayList<>();
        collectFiles(p.dir, files, 0);
        if (files.isEmpty()) { toast("工程里还没有文件"); return; }
        final boolean[] checked = new boolean[files.size()];
        LinearLayout box = Ui.column(this);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 16), Ui.dp(this, 20), Ui.dp(this, 8));
        box.addView(Ui.text(this, "选要保存的文件", 17, Ui.TEXT, true));
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        LinearLayout list = Ui.column(this);
        for (int i = 0; i < files.size(); i++) {
            final int idx = i;
            android.widget.CheckBox cb = new android.widget.CheckBox(this);
            String rel = files.get(i).getAbsolutePath().substring(p.dir.getAbsolutePath().length());
            cb.setText(rel + "  ·  " + Dl.size(files.get(i).length()));
            cb.setTextSize(13);
            cb.setTextColor(Ui.TEXT);
            cb.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
            cb.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                    checked[idx] = on;
                }
            });
            list.addView(cb);
        }
        sv.addView(list);
        box.addView(sv, Ui.lp(-1, Ui.dp(this, 320)));
        final TextView ok = Ui.button(this, "保存选中的文件", true);
        box.addView(ok, Ui.lp(-1, -2));
        final Dialog d = Ui.sheet(this, box);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                java.util.List<File> pick = new java.util.ArrayList<>();
                for (int i = 0; i < files.size(); i++) if (checked[i]) pick.add(files.get(i));
                if (pick.isEmpty()) { toast("一个都没勾"); return; }
                d.dismiss();
                int n = 0;
                File outDir = new File(Store.outputDir(), Store.safeName(p.name));
                for (File f : pick) {
                    try {
                        String rel = f.getAbsolutePath().substring(p.dir.getAbsolutePath().length());
                        if (rel.startsWith("/")) rel = rel.substring(1);
                        File dst = new File(outDir, rel);
                        Store.ensure(dst.getParentFile());
                        copyFile(f, dst);
                        n++;
                    } catch (Throwable t) { }
                }
                toast("已保存 " + n + " 个到 输出/" + p.name);
                showMenu();
            }
        });
    }

    private void collectFiles(File dir, java.util.List<File> out, int depth) {
        if (depth > 4) return;
        File[] fs = dir.listFiles();
        if (fs == null) return;
        java.util.Arrays.sort(fs);
        for (File f : fs) {
            if (f.getName().startsWith(".")) continue;
            if (f.isDirectory()) collectFiles(f, out, depth + 1);
            else out.add(f);
        }
    }

    private void copyFile(File src, File dst) throws Exception {
        java.io.FileInputStream in = new java.io.FileInputStream(src);
        java.io.FileOutputStream os = new java.io.FileOutputStream(dst);
        byte[] buf = new byte[8192];
        int r;
        while ((r = in.read(buf)) > 0) os.write(buf, 0, r);
        in.close();
        os.close();
    }

    // ---------------- 打包 ----------------

    private void showPack() {
        final LinearLayout body = Ui.column(this);
        body.addView(Ui.text(this, "打包", 18, Ui.TEXT, true));
        body.addView(Ui.space(this, 0, Ui.dp(this, 12)));

        // ---- 顶部预览卡：图标 + 名称 + 包名 + 版本 ----
        LinearLayout preview = Ui.row(this);
        preview.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
        preview.setBackground(Ui.roundRect(Ui.SURFACE2, 14, Ui.STROKE, this));
        final ImageView iconView = new ImageView(this);
        LinearLayout.LayoutParams ivp = Ui.lp(Ui.dp(this, 54), Ui.dp(this, 54));
        ivp.rightMargin = Ui.dp(this, 14);
        iconView.setLayoutParams(ivp);
        iconView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iconView.setBackground(Ui.roundRect(0xFFFFFFFF, 12, Ui.STROKE, this));
        preview.addView(iconView);
        LinearLayout pvCol = Ui.column(this);
        final TextView pvName = Ui.text(this, p.name, 16, Ui.TEXT, true);
        final TextView pvPkg = Ui.text(this, Store.normalizePackage(p.pkg), 11, Ui.TEXT3, false);
        final TextView pvVer = Ui.text(this, "版本 " + p.versionName + "（" + p.versionCode + "）", 11, Ui.TEXT3, false);
        pvCol.addView(pvName);
        pvCol.addView(pvPkg);
        pvCol.addView(pvVer);
        preview.addView(pvCol, Ui.lp(0, -2, 1));
        body.addView(preview);

        // ---- 应用信息 ----
        body.addView(Ui.space(this, 0, Ui.dp(this, 14)));
        body.addView(Ui.label(this, "应用名称"));
        final android.widget.EditText nameInput = Ui.input(this, "安装后显示的名称");
        nameInput.setText(p.name);
        body.addView(nameInput, Ui.lp(-1, -2));

        body.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        body.addView(Ui.label(this, "包名（可修改）"));
        final android.widget.EditText pkgInput = Ui.input(this, "例如 top.cosine.myapp");
        pkgInput.setText(Store.normalizePackage(p.pkg));
        body.addView(pkgInput, Ui.lp(-1, -2));

        body.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        body.addView(Ui.label(this, "版本"));
        LinearLayout verRow = Ui.row(this);
        final android.widget.EditText verNameInput = Ui.input(this, "版本名");
        verNameInput.setText(p.versionName);
        final android.widget.EditText verCodeInput = Ui.input(this, "版本号");
        verCodeInput.setText(String.valueOf(p.versionCode));
        verCodeInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        LinearLayout.LayoutParams v1lp = Ui.lp(0, -2, 1.4f);
        v1lp.rightMargin = Ui.dp(this, 8);
        verRow.addView(verNameInput, v1lp);
        verRow.addView(verCodeInput, Ui.lp(0, -2, 1f));
        TextView plusOne = Ui.action(this, "+1", Ui.ACCENT);
        plusOne.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int cur = 1;
                try { cur = Integer.parseInt(verCodeInput.getText().toString().trim()); } catch (Exception ignored) {}
                verCodeInput.setText(String.valueOf(cur + 1));
                refreshPackPreview(pvName, pvPkg, pvVer, iconView, nameInput, pkgInput, verNameInput, verCodeInput);
            }
        });
        verRow.addView(plusOne);
        body.addView(verRow);

        // ---- 图标 ----
        body.addView(Ui.space(this, 0, Ui.dp(this, 12)));
        body.addView(Ui.label(this, "图标"));
        LinearLayout iconRow = Ui.row(this);
        iconRow.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        iconRow.setBackground(Ui.roundRect(Ui.SURFACE2, 10, Ui.STROKE, this));
        iconRow.addView(Ui.text(this, "点击更换打包图标", 13, Ui.TEXT2, false), Ui.lp(0, -2, 1));
        iconRow.addView(Ui.text(this, "›", 16, Ui.TEXT3, false));
        body.addView(iconRow);
        iconRow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickImage(REQ_PACK_ICON); }
        });

        // ---- 签名 ----
        body.addView(Ui.space(this, 0, Ui.dp(this, 12)));
        body.addView(Ui.label(this, "签名"));
        final TextView keyValue = Ui.text(this, packKeyName, 13, Ui.TEXT, false);
        LinearLayout keyRow = Ui.row(this);
        keyRow.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        keyRow.setBackground(Ui.roundRect(Ui.SURFACE2, 10, Ui.STROKE, this));
        keyRow.addView(Ui.text(this, "当前签名", 12, Ui.TEXT3, false), Ui.lp(0, -2, 1));
        keyRow.addView(keyValue);
        keyRow.addView(Ui.text(this, "  ›", 16, Ui.TEXT3, false));
        body.addView(keyRow);
        keyRow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                List<String> names = Keys.list(ProjectActivity.this);
                if (!names.contains(Keys.DEFAULT_NAME)) names.add(0, Keys.DEFAULT_NAME);
                final String[] items = new String[names.size() + 1];
                for (int i = 0; i < names.size(); i++) items[i] = names.get(i);
                items[names.size()] = "添加新签名";
                Ui.choice(ProjectActivity.this, "选择签名", items, packKeyName, new Ui.OnPick() {
                    @Override public void onPick(String value) {
                        if ("添加新签名".equals(value)) {
                            showNewKey(new KeyCb() {
                                @Override public void onKey(String name) {
                                    packKeyName = name;
                                    keyValue.setText(name);
                                }
                            });
                        } else {
                            packKeyName = value;
                            keyValue.setText(value);
                        }
                    }
                });
            }
        });

        // ---- 输出方式 ----
        body.addView(Ui.space(this, 0, Ui.dp(this, 12)));
        body.addView(Ui.label(this, "输出方式"));
        final String[] mode = {"APK"};
        LinearLayout modes = Ui.row(this);
        LinearLayout modes2 = Ui.row(this);
        final TextView zipBtn = pill("ZIP 源码包", null);
        final TextView apkBtn = pill("APK 安装包", null);
        final TextView pcBtn = pill("电脑版", null);
        final TextView shBtn = pill("终端脚本", null);
        LinearLayout.LayoutParams mp1 = Ui.lp(0, -2, 1);
        mp1.rightMargin = Ui.dp(this, 8);
        modes.addView(zipBtn, mp1);
        modes.addView(apkBtn, Ui.lp(0, -2, 1));
        LinearLayout.LayoutParams mp2 = Ui.lp(0, -2, 1);
        mp2.rightMargin = Ui.dp(this, 8);
        mp2.topMargin = Ui.dp(this, 8);
        LinearLayout.LayoutParams mp3 = Ui.lp(0, -2, 1);
        mp3.topMargin = Ui.dp(this, 8);
        modes2.addView(pcBtn, mp2);
        modes2.addView(shBtn, mp3);
        body.addView(modes);
        body.addView(modes2);
        final Runnable paint = new Runnable() {
            @Override public void run() {
                TextView[] all = {zipBtn, apkBtn, pcBtn, shBtn};
                String[] keys = {"ZIP", "APK", "PC", "SH"};
                for (int i = 0; i < all.length; i++) {
                    boolean on = keys[i].equals(mode[0]);
                    all[i].setTextColor(on ? 0xFFFFFFFF : Ui.TEXT);
                    all[i].setBackground(on ? Ui.roundRect(Ui.ACCENT, 10, ProjectActivity.this)
                            : Ui.roundRect(Ui.SURFACE2, 10, Ui.STROKE, ProjectActivity.this));
                }
            }
        };
        zipBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { mode[0] = "ZIP"; paint.run(); }
        });
        apkBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { mode[0] = "APK"; paint.run(); }
        });
        pcBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { mode[0] = "PC"; paint.run(); }
        });
        shBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { mode[0] = "SH"; paint.run(); }
        });
        paint.run();

        // ---- 权限管理（只有打 APK 用得上，但一直显示，免得找不到）----
        body.addView(Ui.space(this, 0, Ui.dp(this, 12)));
        body.addView(Ui.label(this, "权限管理"));
        final TextView permRow = Ui.text(this, "", 13, Ui.TEXT, false);
        permRow.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        permRow.setBackground(Ui.roundRect(Ui.SURFACE2, 10, Ui.STROKE, this));
        permRow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showPerms(permRow); }
        });
        body.addView(permRow);
        refreshPermRow(permRow);
        TextView permTip = Ui.text(this, "勾了哪些，打包时就真的写进安装包的清单。代码要用相机就勾相机，不然装上会闪退。",
                11, Ui.TEXT3, false);
        permTip.setPadding(0, Ui.dp(this, 6), 0, 0);
        permTip.setLineSpacing(Ui.dp(this, 2), 1f);
        body.addView(permTip);

        // ---- 老机型兼容 ----
        body.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        final boolean[] legacy = {getSharedPreferences("cosine", MODE_PRIVATE).getBoolean("packLegacy", true)};
        final TextView legacyRow = Ui.text(this, "", 13, Ui.TEXT, false);
        legacyRow.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        legacyRow.setBackground(Ui.roundRect(Ui.SURFACE2, 10, Ui.STROKE, this));
        final Runnable paintLegacy = new Runnable() {
            @Override public void run() {
                legacyRow.setText((legacy[0] ? "☑ " : "☐ ") + "兼容安卓 5/6 老机型（minSdk 21 / targetSdk 28）");
                legacyRow.setTextColor(legacy[0] ? Ui.ACCENT : Ui.TEXT2);
            }
        };
        legacyRow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                legacy[0] = !legacy[0];
                getSharedPreferences("cosine", MODE_PRIVATE).edit()
                        .putBoolean("packLegacy", legacy[0]).apply();
                paintLegacy.run();
            }
        });
        paintLegacy.run();
        body.addView(legacyRow);

        // ---- 预检结果 ----
        body.addView(Ui.space(this, 0, Ui.dp(this, 14)));
        final TextView checkView = Ui.text(this, "", 12, Ui.TEXT2, false);
        checkView.setLineSpacing(Ui.dp(this, 3), 1f);
        checkView.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        checkView.setBackground(Ui.roundRect(Ui.SURFACE2, 10, Ui.STROKE, this));
        body.addView(checkView, Ui.lp(-1, -2));

        // ---- 上次打包记录 ----
        final String last = getSharedPreferences("cosine", MODE_PRIVATE)
                .getString("packLast_" + p.name, "");
        if (!last.isEmpty()) {
            TextView hist = Ui.text(this, "上次打包：" + last, 11, Ui.TEXT3, false);
            hist.setPadding(0, Ui.dp(this, 8), 0, 0);
            body.addView(hist);
        }

        body.addView(Ui.space(this, 0, Ui.dp(this, 16)));
        final TextView packBtn = pill("开始打包", null);
        packBtn.setBackground(Ui.roundRect(Ui.ACCENT, 12, this));
        packBtn.setTextColor(Color.WHITE);
        packBtn.setPadding(Ui.dp(this, 18), Ui.dp(this, 14), Ui.dp(this, 18), Ui.dp(this, 14));
        body.addView(packBtn, Ui.lp(-1, -2));

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(body);
        int h = (int) (getResources().getDisplayMetrics().heightPixels * 0.72f);
        LinearLayout wrap = Ui.column(this);
        wrap.addView(sv, Ui.lp(-1, h));
        final Dialog d = Ui.sheet(this, wrap);

        final Runnable checker = new Runnable() {
            @Override public void run() {
                checkView.setText(runPrecheck(nameInput.getText().toString().trim(),
                        pkgInput.getText().toString().trim(),
                        verNameInput.getText().toString().trim(),
                        verCodeInput.getText().toString().trim(),
                        packIcon, "APK".equals(mode[0])));
                refreshPackPreview(pvName, pvPkg, pvVer, iconView, nameInput, pkgInput, verNameInput, verCodeInput);
            }
        };
        android.text.TextWatcher watch = new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable s) { checker.run(); }
        };
        nameInput.addTextChangedListener(watch);
        pkgInput.addTextChangedListener(watch);
        verNameInput.addTextChangedListener(watch);
        verCodeInput.addTextChangedListener(watch);
        checker.run();

        packBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String appName = nameInput.getText().toString().trim();
                String pkg = Store.normalizePackage(pkgInput.getText().toString().trim());
                String verName = verNameInput.getText().toString().trim();
                int verCode = 1;
                try { verCode = Integer.parseInt(verCodeInput.getText().toString().trim()); } catch (Exception ignored) {}
                boolean isApk = "APK".equals(mode[0]);

                String problems = precheckProblems(appName, pkg, verName, verCode, packIcon, isApk);
                if (!problems.isEmpty()) {
                    toast("预检未通过：" + problems);
                    checker.run();
                    return;
                }
                p.pkg = pkg;
                p.versionName = verName;
                p.versionCode = verCode;
                p.save();
                d.dismiss();
                runPack(mode[0], appName, pkg, verName, verCode, legacy[0],
                        new ArrayList<String>(packPerms));
            }
        });
    }

    private String dirSizeText(File dir) {
        long total = 0;
        java.util.ArrayDeque<File> stack = new java.util.ArrayDeque<>();
        stack.push(dir);
        int guard = 0;
        while (!stack.isEmpty() && guard++ < 5000) {
            File f = stack.pop();
            File[] cs = f.listFiles();
            if (cs == null) continue;
            for (File c : cs) {
                if (c.isDirectory()) {
                    if (c.getName().equals(".trash")) continue;
                    stack.push(c);
                } else {
                    total += c.length();
                }
            }
        }
        if (total > 1024 * 1024) {
            return String.format(java.util.Locale.CHINA, "%.1f MB", total / 1048576.0);
        }
        return (total / 1024) + " KB";
    }

    private void refreshPackPreview(TextView pvName, TextView pvPkg, TextView pvVer, ImageView iconView,
                                    android.widget.EditText nameInput, android.widget.EditText pkgInput,
                                    android.widget.EditText verNameInput, android.widget.EditText verCodeInput) {
        pvName.setText(nameInput.getText().toString().trim().isEmpty() ? p.name : nameInput.getText().toString().trim());
        pvPkg.setText(Store.normalizePackage(pkgInput.getText().toString().trim()));
        pvVer.setText("版本 " + verNameInput.getText().toString().trim() + "（" + verCodeInput.getText().toString().trim() + "）");
        Bitmap bm = packIcon != null && packIcon.exists() ? BitmapFactory.decodeFile(packIcon.getAbsolutePath()) : null;
        if (bm != null) iconView.setImageBitmap(bm);
        else iconView.setImageResource(R.drawable.ic_app_default);
    }

    /** 预检问题清单，空字符串表示全部通过。 */
    private String precheckProblems(String appName, String pkg, String verName, int verCode,
                                    File icon, boolean isApk) {
        StringBuilder sb = new StringBuilder();
        if (p.mainFile() == null || !p.mainFile().exists() || p.mainFile().length() == 0)
            sb.append("缺少入口文件 cosine02.html；");
        if (appName == null || appName.isEmpty()) sb.append("应用名称为空；");
        else if (Store.nameTooLong(appName)) sb.append("应用名过长；");
        if (!Store.validPackage(pkg)) sb.append("包名格式不正确；");
        if (verName == null || verName.isEmpty()) sb.append("版本名为空；");
        else if (verName.getBytes().length > 14) sb.append("版本名过长（最多 14 个字符）；");
        if (verCode <= 0) sb.append("版本号必须是正整数；");
        if (isApk) {
            // 没换图标 = 用系统默认图标，不弹任何提示；只有「换过又被删了」才提示
            if (icon != null && !icon.exists()) {
                sb.append("你换过的图标文件已被删除，点「点击更换打包图标」重新选一张；");
            } else if (icon != null && icon.exists()) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(icon.getAbsolutePath(), o);
                if (o.outWidth > 0 && o.outWidth < 192) sb.append("图标偏小（建议 512 像素以上）；");
            }
        }
        return sb.toString();
    }

    private String runPrecheck(String appName, String pkg, String verName, String verCodeText,
                               File icon, boolean isApk) {
        int verCode = 1;
        try { verCode = Integer.parseInt(verCodeText); } catch (Exception ignored) {}
        String problems = precheckProblems(appName, pkg, verName, verCode, icon, isApk);
        String okLine = "入口文件 ✓   图标 " + (icon == null ? "默认" : "✓") + "   包名 ✓   版本 ✓   签名 " + packKeyName + " ✓";
        if (problems.isEmpty()) return "预检通过\\n" + okLine;
        return "预检发现问题\\n" + problems.replace("；", "\\n");
    }

    private interface KeyCb {
        void onKey(String name);
    }

    private void refreshPermRow(TextView row) {
        int n = packPerms.size();
        row.setText("已勾选 " + n + " 个权限 · 点这里改  ›");
        row.setTextColor(n > 0 ? Ui.ACCENT : Ui.TEXT2);
    }

    /** 权限勾选面板：一列开关，带全选 / 全不选。 */
    private void showPerms(final TextView row) {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "权限管理", 16, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 4)));
        TextView desc = Ui.text(this, "勾了哪些，打包时就真的写进安装包的清单文件里。"
                + "代码里要用相机就勾相机，不勾的话装上一点就闪退。", 11, Ui.TEXT3, false);
        desc.setLineSpacing(Ui.dp(this, 2), 1f);
        box.addView(desc);
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));

        final java.util.List<android.widget.CheckBox> boxes = new java.util.ArrayList<android.widget.CheckBox>();
        LinearLayout list = Ui.column(this);
        for (int i = 0; i < PERM_TABLE.length; i++) {
            final String perm = PERM_TABLE[i][0];
            android.widget.CheckBox cb = new android.widget.CheckBox(this);
            cb.setText(PERM_TABLE[i][1] + "　·　" + PERM_TABLE[i][2]);
            cb.setTextSize(12);
            cb.setTextColor(Ui.TEXT);
            cb.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
            cb.setChecked(packPerms.contains(perm));
            cb.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8));
            boxes.add(cb);
            list.addView(cb);
        }
        ScrollView sv = new ScrollView(this);
        sv.addView(list);
        box.addView(sv, Ui.lp(-1, (int) (getResources().getDisplayMetrics().heightPixels * 0.42f)));

        LinearLayout quick = Ui.row(this);
        TextView all = Ui.action(this, "全选", Ui.ACCENT);
        TextView none = Ui.action(this, "全不选", Ui.TEXT2);
        quick.addView(all, Ui.lp(0, -2, 1));
        quick.addView(none);
        box.addView(quick);
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));

        LinearLayout actions = Ui.row(this);
        TextView cancel = Ui.action(this, "取消", Ui.TEXT2);
        TextView ok = Ui.action(this, "确定", Ui.ACCENT);
        actions.addView(cancel, Ui.lp(0, -2, 1));
        actions.addView(ok);
        box.addView(actions);
        final Dialog d = Ui.sheet(this, box);

        all.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                for (android.widget.CheckBox cb : boxes) cb.setChecked(true);
            }
        });
        none.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                for (android.widget.CheckBox cb : boxes) cb.setChecked(false);
            }
        });
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                packPerms.clear();
                for (int i = 0; i < boxes.size(); i++) {
                    if (boxes.get(i).isChecked()) packPerms.add(PERM_TABLE[i][0]);
                }
                refreshPermRow(row);
                d.dismiss();
            }
        });
    }

    private void showNewKey(final KeyCb cb) {
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "添加签名", 16, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        TextView desc = Ui.text(this, "将生成 2048 位 RSA 密钥并保存到 Cosine/keys 目录，可重复使用。", 12, Ui.TEXT2, false);
        desc.setLineSpacing(Ui.dp(this, 3), 1f);
        box.addView(desc);
        box.addView(Ui.space(this, 0, Ui.dp(this, 14)));
        final android.widget.EditText input = Ui.input(this, "签名名称");
        input.setText("my-key-" + (Keys.list(this).size() + 1));
        box.addView(input, Ui.lp(-1, -2));
        box.addView(Ui.space(this, 0, Ui.dp(this, 18)));
        LinearLayout actions = Ui.row(this);
        TextView cancel = Ui.action(this, "取消", Ui.TEXT2);
        TextView ok = Ui.action(this, "生成", Ui.ACCENT);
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
                    toast("请输入签名名称");
                    return;
                }
                try {
                    Keys.create(ProjectActivity.this, name);
                    d.dismiss();
                    toast("签名已创建并保存");
                    cb.onKey(name);
                } catch (Exception e) {
                    toast("创建失败：" + e.getMessage());
                }
            }
        });
    }

    private void runPack(final String mode, final String appName, final String pkg,
                        final String versionName, final int versionCode,
                        final boolean legacy, final List<String> perms) {
        final boolean isApk = "APK".equals(mode);
        final ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        final TextView message = Ui.text(this, "准备打包", 12, Ui.TEXT3, false);
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "正在打包", 16, Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 14)));
        box.addView(bar, Ui.lp(-1, Ui.dp(this, 6)));
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        box.addView(message);
        box.addView(Ui.space(this, 0, Ui.dp(this, 12)));
        box.addView(Ui.text(this, "打包过程中请不要退出应用", 11, Ui.TEXT3, false));
        final Dialog d = Ui.sheet(this, box);
        d.setCancelable(false);

        final String keyName = packKeyName;
        final File iconSnapshot = packIcon;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    File keyFile;
                    if (Keys.DEFAULT_NAME.equals(keyName)) {
                        keyFile = Keys.defaultKey(ProjectActivity.this);
                        if (keyFile == null) throw new Exception("无法创建默认签名，请检查存储权限");
                    } else {
                        keyFile = new File(Keys.dir(ProjectActivity.this), keyName + ".p12");
                        if (!keyFile.exists()) keyFile = Keys.defaultKey(ProjectActivity.this);
                    }
                    final File output;
                    if ("APK".equals(mode)) {
                        output = Pack.apk(ProjectActivity.this, p, appName, iconSnapshot, keyFile,
                                versionName, versionCode, perms, legacy, progress(bar, message));
                    } else if ("PC".equals(mode)) {
                        output = Pack.desktop(ProjectActivity.this, p, appName, progress(bar, message));
                    } else if ("SH".equals(mode)) {
                        output = Pack.script(ProjectActivity.this, p, appName, progress(bar, message));
                    } else {
                        output = Pack.zip(ProjectActivity.this, p, appName, progress(bar, message));
                    }
                    // 打包前本地体检 + 十星评分（工程与源码分别过一遍），结果记进记录本
                    Scan.Result scan = Scan.scoreProject(p.dir);
                    Scan.Result srcScan = Scan.scoreSource(new File(p.dir, "src"));
                    String scoreText = scan.toJournalText();
                    if (srcScan.total > 0) scoreText += "\n源码：" + srcScan.starsLine();
                    Journal.log(ProjectActivity.this, Journal.ACT_PACK, appName, output.getAbsolutePath(),
                            "打包成 " + mode + "：" + output.getName(), null);
                    Journal.log(ProjectActivity.this, Journal.ACT_SCORE, p.name, p.dir.getAbsolutePath(),
                            "打包前体检（工程 + 源码）", scoreText);
                    final String scoreFinal = scoreText;
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            d.dismiss();
                            showPackResult(output, mode, scoreFinal);
                        }
                    });
                } catch (final Throwable e) {
                    final String trace = packTrace(e);
                    // 落一份到 Cosine/log/pack-error.txt，方便回头照日志定位
                    try {
                        File logDir = new File(Store.root(), "log");
                        Store.ensure(logDir);
                        Store.writeText(new File(logDir, "pack-error.txt"), trace);
                    } catch (Throwable ignored) { }
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            d.dismiss();
                            showPackError(e, trace);
                        }
                    });
                }
            }
        }).start();
    }

    private String packTrace(Throwable e) {
        java.io.StringWriter sw = new java.io.StringWriter();
        java.io.PrintWriter pw = new java.io.PrintWriter(sw);
        pw.println("时间：" + new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.CHINA)
                .format(new java.util.Date()));
        pw.println("系统：" + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        pw.println("版本：" + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")");
        pw.println();
        e.printStackTrace(pw);
        pw.flush();
        return sw.toString();
    }

    private void showPackError(Throwable e, String trace) {
        String shortMsg = e.getMessage();
        if (shortMsg == null || shortMsg.isEmpty()) shortMsg = e.getClass().getSimpleName();
        if (e instanceof OutOfMemoryError) {
            shortMsg = "内存不够（OutOfMemoryError）：关掉别的应用再试，或先改打 ZIP 包";
        }

        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, "打包失败", 17, Ui.DANGER, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        TextView msg = Ui.text(this, shortMsg, 13, Ui.TEXT2, false);
        msg.setLineSpacing(Ui.dp(this, 3), 1f);
        box.addView(msg);
        box.addView(Ui.space(this, 0, Ui.dp(this, 10)));

        ScrollView sv = new ScrollView(this);
        TextView body = Ui.text(this, trace, 10, Ui.TEXT3, false);
        body.setTextIsSelectable(true);
        sv.addView(body);
        box.addView(sv, Ui.lp(-1, Ui.dp(this, 180)));

        LinearLayout actions = Ui.row(this);
        TextView close = Ui.action(this, "关闭", Ui.TEXT2);
        TextView copy = Ui.action(this, "复制错误", Ui.ACCENT);
        actions.addView(close, Ui.lp(0, -2, 1));
        actions.addView(copy);
        box.addView(Ui.space(this, 0, Ui.dp(this, 12)));
        box.addView(actions);

        final Dialog d = Ui.sheet(this, box);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        copy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("pack-error", trace));
                toast("错误信息已复制");
            }
        });
        d.show();
    }

    private Pack.Progress progress(final ProgressBar bar, final TextView message) {
        return new Pack.Progress() {
            @Override public void onProgress(final int percent, final String msg) {
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        bar.setProgress(percent);
                        message.setText(msg);
                    }
                });
            }
        };
    }

    private void showPackResult(final File out, String mode, String scoreText) {
        final boolean isApk = "APK".equals(mode);
        final boolean isDir = out.isDirectory();
        String chk = isApk ? Pack.selfCheck(this, out) : "";
        boolean bad = chk.contains("失败") || chk.contains("解析不了");
        LinearLayout box = Ui.column(this);
        box.addView(Ui.text(this, bad ? "打包有问题" : "打包完成", 17,
                bad ? Ui.DANGER : Ui.TEXT, true));
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        TextView path = Ui.text(this, out.getAbsolutePath(), 11, Ui.TEXT3, false);
        path.setLineSpacing(Ui.dp(this, 3), 1f);
        box.addView(path);
        if (isApk) {
            TextView check = Ui.text(this, chk, 11,
                    bad ? Ui.DANGER : 0xFF18A058, false);
            LinearLayout.LayoutParams clp = Ui.lp(-1, -2);
            clp.topMargin = Ui.dp(this, 10);
            box.addView(check, clp);
        } else {
            String tip;
            if (isDir) {
                tip = "电脑版文件夹：拷到电脑上，双击「启动.bat」直接开；"
                        + "双击「安装.cmd」会装到电脑并生成桌面快捷方式。";
            } else if (out.getName().endsWith(".sh")) {
                tip = "终端脚本：点「在终端打开」，它会进到工程目录并列出文件。";
            } else {
                tip = "源码包：解压就是整个工程。";
            }
            TextView t = Ui.text(this, tip, 11, Ui.TEXT2, false);
            t.setLineSpacing(Ui.dp(this, 4), 1f);
            LinearLayout.LayoutParams tlp = Ui.lp(-1, -2);
            tlp.topMargin = Ui.dp(this, 10);
            box.addView(t, tlp);
        }
        box.addView(Ui.space(this, 0, Ui.dp(this, 16)));
        if (scoreText != null && !scoreText.isEmpty()) {
            TextView score = Ui.text(this, scoreText, 11, Ui.TEXT2, false);
            score.setBackground(Ui.roundRect(Ui.SURFACE2, 12, Ui.STROKE, this));
            score.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
            score.setLineSpacing(Ui.dp(this, 3), 1f);
            LinearLayout.LayoutParams slp = Ui.lp(-1, -2);
            slp.bottomMargin = Ui.dp(this, 10);
            box.addView(score, slp);
        }

        LinearLayout r1 = Ui.row(this);
        r1.addView(pill("打开文件夹", new View.OnClickListener() {
            @Override public void onClick(View v) {
                openFileManager(out);
            }
        }), pillParams(true));
        if (isApk) {
            r1.addView(pill("立即安装", new View.OnClickListener() {
                @Override public void onClick(View v) {
                    install(out);
                }
            }), pillParams(false));
        } else if (out.getName().endsWith(".sh") && !Variant.isStore()) {
            r1.addView(pill("在终端打开", new View.OnClickListener() {
                @Override public void onClick(View v) {
                    TerminalActivity.open(ProjectActivity.this, out.getAbsolutePath());
                }
            }), pillParams(false));
        } else {
            r1.addView(pill("分享", new View.OnClickListener() {
                @Override public void onClick(View v) {
                    share(out);
                }
            }), pillParams(false));
        }
        box.addView(r1);
        box.addView(Ui.space(this, 0, Ui.dp(this, 8)));

        LinearLayout r2 = Ui.row(this);
        r2.addView(pill("复制路径", new View.OnClickListener() {
            @Override public void onClick(View v) {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("cosine", out.getAbsolutePath()));
                toast("路径已复制");
            }
        }), pillParams(true));
        r2.addView(pill("删除文件", new View.OnClickListener() {
            @Override public void onClick(View v) {
                confirmDeleteOutput(out);
            }
        }), pillParams(false));
        box.addView(r2);

        Ui.sheet(this, box);
        if (isApk) toast("安装包已生成");
    }

    /** 删掉这次生成的东西（文件夹整个删、文件直接删），删前问一句。 */
    private void confirmDeleteOutput(final File out) {
        new android.app.AlertDialog.Builder(this)
                .setTitle("删掉这个？")
                .setMessage(out.isDirectory()
                        ? "会把整个「" + out.getName() + "」文件夹删掉，删了要重新打包。"
                        : "会删掉「" + out.getName() + "」，删了要重新打包。")
                .setPositiveButton("删掉", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        boolean ok;
                        if (out.isDirectory()) { Store.deleteRec(out); ok = !out.exists(); }
                        else ok = out.delete();
                        toast(ok ? "已删除" : "删不掉，可能被别的应用占着");
                    }
                })
                .setNegativeButton("不删", null)
                .show();
    }

    private void openFileManager(File out) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(Uri.parse("content://com.android.externalstorage.documents/document/primary%3ACosine%2Foutput"),
                    "vnd.android.document/directory");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            try {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("*/*");
                startActivity(i);
            } catch (Exception e2) {
                toast("未找到文件管理器");
            }
        }
    }

    private void share(File out) {
        try {
            Uri uri = FileProviderX.uriFor(out);
            String mime = mimeOf(out);
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType(mime);
            i.putExtra(Intent.EXTRA_STREAM, uri);
            i.putExtra(Intent.EXTRA_SUBJECT, out.getName());
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(i, "分享 " + out.getName());
            if (i.resolveActivity(getPackageManager()) == null) {
                toast("这台手机没有可用的分享应用，可以先用「保存到手机」");
                return;
            }
            startActivity(chooser);
        } catch (Exception e) {
            toast("分享失败：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
    }

    private String mimeOf(File f) {
        String n = f.getName().toLowerCase(java.util.Locale.ROOT);
        if (n.endsWith(".apk")) return "application/vnd.android.package-archive";
        if (n.endsWith(".zip")) return "application/zip";
        if (n.endsWith(".cosine")) return "application/octet-stream";
        if (n.endsWith(".png")) return "image/png";
        return "application/octet-stream";
    }

    private static final int REQ_SAVE_COPY = 1004;
    private File pendingSaveFile;

    /** 用系统文件选择器另存一份到手机任意目录（下载目录等），不依赖分享。 */
    private void saveCopy(File out) {
        try {
            pendingSaveFile = out;
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType(mimeOf(out));
            i.putExtra(Intent.EXTRA_TITLE, out.getName());
            startActivityForResult(i, REQ_SAVE_COPY);
        } catch (Exception e) {
            toast("无法打开保存对话框");
        }
    }

    private void install(File out) {
        if (!out.getName().endsWith(".apk")) {
            toast("ZIP 包无法直接安装");
            return;
        }
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            toast("请先允许安装未知应用");
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
                i.setData(Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Exception ignored) {
            }
            return;
        }
        try {
            Uri uri = FileProviderX.uriFor(out);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            toast("无法启动安装");
        }
    }

    // ---------------- 生命周期 ----------------

    @Override
    public void onBackPressed() {
        if (drawer.getVisibility() == View.VISIBLE) {
            closeDrawer();
            return;
        }
        if (editorMode) {
            saveEditor();
            showMenu();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onPause() {
        super.onPause();
        saveEditor();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
