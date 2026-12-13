package top.cosine.editor;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;

/**
 * 代码片段库：点一下复制，粘到工程里就能跑。
 * 全是手写的、不联网也能用的片段，没有一个依赖 CDN。
 */
public class SnippetActivity extends Activity {

    private static final String[][] HTML = {
            {"页面骨架", "<!DOCTYPE html>\n<html lang=\"zh-CN\">\n<head>\n<meta charset=\"utf-8\">\n"
                    + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">\n<title>标题</title>\n"
                    + "<style>\n*{box-sizing:border-box}\nbody{margin:0;font-family:system-ui;padding:16px}\n</style>\n"
                    + "</head>\n<body>\n<h1>你好</h1>\n</body>\n</html>"},
            {"居中的卡片", "<div class=\"card\">内容</div>\n<style>\n.card{max-width:320px;margin:60px auto;padding:20px;\n"
                    + "border-radius:16px;background:#fff;box-shadow:0 8px 24px rgba(0,0,0,.12);text-align:center}\n</style>"},
            {"两栏自适应", "<div class=\"grid\">\n<div>左</div><div>右</div>\n</div>\n<style>\n"
                    + ".grid{display:grid;gap:12px;grid-template-columns:repeat(auto-fit,minmax(140px,1fr))}\n</style>"},
            {"按钮（按下有反馈）", "<button class=\"btn\">点我</button>\n<style>\n.btn{padding:12px 20px;border:0;border-radius:12px;\n"
                    + "background:#2F6BFF;color:#fff;font-size:16px;transition:transform .08s}\n"
                    + ".btn:active{transform:scale(.96)}\n</style>"},
            {"深色模式跟随系统", "<style>\n:root{color-scheme:light dark}\nbody{background:#fff;color:#111}\n"
                    + "@media (prefers-color-scheme:dark){body{background:#0b0f17;color:#eef2fa}}\n</style>"},
            {"读写本地存储", "<script>\nlocalStorage.setItem('k','v');\nconsole.log(localStorage.getItem('k'));\n</script>"},
            {"点击计数器", "<button id=\"b\">0</button>\n<script>\nlet n=0;const b=document.getElementById('b');\n"
                    + "b.onclick=()=>{n++;b.textContent=n};\n</script>"},
            {"打字机效果", "<p id=\"t\"></p>\n<script>\nconst s='一段要被一个字一个字打出来的话。';let i=0;\n"
                    + "const t=document.getElementById('t');\nconst timer=setInterval(()=>{\n"
                    + "  t.textContent=s.slice(0,++i);if(i>=s.length)clearInterval(timer);\n},90);\n</script>"},
            {"canvas 粒子", "<canvas id=\"c\" width=\"320\" height=\"240\"></canvas>\n<script>\n"
                    + "const c=document.getElementById('c'),x=c.getContext('2d');\n"
                    + "const ps=[...Array(60)].map(()=>({x:Math.random()*320,y:Math.random()*240,\n"
                    + "  vx:(Math.random()-.5)*.6,vy:(Math.random()-.5)*.6}));\n"
                    + "function f(){x.clearRect(0,0,320,240);\n  ps.forEach(p=>{p.x+=p.vx;p.y+=p.vy;\n"
                    + "    if(p.x<0||p.x>320)p.vx*=-1;if(p.y<0||p.y>240)p.vy*=-1;\n"
                    + "    x.fillStyle='#2F6BFF';x.fillRect(p.x,p.y,2,2)});\n  requestAnimationFrame(f)}\nf();\n</script>"},
            {"表单校验（不靠库）", "<form id=\"f\"><input id=\"e\" placeholder=\"邮箱\" required type=\"email\">\n"
                    + "<button>提交</button></form>\n<script>\ndocument.getElementById('f').onsubmit=e=>{\n"
                    + "  e.preventDefault();alert(document.getElementById('e').checkValidity()?'格式对':'格式不对');\n};\n</script>"},
            {"fetch 拉 JSON", "<script>\nfetch('data.json').then(r=>r.json()).then(d=>console.log(d))\n"
                    + "  .catch(e=>console.log('没拿到：'+e.message));\n</script>"},
            {"底部固定工具栏", "<div class=\"bar\">首页 · 发现 · 我的</div>\n<style>\n.bar{position:fixed;left:0;right:0;bottom:0;\n"
                    + "padding:14px;text-align:center;background:#fff;border-top:1px solid #e4e8ef}\nbody{padding-bottom:64px}\n</style>"}
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout col = Ui.column(this);
        col.setBackgroundColor(Ui.BG);
        col.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), 0);

        LinearLayout head = Ui.row(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(this, "代码片段", 20, Ui.TEXT, true), Ui.lp(0, -2, 1));
        View close = Ui.action(this, "关闭", Ui.TEXT2);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        head.addView(close);
        col.addView(head);
        col.addView(Ui.label(this, "点一条就复制到剪贴板，粘进工程就能跑；条数 " + (HTML.length + 4) + " 条，全部离线。"));

        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        LinearLayout box = Ui.column(this);
        sv.addView(box);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        for (final String[] it : HTML) box.addView(row(it[0], it[1], "HTML"));
        for (final String[] it : CSS) box.addView(row(it[0], it[1], "CSS"));
        for (final String[] it : JS) box.addView(row(it[0], it[1], "JS"));

        setContentView(col);
    }

    private static final String[][] CSS = {
            {"居中三件套", ".center{display:flex;align-items:center;justify-content:center;min-height:100vh}"},
            {"一行省略号", ".ell{overflow:hidden;white-space:nowrap;text-overflow:ellipsis}"},
            {"多行省略（3 行）", ".clamp{display:-webkit-box;-webkit-line-clamp:3;-webkit-box-orient:vertical;overflow:hidden}"},
            {"骨架屏微光", "@keyframes sk{0%{background-position:-200% 0}100%{background-position:200% 0}}\n"
                    + ".sk{background:linear-gradient(90deg,#eee 25%,#f7f7f7 37%,#eee 63%);background-size:400% 100%;\n"
                    + "  animation:sk 1.4s ease infinite;border-radius:8px;height:16px}"}
    };

    private static final String[][] JS = {
            {"防抖", "function debounce(fn,ms=300){let t;return(...a)=>{clearTimeout(t);t=setTimeout(()=>fn(...a),ms)}}"},
            {"节流", "function throttle(fn,ms=200){let last=0;return(...a)=>{const n=Date.now();"
                    + "if(n-last>=ms){last=n;fn(...a)}}}"},
            {"存工程配置", "const cfg=JSON.parse(localStorage.getItem('cfg')||'{}');\n"
                    + "function save(k,v){cfg[k]=v;localStorage.setItem('cfg',JSON.stringify(cfg))}"},
            {"复制到剪贴板", "async function copy(t){try{await navigator.clipboard.writeText(t);return true}"
                    + "catch(e){return false}}"}
    };

    private View row(String title, final String code, String tag) {
        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        row.setBackground(Ui.roundRect(Ui.SURFACE2, 12, Ui.STROKE, this));

        LinearLayout info = Ui.column(this);
        info.addView(Ui.text(this, title, 15, Ui.TEXT, true));
        String first = code.replace("\n", " ");
        if (first.length() > 46) first = first.substring(0, 46) + "…";
        info.addView(Ui.text(this, first, 11, Ui.TEXT3, false));
        row.addView(info, Ui.lp(0, -2, 1));

        android.widget.TextView badge = Ui.text(this, tag, 11, Ui.ACCENT, true);
        badge.setPadding(Ui.dp(this, 8), Ui.dp(this, 3), Ui.dp(this, 8), Ui.dp(this, 3));
        badge.setBackground(Ui.roundRect(Ui.SURFACE2, 8, Ui.ACCENT, this));
        row.addView(badge);

        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("snippet", code));
                Ui.toast(SnippetActivity.this, "已复制，去工程里粘贴");
            }
        });

        LinearLayout wrap = Ui.column(this);
        wrap.addView(row);
        wrap.addView(Ui.space(this, 0, Ui.dp(this, 8)));
        return wrap;
    }
}