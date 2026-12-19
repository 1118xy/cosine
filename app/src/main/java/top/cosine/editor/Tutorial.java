package top.cosine.editor;

/**
 * 新手教程内容：每一课都有两种看法。
 *
 * 预览教程页面：只讲这个功能是什么、用在哪，配一个能直接看的演示页面；
 * 代码教程页面：跳到代码编辑器，给出带注释的代码，逐段说明作用。
 */
public final class Tutorial {

    private Tutorial() {}

    public static class Lesson {
        public final String title;
        public final String intro;
        public final String html;
        public final String code;
        public final String note;

        Lesson(String title, String intro, String html, String code, String note) {
            this.title = title;
            this.intro = intro;
            this.html = html;
            this.code = code;
            this.note = note;
        }
    }

    public static Lesson[] lessons() {
        return new Lesson[]{
                new Lesson(
                        "1. 认识首页",
                        "首页分三块：顶部是版本和入口按钮，中间是你建过的工程列表，右下角加号用来新建工程。"
                                + "新手模式先把高级入口收起来，需要时在设置里切老手即可。",
                        welcomeHtml(),
                        skeletonCode(),
                        "先把首页逛一圈，知道每个按钮在哪，再进下一课。"),
                new Lesson(
                        "2. 新建一个工程",
                        "点右下角加号，填工程名和包名，选一个框架（一般选 HTML），工程就会建在你之前选的文件夹里。"
                                + "框架库已经内置，没网也能打开。",
                        newProjectHtml(),
                        projectJsonCode(),
                        "包名只能用小写字母、数字和点，开头不能是数字，例如 top.cosine.demo。"),
                new Lesson(
                        "3. 写第一段页面",
                        "进到工程后，代码区从屏幕顶部开始。下面这段代码是一个简单表单：标题、一段文字、一个输入框和按钮。"
                                + "改完随时预览，看效果对不对。",
                        formHtml(),
                        formCode(),
                        "右下角 ↶ ↷ 是撤销和重做；☰ 菜单里是全部操作，键盘上面是常用符号。"),
                new Lesson(
                        "4. 预览与调试",
                        "预览会真全屏打开你的页面。左上角日志按钮能看到页面报错和行号，右上角显示帧率和温度。"
                                + "页面白屏、按钮没反应，先看日志里第一条红色提示。",
                        previewHtml(),
                        previewCode(),
                        "改完代码不用保存退出，预览读到的就是当前工程里的文件。"),
                new Lesson(
                        "5. 文件管理与预览",
                        "工程里的 HTML、图片点一下就能预览；长按文件可以重命名、移动、删除。压缩包（zip）可以直接在这里解压查看。"
                                + "被你重命名过的文件如果打不开，回到应用里用对应方式打开即可。",
                        filesHtml(),
                        filesCode(),
                        "回收站里删掉的东西可以恢复；真删之前想清楚，手机终端没有回收站。"),
                new Lesson(
                        "6. 打包安装 APK",
                        "工程菜单点打包：应用名、包名、版本、图标、签名一屏改完。需要用到的权限在权限管理里打勾，"
                                + "预检通过后一键出 APK。老机型记得勾选「兼容安卓 5/6」。",
                        packHtml(),
                        packCode(),
                        "打包出的 APK 和 cosine 是两个应用，可以同装；签名一致才能覆盖升级。")
        };
    }

    // ---------------- 预览演示页面 ----------------

    private static String welcomeHtml() {
        return "<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<style>body{margin:0;font-family:system-ui;background:#0b0f17;color:#eef2fa;"
                + "display:flex;align-items:center;justify-content:center;height:100vh;text-align:center}"
                + "h1{font-size:24px}p{color:#9aa0ae;font-size:14px}</style></head><body>"
                + "<div><h1>欢迎使用 cosine</h1><p>这是首页演示：工程列表在中间，加号在右下角</p></div>"
                + "</body></html>";
    }

    private static String newProjectHtml() {
        return "<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<style>body{margin:0;padding:24px;font-family:system-ui;background:#f4f6f9;color:#10131a}"
                + ".card{background:#fff;border:1px solid #e4e8ef;border-radius:14px;padding:18px}</style></head><body>"
                + "<div class=\"card\"><h2>新建工程</h2><p>工程名：我的第一个工程</p><p>包名：top.cosine.demo</p><p>框架：HTML</p></div>"
                + "</body></html>";
    }

    private static String formHtml() {
        return "<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<style>body{margin:0;padding:24px;font-family:system-ui;background:#fff;color:#10131a}"
                + "input{width:100%;padding:10px;border:1px solid #e4e8ef;border-radius:10px;margin:8px 0}"
                + "button{background:#2f6bff;color:#fff;border:0;border-radius:10px;padding:10px 18px}</style></head><body>"
                + "<h2>留言板</h2><p>这是一段示例文字，用来测试排版和间距。</p>"
                + "<input type=\"text\" placeholder=\"输入你的名字\">"
                + "<button>提交</button></body></html>";
    }

    private static String previewHtml() {
        return "<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<style>body{margin:0;padding:24px;font-family:system-ui;background:#0b0f17;color:#eef2fa}"
                + ".log{background:#161c28;border-radius:10px;padding:12px;font-size:13px;color:#7ee2a8}</style></head><body>"
                + "<h2>预览调试</h2><div class=\"log\">[日志] 页面加载成功，0 个报错</div>"
                + "<p>左上角日志按钮查看报错和行号，右上角看帧率和温度。</p></body></html>";
    }

    private static String filesHtml() {
        return "<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<style>body{margin:0;padding:24px;font-family:system-ui;background:#f4f6f9;color:#10131a}"
                + ".f{background:#fff;border:1px solid #e4e8ef;border-radius:12px;padding:14px;margin:8px 0}</style></head><body>"
                + "<h2>工程文件</h2><div class=\"f\">index.html · 点一下预览</div>"
                + "<div class=\"f\">logo.png · 图片预览</div><div class=\"f\">素材.zip · 可解压查看</div>"
                + "</body></html>";
    }

    private static String packHtml() {
        return "<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<style>body{margin:0;padding:24px;font-family:system-ui;background:#0b0f17;color:#eef2fa}"
                + ".ok{color:#7ee2a8}</style></head><body>"
                + "<h2>打包 APK</h2><p class=\"ok\">✓ 预检通过，可以打包</p>"
                + "<p>应用名、包名、版本、图标、签名、权限，在打包界面一屏改完。</p></body></html>";
    }

    // ---------------- 代码教程页面（带注释） ----------------

    private static String skeletonCode() {
        return "<!DOCTYPE html>\n"
                + "<html lang=\"zh-CN\">\n"
                + "<head>\n"
                + "  <meta charset=\"utf-8\">\n"
                + "  <!-- 视口：让页面跟着手机屏幕宽度走 -->\n"
                + "  <meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">\n"
                + "  <title>我的页面</title>\n"
                + "</head>\n"
                + "<body>\n"
                + "  <!-- 这里是页面正文：标题、文字、按钮都写在 body 里 -->\n"
                + "  <h1>你好，这是我的第一个页面</h1>\n"
                + "  <p>一段示例文字。</p>\n"
                + "</body>\n"
                + "</html>";
    }

    private static String projectJsonCode() {
        return "{\n"
                + "  // 工程名：在首页列表里显示的名字\n"
                + "  \"name\": \"我的第一个工程\",\n"
                + "  // 包名：应用的唯一标识，小写字母/数字/点，不能以数字开头\n"
                + "  \"pkg\": \"top.cosine.demo\",\n"
                + "  // 框架：HTML 工程就填 html\n"
                + "  \"framework\": \"html\",\n"
                + "  // 版本名和版本号：覆盖升级时版本号要比上次大\n"
                + "  \"versionName\": \"1.0.0\",\n"
                + "  \"versionCode\": 1,\n"
                + "  // 是否横屏：false 竖屏，true 横屏\n"
                + "  \"landscape\": false\n"
                + "}";
    }

    private static String formCode() {
        return "<!DOCTYPE html>\n"
                + "<html lang=\"zh-CN\">\n"
                + "<head>\n"
                + "  <meta charset=\"utf-8\">\n"
                + "  <meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">\n"
                + "  <style>\n"
                + "    /* 页面整体：内边距、字体、底色 */\n"
                + "    body { margin:0; padding:24px; font-family:system-ui; }\n"
                + "    /* 输入框：铺满宽度，圆角，留间距 */\n"
                + "    input { width:100%; padding:10px; border:1px solid #ddd; border-radius:10px; margin:8px 0; }\n"
                + "    /* 按钮：蓝色底、白字、圆角 */\n"
                + "    button { background:#2f6bff; color:#fff; border:0; border-radius:10px; padding:10px 18px; }\n"
                + "  </style>\n"
                + "</head>\n"
                + "<body>\n"
                + "  <h2>留言板</h2>\n"
                + "  <p>这是一段示例文字。</p>\n"
                + "  <!-- 文本输入框，placeholder 是没输入时的提示 -->\n"
                + "  <input type=\"text\" placeholder=\"输入你的名字\">\n"
                + "  <button>提交</button>\n"
                + "</body>\n"
                + "</html>";
    }

    private static String previewCode() {
        return "// 预览调试要点：\n"
                + "// 1. 进工程后点预览，页面会真全屏打开\n"
                + "// 2. 左上角日志：看报错内容和出错行号\n"
                + "// 3. 右上角：帧率(FPS) 和设备温度\n"
                + "// 4. 白屏先查日志第一条红色提示，常见是标签没闭合、路径写错\n\n"
                + "// 一段会在控制台打日志的示例：\n"
                + "<script>\n"
                + "  console.log(\"页面加载成功\");\n"
                + "  // 预览日志按钮会把这里的内容显示出来\n"
                + "</script>";
    }

    private static String filesCode() {
        return "// 工程文件操作说明：\n"
                + "// · HTML / 图片：点一下直接预览\n"
                + "// · 长按文件：重命名、移动、删除\n"
                + "// · zip 压缩包：在应用内解压并预览\n"
                + "// · 重命名导致打不开的文件：回到应用里按对应方式打开\n\n"
                + "// 工程目录建议：\n"
                + "// index.html      入口页面\n"
                + "// images/         图片素材\n"
                + "// css/ js/        样式和脚本（需要时再建）";
    }

    private static String packCode() {
        return "// 打包 APK 流程：\n"
                + "// 1. 工程菜单 → 打包\n"
                + "// 2. 填应用名、包名、版本号、选图标\n"
                + "// 3. 权限管理：代码用到什么权限就勾什么，可全选\n"
                + "// 4. 老机型（安卓 5/6）勾选「兼容模式」：minSdk 21 / targetSdk 28\n"
                + "// 5. 预检通过 → 一键打包，产物在输出目录\n\n"
                + "// 注意：同一应用覆盖升级，签名必须和上次一致，版本号要更大。";
    }
}
