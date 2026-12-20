package top.cosine.editor;

/**
 * 离线代码生成：不联网、不要 Key，按关键词套模板。
 *
 * 老实说它不会「思考」——它认关键词。写「待办」就出待办清单，写「记账」就出记账本。
 * 好处是断网可用、零成本；要真的按你描述从零写，去高级功能里填大模型接口。
 */
public final class LocalGen {

    private LocalGen() {}

    public static final String[] KINDS = {
            "自动判断", "待办清单", "记账本", "计算器", "倒计时", "画板", "登录页", "轮播图"
    };

    public static String generate(String prompt, String kind) {
        String p = prompt == null ? "" : prompt;
        String k = kind == null ? "自动判断" : kind;
        if (k.equals("自动判断")) {
            if (has(p, "待办", "清单", "todo", "任务")) k = "待办清单";
            else if (has(p, "记账", "账本", "花钱", "预算")) k = "记账本";
            else if (has(p, "计算", "算数", "加减")) k = "计算器";
            else if (has(p, "倒计时", "计时", "番茄")) k = "倒计时";
            else if (has(p, "画", "涂鸦", "手写")) k = "画板";
            else if (has(p, "登录", "注册", "账号")) k = "登录页";
            else if (has(p, "轮播", "banner", "图集")) k = "轮播图";
            else k = "待办清单";
        }
        String title = titleOf(p, k);
        if (k.equals("记账本")) return ledger(title);
        if (k.equals("计算器")) return calc(title);
        if (k.equals("倒计时")) return timer(title);
        if (k.equals("画板")) return paint(title);
        if (k.equals("登录页")) return login(title);
        if (k.equals("轮播图")) return carousel(title);
        return todo(title);
    }

    private static boolean has(String s, String... ks) {
        String t = s.toLowerCase();
        for (String k : ks) if (t.contains(k.toLowerCase())) return true;
        return false;
    }

    private static String titleOf(String p, String fallback) {
        String t = p.replaceAll("(?i)做一个|写一个|帮我|生成|一个|网页|页面|小程序|的|app", "").trim();
        if (t.isEmpty() || t.length() > 12) return fallback;
        return t;
    }

    private static String head(String title, String accent) {
        return "<!DOCTYPE html>\n<html lang=\"zh-CN\">\n<head>\n<meta charset=\"utf-8\">\n"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,maximum-scale=1\">\n"
                + "<title>" + esc(title) + "</title>\n<style>\n"
                + "*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}\n"
                + "body{margin:0;font-family:-apple-system,'Noto Sans SC',sans-serif;background:#f5f6f8;color:#16181d}\n"
                + ".wrap{max-width:520px;margin:0 auto;padding:16px 14px 28px}\n"
                + "h1{font-size:19px;margin:6px 0 14px}\n"
                + ".card{background:#fff;border-radius:14px;padding:14px;box-shadow:0 1px 3px rgba(0,0,0,.06);margin-bottom:12px}\n"
                + "button{border:0;border-radius:11px;padding:13px 16px;font-size:15px;background:" + accent
                + ";color:#fff;min-height:44px}\n"
                + "button.ghost{background:#eef1f6;color:#16181d}\n"
                + "input{width:100%;border:1px solid #e2e6ee;border-radius:11px;padding:12px;font-size:15px;outline:none;min-height:44px}\n"
                + ".row{display:flex;gap:8px;align-items:center}\n"
                + ".muted{color:#8a90a0;font-size:12px}\n"
                + "</style>\n</head>\n<body>\n<div class=\"wrap\">\n";
    }

    private static final String TAIL = "</div>\n</body>\n</html>\n";

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    // ---------------- 模板 ----------------

    private static String todo(String title) {
        return head(title, "#2f6bff")
                + "<h1>" + esc(title) + "</h1>\n"
                + "<div class=\"card\"><div class=\"row\">"
                + "<input id=\"t\" placeholder=\"要做的事\"><button id=\"add\">添加</button></div></div>\n"
                + "<div class=\"card\"><div id=\"list\" class=\"muted\">还没有任务</div></div>\n"
                + "<script>\n"
                + "var items=[],box=document.getElementById('list');\n"
                + "function draw(){if(!items.length){box.className='muted';box.textContent='还没有任务';return;}\n"
                + " box.className='';var h='';for(var i=0;i<items.length;i++){\n"
                + "  h+='<div class=\"row\" style=\"padding:10px 0;border-bottom:1px solid #f0f2f6\">'\n"
                + "   +'<span style=\"flex:1;'+(items[i].d?'text-decoration:line-through;color:#9aa0ae':'')+'\" '\n"
                + "   +'onclick=\"toggle('+i+')\">'+items[i].t+'</span>'\n"
                + "   +'<button class=\"ghost\" style=\"padding:8px 12px\" onclick=\"del('+i+')\">删</button></div>';}\n"
                + " box.innerHTML=h;}\n"
                + "function toggle(i){items[i].d=!items[i].d;draw();save();}\n"
                + "function del(i){items.splice(i,1);draw();save();}\n"
                + "function save(){try{localStorage.setItem('cos_todo',JSON.stringify(items));}catch(e){}}\n"
                + "function load(){try{items=JSON.parse(localStorage.getItem('cos_todo')||'[]');}catch(e){items=[];}draw();}\n"
                + "document.getElementById('add').onclick=function(){var v=document.getElementById('t').value.trim();\n"
                + " if(!v)return;items.push({t:v,d:false});document.getElementById('t').value='';draw();save();};\n"
                + "load();\n</script>\n" + TAIL;
    }

    private static String ledger(String title) {
        return head(title, "#1f9d63")
                + "<h1>" + esc(title) + "</h1>\n"
                + "<div class=\"card\"><div class=\"muted\">本月支出</div>"
                + "<div id=\"sum\" style=\"font-size:30px;font-weight:700;margin:6px 0\">¥0.00</div></div>\n"
                + "<div class=\"card\"><div class=\"row\"><input id=\"n\" placeholder=\"项目\">"
                + "<input id=\"a\" type=\"number\" placeholder=\"金额\" style=\"width:110px\">"
                + "<button id=\"add\">记</button></div></div>\n"
                + "<div class=\"card\"><div id=\"list\" class=\"muted\">还没有记录</div></div>\n"
                + "<script>\n"
                + "var rows=[],list=document.getElementById('list');\n"
                + "function draw(){var s=0,h='';for(var i=0;i<rows.length;i++){s+=rows[i].a;\n"
                + " h+='<div class=\"row\" style=\"padding:10px 0;border-bottom:1px solid #f0f2f6\">'\n"
                + "  +'<span style=\"flex:1\">'+rows[i].n+'</span><b>¥'+rows[i].a.toFixed(2)+'</b>'\n"
                + "  +'<button class=\"ghost\" style=\"padding:8px 10px;margin-left:8px\" onclick=\"rm('+i+')\">删</button></div>';}\n"
                + " list.className=h?'':'muted';list.innerHTML=h||'还没有记录';\n"
                + " document.getElementById('sum').textContent='¥'+s.toFixed(2);}\n"
                + "function rm(i){rows.splice(i,1);draw();save();}\n"
                + "function save(){try{localStorage.setItem('cos_ledger',JSON.stringify(rows));}catch(e){}}\n"
                + "document.getElementById('add').onclick=function(){var n=document.getElementById('n').value.trim(),\n"
                + " a=parseFloat(document.getElementById('a').value);if(!n||isNaN(a))return;\n"
                + " rows.push({n:n,a:a});document.getElementById('n').value='';document.getElementById('a').value='';draw();save();};\n"
                + "try{rows=JSON.parse(localStorage.getItem('cos_ledger')||'[]');}catch(e){rows=[];}\ndraw();\n"
                + "</script>\n" + TAIL;
    }

    private static String calc(String title) {
        return head(title, "#7b5cff")
                + "<h1>" + esc(title) + "</h1>\n"
                + "<div class=\"card\"><div id=\"out\" style=\"font-size:34px;text-align:right;min-height:46px;word-break:break-all\">0</div></div>\n"
                + "<div class=\"card\"><div id=\"pad\" style=\"display:grid;grid-template-columns:repeat(4,1fr);gap:8px\"></div></div>\n"
                + "<script>\n"
                + "var keys=['C','(',')','/','7','8','9','*','4','5','6','-','1','2','3','+','0','.','←','='];\n"
                + "var out=document.getElementById('out'),expr='';\n"
                + "var pad=document.getElementById('pad');\n"
                + "for(var i=0;i<keys.length;i++){(function(k){var b=document.createElement('button');\n"
                + " b.textContent=k;b.style.padding='14px 0';b.style.fontSize='17px';\n"
                + " if(k==='=')b.style.gridColumn='span 2';\n"
                + " if(k==='C'||k==='←')b.className='ghost';\n"
                + " b.onclick=function(){press(k)};pad.appendChild(b);})(keys[i]);}\n"
                + "function press(k){\n"
                + " if(k==='C'){expr='';out.textContent='0';return;}\n"
                + " if(k==='←'){expr=expr.slice(0,-1);out.textContent=expr||'0';return;}\n"
                + " if(k==='='){try{var v=Function('return ('+expr+')')();expr=String(v);}catch(e){expr='';out.textContent='算错了';return;}\n"
                + "  out.textContent=expr;return;}\n"
                + " expr+=k;out.textContent=expr;}\n</script>\n" + TAIL;
    }

    private static String timer(String title) {
        return head(title, "#e07b12")
                + "<h1>" + esc(title) + "</h1>\n"
                + "<div class=\"card\" style=\"text-align:center\">"
                + "<div id=\"t\" style=\"font-size:52px;font-weight:700;letter-spacing:2px\">00:00</div></div>\n"
                + "<div class=\"card\"><div class=\"row\">"
                + "<input id=\"m\" type=\"number\" placeholder=\"分钟\" value=\"5\">"
                + "<button id=\"start\">开始</button><button id=\"reset\" class=\"ghost\">重置</button></div></div>\n"
                + "<script>\n"
                + "var left=0,timer=null,t=document.getElementById('t');\n"
                + "function paint(){var m=Math.floor(left/60),s=left%60;\n"
                + " t.textContent=(m<10?'0':'')+m+':'+(s<10?'0':'')+s;}\n"
                + "function run(){if(timer)return;timer=setInterval(function(){if(left<=0){clearInterval(timer);timer=null;\n"
                + "  try{navigator.vibrate&&navigator.vibrate(500);}catch(e){}return;}left--;paint();},1000);}\n"
                + "document.getElementById('start').onclick=function(){if(!left){left=(parseInt(document.getElementById('m').value)||5)*60;paint();}run();};\n"
                + "document.getElementById('reset').onclick=function(){clearInterval(timer);timer=null;left=0;paint();};\n"
                + "paint();\n</script>\n" + TAIL;
    }

    private static String paint(String title) {
        return head(title, "#2f6bff")
                + "<h1>" + esc(title) + "</h1>\n"
                + "<div class=\"card\" style=\"padding:0;overflow:hidden\">"
                + "<canvas id=\"c\" style=\"width:100%;height:340px;display:block;touch-action:none\"></canvas></div>\n"
                + "<div class=\"card\"><div class=\"row\">"
                + "<button class=\"ghost\" id=\"clear\">清空</button>"
                + "<button id=\"save\">保存图片</button>"
                + "<span class=\"muted\" id=\"tip\">手指在框里画</span></div></div>\n"
                + "<script>\n"
                + "var c=document.getElementById('c'),x=c.getContext('2d'),drawing=false,last=null;\n"
                + "function fit(){var r=c.getBoundingClientRect();c.width=r.width*2;c.height=r.height*2;\n"
                + " x.scale(2,2);x.lineWidth=3;x.lineCap='round';x.strokeStyle='#16181d';}\n"
                + "function pos(e){var r=c.getBoundingClientRect();var p=e.touches?e.touches[0]:e;\n"
                + " return {x:p.clientX-r.left,y:p.clientY-r.top};}\n"
                + "c.ontouchstart=c.onmousedown=function(e){drawing=true;last=pos(e);e.preventDefault();};\n"
                + "c.ontouchmove=c.onmousemove=function(e){if(!drawing)return;var p=pos(e);\n"
                + " x.beginPath();x.moveTo(last.x,last.y);x.lineTo(p.x,p.y);x.stroke();last=p;e.preventDefault();};\n"
                + "c.ontouchend=c.onmouseup=function(){drawing=false;};\n"
                + "document.getElementById('clear').onclick=function(){x.clearRect(0,0,c.width,c.height);};\n"
                + "document.getElementById('save').onclick=function(){var a=document.createElement('a');\n"
                + " a.download='drawing.png';a.href=c.toDataURL('image/png');a.click();\n"
                + " document.getElementById('tip').textContent='已导出';};\n"
                + "fit();\n</script>\n" + TAIL;
    }

    private static String login(String title) {
        return head(title, "#2f6bff")
                + "<h1>" + esc(title) + "</h1>\n"
                + "<div class=\"card\">\n"
                + "<div style=\"text-align:center;padding:10px 0 18px\">"
                + "<div style=\"width:64px;height:64px;border-radius:18px;background:#2f6bff;margin:0 auto 10px\"></div>"
                + "<div class=\"muted\">登录后同步你的数据</div></div>\n"
                + "<input id=\"u\" placeholder=\"手机号或邮箱\">\n<div style=\"height:10px\"></div>\n"
                + "<input id=\"p\" type=\"password\" placeholder=\"密码\">\n<div style=\"height:14px\"></div>\n"
                + "<button id=\"go\" style=\"width:100%\">登录</button>\n"
                + "<div style=\"height:10px\"></div>\n"
                + "<button class=\"ghost\" id=\"reg\" style=\"width:100%;background:#fff;border:1px solid #e2e6ee\">没有账号？注册</button>\n"
                + "<div id=\"msg\" class=\"muted\" style=\"margin-top:12px;text-align:center\"></div>\n"
                + "</div>\n"
                + "<script>\n"
                + "function t(s){return (s||'').trim();}\n"
                + "document.getElementById('go').onclick=function(){var u=t(document.getElementById('u').value),\n"
                + " p=t(document.getElementById('p').value),m=document.getElementById('msg');\n"
                + " if(!u){m.textContent='先填账号';return;}\n"
                + " if(p.length<6){m.textContent='密码至少 6 位';return;}\n"
                + " m.textContent='登录中…';\n"
                + " setTimeout(function(){m.textContent='演示页面：这里接你自己的接口';},600);};\n"
                + "document.getElementById('reg').onclick=function(){document.getElementById('msg').textContent='演示页面：跳注册';};\n</script>\n" + TAIL;
    }

    private static String carousel(String title) {
        return head(title, "#16181d")
                + "<h1>" + esc(title) + "</h1>\n"
                + "<div class=\"card\" style=\"padding:0;overflow:hidden\">"
                + "<div id=\"box\" style=\"display:flex;transition:transform .35s\"></div>"
                + "<div id=\"dots\" style=\"display:flex;gap:6px;justify-content:center;padding:10px\"></div></div>\n"
                + "<div class=\"card\"><div class=\"row\"><button class=\"ghost\" id=\"prev\">上一张</button>"
                + "<button id=\"next\" style=\"flex:1\">下一张</button></div></div>\n"
                + "<script>\n"
                + "var colors=['#2f6bff','#1f9d63','#7b5cff','#e07b12'],names=['第一张','第二张','第三张','第四张'];\n"
                + "var box=document.getElementById('box'),dots=document.getElementById('dots'),idx=0;\n"
                + "for(var i=0;i<colors.length;i++){var d=document.createElement('div');\n"
                + " d.style.minWidth='100%';d.style.height='180px';d.style.background=colors[i];d.style.color='#fff';\n"
                + " d.style.display='flex';d.style.alignItems='center';d.style.justifyContent='center';d.style.fontSize='18px';\n"
                + " d.textContent=names[i];box.appendChild(d);\n"
                + " var dot=document.createElement('span');dot.style.width='7px';dot.style.height='7px';dot.style.borderRadius='50%';\n"
                + " dot.style.background='#d8dce5';dots.appendChild(dot);}\n"
                + "function go(i){idx=(i+colors.length)%colors.length;box.style.transform='translateX(-'+(idx*100)+'%)';\n"
                + " for(var k=0;k<dots.children.length;k++)dots.children[k].style.background=k===idx?'#2f6bff':'#d8dce5';}\n"
                + "document.getElementById('next').onclick=function(){go(idx+1);};\n"
                + "document.getElementById('prev').onclick=function(){go(idx-1);};\n"
                + "var auto=setInterval(function(){go(idx+1);},3200);\n"
                + "box.addEventListener('touchstart',function(){clearInterval(auto);});\n"
                + "go(0);\n</script>\n" + TAIL;
    }
}