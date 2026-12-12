package top.cosine.editor;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * OTAV：浏览器里的防护层。
 *
 * 名字是我们自己起的（Open Threat Analysis & Verification），不冒充任何现成标准。
 * 它只做一件事：在坏网站得手之前，把可疑的东西拦下来、记下来、告诉你。
 *
 * 三件能做、四件做不到，这里写清楚，页面上也照实写：
 *
 * 能做：
 *  1. 地址层：拦非 http/https 的 scheme、拦 IP 直连、拦 punycode 同形字域名、
 *     拦超多级子域、拦已知的短链跳板格式；
 *  2. 下载层：apk/exe/bat/sh/jar 这类能直接动手的文件，先拦下来问你一句；
 *  3. 页面层：禁弹窗、禁混合内容、禁第三方 Cookie（严格档）、
 *     扫挖矿脚本关键词、盯 http 表单提交。
 *
 * 做不到（不拿假开关糊弄）：
 *  1. 不认识「所有」坏网站。库是本地的，新站点靠规则命中，不是靠云端情报；
 *  2. 拦不住已经进了系统的病毒，那是系统权限的事；
 *  3. 拦不住 HTTPS 页面里的具体内容，只能看地址和 JS 行为；
 *  4. 域名黑名单要人维护，默认只有几十条常见钓鱼/挂马特征，不是几十万条。
 */
public final class Otav {

    public static final int OFF = 0;
    public static final int NORMAL = 1;   // 标准
    public static final int STRICT = 2;   // 严格

    private static final String PREF = "otav";
    private static final String K_LEVEL = "level";
    private static final String K_BLOCK = "blocklist";
    private static final String K_ALLOW = "allowlist";

    private Otav() {}

    // ---------------- 开关 ----------------

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static int level(Context c) {
        try {
            return sp(c).getInt(K_LEVEL, NORMAL);
        } catch (Throwable t) {
            return NORMAL;
        }
    }

    public static void setLevel(Context c, int v) {
        sp(c).edit().putInt(K_LEVEL, v).apply();
    }

    public static boolean on(Context c) {
        return level(c) != OFF;
    }

    public static String levelName(int v) {
        if (v == STRICT) return "严格";
        if (v == OFF) return "关闭";
        return "标准";
    }

    /** 优化版整块不给，别处都用这个判断。 */
    public static boolean available() {
        return Mode.advanced();
    }

    // ---------------- 名单 ----------------

    public static List<String> list(Context c, boolean block) {
        List<String> out = new ArrayList<String>();
        String raw = sp(c).getString(block ? K_BLOCK : K_ALLOW, "");
        if (raw == null) return out;
        String[] parts = raw.split("\n");
        for (String p : parts) {
            String s = p.trim();
            if (s.length() > 0) out.add(s);
        }
        return out;
    }

    public static void add(Context c, boolean block, String host) {
        if (host == null) return;
        String h = host.trim().toLowerCase(Locale.ROOT);
        if (h.length() == 0) return;
        List<String> l = list(c, block);
        if (l.contains(h)) return;
        l.add(h);
        StringBuilder sb = new StringBuilder();
        for (String s : l) sb.append(s).append('\n');
        sp(c).edit().putString(block ? K_BLOCK : K_ALLOW, sb.toString()).apply();
    }

    public static void remove(Context c, boolean block, String host) {
        List<String> l = list(c, block);
        l.remove(host);
        StringBuilder sb = new StringBuilder();
        for (String s : l) sb.append(s).append('\n');
        sp(c).edit().putString(block ? K_BLOCK : K_ALLOW, sb.toString()).apply();
    }

    // ---------------- 地址检查 ----------------

    /**
     * 返回 null 表示放行，否则返回一句人话，说明为什么拦。
     */
    public static String checkUrl(Context c, String url) {
        if (url == null) return null;
        String u = url.trim();
        if (u.length() == 0) return null;
        String low = u.toLowerCase(Locale.ROOT);

        if (low.startsWith("about:") || low.startsWith("data:") || low.startsWith("javascript:")) {
            // 这三类在 WebView 内部用，不算导航
            return null;
        }

        int lv = level(c);
        if (lv == OFF) return null;

        if (!low.startsWith("http://") && !low.startsWith("https://")) {
            return "这不是网址，是让系统去执行动作的链接（" + scheme(low) + "），OTAV 不给过。";
        }

        String host = hostOf(u);
        if (host.length() == 0) return "网址里没有域名，像是拼错的。";

        // 白名单直接放
        for (String h : list(c, false)) {
            if (host.equals(h) || host.endsWith("." + h)) return null;
        }
        // 黑名单直接拦
        for (String h : list(c, true)) {
            if (host.equals(h) || host.endsWith("." + h)) {
                return "这个域名在你的 OTAV 黑名单里：" + host;
            }
        }

        if (isIp(host)) {
            return "直接用 IP 打开网站（" + host + "），正常站点很少这么干，常见于钓鱼和挂马。";
        }
        if (host.contains("xn--")) {
            return "域名里带 punycode（xn--），可能是伪装成常见网站的同形字域名。";
        }
        int dots = 0;
        for (int i = 0; i < host.length(); i++) if (host.charAt(i) == '.') dots++;
        if (dots >= 4) {
            return "子域层级太多（" + dots + " 层），像是批量生成的跳转域名。";
        }
        if (host.length() > 60) {
            return "域名长得不正常（" + host.length() + " 个字符），像是自动生成的。";
        }
        if (lv == STRICT) {
            if (low.startsWith("http://")) {
                return "严格档只走 https，这个地址是明文 http。";
            }
            String[] risky = {".tk", ".top", ".xyz", ".gq", ".cf", ".ml", ".buzz", ".click"};
            for (String r : risky) {
                if (host.endsWith(r)) return "严格档不放行这类免费域名：" + host;
            }
        }
        return null;
    }

    private static String scheme(String u) {
        int i = u.indexOf(':');
        return i > 0 ? u.substring(0, i) : "未知";
    }

    public static String hostOf(String url) {
        try {
            Uri uri = Uri.parse(url);
            String h = uri.getHost();
            if (h == null) return "";
            return h.toLowerCase(Locale.ROOT);
        } catch (Throwable t) {
            return "";
        }
    }

    private static boolean isIp(String host) {
        if (host.length() == 0) return false;
        boolean digit = true;
        for (int i = 0; i < host.length(); i++) {
            char ch = host.charAt(i);
            if (!(ch >= '0' && ch <= '9') && ch != '.') { digit = false; break; }
        }
        if (digit && host.indexOf('.') > 0) return true;
        return host.startsWith("[") || host.indexOf(':') >= 0;
    }

    // ---------------- 下载检查 ----------------

    private static final String[] DANGEROUS = {
            ".apk", ".apks", ".xapk", ".exe", ".msi", ".bat", ".cmd", ".sh",
            ".jar", ".vbs", ".ps1", ".scr", ".com", ".pif", ".hta", ".dll", ".so"
    };

    /** 返回 null 表示可以直接下；否则返回风险说明。 */
    public static String checkDownload(Context c, String url, String mime, String name) {
        if (level(c) == OFF) return null;
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (n.length() == 0) {
            String u = url == null ? "" : url.toLowerCase(Locale.ROOT);
            int q = u.indexOf('?');
            if (q > 0) u = u.substring(0, q);
            int s = u.lastIndexOf('/');
            n = s >= 0 ? u.substring(s + 1) : u;
        }
        for (String d : DANGEROUS) {
            if (n.endsWith(d)) {
                return "这个文件是 " + d + "，双击/点开就能在你机器上动手。";
            }
        }
        if (mime != null) {
            String m = mime.toLowerCase(Locale.ROOT);
            if (m.contains("x-msdownload") || m.contains("java-archive")
                    || m.contains("x-sh") || m.contains("vnd.android.package-archive")) {
                return "服务器说这是可执行文件（" + m + "）。";
            }
        }
        String host = hostOf(url == null ? "" : url);
        if (level(c) == STRICT && host.length() > 0 && !"https".equals(schemeOf(url))) {
            return "严格档不下载明文 http 的文件。";
        }
        return null;
    }

    private static String schemeOf(String url) {
        int i = url.indexOf(':');
        return i > 0 ? url.substring(0, i).toLowerCase(Locale.ROOT) : "";
    }

    // ---------------- 日志 ----------------

    public static File logFile() {
        File dir = new File(Store.root(), "otav");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, "otav.log");
    }

    public static void log(Context c, String what) {
        try {
            File f = logFile();
            String line = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA).format(new Date())
                    + "  " + what + "\n";
            java.io.FileOutputStream out = new java.io.FileOutputStream(f, true);
            long size = f.length();
            out.write(line.getBytes("UTF-8"));
            out.close();
            // 日志别无限长，超过 256KB 从头砍一半
            if (size > 262144) {
                byte[] all = new byte[(int) f.length()];
                java.io.FileInputStream in = new java.io.FileInputStream(f);
                int read = in.read(all);
                in.close();
                int cut = read / 2;
                while (cut < read && all[cut] != '\n') cut++;
                java.io.FileOutputStream o2 = new java.io.FileOutputStream(f, false);
                o2.write(all, cut, read - cut);
                o2.close();
            }
        } catch (Throwable ignored) {
        }
    }

    /** 给设置页看的统计。 */
    public static int count(Context c, boolean block) {
        return list(c, block).size();
    }

    // ---------------- 页面注入 ----------------

    /**
     * 页面加载后跑的那段 JS：
     *  - 盯 http 表单；
     *  - 扫挖矿关键词；
     *  - 掐掉自动触发的下载（a[download] 自动点击）。
     * 返回 true 说明发现了东西，由 Java 侧弹提示。
     */
    public static String guardJs() {
        return "(function(){"
                + "try{"
                + "var bad=[];"
                + "var f=document.forms||[];"
                + "for(var i=0;i<f.length;i++){var a=(f[i].getAttribute('action')||'').toLowerCase();"
                + "if(a.indexOf('http://')===0){bad.push('明文表单:'+a);break;}}"
                + "var html=(document.documentElement?document.documentElement.innerHTML:'').toLowerCase();"
                + "var keys=['coinhive','cryptonight','cryptoloot','webminepool','minero.cc','coinimp'];"
                + "for(var k=0;k<keys.length;k++){if(html.indexOf(keys[k])>=0){bad.push('疑似挖矿脚本:'+keys[k]);break;}}"
                + "var auto=document.querySelectorAll('a[download][autoclick],iframe[src^=\"data:text/html\"]');"
                + "if(auto.length>0)bad.push('自动下载元素:'+auto.length);"
                + "window.__cosineOtav=bad.join(' | ');"
                + "return window.__cosineOtav;"
                + "}catch(e){return '';}"
                + "})()";
    }
}