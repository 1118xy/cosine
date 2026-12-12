package top.cosine.editor;

import android.content.Context;

/** 新建工程时的框架模板。 */
public final class Templates {

    public static final String DEFAULT = "默认框架";

    public static final String[] FRAMEWORKS = new String[]{
            DEFAULT,
            "音乐播放器",
            "空白 HTML",
            "Vue 3",
            "React 18",
            "Bootstrap 5",
            "Tailwind CSS",
            "jQuery",
            "Alpine.js",
            "Three.js",
            "Chart.js",
            "抽奖转盘",
            "猜数字",
            "打地鼠",
            "番茄钟"
    };

    /** 框架分组，新建工程时按组显示按钮。 */
    public static final String[][] GROUPS = new String[][]{
            {"网页框架", "默认框架", "空白 HTML", "Vue 3", "React 18", "Bootstrap 5",
                    "Tailwind CSS", "jQuery", "Alpine.js", "Three.js", "Chart.js"},
            {"娱乐", "文件转链接", "音乐播放器", "抽奖转盘", "猜数字", "打地鼠", "番茄钟"}
    };

    private Templates() {}

    /** 音乐播放器模板：单文件、自己选歌、支持 lrc 歌词按时间轴逐句高亮，不内置音乐。 */
    public static String musicPlayer(String name) {
        String safe = name == null ? "音乐播放器" : name.replace("<", "").replace(">", "");
        return ""
                + "<!DOCTYPE html>\n"
                + "<html lang=\"zh-CN\">\n"
                + "<head>\n"
                + "<meta charset=\"UTF-8\">\n"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,viewport-fit=cover\">\n"
                + "<title>\" + safe + \"</title>\n"
                + "<style>\n"
                + ":root{--bg:#f6f7fb;--card:#ffffff;--line:#e5e9f2;--text:#141821;--sub:#6b7280;--acc:#2f6bff}\n"
                + "@media (prefers-color-scheme:dark){:root{--bg:#0e1116;--card:#161b23;--line:#232a35;--text:#e8edf6;--sub:#8b95a7;--acc:#5b8cff}}\n"
                + "*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}\n"
                + "body{margin:0;background:var(--bg);color:var(--text);padding:18px;font-family:-apple-system,'PingFang SC','Microsoft YaHei',sans-serif}\n"
                + ".card{background:var(--card);border:1px solid var(--line);border-radius:18px;padding:18px;max-width:600px;margin:0 auto}\n"
                + "h1{font-size:17px;margin:0 0 6px}\n"
                + ".hint{font-size:12px;color:var(--sub);line-height:1.6}\n"
                + ".row{display:flex;gap:10px;align-items:center;flex-wrap:wrap;margin-top:12px}\n"
                + "button,input[type=file]::file-selector-button{font:inherit;font-size:13px;padding:9px 14px;border-radius:12px;border:1px solid var(--line);background:transparent;color:var(--text)}\n"
                + "button.primary{background:var(--acc);border-color:var(--acc);color:#fff}\n"
                + "button.on{border-color:var(--acc);color:var(--acc)}\n"
                + "input[type=range]{width:100%;margin-top:14px}\n"
                + "input[type=text]{flex:1;min-width:0;font:inherit;font-size:13px;padding:9px 12px;border-radius:12px;border:1px solid var(--line);background:transparent;color:var(--text)}\n"
                + "input[type=file]{font-size:12px;color:var(--sub);max-width:100%}\n"
                + ".time{display:flex;justify-content:space-between;font-size:11px;color:var(--sub);margin-top:6px}\n"
                + "#lyrics{height:230px;overflow:auto;margin-top:14px;text-align:center;line-height:1.9;font-size:14px;color:var(--sub);scroll-behavior:smooth}\n"
                + "#lyrics p{margin:0;padding:6px 0;transition:color .12s ease}\n"
                + "#lyrics p.now{color:var(--acc);font-weight:600;font-size:16px}\n"
                + ".tag{font-size:11px;color:var(--sub);margin-top:4px}\n"
                + "</style>\n"
                + "</head>\n"
                + "<body>\n"
                + "<div class=\"card\">\n"
                + "  <h1>\" + safe + \"</h1>\n"
                + "  <div class=\"hint\">点下面挑一个手机里的音频就能播放。工程里不再内置任何音乐，也不会把文件复制进项目。</div>\n"
                + "  <div class=\"row\"><input type=\"file\" id=\"file\" accept=\"audio/*,video/*\"></div>\n"
                + "  <div class=\"row\"><span class=\"tag\">手动换一首：上面这个</span></div>\n"
                + "  <div class=\"row\"><input type=\"text\" id=\"url\" placeholder=\"音频直链，可不填\"><button id=\"load\">加载</button></div>\n"
                + "  <div class=\"row\">\n"
                + "    <button id=\"play\" class=\"primary\">播放</button>\n"
                + "    <button id=\"save\">保存音频</button>\n"
                + "    <span class=\"tag\" id=\"name\">未选择</span>\n"
                + "  </div>\n"
                + "  <input type=\"range\" id=\"seek\" min=\"0\" max=\"1000\" value=\"0\">\n"
                + "  <div class=\"time\"><span id=\"cur\">00:00</span><span id=\"dur\">00:00</span></div>\n"
                + "  <div class=\"row\" id=\"rates\"></div>\n"
                + "  <div class=\"row\"><input type=\"file\" id=\"lrcFile\" accept=\".lrc,text/plain\"><span class=\"tag\">选 lrc 歌词文件，可选</span></div>\n"
                + "  <div id=\"lyrics\"><p>还没有歌词</p></div>\n"
                + "</div>\n"
                + "<audio id=\"au\" preload=\"metadata\"></audio>\n"
                + "<script>\n"
                + "var au=document.getElementById('au');\n"
                + "var btnPlay=document.getElementById('play');\n"
                + "var seek=document.getElementById('seek');\n"
                + "var curEl=document.getElementById('cur');\n"
                + "var durEl=document.getElementById('dur');\n"
                + "var nameEl=document.getElementById('name');\n"
                + "var box=document.getElementById('lyrics');\n"
                + "var ratesEl=document.getElementById('rates');\n"
                + "var lastUrl=null;\n"
                + "var lines=[];\n"
                + "var nowIndex=-1;\n"
                + "\n"
                + "function fmt(t){ if(!isFinite(t)||t<0) t=0; var m=Math.floor(t/60); var s=Math.floor(t%60); return (m<10?'0':'')+m+':'+(s<10?'0':'')+s; }\n"
                + "\n"
                + "function setSource(src,name){\n"
                + "  if(lastUrl){ try{ URL.revokeObjectURL(lastUrl); }catch(e){} lastUrl=null; }\n"
                + "  au.pause(); au.removeAttribute('src'); au.load();\n"
                + "  nowIndex=-1;\n"
                + "  au.src=src; nameEl.textContent=name||'已加载';\n"
                + "  if(src.indexOf('blob:')===0) lastUrl=src;\n"
                + "}\n"
                + "\n"
                + "document.getElementById('file').onchange=function(e){\n"
                + "  var f=e.target.files&&e.target.files[0]; if(!f) return;\n"
                + "  window.__userPicked=true;\n"
                + "  setSource(URL.createObjectURL(f), f.name);\n"
                + "  window.__file=f;\n"
                + "};\n"
                + "\n"
                + "document.getElementById('load').onclick=function(){\n"
                + "  var u=document.getElementById('url').value.trim();\n"
                + "  if(!u){ return; }\n"
                + "  window.__file=null;\n"
                + "  setSource(u,'网络音频');\n"
                + "};\n"
                + "\n"
                + "btnPlay.onclick=function(){\n"
                + "  if(!au.src){ return; }\n"
                + "  if(au.paused){ au.play(); } else { au.pause(); }\n"
                + "};\n"
                + "\n"
                + "au.onplay=function(){ btnPlay.textContent='暂停'; startTick(); };\n"
                + "au.onpause=function(){ btnPlay.textContent='播放'; };\n"
                + "au.onended=function(){ btnPlay.textContent='播放'; };\n"
                + "\n"
                + "au.onloadedmetadata=function(){ durEl.textContent=fmt(au.duration); };\n"
                + "au.ontimeupdate=function(){\n"
                + "  if(au.duration>0){ seek.value=Math.round(au.currentTime*1000/au.duration); }\n"
                + "  curEl.textContent=fmt(au.currentTime);\n"
                + "};\n"
                + "\n"
                + "seek.oninput=function(){\n"
                + "  if(au.duration>0){ au.currentTime=au.duration*seek.value/1000; }\n"
                + "};\n"
                + "\n"
                + "var speeds=[0.5,0.75,1,1.25,1.5,2];\n"
                + "speeds.forEach(function(v){\n"
                + "  var b=document.createElement('button');\n"
                + "  b.textContent=v+'x';\n"
                + "  b.onclick=function(){\n"
                + "    au.playbackRate=v;\n"
                + "    au.preservesPitch=true;\n"
                + "    Array.prototype.forEach.call(ratesEl.children,function(x){ x.className=''; });\n"
                + "    b.className='on';\n"
                + "  };\n"
                + "  if(v===1) b.className='on';\n"
                + "  ratesEl.appendChild(b);\n"
                + "});\n"
                + "\n"
                + "function parseLrc(text){\n"
                + "  var out=[];\n"
                + "  var rows=text.split(/\\r?\\n/);\n"
                + "  for(var i=0;i<rows.length;i++){\n"
                + "    var line=rows[i];\n"
                + "    var stamps=[];\n"
                + "    var re=/\\[(\\d{1,2}):(\\d{1,2})(?:[.:](\\d{1,3}))?\\]/g;\n"
                + "    var m;\n"
                + "    while((m=re.exec(line))!==null){\n"
                + "      var ms=0;\n"
                + "      if(m[3]){ ms=parseInt(m[3],10); if(m[3].length===2) ms*=10; if(m[3].length===1) ms*=100; }\n"
                + "      stamps.push(parseInt(m[1],10)*60+parseInt(m[2],10)+ms/1000);\n"
                + "    }\n"
                + "    var words=line.replace(re,'').trim();\n"
                + "    if(!stamps.length||!words) continue;\n"
                + "    for(var k=0;k<stamps.length;k++) out.push({t:stamps[k],s:words});\n"
                + "  }\n"
                + "  out.sort(function(a,b){ return a.t-b.t; });\n"
                + "  return out;\n"
                + "}\n"
                + "\n"
                + "function renderLrc(text){\n"
                + "  lines=parseLrc(text);\n"
                + "  box.innerHTML='';\n"
                + "  if(!lines.length){ box.innerHTML='<p>歌词里没有时间轴，无法逐句同步</p>'; return; }\n"
                + "  for(var i=0;i<lines.length;i++){\n"
                + "    var p=document.createElement('p');\n"
                + "    p.textContent=lines[i].s;\n"
                + "    p.dataset.i=i;\n"
                + "    box.appendChild(p);\n"
                + "  }\n"
                + "  nowIndex=-1;\n"
                + "}\n"
                + "\n"
                + "document.getElementById('lrcFile').onchange=function(e){\n"
                + "  var f=e.target.files&&e.target.files[0]; if(!f) return;\n"
                + "  var r=new FileReader();\n"
                + "  r.onload=function(){ renderLrc(String(r.result)); };\n"
                + "  r.readAsText(f,'UTF-8');\n"
                + "};\n"
                + "\n"
                + "function highlight(t){\n"
                + "  if(!lines.length) return;\n"
                + "  var idx=-1;\n"
                + "  var lo=0,hi=lines.length-1;\n"
                + "  while(lo<=hi){\n"
                + "    var mid=(lo+hi)>>1;\n"
                + "    if(lines[mid].t<=t){ idx=mid; lo=mid+1; } else { hi=mid-1; }\n"
                + "  }\n"
                + "  if(idx===nowIndex) return;\n"
                + "  nowIndex=idx;\n"
                + "  var ps=box.children;\n"
                + "  for(var i=0;i<ps.length;i++){\n"
                + "    if(i===idx){ ps[i].className='now'; } else { ps[i].className=''; }\n"
                + "  }\n"
                + "  if(idx>=0&&ps[idx]){\n"
                + "    var target=ps[idx].offsetTop-box.clientHeight/2+ps[idx].offsetHeight/2;\n"
                + "    if(target<0) target=0;\n"
                + "    box.scrollTop=target;\n"
                + "  }\n"
                + "}\n"
                + "\n"
                + "var ticking=false;\n"
                + "function startTick(){\n"
                + "  if(ticking) return;\n"
                + "  ticking=true;\n"
                + "  function loop(){\n"
                + "    if(au.paused){ ticking=false; return; }\n"
                + "    highlight(au.currentTime);\n"
                + "    requestAnimationFrame(loop);\n"
                + "  }\n"
                + "  requestAnimationFrame(loop);\n"
                + "}\n"
                + "\n"
                + "document.getElementById('save').onclick=function(){\n"
                + "  if(!au.src){ return; }\n"
                + "  var a=document.createElement('a');\n"
                + "  a.href=au.src;\n"
                + "  var f=window.__file;\n"
                + "  a.download=(f&&f.name)?f.name:(nameEl.textContent||'audio')+'.mp3';\n"
                + "  document.body.appendChild(a); a.click(); document.body.removeChild(a);\n"
                + "};\n"
                + "\n"
                + "function loadLrcText(t){\n"
                + "  if(t&&t.indexOf('[')>=0){ renderLrc(t); }\n"
                + "}\n"
                + "\n"
                + "window.addEventListener('pagehide',function(){\n"
                + "  au.pause(); au.removeAttribute('src'); au.load();\n"
                + "  if(lastUrl){ try{ URL.revokeObjectURL(lastUrl); }catch(e){} }\n"
                + "});\n"
                + "</script>\n"
                + "</body>\n"
                + "</html>\n"
                + "\n";
    }

    /** 文件转链接：把本地文件转成 data URL 或 blob 链接，能直接粘进 HTML 用。 */
    public static String fileLink(String name) {
        String safe = name == null ? "文件转链接" : name.replace("<", "").replace(">", "");
        return join(
                "<!DOCTYPE html>",
                "<html lang=\"zh-CN\">",
                "<head>",
                "<meta charset=\"UTF-8\">",
                "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">",
                "<title>" + safe + "</title>",
                "<style>",
                "*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}",
                "body{margin:0;background:#f6f7fb;color:#141821;padding:18px;font-family:-apple-system,'PingFang SC','Microsoft YaHei',sans-serif}",
                "@media (prefers-color-scheme:dark){body{background:#0e1116;color:#e8edf6}.card{background:#161b23;border-color:#232a35}.out{background:#0e1116;color:#c8d2e4}}",
                ".card{background:#fff;border:1px solid #e5e9f2;border-radius:18px;padding:18px;max-width:640px;margin:0 auto}",
                "h1{font-size:17px;margin:0 0 6px}",
                ".hint{font-size:12px;color:#6b7280;line-height:1.7}",
                ".row{display:flex;gap:10px;align-items:center;flex-wrap:wrap;margin-top:12px}",
                "button,input[type=file]::file-selector-button{font:inherit;font-size:13px;padding:9px 14px;border-radius:12px;border:1px solid #e5e9f2;background:transparent;color:inherit}",
                "button.primary{background:#2f6bff;border-color:#2f6bff;color:#fff}",
                ".out{width:100%;height:110px;margin-top:10px;font-family:ui-monospace,Menlo,monospace;font-size:11px;line-height:1.5;padding:10px;border-radius:12px;border:1px solid #e5e9f2;background:#fbfcfe;color:#3b4352;word-break:break-all}",
                ".meta{font-size:12px;color:#6b7280;margin-top:8px;line-height:1.7}",
                ".prev{margin-top:12px}",
                ".prev img,.prev video{max-width:100%;border-radius:12px}",
                ".warn{color:#d64545}",
                "</style>",
                "</head>",
                "<body>",
                "<div class=\"card\">",
                "<h1>" + safe + "</h1>",
                "<div class=\"hint\">选一个文件，下面直接给出能粘进代码里的链接。图片、音频、视频可以当场预览。</div>",
                "<div class=\"row\"><input type=\"file\" id=\"f\"></div>",
                "<div class=\"meta\" id=\"meta\">还没有选择文件</div>",
                "<div class=\"prev\" id=\"prev\"></div>",
                "<div class=\"row\">",
                "<button class=\"primary\" id=\"copy\">复制链接</button>",
                "<button id=\"short\">改成长链接</button>",
                "<button id=\"clear\">清空</button>",
                "</div>",
                "<textarea class=\"out\" id=\"out\" readonly placeholder=\"链接会显示在这里\"></textarea>",
                "<div class=\"meta\">data URL 会把文件内容整段编进代码，1 MB 的文件大约变成 1.4 MB 文本，图片建议先压缩。长链接是本地生成的，只在这次打开时有效。</div>",
                "</div>",
                "<script>",
                "var inp=document.getElementById('f');",
                "var meta=document.getElementById('meta');",
                "var prev=document.getElementById('prev');",
                "var out=document.getElementById('out');",
                "var cur=null, objUrl=null;",
                "function kb(n){ if(n<1024) return n+' B'; if(n<1048576) return (n/1024).toFixed(1)+' KB'; return (n/1048576).toFixed(2)+' MB'; }",
                "inp.onchange=function(e){",
                "  var f=e.target.files&&e.target.files[0]; if(!f) return;",
                "  if(objUrl){ try{ URL.revokeObjectURL(objUrl); }catch(x){} objUrl=null; }",
                "  cur=f; prev.innerHTML=''; out.value='';",
                "  meta.textContent=f.name+' · '+kb(f.size)+' · '+(f.type||'未知类型');",
                "  var r=new FileReader();",
                "  r.onload=function(){",
                "    var d=String(r.result);",
                "    out.value=d;",
                "    if(f.size>2097152){ meta.innerHTML+='<span class=\"warn\"> · 超过 2 MB，粘进代码会比较卡</span>'; }",
                "    var t=f.type||'';",
                "    if(t.indexOf('image/')===0){ prev.innerHTML='<img alt=\"\" src=\"'+d+'\">'; }",
                "    else if(t.indexOf('audio/')===0){ prev.innerHTML='<audio controls style=\"width:100%\" src=\"'+d+'\"></audio>'; }",
                "    else if(t.indexOf('video/')===0){ prev.innerHTML='<video controls style=\"width:100%\" src=\"'+d+'\"></video>'; }",
                "  };",
                "  r.readAsDataURL(f);",
                "};",
                "document.getElementById('short').onclick=function(){",
                "  if(!cur){ return; }",
                "  if(objUrl){ try{ URL.revokeObjectURL(objUrl); }catch(x){} }",
                "  objUrl=URL.createObjectURL(cur);",
                "  out.value=objUrl;",
                "};",
                "document.getElementById('clear').onclick=function(){",
                "  cur=null; inp.value=''; out.value=''; prev.innerHTML='';",
                "  if(objUrl){ try{ URL.revokeObjectURL(objUrl); }catch(x){} objUrl=null; }",
                "  meta.textContent='还没有选择文件';",
                "};",
                "document.getElementById('copy').onclick=function(){",
                "  if(!out.value){ return; }",
                "  out.select();",
                "  var ok=false;",
                "  try{ ok=document.execCommand('copy'); }catch(x){}",
                "  if(!ok&&navigator.clipboard){ navigator.clipboard.writeText(out.value); }",
                "  meta.textContent=ok?'已复制到剪贴板':'长按上面文本框手动复制';",
                "};",
                "</script>",
                "</body>",
                "</html>");
    }

    /** 1.14.0 起不再内置示例音乐与封面，工程里只保留一个空的 music 目录占位。 */
    public static void copyMusic(Context c, java.io.File projectDir) {
        try {
            Store.ensure(new java.io.File(projectDir, "music"));
        } catch (Throwable ignored) { }
    }

    private static void copyAsset(Context c, String name, java.io.File out) throws Exception {
        java.io.InputStream in = c.getAssets().open(name);
        java.io.FileOutputStream fo = new java.io.FileOutputStream(out);
        byte[] b = new byte[8192];
        int r;
        while ((r = in.read(b)) > 0) fo.write(b, 0, r);
        fo.close();
        in.close();
    }

    /** 每个框架自带的新手指引：选择器、标题、说明。 */
    public static String guideJson(String framework) {
        String fw = framework == null ? "" : framework;
        StringBuilder b = new StringBuilder();
        b.append("{\"items\":[");
        if ("文件转链接".equals(fw)) {
            item(b, "#f", "选择文件", "点这里挑一个文件，图片、音频、视频、文本都可以，选完自动转成链接。");
            item(b, "#out", "链接框", "这里显示转换结果。data URL 能直接粘进 img 的 src 或 a 的 href，离线也能用。");
            item(b, "#copy", "复制链接", "点一下把整段链接复制走，粘到代码编辑器里即可。");
            item(b, "#short", "改成长链接", "生成一段更短的本地链接，适合临时测试，页面关掉就失效。");
            item(b, "#prev", "预览区", "图片、音频、视频会在这里直接显示，用来确认文件本身就是你要的那个。");
        } else if ("音乐播放器".equals(fw)) {
            item(b, "#file", "选择音频", "点这里从手机里挑一个音频文件，选完直接播放。文件不会复制进工程，只在这次打开时生效。");
            item(b, "#play", "播放控制", "播放与暂停。进度条可以拖动，下面还有 0.5x 到 2x 的变速按钮。");
            item(b, "#lrcFile", "歌词文件", "选 .lrc 歌词，带时间轴才会逐句高亮；纯文本歌词只能整段显示。");
            item(b, "#lyrics", "歌词区", "正在唱的那一句会变色加粗，随播放进度自动滚动。");
        } else if ("抽奖转盘".equals(fw)) {
            item(b, "#wheel", "转盘", "八格转盘，用 CSS 渐变画的，改颜色就改这段 conic-gradient。");
            item(b, "#go", "开始抽奖", "点一下随机转 5 圈，停下后显示结果。prizes 数组里就是奖项文字。");
            item(b, "#tip", "结果", "这里显示抽到的奖项，想改奖项名称就改脚本里的 prizes。");
        } else if ("猜数字".equals(fw)) {
            item(b, "#num", "输入框", "输入 1 到 100 的整数，点确定提交。");
            item(b, "#ok", "确定", "判断大小并扣一次机会，一共 7 次。");
            item(b, "#tip", "提示", "显示太大了、太小了、还剩几次，或者答案。");
            item(b, "#again", "重新开始", "换一个随机答案，机会重置为 7 次。");
        } else if ("打地鼠".equals(fw)) {
            item(b, "#grid", "九宫格", "九个洞，地鼠随机冒出来，点中加分。");
            item(b, "#score", "得分", "点中一次加一分。");
            item(b, "#time", "倒计时", "每局 30 秒，时间到自动结算。");
            item(b, "#start", "开始游戏", "重置分数和倒计时，开始刷地鼠。");
        } else if ("番茄钟".equals(fw)) {
            item(b, "#clock", "倒计时", "大字显示剩余时间，专注 25 分钟、休息 5 分钟。");
            item(b, "#toggle", "开始暂停", "开始后按钮变成暂停，可以随时停。");
            item(b, "#mode", "切换模式", "在专注和休息之间切换，切换会重置计时。");
            item(b, "#reset", "重置", "把当前模式的时间恢复到满。");
        } else {
            item(b, "h1", "标题", "页面的大标题，改这里的文字就能换名字。");
            item(b, ".card", "内容卡片", "页面主体内容都放在这张卡片里，里面的文字和按钮可以直接改。");
            item(b, "body", "页面背景", "背景色在 style 里的 body 规则，改 background 就能换配色。");
        }
        b.append("]}");
        return b.toString();
    }

    private static void item(StringBuilder b, String sel, String title, String text) {
        if (b.charAt(b.length() - 1) != '[') b.append(',');
        b.append("{\"sel\":\"").append(esc(sel))
                .append("\",\"title\":\"").append(esc(title))
                .append("\",\"text\":\"").append(esc(text)).append("\"}");
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ");
    }

    private static String join(String... lines) {
        // String.join 是 API 26，安卓 5 上没有，自己拼
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) sb.append('\n');
            sb.append(lines[i]);
        }
        return sb.append('\n').toString();
    }

    private static String head(String title) {
        return join(
                "<!DOCTYPE html>",
                "<html lang=\"zh-CN\">",
                "<head>",
                "<meta charset=\"UTF-8\">",
                "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no\">",
                "<title>" + title + "</title>",
                "<style>",
                "*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}",
                "body{margin:0;min-height:100vh;font-family:-apple-system,'PingFang SC','Microsoft YaHei',sans-serif;",
                "background:#0f1115;color:#e8eaf0;display:flex;flex-direction:column;align-items:center;justify-content:center;padding:20px}",
                "h1{font-size:20px;margin:0 0 14px;letter-spacing:1px}",
                ".card{width:100%;max-width:420px;background:#171a20;border:1px solid #262b36;border-radius:18px;padding:20px}",
                ".btn{appearance:none;border:0;border-radius:12px;padding:13px 18px;font-size:15px;font-weight:600;",
                "background:#2f6bff;color:#fff;cursor:pointer;width:100%}",
                ".btn:active{opacity:.85}",
                ".btn.ghost{background:transparent;border:1px solid #333a48;color:#c8cede}",
                ".tip{font-size:13px;color:#8c93a3;margin-top:12px;text-align:center;min-height:20px;line-height:1.5}",
                "</style>",
                "</head>",
                "<body>");
    }

    /** 抽奖转盘。 */
    public static String wheel(String name) {
        String title = name == null ? "抽奖转盘" : name;
        return head(title) + join(
                "<h1>" + title + "</h1>",
                "<div class=\"card\">",
                "<div style=\"position:relative;width:100%;padding-top:100%\">",
                "<div id=\"wheel\" style=\"position:absolute;inset:0;border-radius:50%;border:8px solid #222835;",
                "background:conic-gradient(#2f6bff 0 45deg,#f0b429 45deg 90deg,#e0533d 90deg 135deg,#2fa26b 135deg 180deg,",
                "#7b5cff 180deg 225deg,#2f6bff 225deg 270deg,#f0b429 270deg 315deg,#e0533d 315deg 360deg);",
                "transition:transform 4s cubic-bezier(.17,.67,.12,1)\"></div>",
                "<div style=\"position:absolute;left:50%;top:50%;transform:translate(-50%,-50%);width:64px;height:64px;",
                "border-radius:50%;background:#171a20;border:3px solid #333a48;display:flex;align-items:center;",
                "justify-content:center;font-size:12px;color:#8c93a3\">GO</div>",
                "<div style=\"position:absolute;left:50%;top:-6px;transform:translateX(-50%);width:0;height:0;",
                "border-left:11px solid transparent;border-right:11px solid transparent;border-top:22px solid #fff\"></div>",
                "</div>",
                "<div style=\"margin-top:18px\"><button class=\"btn\" id=\"go\">开始抽奖</button></div>",
                "<div class=\"tip\" id=\"tip\">点一下，看看转到哪一格</div>",
                "</div>",
                "<script>",
                "var prizes=['谢谢参与','优惠券','再来一次','一等奖','积分 10','小礼品','再试一次','二等奖'];",
                "var wheel=document.getElementById('wheel'),tip=document.getElementById('tip'),go=document.getElementById('go');",
                "var deg=0,busy=false;",
                "go.onclick=function(){",
                "  if(busy)return; busy=true;",
                "  var i=Math.floor(Math.random()*prizes.length);",
                "  var target=360*5+(360-deg%360)+ (360-i*45-22.5);",
                "  deg+=target;",
                "  wheel.style.transform='rotate('+deg+'deg)';",
                "  tip.textContent='转动中…';",
                "  setTimeout(function(){ tip.textContent='结果：'+prizes[i]; busy=false; },4100);",
                "};",
                "</script>",
                "</body>",
                "</html>");
    }

    /** 猜数字。 */
    public static String guess(String name) {
        String title = name == null ? "猜数字" : name;
        return head(title) + join(
                "<h1>" + title + "</h1>",
                "<div class=\"card\">",
                "<div class=\"tip\" style=\"margin:0 0 14px\">我想了一个 1 到 100 之间的整数，你猜是多少</div>",
                "<input id=\"num\" type=\"number\" inputmode=\"numeric\" placeholder=\"输入一个数字\"",
                " style=\"width:100%;padding:14px;border-radius:12px;border:1px solid #333a48;background:#11141a;color:#e8eaf0;font-size:16px;outline:none\">",
                "<div style=\"margin-top:12px\"><button class=\"btn\" id=\"ok\">确定</button></div>",
                "<div class=\"tip\" id=\"tip\">还剩 7 次机会</div>",
                "<div style=\"margin-top:10px\"><button class=\"btn ghost\" id=\"again\">重新开始</button></div>",
                "</div>",
                "<script>",
                "var target,left;",
                "var tip=document.getElementById('tip'),num=document.getElementById('num');",
                "function reset(){ target=Math.floor(Math.random()*100)+1; left=7; tip.textContent='还剩 7 次机会'; num.value=''; }",
                "reset();",
                "document.getElementById('ok').onclick=function(){",
                "  var v=parseInt(num.value,10);",
                "  if(!v||v<1||v>100){ tip.textContent='请输入 1 到 100 的整数'; return; }",
                "  left--;",
                "  if(v===target){ tip.textContent='猜对了，答案就是 '+target; return; }",
                "  if(left<=0){ tip.textContent='机会用完了，答案是 '+target; return; }",
                "  tip.textContent=(v<target?'太小了':'太大了')+'，还剩 '+left+' 次';",
                "  num.value='';",
                "};",
                "document.getElementById('again').onclick=reset;",
                "</script>",
                "</body>",
                "</html>");
    }

    /** 打地鼠。 */
    public static String mole(String name) {
        String title = name == null ? "打地鼠" : name;
        return head(title) + join(
                "<h1>" + title + "</h1>",
                "<div class=\"card\">",
                "<div style=\"display:flex;justify-content:space-between;font-size:14px;color:#8c93a3;margin-bottom:12px\">",
                "<span>得分 <b id=\"score\" style=\"color:#e8eaf0\">0</b></span><span>剩余 <b id=\"time\" style=\"color:#e8eaf0\">30</b> 秒</span></div>",
                "<div id=\"grid\" style=\"display:grid;grid-template-columns:repeat(3,1fr);gap:10px\"></div>",
                "<div style=\"margin-top:16px\"><button class=\"btn\" id=\"start\">开始游戏</button></div>",
                "</div>",
                "<script>",
                "var grid=document.getElementById('grid'),scoreEl=document.getElementById('score'),timeEl=document.getElementById('time');",
                "var score=0,time=30,playing=false,hole=null,timer=null,moleTimer=null;",
                "for(var i=0;i<9;i++){",
                "  var d=document.createElement('div');",
                "  d.style.cssText='padding-top:100%;position:relative;border-radius:16px;background:#11141a;border:1px solid #262b36';",
                "  d.dataset.i=i;",
                "  var m=document.createElement('div');",
                "  m.style.cssText='position:absolute;inset:22%;border-radius:50%;background:#8c6b3f;opacity:0;transition:opacity .12s';",
                "  d.appendChild(m);",
                "  d.onclick=function(){",
                "    if(!playing)return;",
                "    var m=this.firstChild;",
                "    if(m.style.opacity==='1'){ m.style.opacity='0'; score++; scoreEl.textContent=score; }",
                "  };",
                "  grid.appendChild(d);",
                "}",
                "function pop(){",
                "  var all=grid.children;",
                "  for(var i=0;i<all.length;i++) all[i].firstChild.style.opacity='0';",
                "  var k=Math.floor(Math.random()*9);",
                "  all[k].firstChild.style.opacity='1';",
                "}",
                "document.getElementById('start').onclick=function(){",
                "  if(playing)return;",
                "  playing=true; score=0; time=30; scoreEl.textContent=0; timeEl.textContent=30;",
                "  moleTimer=setInterval(pop,750);",
                "  timer=setInterval(function(){",
                "    time--; timeEl.textContent=time;",
                "    if(time<=0){ clearInterval(timer); clearInterval(moleTimer); playing=false; pop();",
                "      for(var i=0;i<grid.children.length;i++) grid.children[i].firstChild.style.opacity='0';",
                "      alert('时间到，得分 '+score); }",
                "  },1000);",
                "};",
                "</script>",
                "</body>",
                "</html>");
    }

    /** 番茄钟。 */
    public static String pomodoro(String name) {
        String title = name == null ? "番茄钟" : name;
        return head(title) + join(
                "<h1>" + title + "</h1>",
                "<div class=\"card\" style=\"text-align:center\">",
                "<div id=\"clock\" style=\"font-size:56px;font-weight:700;letter-spacing:2px;margin:10px 0 6px\">25:00</div>",
                "<div class=\"tip\" id=\"state\" style=\"margin:0 0 18px\">专注 25 分钟，休息 5 分钟</div>",
                "<button class=\"btn\" id=\"toggle\">开始</button>",
                "<div style=\"height:10px\"></div>",
                "<button class=\"btn ghost\" id=\"reset\">重置</button>",
                "<div style=\"height:10px\"></div>",
                "<button class=\"btn ghost\" id=\"mode\">切换到休息 5 分钟</button>",
                "</div>",
                "<script>",
                "var work=25*60,rest=5*60,total=work,left=work,running=false,timer=null,isWork=true;",
                "var clock=document.getElementById('clock'),state=document.getElementById('state');",
                "function fmt(s){ var m=Math.floor(s/60),x=s%60; return (m<10?'0':'')+m+':'+(x<10?'0':'')+x; }",
                "function draw(){ clock.textContent=fmt(left); }",
                "function tick(){",
                "  if(left>0){ left--; draw(); }",
                "  else {",
                "    clearInterval(timer); timer=null; running=false;",
                "    document.getElementById('toggle').textContent='开始';",
                "    state.textContent=isWork?'专注结束，休息一下':'休息结束，继续加油';",
                "    try{ if(navigator.vibrate) navigator.vibrate([200,100,200]); }catch(e){}",
                "  }",
                "}",
                "document.getElementById('toggle').onclick=function(){",
                "  if(running){ clearInterval(timer); timer=null; running=false; this.textContent='继续'; }",
                "  else { timer=setInterval(tick,1000); running=true; this.textContent='暂停'; }",
                "};",
                "document.getElementById('reset').onclick=function(){",
                "  clearInterval(timer); timer=null; running=false; left=total; draw();",
                "  document.getElementById('toggle').textContent='开始';",
                "  state.textContent=isWork?'专注 25 分钟，休息 5 分钟':'休息 5 分钟';",
                "};",
                "document.getElementById('mode').onclick=function(){",
                "  clearInterval(timer); timer=null; running=false;",
                "  isWork=!isWork; total=isWork?work:rest; left=total; draw();",
                "  this.textContent=isWork?'切换到休息 5 分钟':'切换到专注 25 分钟';",
                "  document.getElementById('toggle').textContent='开始';",
                "  state.textContent=isWork?'专注 25 分钟':'休息 5 分钟';",
                "};",
                "draw();",
                "</script>",
                "</body>",
                "</html>");
    }

    public static String html(String name, String pkg, String framework, Context c) {
        String fw = framework == null ? "" : framework;
        if ("文件转链接".equals(fw)) return fileLink(name);
        if ("音乐播放器".equals(fw)) return musicPlayer(name);
        if ("抽奖转盘".equals(fw)) return wheel(name);
        if ("猜数字".equals(fw)) return guess(name);
        if ("打地鼠".equals(fw)) return mole(name);
        if ("番茄钟".equals(fw)) return pomodoro(name);
        String head = ""
                + "<!DOCTYPE html>\n"
                + "<html lang=\"zh-CN\">\n"
                + "<head>\n"
                + "  <meta charset=\"UTF-8\">\n"
                + "  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n"
                + "  <title>" + name + "</title>\n";
        String style = ""
                + "  <style>\n"
                + "    * { box-sizing: border-box; }\n"
                + "    body {\n"
                + "      margin: 0;\n"
                + "      min-height: 100vh;\n"
                + "      font-family: -apple-system, 'Segoe UI', 'PingFang SC', 'Microsoft YaHei', sans-serif;\n"
                + "      background: #0f1115;\n"
                + "      color: #e8eaf0;\n"
                + "      display: flex;\n"
                + "      align-items: center;\n"
                + "      justify-content: center;\n"
                + "    }\n"
                + "    .card { padding: 32px; text-align: center; }\n"
                + "    h1 { font-size: 26px; margin: 0 0 8px; letter-spacing: 1px; }\n"
                + "    p { color: #8c93a3; font-size: 14px; margin: 4px 0; }\n"
                + "    .tag { display: inline-block; margin-top: 18px; padding: 6px 14px;\n"
                + "      border: 1px solid #2a2f3a; border-radius: 999px; font-size: 12px; color: #4c8dff; }\n"
                + "  </style>\n";

        String body;
        String extraHead = "";
        String extraBody = "";

        if ("Vue 3".equals(fw)) {
            extraHead = "  <script src=\"lib/vue.global.prod.js\"></script>\n";
            body = ""
                    + "  <div id=\"app\" class=\"card\">\n"
                    + "    <h1>{{ title }}</h1>\n"
                    + "    <p>Vue 3 工程已就绪</p>\n"
                    + "    <button class=\"tag\" @click=\"count++\">点击 {{ count }} 次</button>\n"
                    + "  </div>\n";
            extraBody = ""
                    + "  <script>\n"
                    + "    const { createApp } = Vue;\n"
                    + "    createApp({\n"
                    + "      data() {\n"
                    + "        return { title: '" + name + "', count: 0 };\n"
                    + "      }\n"
                    + "    }).mount('#app');\n"
                    + "  </script>\n";
        } else if ("React 18".equals(fw)) {
            extraHead = ""
                    + "  <script src=\"lib/react.production.min.js\"></script>\n"
                    + "  <script src=\"lib/react-dom.production.min.js\"></script>\n";
            body = "  <div id=\"app\"></div>\n";
            extraBody = ""
                    + "  <script>\n"
                    + "    const e = React.createElement;\n"
                    + "    function App() {\n"
                    + "      const [n, setN] = React.useState(0);\n"
                    + "      return e('div', { className: 'card' },\n"
                    + "        e('h1', null, '" + name + "'),\n"
                    + "        e('p', null, 'React 18 工程已就绪'),\n"
                    + "        e('button', { className: 'tag', onClick: () => setN(n + 1) }, '点击 ' + n + ' 次')\n"
                    + "      );\n"
                    + "    }\n"
                    + "    ReactDOM.createRoot(document.getElementById('app')).render(e(App));\n"
                    + "  </script>\n";
        } else if ("Bootstrap 5".equals(fw)) {
            extraHead = "  <link href=\"lib/bootstrap.min.css\" rel=\"stylesheet\">\n";
            body = ""
                    + "  <div class=\"card text-center p-4\">\n"
                    + "    <h1 class=\"mb-3\">" + name + "</h1>\n"
                    + "    <p class=\"text-secondary\">Bootstrap 5 工程已就绪</p>\n"
                    + "    <button class=\"btn btn-primary mt-3\">开始</button>\n"
                    + "  </div>\n";
        } else if ("Tailwind CSS".equals(fw)) {
            extraHead = "  <link href=\"lib/cosine-utilities.css\" rel=\"stylesheet\">\n";
            body = ""
                    + "  <div class=\"text-center p-8\">\n"
                    + "    <h1 class=\"text-3xl font-bold mb-2\">" + name + "</h1>\n"
                    + "    <p class=\"text-slate-400\">工具类样式已内置（本地，无需联网）</p>\n"
                    + "    <button class=\"mt-6 px-5 py-2 rounded-full bg-blue-500 text-white\">开始</button>\n"
                    + "  </div>\n";
        } else if ("jQuery".equals(fw)) {
            extraHead = "  <script src=\"lib/jquery.min.js\"></script>\n";
            body = ""
                    + "  <div class=\"card\">\n"
                    + "    <h1>" + name + "</h1>\n"
                    + "    <p>jQuery 工程已就绪</p>\n"
                    + "    <button class=\"tag\" id=\"btn\">点击 0 次</button>\n"
                    + "  </div>\n";
            extraBody = ""
                    + "  <script>\n"
                    + "    let n = 0;\n"
                    + "    $('#btn').on('click', function () {\n"
                    + "      n++;\n"
                    + "      $(this).text('点击 ' + n + ' 次');\n"
                    + "    });\n"
                    + "  </script>\n";
        } else if ("Alpine.js".equals(fw)) {
            extraHead = "  <script defer src=\"lib/alpine.min.js\"></script>\n";
            body = ""
                    + "  <div class=\"card\" x-data=\"{ n: 0 }\">\n"
                    + "    <h1>" + name + "</h1>\n"
                    + "    <p>Alpine.js 工程已就绪</p>\n"
                    + "    <button class=\"tag\" @click=\"n++\">点击 <span x-text=\"n\">0</span> 次</button>\n"
                    + "  </div>\n";
        } else if ("Three.js".equals(fw)) {
            extraHead = "  <script src=\"lib/three.min.js\"></script>\n";
            body = "  <canvas id=\"scene\"></canvas>\n";
            extraBody = ""
                    + "  <script>\n"
                    + "    const renderer = new THREE.WebGLRenderer({ canvas: document.getElementById('scene') });\n"
                    + "    renderer.setSize(window.innerWidth, window.innerHeight);\n"
                    + "    const scene = new THREE.Scene();\n"
                    + "    const camera = new THREE.PerspectiveCamera(60, window.innerWidth / window.innerHeight, 0.1, 100);\n"
                    + "    camera.position.z = 4;\n"
                    + "    const cube = new THREE.Mesh(new THREE.BoxGeometry(1.4, 1.4, 1.4),\n"
                    + "      new THREE.MeshNormalMaterial());\n"
                    + "    scene.add(cube);\n"
                    + "    (function loop() {\n"
                    + "      requestAnimationFrame(loop);\n"
                    + "      cube.rotation.x += 0.01;\n"
                    + "      cube.rotation.y += 0.013;\n"
                    + "      renderer.render(scene, camera);\n"
                    + "    })();\n"
                    + "  </script>\n";
        } else if ("Chart.js".equals(fw)) {
            extraHead = "  <script src=\"lib/chart.umd.min.js\"></script>\n";
            body = ""
                    + "  <div class=\"card\" style=\"width:92vw;max-width:520px\">\n"
                    + "    <h1>" + name + "</h1>\n"
                    + "    <p>Chart.js 工程已就绪</p>\n"
                    + "    <canvas id=\"chart\"></canvas>\n"
                    + "  </div>\n";
            extraBody = ""
                    + "  <script>\n"
                    + "    new Chart(document.getElementById('chart'), {\n"
                    + "      type: 'line',\n"
                    + "      data: {\n"
                    + "        labels: ['一', '二', '三', '四', '五'],\n"
                    + "        datasets: [{ label: '示例', data: [12, 19, 9, 15, 22],\n"
                    + "          borderColor: '#4c8dff', tension: 0.35 }]\n"
                    + "      },\n"
                    + "      options: { plugins: { legend: { labels: { color: '#8c93a3' } } } }\n"
                    + "    });\n"
                    + "  </script>\n";
        } else if ("空白 HTML".equals(fw)) {
            body = "  <div class=\"card\">\n    <h1>" + name + "</h1>\n  </div>\n";
        } else {
            body = ""
                    + "  <div class=\"card\">\n"
                    + "    <h1>" + name + "</h1>\n"
                    + "    <p>" + pkg + "</p>\n"
                    + "    <span class=\"tag\">cosine 工程</span>\n"
                    + "  </div>\n";
        }

        return head + extraHead + style + "</head>\n<body>\n" + body + extraBody + "</body>\n</html>\n";
    }

    /** 各框架需要的本地库文件（相对 assets/lib）。 */
    public static String[] libsFor(String framework) {
        String fw = framework == null ? "" : framework;
        if ("Vue 3".equals(fw)) return new String[]{"vue.global.prod.js"};
        if ("React 18".equals(fw))
            return new String[]{"react.production.min.js", "react-dom.production.min.js"};
        if ("Bootstrap 5".equals(fw)) return new String[]{"bootstrap.min.css"};
        if ("Tailwind CSS".equals(fw)) return new String[]{"cosine-utilities.css"};
        if ("jQuery".equals(fw)) return new String[]{"jquery.min.js"};
        if ("Alpine.js".equals(fw)) return new String[]{"alpine.min.js"};
        if ("Three.js".equals(fw)) return new String[]{"three.min.js"};
        if ("Chart.js".equals(fw)) return new String[]{"chart.umd.min.js"};
        return new String[0];
    }

    /** 把框架所需的本地库复制到工程 lib 目录，保证断网也能打开。 */
    public static void copyLibs(Context c, java.io.File projectDir, String framework) {
        String[] names = libsFor(framework);
        if (names.length == 0) return;
        java.io.File libDir = new java.io.File(projectDir, "lib");
        Store.ensure(libDir);
        for (String name : names) {
            java.io.File out = new java.io.File(libDir, name);
            if (out.exists() && out.length() > 0) continue;
            try {
                java.io.InputStream in = c.getAssets().open("lib/" + name);
                java.io.OutputStream os = new java.io.FileOutputStream(out);
                byte[] buf = new byte[8192];
                int r;
                while ((r = in.read(buf)) > 0) os.write(buf, 0, r);
                in.close();
                os.close();
            } catch (Exception ignored) {
            }
        }
    }

    public static String thirdPage(String name, String pkg, Context c) {
        return ""
                + "<!DOCTYPE html>\n"
                + "<html lang=\"zh-CN\">\n"
                + "<head>\n"
                + "  <meta charset=\"UTF-8\">\n"
                + "  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n"
                + "  <title>" + name + " - 网页</title>\n"
                + "  <style>\n"
                + "    body { margin: 0; padding: 24px; background: #0f1115; color: #e8eaf0;\n"
                + "      font-family: -apple-system, 'PingFang SC', sans-serif; }\n"
                + "    h2 { font-size: 18px; }\n"
                + "    p { color: #8c93a3; font-size: 14px; line-height: 1.7; }\n"
                + "  </style>\n"
                + "</head>\n"
                + "<body>\n"
                + "  <h2>附加网页</h2>\n"
                + "  <p>该页面属于工程 " + name + "（" + pkg + "），可用于放置说明页、二级页面等内容。</p>\n"
                + "</body>\n"
                + "</html>\n";
    }

    /** 新手测试示例：清空当前代码后加载。 */
    public static String beginnerSample() {
        return "<!DOCTYPE html>\n<html lang=\"zh-CN\">\n<head>\n"
                + "  <meta charset=\"UTF-8\">\n"
                + "  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n"
                + "  <title>新手测试</title>\n"
                + "  <style>\n"
                + "    body { margin:0; min-height:100vh; background:#f6f8fc; color:#10131a;"
                + "      font-family:system-ui, sans-serif; display:flex; align-items:center;"
                + "      justify-content:center; padding:24px; }\n"
                + "    .card { background:#fff; border:1px solid #e4e8ef; border-radius:18px;"
                + "      padding:28px 24px; max-width:420px; width:100%; text-align:center; }\n"
                + "    h1 { font-size:24px; margin:0 0 10px; color:#2f6bff; }\n"
                + "    p { color:#5b6272; font-size:14px; line-height:1.7; margin:0 0 20px; }\n"
                + "    button { padding:12px 28px; border:none; border-radius:999px; background:#2f6bff;"
                + "      color:#fff; font-size:15px; }\n"
                + "    .out { margin-top:16px; font-size:13px; color:#2f6bff; min-height:18px; }\n"
                + "  </style>\n</head>\n<body>\n"
                + "  <div class=\"card\">\n"
                + "    <h1>新手测试</h1>\n"
                + "    <p>如果你能看到这个页面，说明编辑器和预览都已经正常工作。</p>\n"
                + "    <button id=\"btn\">点我测试</button>\n"
                + "    <div class=\"out\" id=\"out\"></div>\n"
                + "  </div>\n"
                + "  <script>\n"
                + "    var n = 0;\n"
                + "    document.getElementById(\"btn\").addEventListener(\"click\", function () {\n"
                + "      n++;\n"
                + "      document.getElementById(\"out\").textContent = \"已点击 \" + n + \" 次，交互正常\";\n"
                + "    });\n"
                + "  </script>\n</body>\n</html>\n";
    }

    /** 分档示例分类。 */
    public static String[] testCategories() {
        return new String[]{"游戏", "生活", "娱乐", "其他"};
    }

    /** 某分类下的示例名称。 */
    public static String[] testExamples(String category) {
        if ("游戏".equals(category)) {
            return new String[]{"点击计数", "猜数字", "颜色猜谜"};
        }
        if ("生活".equals(category)) {
            return new String[]{"待办清单", "简易计算器", "备忘卡片"};
        }
        if ("娱乐".equals(category)) {
            return new String[]{"搞笑段子", "抽象短句", "小剧场", "运气转盘"};
        }
        return new String[]{"表单示例", "文字排版", "图片占位"};
    }

    /** 某示例对应的 HTML。 */
    public static String testExampleHtml(String category, String name) {
        String title = category + " · " + name;
        String body;
        if ("点击计数".equals(name)) {
            body = "<button id=\"b\">点击计数</button><div id=\"o\">0</div>"
                    + "<script>var n=0;document.getElementById('b').onclick=function(){n++;document.getElementById('o').textContent=n;};</script>";
        } else if ("猜数字".equals(name)) {
            body = "<p>猜数字示例：输入 1 到 10 的数字</p><input id=\"i\" type=\"number\">"
                    + "<button id=\"b\">猜</button><div id=\"o\"></div>"
                    + "<script>var t=Math.floor(Math.random()*10)+1;document.getElementById('b').onclick=function(){var v=+document.getElementById('i').value;document.getElementById('o').textContent=v===t?'猜对了':'再试一次';};</script>";
        } else if ("颜色猜谜".equals(name)) {
            body = "<p>点按钮换颜色</p><button id=\"b\">换颜色</button><div id=\"o\" style=\"width:120px;height:120px;border-radius:16px;margin-top:12px\"></div>"
                    + "<script>var cs=['#2f6bff','#2f855a','#b7791f','#d64545','#7c3aed'];var i=0;document.getElementById('b').onclick=function(){i=(i+1)%cs.length;document.getElementById('o').style.background=cs[i];};</script>";
        } else if ("待办清单".equals(name)) {
            body = "<input id=\"i\" placeholder=\"输入事项\"><button id=\"b\">添加</button><ul id=\"l\"></ul>"
                    + "<script>document.getElementById('b').onclick=function(){var v=document.getElementById('i').value.trim();if(!v)return;var li=document.createElement('li');li.textContent=v;document.getElementById('l').appendChild(li);document.getElementById('i').value='';};</script>";
        } else if ("简易计算器".equals(name)) {
            body = "<input id=\"a\" type=\"number\"> <input id=\"b\" type=\"number\">"
                    + "<button id=\"b2\">相加</button><div id=\"o\"></div>"
                    + "<script>document.getElementById('b2').onclick=function(){var x=+document.getElementById('a').value,y=+document.getElementById('b').value;document.getElementById('o').textContent='结果：'+(x+y);};</script>";
        } else if ("备忘卡片".equals(name)) {
            body = "<p>在这里写下一条备忘。</p><textarea id=\"t\" style=\"width:100%;height:80px\"></textarea><div id=\"o\"></div>"
                    + "<script>var t=document.getElementById('t');t.oninput=function(){document.getElementById('o').textContent='已输入 '+t.value.length+' 字';};</script>";
        } else if ("搞笑段子".equals(name)) {
            String[] jokes = {"今天把闹钟关了之后，我又梦见自己已经起过床了。",
                "减肥计划：从明天开始，今天先吃顿好的给自己壮行。",
                "我的注意力集中能力，主要集中在不想干活这件事上。",
                "计划很丰满，执行很骨感，中间还隔着一个赖床的我。"};
            body = "<p>点按钮换一条原创段子。</p><button id=\"b\">换一条</button><div id=\"o\" style=\"margin-top:14px;padding:16px;background:#fff;border:1px solid #e4e8ef;border-radius:14px;line-height:1.7\"></div>"
                + "<script>var j=" + jsArray(jokes) + ";var i=-1;document.getElementById('b').onclick=function(){i=(i+1)%j.length;document.getElementById('o').textContent=j[i];};</script>";
        } else if ("抽象短句".equals(name)) {
            String[] abs = {"屏幕一亮，灵魂上班，屏幕一暗，身体下班。",
                "在知识的海洋里，我像一条搁浅的路由器。",
                "思绪在飞，网线在抖，人在原地发呆。",
                "表面波澜不惊，后台程序全在报错。"};
            body = "<p>点按钮换一句抽象短句。</p><button id=\"b\">换一句</button><div id=\"o\" style=\"margin-top:14px;padding:16px;background:#fff;border:1px solid #e4e8ef;border-radius:14px;line-height:1.7\"></div>"
                + "<script>var a=" + jsArray(abs) + ";var i=-1;document.getElementById('b').onclick=function(){i=(i+1)%a.length;document.getElementById('o').textContent=a[i];};</script>";
        } else if ("小剧场".equals(name)) {
            body = "<h2>夜班便利店</h2><p>凌晨两点，店里只剩一盏灯和一个整理货架的人。门铃响了，进来的客人只买了一瓶水，结账时却聊起了今晚的月亮。</p><p>货架上的零食静静躺着，窗外的街道偶尔驶过一辆车。这个人忽然觉得，深夜的便利店像一座可以歇脚的小岛。</p><p style=\"color:#9aa0ae\">（原创短篇，可继续在编辑器里续写）</p>";
        } else if ("运气转盘".equals(name)) {
            String[] luck = {"今天适合写代码", "今天适合早点休息", "今天适合试一个新想法", "今天适合整理文件", "今天运气平平，稳步就好"};
            body = "<p>点按钮转一次运气。</p><button id=\"b\">开始转盘</button><div id=\"o\" style=\"margin-top:14px;padding:16px;background:#fff;border:1px solid #e4e8ef;border-radius:14px;line-height:1.7\"></div>"
                + "<script>var l=" + jsArray(luck) + ";document.getElementById('b').onclick=function(){var x=l[Math.floor(Math.random()*l.length)];document.getElementById('o').textContent=x;};</script>";
        } else if ("表单示例".equals(name)) {
            body = "<label>名称</label><input id=\"n\"><br><br><button id=\"b\">提交</button><div id=\"o\"></div>"
                    + "<script>document.getElementById('b').onclick=function(){document.getElementById('o').textContent='已提交：'+document.getElementById('n').value;};</script>";
        } else if ("文字排版".equals(name)) {
            body = "<h1>标题示例</h1><p>这是一段用于测试排版的正文，包含加粗、换行和段落间距。</p><p>第二段文字。</p>";
        } else {
            body = "<div style=\"width:100%;height:160px;background:#e4e8ef;border-radius:16px;display:flex;align-items:center;justify-content:center;color:#9aa0ae\">图片占位</div>";
        }
        return "<!DOCTYPE html>\n<html lang=\"zh-CN\"><head><meta charset=\"UTF-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1.0\"><title>" + title + "</title>"
                + "<style>body{margin:0;padding:24px;background:#f6f8fc;color:#10131a;font-family:system-ui,sans-serif;}"
                + "input,textarea{padding:10px;border:1px solid #e4e8ef;border-radius:10px;background:#fff;width:100%;box-sizing:border-box;}"
                + "button{margin-top:12px;padding:10px 22px;border:none;border-radius:999px;background:#2f6bff;color:#fff;}</style></head><body>"
                + "<h1 style=\"font-size:20px\">" + title + "</h1>" + body + "</body></html>";
    }

    private static String jsArray(String[] arr) {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < arr.length; i++) {
            if (i > 0) b.append(",");
            b.append('"').append(arr[i].replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ")).append('"');
        }
        return b.append("]").toString();
    }
}
