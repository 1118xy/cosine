package top.cosine.editor;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 首次启动的隐私政策与年龄确认。未同意前不申请任何权限。 */
public class Privacy {

    public static final String VERSION = "2026-12-29";

    private static final String KEY_AGREE = "privacy_agreed";
    private static final String KEY_ADULT = "privacy_adult";

    private static final String BODY =
            "【一、我们收集什么】\n"
            + "cosine 不需要注册，不需要手机号、微信号、邮箱。我们不收集你的姓名、身份证号、位置、通讯录、相册、通话记录、设备标识码。你在应用里写的代码、建的工程，只保存在这台手机本地，不会上传到任何服务器。\n\n"
            + "【二、本机保存哪些数据】\n"
            + "1. 工程文件：保存在应用私有目录或你指定的存储位置；\n"
            + "2. 打包产生的临时文件：打包完成后自动清理；\n"
            + "3. 回收站：删除的工程会先进入回收站，由你决定恢复或彻底删除；\n"
            + "4. 界面设置：字号缩放、主题、上次打开的工程等。\n\n"
            + "【三、申请哪些权限，为什么】\n"
            + "1. 存储权限：读写你的工程文件、把打包结果写入存储；\n"
            + "2. 安装应用权限：把你打包出来的应用安装到手机上，仅在你点击“安装”时使用；\n"
            + "3. 通知权限：版本更新与打包完成的提示。\n"
            + "以上权限都可以在系统设置里随时关闭，关闭后对应功能不可用，其他功能不受影响。\n\n"
            + "【四、联网说明】\n"
            + "编辑、预览、打包、音乐播放全部在本机完成，不需要联网。只有当你自己填写了远程更新地址时，应用才会访问该地址以获取你设置的更新说明。\n\n"
            + "【五、你导出的应用】\n"
            + "你用 cosine 打包出来的应用是独立的软件，它是否收集数据取决于你写的代码，不受本政策约束。\n\n"
            + "【六、未成年人保护】\n"
            + "未满 18 周岁的用户，应当在监护人陪同下阅读本政策，并由监护人同意后使用。我们不面向未成年人推送任何广告或付费内容，也不会收集未成年人的个人信息。\n\n"
            + "【七、如何删除你的数据】\n"
            + "在应用内删除工程即可清除对应文件；卸载 cosine 会清除应用私有目录下的全部数据。卸载前建议先导出你需要的工程。\n\n"
            + "【八、隐私空间】\n"
            + "你可以在应用里建一个隐私空间，设置密码和密保问题。密码和答案只以加盐哈希的形式存在这台手机本地，不上传、我们也不知道你设了什么。密码忘了、密保也答错时，这个空间里的东西就打不开了，这是设计的代价，请务必记牢。\n\n"
            + "【九、外接存储与安装包】\n"
            + "1. 你可以把工程放在 SD 卡、U 盘或外接设备上。应用只会读写你选中的那个目录，拔出设备后再插回来会重新绑定；\n"
            + "2. 修改位置时不会自动删除原位置的文件，复制还是移动由你选择；\n"
            + "3. 安装 APK 需要系统「安装未知应用」授权，最终确认由系统安装器完成，我们不会绕过它。\n\n"
            + "【十、浏览器与下载】\n"
            + "1. 浏览器用系统 WebView，不打包第三方内核，不上传你的浏览记录；书签、历史、下载记录都存在本地，可随时清空；\n"
            + "2. 下载文件保存在应用自己的目录，卸载时一起删除；\n"
            + "3. OTAV 防护日志存在本地 Cosine/otav/otav.log，超过 256KB 自动裁剪，不上传。\n\n"
            + "【十一、政策更新】\n"
            + "政策内容如有变化，会在新版本首次启动时重新向你展示并征求同意。\n\n"
            + "【十二、投屏】\n"
            + "投屏是你主动开启的系统录屏：开启时系统会弹出「开始录制」确认，画面只在同一个 Wi-Fi 里发给你自己的电视或电脑浏览器，不上传任何外部服务器，点停止或关掉应用就断开。\n\n"
            + "【十三、安全中心与 AI 离线包】\n"
            + "1. 安全中心里的问题是编辑器自己记录的报错摘要，只存在本机 Cosine/log 与 Cosine/ai 两个目录，不上传；\n"
            + "2. AI 离线包会在联网时从官方地址下载到本机 Cosine/ai/，下不到就用安装包内置的一份，全程不读取你的工程内容；\n"
            + "3. 安全中心不会自动上传你的日志，也不会把你的问题发到任何服务器。\n\n"
            + "【十四、团队中心与 GitHub】\n"
            + "1. 团队中心要用你自己的 GitHub token 才能连仓库，token 只写在本机设置里，不上传到我们这边；\n"
            + "2. 连接后读取的仓库信息、成员、提交记录只显示在本地页面；\n"
            + "3. 你随时可以在团队中心点「断开」，本机保存的 token 会被删掉；\n"
            + "4. 上传工程到仓库是你主动点的操作，内容由你自己决定。\n\n"
            + "【十五、多样式与系统文件】\n"
            + "1. 六种屏幕形态只是界面样式，不修改系统、不写系统分区；\n"
            + "2. 切换模式时下载的系统文件只是布局与驱动样式包，存在 Cosine/style/，可随时删除；\n"
            + "3. 型号、系统版本、屏幕、电池这些参数是你自己填的展示信息，不读取真实硬件标识。\n\n"
            + "【十六、本地文件树（132 个文件夹）】\n"
            + "1. 第一次进编辑器时，应用会在你选的存储位置下面铺一套自己的目录 CosineFiles：132 个文件夹、1500 多个文件，每个文件夹 12 个文件（说明、示例页、配置、样式、脚本、数据、许可、清单，以及 2 个隐藏的 .sys 神秘系统文件），另有一个 _高级区 放 24 个 .sys 与密钥环示例；\n"
            + "2. 这些是真实文件，不是界面装饰：文件管理器里能看到、能改、能删；你在应用内删掉某个文件夹，里面的文件一起没；\n"
            + "3. 卸载应用会清除应用私有目录里的那一份；如果文件树在公共存储（内部存储/Cosine/CosineFiles），卸载时不一定跟着删，请自己确认；\n"
            + "4. 这些文件里不含任何个人信息，只有示例文本与占位参数。\n\n"
            + "【十七、使用记录（按了什么、用了多久）】\n"
            + "1. 为了让「备份与管理」能说清你用过什么，应用会记录：打开的时间、点了哪个功能、所在界面、当时的版本与机型、累计使用时长；\n"
            + "2. 记录写在 Cosine/使用记录/usage.jsonl（一行一条）与设置里，只在这台手机上，不联网、不上传、不卖给任何人；\n"
            + "3. 你在「备份与管理 → 看完整记录」能看到全部内容，也能一键清空；\n"
            + "4. 记录里不含你的工程内容、不含输入的文字、不含截图。\n\n"
            + "【十八、安装包（Cosine）与保存到手机】\n"
            + "1. 安装包不收集任何数据，它只做下载、读自带文档、把文件写到手机；\n"
            + "2. 「保存到手机」会把文档与链接清单写进 内部存储/Download/Cosine资料库，并另写一份到 Android/data/top.cosine.setup/files/Cosine资料库；这两处都是你自己的存储，我们读不到；\n"
            + "3. 下载走系统下载器，未完成的文件存在应用私有目录，卸载即清；\n"
            + "4. 隐私空间密码只在本机做 SHA-256 哈希，明文不落地，忘记只能清数据。\n\n"
            + "【十九、写在最后】\n"
            + "科技不是高高在上的，要靠努力。\n\n"
            + "生效日期：" + VERSION + "\n"
            + "适用版本：cosine 1.51.0 及以后";

    public static boolean agreed(Context c) {
        try {
            String v = c.getSharedPreferences("cosine", Context.MODE_PRIVATE)
                    .getString(KEY_AGREE, "");
            // 协议改过版本就得重新同意一次，老版本存的是 "true"
            return VERSION.equals(v);
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isAdult(Context c) {
        return c.getSharedPreferences("cosine", Context.MODE_PRIVATE).getBoolean(KEY_ADULT, false);
    }

    public static void reset(Context c) {
        c.getSharedPreferences("cosine", Context.MODE_PRIVATE).edit()
                .remove(KEY_AGREE).apply();
    }

    /** 只在未同意时弹出。同意后执行 next。 */
    public static void showIfNeeded(final Activity a, final Runnable next) {
        if (agreed(a)) {
            if (next != null) next.run();
            return;
        }
        try {
            show(a, next);
        } catch (Throwable t) {
            // 弹窗起不来也不能把人卡在白屏，直接放行
            if (next != null) next.run();
        }
    }

    public static void show(final Activity a, final Runnable next) {
        final Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setCancelable(false);

        LinearLayout box = Ui.column(a);
        box.setPadding(Ui.dp(a, 18), Ui.dp(a, 18), Ui.dp(a, 18), Ui.dp(a, 14));
        box.setBackground(Ui.roundRect(Ui.SURFACE, 18, Ui.STROKE, a));

        box.addView(Ui.text(a, "隐私政策与用户须知", 18, Ui.TEXT, true));
        box.addView(Ui.space(a, 0, Ui.dp(a, 4)));
        box.addView(Ui.text(a, "使用 cosine 前，请先阅读下面的内容。", 12, Ui.TEXT3, false));
        box.addView(Ui.space(a, 0, Ui.dp(a, 4)));
        box.addView(Ui.text(a, "往下滑到最底部，有一句话可以听。", 11, 0xFF7A2BE2, false));
        final TextView laws = Ui.text(a, "📖 想先看「210 条安全法规」？点这里（不点同意也能看）", 12, 0xFF2B78C2, false);
        laws.setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 8));
        laws.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { LawsActivity.open(a, "laws"); }
        });
        box.addView(laws);

        box.addView(Ui.space(a, 0, Ui.dp(a, 12)));

        final TextView body = Ui.text(a, BODY, 12, Ui.TEXT2, false);
        body.setLineSpacing(Ui.dp(a, 4), 1f);
        final android.media.MediaPlayer[] mp = new android.media.MediaPlayer[1];
        LinearLayout inner = Ui.column(a);
        inner.addView(body);
        inner.addView(sloganFooter(a, mp));
        ScrollView sc = new ScrollView(a);
        sc.setBackground(Ui.roundRect(Ui.SURFACE2, 12, a));
        sc.setPadding(Ui.dp(a, 12), Ui.dp(a, 10), Ui.dp(a, 12), Ui.dp(a, 10));
        sc.addView(inner);
        LinearLayout.LayoutParams scLp = Ui.lp(-1, Ui.dp(a, 300));
        box.addView(sc, scLp);
        box.addView(Ui.space(a, 0, Ui.dp(a, 12)));

        box.addView(Ui.label(a, "你的年龄"));
        box.addView(Ui.space(a, 0, Ui.dp(a, 6)));

        final TextView adult = Ui.text(a, "我已满 18 周岁", 13, Ui.TEXT2, false);
        final TextView minor = Ui.text(a, "我未满 18 周岁", 13, Ui.TEXT2, false);
        final TextView[] chips = {adult, minor};
        for (TextView chip : chips) {
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(Ui.dp(a, 8), Ui.dp(a, 11), Ui.dp(a, 8), Ui.dp(a, 11));
        }
        LinearLayout chipRow = Ui.row(a);
        chipRow.addView(adult, Ui.lp(0, -2, 1));
        chipRow.addView(Ui.space(a, Ui.dp(a, 8), 0));
        chipRow.addView(minor, Ui.lp(0, -2, 1));
        box.addView(chipRow);

        box.addView(Ui.space(a, 0, Ui.dp(a, 8)));
        final TextView hint = Ui.text(a, "请选择后继续。未满 18 周岁需由监护人阅读并同意。",
                11, Ui.TEXT3, false);
        box.addView(hint);

        box.addView(Ui.space(a, 0, Ui.dp(a, 12)));

        final int[] pick = {0}; // 0 未选 1 成年 2 未成年

        final Button deny = Ui.button(a, "不同意并退出", false);
        final Button allow = Ui.button(a, "同意并继续", true);

        adult.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                pick[0] = 1;
                paint(a, chips, adult);
                hint.setText("你已确认年满 18 周岁，可以自行决定是否同意。");
                hint.setTextColor(Ui.TEXT3);
            }
        });
        minor.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                pick[0] = 2;
                paint(a, chips, minor);
                hint.setText("请把手机交给监护人，由监护人阅读上面的政策并点击下方同意按钮。");
                hint.setTextColor(0xFFB5621E);
                allow.setText("监护人同意并继续");
            }
        });

        allow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (pick[0] == 0) {
                    hint.setText("请先选择你是否满 18 周岁。");
                    hint.setTextColor(Ui.DANGER);
                    return;
                }
                a.getSharedPreferences("cosine", Context.MODE_PRIVATE).edit()
                        .putString(KEY_AGREE, VERSION)
                        .putBoolean(KEY_ADULT, pick[0] == 1)
                        .apply();
                d.dismiss();
                if (next != null) next.run();
            }
        });

        deny.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                a.finishAffinity();
            }
        });

        LinearLayout btnRow = Ui.row(a);
        btnRow.addView(deny, Ui.lp(0, -2, 1));
        btnRow.addView(Ui.space(a, Ui.dp(a, 10), 0));
        btnRow.addView(allow, Ui.lp(0, -2, 1));
        box.addView(btnRow);

        d.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override public void onDismiss(android.content.DialogInterface di) { stopAudio(mp[0]); }
        });
        d.setContentView(box);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            w.setDimAmount(0.7f);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            w.setAttributes(lp);
            w.setGravity(Gravity.CENTER);
            View decor = w.getDecorView();
            decor.setPadding(Ui.dp(a, 12), 0, Ui.dp(a, 12), 0);
        }
        d.show();
        if (w != null) w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    /** 只读查看（设置/开发者面板里再次打开）。 */
    public static void showInfo(final Activity a) {
        LinearLayout box = Ui.column(a);
        box.addView(Ui.text(a, "隐私政策", 17, Ui.TEXT, true));
        box.addView(Ui.space(a, 0, Ui.dp(a, 4)));
        box.addView(Ui.text(a, isAdult(a) ? "已确认：已满 18 周岁" : "已确认：未满 18 周岁（监护人同意）",
                12, Ui.TEXT3, false));
        box.addView(Ui.space(a, 0, Ui.dp(a, 12)));
        final TextView body = Ui.text(a, BODY, 12, Ui.TEXT2, false);
        body.setLineSpacing(Ui.dp(a, 4), 1f);
        final android.media.MediaPlayer[] mp = new android.media.MediaPlayer[1];
        LinearLayout inner = Ui.column(a);
        inner.addView(body);
        inner.addView(sloganFooter(a, mp));
        ScrollView sc = new ScrollView(a);
        sc.setBackground(Ui.roundRect(Ui.SURFACE2, 12, a));
        sc.setPadding(Ui.dp(a, 12), Ui.dp(a, 10), Ui.dp(a, 12), Ui.dp(a, 10));
        sc.addView(inner);
        box.addView(sc, Ui.lp(-1, Ui.dp(a, 340)));
        box.addView(Ui.space(a, 0, Ui.dp(a, 12)));
        Button close = Ui.button(a, "关闭", false);
        box.addView(close, Ui.lp(-1, -2));
        final Dialog d = Ui.sheet(a, box);
        d.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override public void onDismiss(android.content.DialogInterface di) { stopAudio(mp[0]); }
        });
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
    }

    /** 政策最底下的那句话：标语 + 播放按钮 + 投屏入口，滑到底才看得到。 */
    private static LinearLayout sloganFooter(final Activity a, final android.media.MediaPlayer[] holder) {
        LinearLayout box = Ui.column(a);
        Ui.divider(box, a);
        box.addView(Ui.space(a, 0, Ui.dp(a, 10)));
        box.addView(Ui.text(a, "“科技不是高高在上的，要靠努力。”", 14, 0xFF7A2BE2, true));
        box.addView(Ui.space(a, 0, Ui.dp(a, 4)));
        box.addView(Ui.text(a, "你已经滑到最底部了。想听这句话，点下面的播放。", 11, Ui.TEXT3, false));
        box.addView(Ui.space(a, 0, Ui.dp(a, 8)));
        final Button play = Ui.button(a, "▶ 播放这句话", false);
        play.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    if (holder[0] != null) { holder[0].release(); holder[0] = null; }
                    holder[0] = android.media.MediaPlayer.create(a, R.raw.slogan);
                    holder[0].setOnCompletionListener(new android.media.MediaPlayer.OnCompletionListener() {
                        @Override public void onCompletion(android.media.MediaPlayer mp) { play.setText("▶ 再听一遍"); }
                    });
                    holder[0].start();
                    play.setText("▶ 正在播放…");
                } catch (Throwable t) {
                    play.setText("这台手机播不了这段声音");
                }
            }
        });
        box.addView(play, Ui.lp(-1, -2));
        box.addView(Ui.space(a, 0, Ui.dp(a, 6)));
        final Button cast = Ui.button(a, "投屏到电视 / 电脑", false);
        cast.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try { a.startActivity(new android.content.Intent(a, CastActivity.class)); }
                catch (Throwable t) { }
            }
        });
        box.addView(cast, Ui.lp(-1, -2));
        box.addView(Ui.text(a, "投的是整个手机的实时画面，不只是这个页面。", 10, Ui.TEXT3, false));
        return box;
    }

    private static void stopAudio(android.media.MediaPlayer mp) {
        try { if (mp != null) { mp.stop(); mp.release(); } } catch (Throwable ignored) { }
    }

    private static void paint(Activity a, TextView[] chips, TextView on) {
        for (TextView chip : chips) {
            boolean sel = chip == on;
            chip.setTextColor(sel ? 0xFFFFFFFF : Ui.TEXT2);
            chip.setBackground(Ui.roundRect(sel ? Ui.ACCENT : Ui.SURFACE2, 12,
                    sel ? Ui.ACCENT : Ui.STROKE, a));
        }
    }
}
