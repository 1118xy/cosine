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

    public static final String VERSION = "2027-01-02";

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
            + "【十九、服务器（手机变网站）】\n"
            + "1. 服务器是你自己在这台手机上开的一个局域网网页服务，只在你点「启动」之后才存在，关掉就停；\n"
            + "2. 访问者的 IP、设备型号、访问时间、传了多少流量，只记录在这台手机的内存里，最多留几十条，关掉服务器就清了，不上传、不发给我们；\n"
            + "3. 别人打开你服务器上那一页看到的内容，完全由你自己决定（默认那一页就是一句话加说明），我们不往里塞任何东西；\n"
            + "4. 你自己设的访问密码以原样文字存在本机设置里（不加云同步），忘了就重设，我们拿不到；\n"
            + "5. 服务器不会自己连外网，也不会把你的地址上报给任何目录服务。\n\n"
            + "【二十、服务器机房与代理】\n"
            + "1. 机房是在这台手机上同时开多个端口，每个端口都是真实的监听，台数由你选，关掉就全部关闭；\n"
            + "2. 你放进机房的 APK、图片、文档，会先复制一份到应用自己的目录（/data/data/top.cosine.toolbox/files/room），删掉条目或卸载应用就一起清掉；\n"
            + "3. 「代理 / 转网址」是你让它替你去抓一个网页：请求从这台手机发出，抓回来的内容回给访问者，我们不在中间保存，也不建任何账号；\n"
            + "4. 代理不会绕过任何网站的访问限制，也不会替你翻墙：对方不让访问，你这里就打不开，这是常态；\n"
            + "5. 你让别人通过代理看什么，责任在你：不要转发违法内容，不要把别人的私密页面挂出来。\n\n"
            + "【二十一、权限与联网，逐条说清】\n"
            + "1. 网络：开服务器、机房、代理、在线更新、AI 离线包下载要用；\n"
            + "2. 存储 / 所有文件访问：读你自己的工程、把文件拷进机房、导出压缩包与文档；\n"
            + "3. 相机：只有你打开热成像仪时才用，画面只在本机处理，不录像、不上传；\n"
            + "4. 麦克风：只有你按住语音输入或者开灵动岛听歌可视化时才用；\n"
            + "5. 通知：打包完成、下载完成、灵动岛常驻提示；\n"
            + "6. 安装未知应用：把你打包出来的 APK 交给系统安装器，最终确认永远由系统弹窗你亲手点；\n"
            + "7. 以上任何一项都可以在系统设置里关掉，关掉只影响对应功能，其他照常。\n\n"
            + "【二十二、本版（1.61.3）改了什么】\n"
            + "1. 修：服务器页面横屏时下半部分被切掉、安全页看不到密码输入框、启动失败不说原因；\n"
            + "2. 修：功能大全里点一项会退回桌面、要重复点；灵动岛关不掉、杀了后台还挂着；\n"
            + "3. 新：服务器机房 1.1 —— 一次开几十到几百个真端口，能放 APK/图片/文档、能转网址、能在应用内打开网址；\n"
            + "4. 新：隐私政策与隐私安全改成整页可滑，横屏竖屏都能点到底部的按钮；\n"
            + "5. 政策内容本身也改了：补上服务器、机房、代理这三块怎么处理数据；\n"
            + "6. 版本变化时这份政策要重新看一遍、重新点同意，不点就进不去编辑器。\n\n"
            + "【二十三、关于未成年人】\n"
            + "未满 18 周岁请让监护人一起看。开服务器、机房这类会让别的设备连进来的功能，建议只在家里 WiFi 用，不要放在学校或外面公共网络上。\n\n"
            + "【二十四、写在最后】\n"
            + "科技不是高高在上的，要靠努力。\n\n"
            + "生效日期：" + VERSION + "\n"
            + "适用版本：cosine 增强 1.51.0 及以后（本份对应 1.61.3）";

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

    /** 隐私安全：怎么保护自己。和隐私政策一起看，两篇都在这一个页面里。 */
    private static final String BODY_SAFE =
            "【一、这份是干什么的】\n"
            + "上一页讲我们怎么处理你的数据；这一页讲你自己怎么不被坑。cosine 里有一堆“会把别人放进来”的功能（服务器、机房、代理、投屏），用之前先花两分钟看完。\n\n"
            + "【二、开服务器之前】\n"
            + "1. 只在家里 WiFi 或者自己的热点上开，学校、商场、酒店这种公共 WiFi 不要开；\n"
            + "2. 开了就设密码（安全 → 密码保护），哪怕只是给同桌看，也别裸着；\n"
            + "3. 不要把地址发到群里、发到网上。地址就是门牌号，谁拿到谁能进；\n"
            + "4. 用完了点“关闭服务器”，别一直挂着过夜。\n\n"
            + "【三、开服务器机房之前】\n"
            + "1. 台数别一上来就 300，老手机扛不住，32～64 够用；\n"
            + "2. 只放你自己的东西：自己的 APK、自己的作业、自己的图。别人的照片、别人的文件不要往上放；\n"
            + "3. 代理（转网址）只用来抓公开网页，别拿它去登别人的账号；\n"
            + "4. 机房里放的文件会存进应用目录，不用了就删掉，卸载也会清。\n\n"
            + "【四、密码怎么设】\n"
            + "1. 至少 8 位，别用 1234、8888、生日；\n"
            + "2. 服务器密码、隐私空间密码、手机锁屏密码，三个不要设成同一个；\n"
            + "3. 密码只记在自己脑子里或者纸上，不要发微信、不要存备忘录同步。\n\n"
            + "【五、别人发来的东西】\n"
            + "1. 不认识的 APK 不要装，尤其是“破解版”“免费会员”；\n"
            + "2. 装之前看一眼它要什么权限：一个手电筒要读通讯录，那就是有问题；\n"
            + "3. 网页让你输账号密码、让你扫码付钱的，先退出来问家长。\n\n"
            + "【六、投屏与热成像】\n"
            + "1. 投屏是整块屏幕的实时画面，投之前先关掉聊天窗口；\n"
            + "2. 热成像用的是摄像头画面算颜色，不是真的测温，别拿它当体温计用。\n\n"
            + "【七、灵动岛与悬浮窗】\n"
            + "1. 悬浮窗会盖在别的应用上面，不想被看到就关掉（灵动岛 → 关闭）；\n"
            + "2. 关掉之后不会再自己弹回来；如果还挂着，回灵动岛点一次关闭，或者重启手机。\n\n"
            + "【八、文件与备份】\n"
            + "1. 重要的工程自己导一份压缩包，别只放在手机上；\n"
            + "2. 备份里可能带着你的代码和截图，发给别人之前先想清楚；\n"
            + "3. 回收站里的东西不是没了，是等着你确认删除。\n\n"
            + "【九、遇到问题怎么办】\n"
            + "1. 服务器打不开：先看“调试”页，它会说清是端口被占、没连 WiFi 还是权限没给；\n"
            + "2. 怀疑被人连了：服务器 → 修改 → 谁在连，看 IP，直接踢；严重就一键关站再改密码；\n"
            + "3. 觉得不对劲：关掉服务器、关掉悬浮窗，卸载重装，工程先在备份里导出。\n\n"
            + "【十、一句话】\n"
            + "能被别人连进来，就说明你手里握着一个开关。开之前想一下，关的时候别忘。\n\n"
            + "更新日期：" + VERSION;

    /** 整页可滑的隐私政策 + 隐私安全，横屏竖屏都点得到底部的按钮。 */
    public static void show(final Activity a, final Runnable next) {
        final Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setCancelable(false);

        final LinearLayout box = Ui.column(a);
        int pad = Ui.dp(a, 14);
        box.setPadding(pad, pad, pad, pad);
        box.setBackground(Ui.roundRect(Ui.SURFACE, 18, Ui.STROKE, a));

        LinearLayout head = Ui.row(a);
        LinearLayout hcol = Ui.column(a);
        hcol.addView(Ui.text(a, "隐私政策 · 隐私安全", 17, Ui.TEXT, true));
        hcol.addView(Ui.text(a, "两篇都要看，看到底部再点同意。版本 " + VERSION,
                11, Ui.TEXT3, false));
        head.addView(hcol, Ui.lp(0, -2, 1));
        TextView laws = Ui.text(a, "📖 法规", 12, 0xFF2B78C2, false);
        laws.setPadding(Ui.dp(a, 8), Ui.dp(a, 8), Ui.dp(a, 4), Ui.dp(a, 8));
        laws.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { LawsActivity.open(a, "laws"); }
        });
        head.addView(laws, Ui.lp(-2, -2));
        box.addView(head);
        box.addView(Ui.space(a, 0, Ui.dp(a, 6)));

        // 两篇切换
        final TextView tabP = Ui.text(a, "隐私政策", 12, Ui.TEXT2, false);
        final TextView tabS = Ui.text(a, "隐私安全", 12, Ui.TEXT2, false);
        final TextView[] tabs = {tabP, tabS};
        for (TextView t : tabs) {
            t.setGravity(Gravity.CENTER);
            t.setPadding(Ui.dp(a, 10), Ui.dp(a, 8), Ui.dp(a, 10), Ui.dp(a, 8));
        }
        LinearLayout tabRow = Ui.row(a);
        tabRow.addView(tabP, Ui.lp(0, -2, 1));
        tabRow.addView(Ui.space(a, Ui.dp(a, 8), 0));
        tabRow.addView(tabS, Ui.lp(0, -2, 1));
        box.addView(tabRow);
        box.addView(Ui.space(a, 0, Ui.dp(a, 8)));

        final TextView body = Ui.text(a, BODY, 12, Ui.TEXT2, false);
        body.setLineSpacing(Ui.dp(a, 4), 1f);
        final android.media.MediaPlayer[] mp = new android.media.MediaPlayer[1];
        LinearLayout inner = Ui.column(a);
        inner.addView(body);
        final LinearLayout footHolder = Ui.column(a);
        inner.addView(footHolder);
        ScrollView sc = new ScrollView(a);
        sc.setBackground(Ui.roundRect(Ui.SURFACE2, 12, a));
        sc.setPadding(Ui.dp(a, 12), Ui.dp(a, 10), Ui.dp(a, 12), Ui.dp(a, 10));
        sc.addView(inner);
        box.addView(sc, Ui.lp(-1, 0, 1));

        final boolean[] seen = {false, false};
        final Runnable paintTabs = new Runnable() {
            @Override public void run() {
                boolean p = body.getText().toString().startsWith("【一、我们收集什么");
                TextView on = p ? tabP : tabS;
                for (TextView t : tabs) {
                    boolean sel = t == on;
                    t.setTextColor(sel ? 0xFFFFFFFF : Ui.TEXT2);
                    t.setBackground(Ui.roundRect(sel ? Ui.ACCENT : Ui.SURFACE2, 12,
                            sel ? Ui.ACCENT : Ui.STROKE, a));
                }
            }
        };
        tabP.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                seen[0] = true;
                body.setText(BODY);
                sc.scrollTo(0, 0);
                paintTabs.run();
            }
        });
        tabS.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                seen[1] = true;
                body.setText(BODY_SAFE);
                sc.scrollTo(0, 0);
                paintTabs.run();
            }
        });
        seen[0] = true;
        paintTabs.run();

        final LinearLayout footer = sloganFooter(a, mp);
        footHolder.addView(footer);

        box.addView(Ui.space(a, 0, Ui.dp(a, 8)));

        box.addView(Ui.label(a, "你的年龄"));
        box.addView(Ui.space(a, 0, Ui.dp(a, 6)));

        final TextView adult = Ui.text(a, "我已满 18 周岁", 12.5f, Ui.TEXT2, false);
        final TextView minor = Ui.text(a, "我未满 18 周岁", 12.5f, Ui.TEXT2, false);
        final TextView[] chips = {adult, minor};
        for (TextView chip : chips) {
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(Ui.dp(a, 8), Ui.dp(a, 10), Ui.dp(a, 8), Ui.dp(a, 10));
        }
        LinearLayout chipRow = Ui.row(a);
        chipRow.addView(adult, Ui.lp(0, -2, 1));
        chipRow.addView(Ui.space(a, Ui.dp(a, 8), 0));
        chipRow.addView(minor, Ui.lp(0, -2, 1));
        box.addView(chipRow);

        final TextView hint = Ui.text(a, "请选择后继续。未满 18 周岁需由监护人阅读并同意。",
                10.5f, Ui.TEXT3, false);
        hint.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6));
        box.addView(hint);

        final int[] pick = {0};
        final Button deny = Ui.button(a, "不同意并退出", false);
        final Button allow = Ui.button(a, "同意并继续", true);
        LinearLayout btnRow = Ui.row(a);
        btnRow.addView(deny, Ui.lp(0, -2, 1));
        btnRow.addView(Ui.space(a, Ui.dp(a, 8), 0));
        btnRow.addView(allow, Ui.lp(0, -2, 1));
        box.addView(btnRow);

        adult.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                pick[0] = 1;
                paint(a, chips, adult);
                hint.setText("你已确认年满 18 周岁，可以自己决定。");
                hint.setTextColor(Ui.TEXT3);
            }
        });
        minor.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                pick[0] = 2;
                paint(a, chips, minor);
                hint.setText("请把手机交给监护人，由监护人看完上面的内容再点同意。");
                hint.setTextColor(0xFFB5621E);
                allow.setText("监护人同意并继续");
            }
        });

        allow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (pick[0] == 0) {
                    hint.setText("请先选一下你是否满 18 周岁。");
                    hint.setTextColor(Ui.DANGER);
                    return;
                }
                if (!seen[1]) {
                    hint.setText("「隐私安全」那篇还没点开，点上面第二个页签看一眼再同意。");
                    hint.setTextColor(0xFFB5621E);
                    return;
                }
                // 第二步：再确认一次
                new android.app.AlertDialog.Builder(a)
                        .setTitle("确定同意吗？")
                        .setMessage("点「确定」就会记住：你已经看完《隐私政策》和《隐私安全》。\n"
                                + "下次换版本（政策有改动）才会再出现一次。")
                        .setPositiveButton("确定", new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface di, int w) {
                                a.getSharedPreferences("cosine", Context.MODE_PRIVATE).edit()
                                        .putString(KEY_AGREE, VERSION)
                                        .putBoolean(KEY_ADULT, pick[0] == 1)
                                        .apply();
                                stopAudio(mp[0]);
                                d.dismiss();
                                if (next != null) next.run();
                            }
                        })
                        .setNegativeButton("再看看", null)
                        .show();
            }
        });

        deny.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                stopAudio(mp[0]);
                d.dismiss();
                a.finishAffinity();
            }
        });

        d.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override public void onDismiss(android.content.DialogInterface di) { stopAudio(mp[0]); }
        });
        d.setContentView(box, new ViewGroup.LayoutParams(-1, -1));
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.WHITE));
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.MATCH_PARENT;
            w.setAttributes(lp);
            w.setGravity(Gravity.CENTER);
        }
        d.show();
        if (w != null) {
            // 留一点边距，但不许超过屏幕：横屏时也能滚、按钮也在
            int m = Ui.dp(a, 8);
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
            View decor = w.getDecorView();
            decor.setPadding(m, m, m, m);
        }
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
