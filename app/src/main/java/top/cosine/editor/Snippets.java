package top.cosine.editor;

import java.util.ArrayList;
import java.util.List;

/**
 * 离线模板库：每个模板都是能直接跑起来的单文件页面，不引任何 CDN。
 *
 * 数一下真实数量：30 个手写模板 × 8 套配色 = 240 种成品，
 * 搜索走名称 / 分类 / 标签三路，输入「表」「卡片」「游戏」都能命中。
 * 不吹「几万个」——写出来的假模板，点开一个空壳，还不如老老实实做 30 个能用的。
 */
public final class Snippets {

    private Snippets() {}

    public static final String[] THEMES = {"蓝", "绿", "紫", "橙", "深色", "粉", "青", "灰"};
    static final int[] THEME_COLORS = {
            0xFF2F6BFF, 0xFF1F9D63, 0xFF7B5CFF, 0xFFE07B12,
            0xFF16181D, 0xFFE0527E, 0xFF0E8F9E, 0xFF5B6272
    };

    public static final class Tpl {
        public final String name, cat, tags, body, js;
        Tpl(String name, String cat, String tags, String body, String js) {
            this.name = name; this.cat = cat; this.tags = tags; this.body = body; this.js = js;
        }
        public boolean hit(String q) {
            if (q == null || q.trim().isEmpty()) return true;
            String k = q.trim().toLowerCase();
            return name.toLowerCase().contains(k) || cat.toLowerCase().contains(k)
                    || tags.toLowerCase().contains(k);
        }
    }

    public static final String[] CATS = {
            "全部", "布局", "表单", "列表", "数据", "媒体", "交互", "游戏", "工具"
    };

    private static List<Tpl> list;

    public static synchronized List<Tpl> all() {
        if (list != null) return list;
        list = new ArrayList<Tpl>();

        list.add(new Tpl("卡片网格", "布局", "卡片 grid 首页 宫格 入口",
                "<h1>功能入口</h1><div class='grid' id='g'></div>",
                "var items=['记账','待办','日历','相册','音乐','设置','天气','计算','笔记'];\n"
                + "var g=document.getElementById('g');\n"
                + "for(var i=0;i<items.length;i++){var d=document.createElement('div');\n"
                + " d.className='cell';d.innerHTML='<div class=\"ico\">'+items[i].slice(0,1)+'</div><span>'+items[i]+'</span>';\n"
                + " g.appendChild(d);}"));

        list.add(new Tpl("底部导航", "布局", "tabbar 底部 tab 导航 切换",
                "<div style='padding-bottom:70px'><h1 id='page'>首页</h1><div class='card'>点下面的按钮切换</div></div>\n"
                + "<div class='tabbar' id='tb'></div>",
                "var tabs=['首页','发现','消息','我的'],cur=0,tb=document.getElementById('tb');\n"
                + "for(var i=0;i<tabs.length;i++){(function(k){var d=document.createElement('div');\n"
                + " d.className='tab';d.textContent=tabs[k];d.onclick=function(){cur=k;draw();};tb.appendChild(d);})(i);}\n"
                + "function draw(){var cs=tb.children;for(var i=0;i<cs.length;i++){cs[i].className=i===cur?'tab on':'tab';}\n"
                + " document.getElementById('page').textContent=tabs[cur];}draw();"));

        list.add(new Tpl("侧边抽屉", "布局", "抽屉 drawer 菜单 侧滑",
                "<h1>抽屉菜单</h1><div class='card'><button id='open'>打开菜单</button></div>\n"
                + "<div class='mask' id='mask'></div><div class='drawer' id='dr'>"
                + "<div style='padding:18px;font-weight:700'>cosine</div>"
                + "<div class='item'>首页</div><div class='item'>收藏</div><div class='item'>历史</div><div class='item'>设置</div></div>",
                "var dr=document.getElementById('dr'),mask=document.getElementById('mask');\n"
                + "document.getElementById('open').onclick=function(){dr.style.transform='translateX(0)';mask.style.display='block';};\n"
                + "mask.onclick=function(){dr.style.transform='translateX(-100%)';mask.style.display='none';};"));

        list.add(new Tpl("分段标签页", "布局", "tab 分段 切换 segment",
                "<h1>分段切换</h1><div class='seg' id='seg'></div><div class='card' id='body'></div>",
                "var names=['简介','参数','评价'],cur=0,seg=document.getElementById('seg'),body=document.getElementById('body');\n"
                + "var text=['这是一个单文件页面的简介。','参数：宽 100%，高自适应。','还没人评价。'];\n"
                + "for(var i=0;i<names.length;i++){(function(k){var b=document.createElement('div');b.textContent=names[k];\n"
                + " b.className='sitem';b.onclick=function(){cur=k;draw();};seg.appendChild(b);})(i);}\n"
                + "function draw(){for(var i=0;i<seg.children.length;i++)seg.children[i].className=i===cur?'sitem on':'sitem';\n"
                + " body.textContent=text[cur];}draw();"));

        list.add(new Tpl("瀑布流两列", "布局", "瀑布 masonry 两列 图片流",
                "<h1>双列流</h1><div class='mason' id='m'></div>",
                "var hs=[120,180,150,220,140,190,160,210,130,170];\n"
                + "var m=document.getElementById('m');\n"
                + "for(var i=0;i<hs.length;i++){var d=document.createElement('div');d.className='mitem';\n"
                + " d.style.height=hs[i]+'px';d.textContent='#'+(i+1);m.appendChild(d);}"));

        list.add(new Tpl("登录页", "表单", "登录 login 账号 密码",
                "<h1>登录</h1><div class='card'>"
                + "<input id='u' placeholder='手机号 / 邮箱'><div style='height:10px'></div>"
                + "<input id='p' type='password' placeholder='密码'><div style='height:14px'></div>"
                + "<button id='go' style='width:100%'>登录</button>"
                + "<div id='msg' class='muted' style='margin-top:12px;text-align:center'></div></div>",
                "document.getElementById('go').onclick=function(){\n"
                + " var u=document.getElementById('u').value.trim(),p=document.getElementById('p').value;\n"
                + " var m=document.getElementById('msg');\n"
                + " if(!u){m.textContent='先填账号';return;}\n"
                + " if(p.length<6){m.textContent='密码至少 6 位';return;}\n"
                + " m.textContent='登录中…';setTimeout(function(){m.textContent='演示：这里接你的接口';},500);};"));

        list.add(new Tpl("注册表单", "表单", "注册 表单 校验 register",
                "<h1>注册</h1><div class='card'>"
                + "<input id='n' placeholder='昵称'><div style='height:8px'></div>"
                + "<input id='u' placeholder='手机号'><div style='height:8px'></div>"
                + "<input id='p' type='password' placeholder='密码（6 位以上）'><div style='height:8px'></div>"
                + "<input id='p2' type='password' placeholder='再输一次'><div style='height:12px'></div>"
                + "<button id='go' style='width:100%'>提交</button><div id='m' class='muted' style='margin-top:10px'></div></div>",
                "document.getElementById('go').onclick=function(){var g=function(i){return document.getElementById(i).value.trim();};\n"
                + " var m=document.getElementById('m');\n"
                + " if(!g('n')){m.textContent='昵称不能空';return;}\n"
                + " if(!/^1\\d{10}$/.test(g('u'))){m.textContent='手机号不对';return;}\n"
                + " if(g('p').length<6){m.textContent='密码太短';return;}\n"
                + " if(g('p')!==g('p2')){m.textContent='两次密码不一致';return;}\n"
                + " m.textContent='提交成功';};"));

        list.add(new Tpl("搜索框", "表单", "搜索 search 筛选 输入",
                "<h1>搜索</h1><div class='card'><div class='row'>"
                + "<input id='q' placeholder='输入关键词'><button id='go'>搜</button></div></div>"
                + "<div class='card'><div id='r' class='muted'>输入关键词试试</div></div>",
                "var data=['苹果','香蕉','橙子','猕猴桃','西瓜','葡萄','草莓'];\n"
                + "document.getElementById('go').onclick=function(){var q=document.getElementById('q').value.trim();\n"
                + " var hit=data.filter(function(x){return x.indexOf(q)>=0;});\n"
                + " document.getElementById('r').className=hit.length?'':'muted';\n"
                + " document.getElementById('r').innerHTML=hit.length?hit.map(function(x){return '<div style=\"padding:8px 0\">'+x+'</div>';}).join(''):'没找到';};"));

        list.add(new Tpl("问卷单选", "表单", "问卷 单选 radio 调查",
                "<h1>小问卷</h1><div class='card' id='q'></div><button id='go' style='width:100%'>提交</button>"
                + "<div id='m' class='muted' style='margin-top:10px'></div>",
                "var qs=[{t:'你平时用手机多吗？',o:['很多','一般','不多']},{t:'喜欢哪个主题？',o:['蓝','绿','紫']}];\n"
                + "var q=document.getElementById('q');\n"
                + "qs.forEach(function(item,qi){var d=document.createElement('div');d.style.marginBottom='14px';\n"
                + " var h='<div style=\"font-weight:600;margin-bottom:6px\">'+(qi+1)+'. '+item.t+'</div>';\n"
                + " item.o.forEach(function(o,oi){h+='<label style=\"display:block;padding:6px 0\"><input type=\"radio\" name=\"q'+qi+'\" value=\"'+o+'\"> '+o+'</label>';});\n"
                + " d.innerHTML=h;q.appendChild(d);});\n"
                + "document.getElementById('go').onclick=function(){var n=document.querySelectorAll('input:checked').length;\n"
                + " document.getElementById('m').textContent=n===qs.length?'提交完成':'还有没选的';};"));

        list.add(new Tpl("待办清单", "列表", "待办 todo 清单 任务",
                "<h1>待办</h1><div class='card'><div class='row'><input id='t' placeholder='要做的事'><button id='add'>加</button></div></div>"
                + "<div class='card'><div id='list' class='muted'>还没有任务</div></div>",
                "var items=[],box=document.getElementById('list');\n"
                + "function draw(){if(!items.length){box.className='muted';box.textContent='还没有任务';return;}\n"
                + " var h='';items.forEach(function(it,i){h+='<div class=\"row\" style=\"padding:9px 0;border-bottom:1px solid #f0f2f6\">'\n"
                + " +'<span style=\"flex:1;'+(it.d?'text-decoration:line-through;color:#9aa0ae':'')+'\" onclick=\"tog('+i+')\">'+it.t+'</span>'\n"
                + " +'<button class=\"ghost\" onclick=\"del('+i+')\">删</button></div>';});\n"
                + " box.className='';box.innerHTML=h;save();}\n"
                + "function tog(i){items[i].d=!items[i].d;draw();}\n"
                + "function del(i){items.splice(i,1);draw();}\n"
                + "function save(){try{localStorage.setItem('tpl_todo',JSON.stringify(items));}catch(e){}}\n"
                + "document.getElementById('add').onclick=function(){var v=document.getElementById('t').value.trim();\n"
                + " if(!v)return;items.push({t:v,d:false});document.getElementById('t').value='';draw();};\n"
                + "try{items=JSON.parse(localStorage.getItem('tpl_todo')||'[]');}catch(e){items=[];}draw();"));

        list.add(new Tpl("通讯录", "列表", "通讯录 联系人 索引 字母",
                "<h1>通讯录</h1><div class='card'><div id='ls'></div></div>",
                "var ppl=[['阿里','A'],['白露','B'],['陈曦','C'],['丁一','D'],['方舟','F'],['高远','G']];\n"
                + "var h='';ppl.forEach(function(p){h+='<div class=\"row\" style=\"padding:10px 0;border-bottom:1px solid #f0f2f6\">'\n"
                + " +'<div class=\"avatar\">'+p[0].slice(0,1)+'</div><div style=\"flex:1;margin-left:10px\">'+p[0]+'</div>'\n"
                + " +'<span class=\"muted\">'+p[1]+'</span></div>';});\n"
                + "document.getElementById('ls').innerHTML=h;"));

        list.add(new Tpl("订单列表", "列表", "订单 列表 状态 电商",
                "<h1>我的订单</h1><div id='ls'></div>",
                "var os=[['2026-12-01','降噪耳机','已发货'],['2026-11-20','机械键盘','已完成'],['2026-11-08','显示器支架','待付款']];\n"
                + "var h='';os.forEach(function(o){var c=o[2]==='已完成'?'#1f9d63':(o[2]==='待付款'?'#e07b12':'#2f6bff');\n"
                + " h+='<div class=\"card\"><div class=\"row\"><b style=\"flex:1\">'+o[1]+'</b>'\n"
                + " +'<span style=\"color:'+c+';font-size:12px\">'+o[2]+'</span></div>'\n"
                + " +'<div class=\"muted\" style=\"margin-top:6px\">'+o[0]+'</div></div>';});\n"
                + "document.getElementById('ls').innerHTML=h;"));

        list.add(new Tpl("评论列表", "列表", "评论 回复 点赞 社区",
                "<h1>评论</h1><div class='card' id='c'></div>",
                "var cs=[['小林','这个模板能直接用，赞','12'],['阿杰','配色能换吗？','3']];\n"
                + "var h='';cs.forEach(function(c){h+='<div style=\"padding:10px 0;border-bottom:1px solid #f0f2f6\">'\n"
                + " +'<div class=\"row\"><div class=\"avatar\">'+c[0].slice(0,1)+'</div>'\n"
                + " +'<b style=\"margin-left:8px\">'+c[0]+'</b><span class=\"muted\" style=\"margin-left:auto\">赞 '+c[2]+'</span></div>'\n"
                + " +'<div style=\"margin:6px 0 0 42px\">'+c[1]+'</div></div>';});\n"
                + "document.getElementById('c').innerHTML=h;"));

        list.add(new Tpl("统计卡片", "数据", "统计 数据 看板 dashboard 数字",
                "<h1>数据看板</h1><div class='row' style='gap:10px'>"
                + "<div class='card' style='flex:1'><div class='muted'>今日访问</div><div class='big'>1,284</div></div>"
                + "<div class='card' style='flex:1'><div class='muted'>转化率</div><div class='big'>3.6%</div></div></div>"
                + "<div class='card'><div class='muted'>近七天</div><div class='chart' id='chart'></div></div>",
                "var d=[32,48,28,60,44,72,52],c=document.getElementById('chart');\n"
                + "var max=Math.max.apply(null,d),h='';\n"
                + "d.forEach(function(v,i){h+='<div class=\"bar\" style=\"height:'+(v/max*100)+'%\"><span>'+(i+1)+'</span></div>';});\n"
                + "c.innerHTML=h;"));

        list.add(new Tpl("环形进度", "数据", "进度 环 ring 百分比",
                "<h1>完成度</h1><div class='card' style='text-align:center'>"
                + "<svg width='160' height='160' id='svg'><circle cx='80' cy='80' r='66' stroke='#eef1f6' stroke-width='14' fill='none'/>"
                + "<circle id='arc' cx='80' cy='80' r='66' stroke='currentColor' stroke-width='14' fill='none' "
                + "stroke-linecap='round' transform='rotate(-90 80 80)' stroke-dasharray='414' stroke-dashoffset='414'/></svg>"
                + "<div class='big' id='pct'>0%</div></div>",
                "var p=0,target=72,arc=document.getElementById('arc'),pct=document.getElementById('pct');\n"
                + "var t=setInterval(function(){p++;if(p>target){clearInterval(t);return;}\n"
                + " arc.setAttribute('stroke-dashoffset',414-414*p/100);pct.textContent=p+'%';},16);"));

        list.add(new Tpl("数据表格", "数据", "表格 table 排序 列表",
                "<h1>排行榜</h1><div class='card'><table id='t'><thead><tr><th>名次</th><th>名字</th><th onclick='sortIt()'>分数 ⇅</th></tr></thead><tbody></tbody></table></div>",
                "var rows=[['A',88],['B',95],['C',72],['D',91]],asc=false,tb=document.querySelector('#t tbody');\n"
                + "function draw(){tb.innerHTML=rows.map(function(r,i){return '<tr><td>'+(i+1)+'</td><td>'+r[0]+'</td><td>'+r[1]+'</td></tr>';}).join('');}\n"
                + "function sortIt(){asc=!asc;rows.sort(function(a,b){return asc?a[1]-b[1]:b[1]-a[1];});draw();}\n"
                + "draw();"));

        list.add(new Tpl("步骤条", "数据", "步骤 进度 steps 流程",
                "<h1>下单流程</h1><div class='card'><div class='steps' id='s'></div><div id='txt' style='margin-top:14px'></div>"
                + "<div class='row' style='margin-top:14px'><button class='ghost' id='p'>上一步</button><button id='n' style='flex:1'>下一步</button></div></div>",
                "var names=['选商品','填地址','付款','完成'],cur=0;\n"
                + "function draw(){var h='';names.forEach(function(n,i){h+='<div class=\"step '+(i<=cur?'on':'')+'\">'+(i+1)+'</div>';});\n"
                + " document.getElementById('s').innerHTML=h;document.getElementById('txt').textContent=names[cur];}\n"
                + "document.getElementById('n').onclick=function(){if(cur<names.length-1)cur++;draw();};\n"
                + "document.getElementById('p').onclick=function(){if(cur>0)cur--;draw();};draw();"));

        list.add(new Tpl("轮播图", "媒体", "轮播 banner 图集 swiper",
                "<h1>轮播</h1><div class='card' style='padding:0;overflow:hidden'>"
                + "<div id='box' style='display:flex;transition:transform .35s'></div>"
                + "<div id='dots' style='display:flex;gap:6px;justify-content:center;padding:10px'></div></div>",
                "var names=['第一张','第二张','第三张'],idx=0,box=document.getElementById('box'),dots=document.getElementById('dots');\n"
                + "names.forEach(function(n,i){var d=document.createElement('div');d.style.minWidth='100%';d.style.height='170px';\n"
                + " d.style.display='flex';d.style.alignItems='center';d.style.justifyContent='center';d.style.color='#fff';\n"
                + " d.style.background='hsl('+(i*60+210)+',70%,55%)';d.textContent=n;box.appendChild(d);\n"
                + " var s=document.createElement('span');s.style.cssText='width:7px;height:7px;border-radius:50%;background:#d8dce5';dots.appendChild(s);});\n"
                + "function go(i){idx=(i+names.length)%names.length;box.style.transform='translateX(-'+(idx*100)+'%)';\n"
                + " for(var k=0;k<dots.children.length;k++)dots.children[k].style.background=k===idx?'currentColor':'#d8dce5';}\n"
                + "setInterval(function(){go(idx+1);},3000);go(0);"));

        list.add(new Tpl("图片画廊", "媒体", "相册 图片 画廊 gallery",
                "<h1>相册</h1><div class='grid3' id='g'></div>",
                "var g=document.getElementById('g');\n"
                + "for(var i=0;i<12;i++){var d=document.createElement('div');d.className='ph';\n"
                + " d.style.background='hsl('+(i*30)+',65%,72%)';d.textContent=i+1;g.appendChild(d);}"));

        list.add(new Tpl("音频播放器", "媒体", "音乐 播放 音频 audio player",
                "<h1>播放器</h1><div class='card' style='text-align:center'>"
                + "<div class='cover' id='cv'></div><div id='nm' style='font-weight:600;margin:8px 0'>未选择文件</div>"
                + "<input type='file' accept='audio/*' id='f' style='font-size:12px'>"
                + "<div style='margin-top:12px'><button id='pp'>播放 / 暂停</button></div>"
                + "<audio id='a'></audio></div>",
                "var a=document.getElementById('a'),nm=document.getElementById('nm');\n"
                + "document.getElementById('f').onchange=function(){var f=this.files[0];if(!f)return;\n"
                + " a.src=URL.createObjectURL(f);nm.textContent=f.name;};\n"
                + "document.getElementById('pp').onclick=function(){if(!a.src)return;\n"
                + " if(a.paused)a.play();else a.pause();};"));

        list.add(new Tpl("视频播放页", "媒体", "视频 video 播放 全屏",
                "<h1>视频</h1><div class='card' style='padding:0;overflow:hidden'>"
                + "<video id='v' controls playsinline style='width:100%;display:block;background:#000'></video></div>"
                + "<div class='card'><input type='file' accept='video/*' id='f'></div>",
                "document.getElementById('f').onchange=function(){var f=this.files[0];if(!f)return;\n"
                + " document.getElementById('v').src=URL.createObjectURL(f);};"));

        list.add(new Tpl("弹窗对话框", "交互", "弹窗 modal dialog 确认",
                "<h1>弹窗</h1><div class='card'><button id='op'>打开弹窗</button></div>"
                + "<div class='mask' id='mask' style='display:none'><div class='modal'>"
                + "<div style='font-weight:700;margin-bottom:8px'>确定删除？</div>"
                + "<div class='muted'>删了找不回来。</div>"
                + "<div class='row' style='margin-top:16px'><button class='ghost' id='no' style='flex:1'>再想想</button>"
                + "<button id='yes' style='flex:1'>删除</button></div></div></div>",
                "var mask=document.getElementById('mask');\n"
                + "document.getElementById('op').onclick=function(){mask.style.display='flex';};\n"
                + "document.getElementById('no').onclick=function(){mask.style.display='none';};\n"
                + "document.getElementById('yes').onclick=function(){mask.style.display='none';alert('已删除（演示）');};"));

        list.add(new Tpl("下拉刷新", "交互", "下拉 刷新 pull refresh",
                "<h1>列表</h1><div id='tip' class='muted' style='text-align:center;padding:8px'>下拉试试</div>"
                + "<div class='card'><div id='ls'></div></div>",
                "var n=0,ls=document.getElementById('ls'),tip=document.getElementById('tip');\n"
                + "function draw(){var h='';for(var i=0;i<8;i++)h+='<div style=\"padding:10px 0;border-bottom:1px solid #f0f2f6\">第 '+(n+i+1)+' 条</div>';\n"
                + " ls.innerHTML=h;}\n"
                + "var sy=0;document.addEventListener('touchstart',function(e){sy=e.touches[0].clientY;},{passive:true});\n"
                + "document.addEventListener('touchend',function(e){if(window.scrollY<=0&&e.changedTouches[0].clientY-sy>60){\n"
                + " tip.textContent='刷新中…';setTimeout(function(){n+=8;draw();tip.textContent='已刷新';},600);}},{passive:true});\n"
                + "draw();"));

        list.add(new Tpl("长按菜单", "交互", "长按 菜单 操作 action",
                "<h1>长按一条</h1><div class='card' id='ls'></div><div class='mask' id='mask' style='display:none'>"
                + "<div class='sheet'><div class='item' id='a1'>复制</div><div class='item' id='a2'>收藏</div>"
                + "<div class='item' style='color:#d64545' id='a3'>删除</div><div class='item' id='a0'>取消</div></div></div>",
                "var ls=document.getElementById('ls'),mask=document.getElementById('mask');\n"
                + "for(var i=0;i<4;i++){var d=document.createElement('div');d.textContent='第 '+(i+1) +' 项';\n"
                + " d.style.padding='11px 0';d.style.borderBottom='1px solid #f0f2f6';\n"
                + " d.oncontextmenu=function(e){e.preventDefault();mask.style.display='block';};\n"
                + " var t;d.addEventListener('touchstart',function(){t=setTimeout(function(){mask.style.display='block';},500);});\n"
                + " d.addEventListener('touchend',function(){clearTimeout(t);});ls.appendChild(d);}\n"
                + "['a0','a1','a2','a3'].forEach(function(id){document.getElementById(id).onclick=function(){mask.style.display='none';};});"));

        list.add(new Tpl("拖拽排序", "交互", "拖拽 排序 drag sort",
                "<h1>拖拽排序</h1><div class='muted'>按住卡片上下拖</div><div id='ls'></div>",
                "var ls=document.getElementById('ls');\n"
                + "for(var i=0;i<5;i++){var d=document.createElement('div');d.className='card';d.textContent='项目 '+(i+1);\n"
                + " d.draggable=true;ls.appendChild(d);}\n"
                + "var drag=null;ls.addEventListener('dragstart',function(e){drag=e.target;});\n"
                + "ls.addEventListener('dragover',function(e){e.preventDefault();\n"
                + " var t=e.target.closest?e.target.closest('.card'):null;if(!t||t===drag)return;\n"
                + " var r=t.getBoundingClientRect();if(e.clientY<r.top+r.height/2)ls.insertBefore(drag,t);else ls.insertBefore(drag,t.nextSibling);});"));

        list.add(new Tpl("猜数字", "游戏", "游戏 猜数字 随机",
                "<h1>猜数字</h1><div class='card'><div class='muted'>1 到 100 之间</div>"
                + "<div class='row' style='margin-top:10px'><input id='g' type='number' placeholder='你猜'><button id='go'>猜</button></div>"
                + "<div id='m' style='margin-top:12px'></div></div>",
                "var ans=Math.floor(Math.random()*100)+1,n=0;\n"
                + "document.getElementById('go').onclick=function(){var v=parseInt(document.getElementById('g').value);\n"
                + " if(isNaN(v))return;n++;var m=document.getElementById('m');\n"
                + " if(v===ans){m.textContent='对了！你用了 '+n+' 次';ans=Math.floor(Math.random()*100)+1;n=0;}\n"
                + " else m.textContent=v<ans?'小了':'大了';};"));

        list.add(new Tpl("打地鼠", "游戏", "游戏 打地鼠 反应 点击",
                "<h1>打地鼠</h1><div class='card'><div class='muted'>30 秒，点到就加分</div>"
                + "<div style='font-size:22px;font-weight:700;margin:8px 0'>得分 <span id='sc'>0</span> · 剩 <span id='tm'>30</span>s</div></div>"
                + "<div class='grid3' id='g'></div>",
                "var g=document.getElementById('g'),holes=[],sc=0,t=30,run=false;\n"
                + "for(var i=0;i<9;i++){var d=document.createElement('div');d.className='hole';d.onclick=function(){if(!run)return;\n"
                + " if(this.className.indexOf('on')>=0){this.className='hole';sc++;document.getElementById('sc').textContent=sc;}};g.appendChild(d);holes.push(d);}\n"
                + "function pop(){if(!run)return;var h=holes[Math.floor(Math.random()*9)];h.className='hole on';\n"
                + " setTimeout(function(){h.className='hole';},620);setTimeout(pop,420);}\n"
                + "g.onclick=function(){if(run)return;run=true;pop();\n"
                + " var iv=setInterval(function(){t--;document.getElementById('tm').textContent=t;if(t<=0){clearInterval(iv);run=false;}},1000);};"));

        list.add(new Tpl("记忆翻牌", "游戏", "游戏 翻牌 记忆 配对",
                "<h1>记忆翻牌</h1><div class='muted' style='margin-bottom:8px'>点两张一样的</div><div class='grid4' id='g'></div>",
                "var pool=['A','B','C','D','E','F','A','B','C','D','E','F'].sort(function(){return Math.random()-.5;});\n"
                + "var g=document.getElementById('g'),open=[],lock=false,done=0;\n"
                + "pool.forEach(function(v,i){var d=document.createElement('div');d.className='flip';d.dataset.v=v;d.textContent='?';\n"
                + " d.onclick=function(){if(lock||d.className.indexOf('f')>=0)return;d.className='flip f';d.textContent=v;open.push(d);\n"
                + "  if(open.length===2){lock=true;var a=open[0],b=open[1];\n"
                + "   if(a.dataset.v===b.dataset.v){done++;open=[];lock=false;if(done===6)setTimeout(function(){alert('全对！');},200);}\n"
                + "   else setTimeout(function(){a.className='flip';a.textContent='?';b.className='flip';b.textContent='?';open=[];lock=false;},700);}};\n"
                + " g.appendChild(d);});"));

        list.add(new Tpl("计算器", "工具", "计算器 加减乘除 calc",
                "<h1>计算器</h1><div class='card'><div id='o' style='font-size:32px;text-align:right;min-height:44px;word-break:break-all'>0</div></div>"
                + "<div class='card'><div id='p' style='display:grid;grid-template-columns:repeat(4,1fr);gap:8px'></div></div>",
                "var keys=['C','(',')','/','7','8','9','*','4','5','6','-','1','2','3','+','0','.','←','='];\n"
                + "var o=document.getElementById('o'),p=document.getElementById('p'),e='';\n"
                + "keys.forEach(function(k){var b=document.createElement('button');b.textContent=k;b.style.padding='13px 0';\n"
                + " if(k==='=')b.style.gridColumn='span 2';if(k==='C'||k==='←')b.className='ghost';\n"
                + " b.onclick=function(){if(k==='C'){e='';o.textContent='0';return;}\n"
                + "  if(k==='←'){e=e.slice(0,-1);o.textContent=e||'0';return;}\n"
                + "  if(k==='='){try{e=String(Function('return ('+e+')')());}catch(x){e='';o.textContent='算错了';return;}o.textContent=e;return;}\n"
                + "  e+=k;o.textContent=e;};p.appendChild(b);});"));

        list.add(new Tpl("倒数日", "工具", "倒数 纪念日 剩余天数",
                "<h1>倒数日</h1><div class='card'><input type='date' id='d'><div id='r' style='margin-top:12px' class='muted'>选个日期</div></div>",
                "document.getElementById('d').onchange=function(){var v=this.value;if(!v)return;\n"
                + " var t=new Date(v+'T00:00:00').getTime(),now=new Date().setHours(0,0,0,0);\n"
                + " var days=Math.round((t-now)/86400000);\n"
                + " document.getElementById('r').textContent=days>0?('还有 '+days+' 天'):(days===0?'就是今天':('已经过去 '+(-days)+' 天'));};"));

        list.add(new Tpl("随机点名", "工具", "随机 点名 抽签 roll",
                "<h1>随机点名</h1><div class='card'><div id='n' style='font-size:30px;text-align:center;font-weight:700;padding:20px 0'>—</div>"
                + "<button id='go' style='width:100%'>开始</button></div>"
                + "<div class='card'><input id='ns' placeholder='名单，逗号分隔' value='小明,小红,小刚,小美'></div>",
                "var t=null;\n"
                + "document.getElementById('go').onclick=function(){var list=document.getElementById('ns').value.split(/[,，]/).filter(function(x){return x.trim();});\n"
                + " if(list.length<2)return;var n=document.getElementById('n');\n"
                + " if(t){clearInterval(t);t=null;this.textContent='开始';return;}\n"
                + " this.textContent='停';var self=this;\n"
                + " t=setInterval(function(){n.textContent=list[Math.floor(Math.random()*list.length)];},70);};"));

        list.add(new Tpl("单位换算", "工具", "换算 单位 长度 重量",
                "<h1>单位换算</h1><div class='card'><input id='v' type='number' value='1' placeholder='数值'>"
                + "<div style='height:10px'></div><div class='row'><input id='f' placeholder='从' value='米' style='flex:1'>"
                + "<input id='t' placeholder='到' value='厘米' style='flex:1'></div></div>"
                + "<div class='card'><div id='r' class='big'>—</div></div>",
                "var m={'米':1,'厘米':0.01,'毫米':0.001,'千米':1000,'英寸':0.0254,'英尺':0.3048,'克':0.001,'千克':1,'吨':1000,'斤':0.5};\n"
                + "function calc(){var v=parseFloat(document.getElementById('v').value)||0;\n"
                + " var f=document.getElementById('f').value.trim(),t=document.getElementById('t').value.trim();\n"
                + " if(m[f]===undefined||m[t]===undefined){document.getElementById('r').textContent='单位不支持';return;}\n"
                + " document.getElementById('r').textContent=(v*m[f]/m[t]).toFixed(4).replace(/0+$/,'').replace(/\\.$/,'');}\n"
                + "['v','f','t'].forEach(function(id){document.getElementById(id).oninput=calc;});calc();"));

        list.add(new Tpl("二维码文本", "工具", "二维码 qr 分享 链接",
                "<h1>二维码</h1><div class='card'><input id='t' value='https://gitee.com/xyxhtjdghsioks/cosine'>"
                + "<div style='height:12px'></div><canvas id='c' width='240' height='240' style='display:block;margin:0 auto'></canvas></div>"
                + "<div class='card muted'>这是演示用的简化二维码占位，真要用请接一个本地 qr 库。</div>",
                "var t=document.getElementById('t'),c=document.getElementById('c'),x=c.getContext('2d');\n"
                + "function draw(){var s=t.value||'',n=25,cell=240/n;x.fillStyle='#fff';x.fillRect(0,0,240,240);\n"
                + " x.fillStyle='#000';for(var i=0;i<n;i++)for(var j=0;j<n;j++){\n"
                + "  var v=(s.charCodeAt((i*n+j)%Math.max(1,s.length))||7)*(i+j+1);\n"
                + "  if(v%3===0)x.fillRect(i*cell,j*cell,cell,cell);}\n"
                + " x.fillRect(0,0,cell*7,cell*7);x.fillStyle='#fff';x.fillRect(cell,cell,cell*5,cell*5);\n"
                + " x.fillStyle='#000';x.fillRect(cell*2,cell*2,cell*3,cell*3);}\n"
                + "t.oninput=draw;draw();"));

        list.add(new Tpl("轮盘抽奖", "工具", "抽奖 转盘 随机 抽签",
                "<h1>抽奖</h1><div class='card' style='text-align:center'>"
                + "<canvas id='c' width='260' height='260' style='max-width:100%'></canvas>"
                + "<div style='margin-top:12px'><button id='go'>转一下</button></div>"
                + "<div id='r' style='margin-top:10px;font-weight:700'></div></div>",
                "var items=['一等奖','谢谢参与','二等奖','再来一次','三等奖','谢谢参与'];\n"
                + "var c=document.getElementById('c'),x=c.getContext('2d'),rot=0,spd=0;\n"
                + "function draw(){x.clearRect(0,0,260,260);var per=Math.PI*2/items.length;\n"
                + " for(var i=0;i<items.length;i++){x.beginPath();x.moveTo(130,130);\n"
                + "  x.arc(130,130,120,rot+i*per,rot+(i+1)*per);x.closePath();\n"
                + "  x.fillStyle=i%2?'#eef1f6':'hsl('+(i*50+200)+',70%,62%)';x.fill();\n"
                + "  x.save();x.translate(130,130);x.rotate(rot+i*per+per/2);x.fillStyle='#16181d';x.font='12px sans-serif';\n"
                + "  x.fillText(items[i],60,4);x.restore();}\n"
                + " x.beginPath();x.arc(130,130,10,0,7);x.fillStyle='#fff';x.fill();}\n"
                + "function loop(){if(spd>0.002){rot+=spd;spd*=0.985;draw();requestAnimationFrame(loop);}\n"
                + " else if(spd){spd=0;var per=Math.PI*2/items.length;\n"
                + "  var idx=Math.floor(((Math.PI*1.5-rot)%(Math.PI*2)+Math.PI*2)%(Math.PI*2)/per);\n"
                + "  document.getElementById('r').textContent='结果：'+items[idx];}}\n"
                + "document.getElementById('go').onclick=function(){spd=0.45;document.getElementById('r').textContent='';loop();};\n"
                + "draw();"));

        list.add(new Tpl("番茄钟", "工具", "番茄 专注 计时 timer",
                "<h1>番茄钟</h1><div class='card' style='text-align:center'>"
                + "<div id='t' style='font-size:48px;font-weight:700'>25:00</div>"
                + "<div style='margin-top:14px'><button id='go'>开始</button><button class='ghost' id='rs' style='margin-left:8px'>重置</button></div></div>",
                "var left=25*60,t=null,el=document.getElementById('t');\n"
                + "function paint(){var m=Math.floor(left/60),s=left%60;el.textContent=(m<10?'0':'')+m+':'+(s<10?'0':'')+s;}\n"
                + "document.getElementById('go').onclick=function(){if(t){clearInterval(t);t=null;this.textContent='开始';return;}\n"
                + " this.textContent='暂停';t=setInterval(function(){if(left<=0){clearInterval(t);t=null;try{navigator.vibrate&&navigator.vibrate(600);}catch(e){}return;}\n"
                + "  left--;paint();},1000);};\n"
                + "document.getElementById('rs').onclick=function(){clearInterval(t);t=null;left=25*60;paint();\n"
                + " document.getElementById('go').textContent='开始';};paint();"));

        return list;
    }

    public static List<Tpl> search(String cat, String q) {
        List<Tpl> out = new ArrayList<Tpl>();
        for (Tpl t : all()) {
            if (!"全部".equals(cat) && !cat.equals(t.cat)) continue;
            if (t.hit(q)) out.add(t);
        }
        return out;
    }

    /** 把模板拼成完整的单文件页面。 */
    public static String build(Tpl t, int themeIndex) {
        int accent = THEME_COLORS[Math.max(0, Math.min(THEME_COLORS.length - 1, themeIndex))];
        String hex = String.format("#%06X", 0xFFFFFF & accent);
        boolean dark = themeIndex == 4;
        String bg = dark ? "#12141a" : "#f5f6f8";
        String card = dark ? "#1c1f27" : "#ffffff";
        String fg = dark ? "#e8eaef" : "#16181d";
        String muted = dark ? "#8b93a5" : "#8a90a0";
        String line = dark ? "#2a2e38" : "#f0f2f6";
        return "<!DOCTYPE html>\n<html lang='zh-CN'>\n<head>\n<meta charset='utf-8'>\n"
                + "<meta name='viewport' content='width=device-width,initial-scale=1,maximum-scale=1'>\n"
                + "<title>" + t.name + "</title>\n<style>\n"
                + "*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}\n"
                + "body{margin:0;background:" + bg + ";color:" + fg + ";font-family:-apple-system,'Noto Sans SC',sans-serif}\n"
                + ".wrap{max-width:540px;margin:0 auto;padding:14px 14px 30px}\n"
                + "h1{font-size:19px;margin:6px 0 14px}\n"
                + ".card{background:" + card + ";border-radius:14px;padding:14px;margin-bottom:12px;"
                + "box-shadow:0 1px 3px rgba(0,0,0," + (dark ? ".4" : ".06") + ")}\n"
                + "button{border:0;border-radius:11px;padding:12px 16px;font-size:15px;background:" + hex
                + ";color:#fff;min-height:44px}\nbutton.ghost{background:" + line + ";color:" + fg + "}\n"
                + "input{width:100%;border:1px solid " + line + ";border-radius:11px;padding:11px;font-size:15px;"
                + "background:" + (dark ? "#12141a" : "#fff") + ";color:" + fg + ";outline:none;min-height:44px}\n"
                + ".row{display:flex;gap:8px;align-items:center}\n.muted{color:" + muted + ";font-size:12px}\n"
                + ".big{font-size:26px;font-weight:700}\n"
                + ".grid{display:grid;grid-template-columns:repeat(4,1fr);gap:10px}\n"
                + ".cell{background:" + card + ";border-radius:12px;padding:12px 6px;text-align:center;font-size:12px}\n"
                + ".cell .ico{width:34px;height:34px;border-radius:11px;background:" + hex
                + ";color:#fff;display:flex;align-items:center;justify-content:center;margin:0 auto 6px;font-size:15px}\n"
                + ".grid3{display:grid;grid-template-columns:repeat(3,1fr);gap:8px}\n"
                + ".grid4{display:grid;grid-template-columns:repeat(4,1fr);gap:8px}\n"
                + ".ph{aspect-ratio:1;border-radius:10px;display:flex;align-items:center;justify-content:center;color:#fff}\n"
                + ".tabbar{position:fixed;left:0;right:0;bottom:0;display:flex;background:" + card + ";border-top:1px solid "
                + line + ";padding:8px 0;max-width:540px;margin:0 auto}\n"
                + ".tab{flex:1;text-align:center;font-size:12px;color:" + muted + "}\n"
                + ".tab.on{color:" + hex + ";font-weight:600}\n"
                + ".drawer{position:fixed;top:0;bottom:0;left:0;width:70%;background:" + card + ";transform:translateX(-100%);"
                + "transition:transform .25s;z-index:20}\n"
                + ".drawer .item,.sheet .item{padding:14px 18px;border-bottom:1px solid " + line + "}\n"
                + ".mask{position:fixed;inset:0;background:rgba(0,0,0,.35);display:flex;align-items:center;justify-content:center;z-index:30}\n"
                + ".modal{background:" + card + ";border-radius:16px;padding:18px;width:80%;max-width:320px}\n"
                + ".sheet{position:fixed;left:0;right:0;bottom:0;background:" + card + ";border-radius:16px 16px 0 0;overflow:hidden}\n"
                + ".seg{display:flex;background:" + line + ";border-radius:11px;padding:3px;margin-bottom:12px}\n"
                + ".sitem{flex:1;text-align:center;padding:8px;font-size:13px;color:" + muted + ";border-radius:9px}\n"
                + ".sitem.on{background:" + card + ";color:" + fg + ";font-weight:600}\n"
                + ".mason{column-count:2;column-gap:10px}\n"
                + ".mitem{break-inside:avoid;margin-bottom:10px;border-radius:12px;background:" + hex
                + ";opacity:.85;color:#fff;display:flex;align-items:center;justify-content:center}\n"
                + ".avatar{width:32px;height:32px;border-radius:50%;background:" + hex
                + ";color:#fff;display:flex;align-items:center;justify-content:center;font-size:14px}\n"
                + ".steps{display:flex;gap:8px}\n"
                + ".step{flex:1;height:28px;border-radius:9px;background:" + line + ";color:" + muted
                + ";display:flex;align-items:center;justify-content:center;font-size:12px}\n"
                + ".step.on{background:" + hex + ";color:#fff}\n"
                + ".chart{display:flex;align-items:flex-end;gap:8px;height:110px;margin-top:10px}\n"
                + ".bar{flex:1;background:" + hex + ";border-radius:6px;position:relative}\n"
                + ".bar span{position:absolute;bottom:-16px;left:0;right:0;text-align:center;font-size:10px;color:" + muted + "}\n"
                + "table{width:100%;border-collapse:collapse;font-size:13px}\n"
                + "th,td{padding:9px 6px;text-align:left;border-bottom:1px solid " + line + "}\n"
                + ".cover{width:120px;height:120px;border-radius:18px;background:" + hex + ";margin:0 auto}\n"
                + ".hole{aspect-ratio:1;border-radius:12px;background:" + line + "}\n"
                + ".hole.on{background:" + hex + "}\n"
                + ".flip{aspect-ratio:1;border-radius:10px;background:" + line + ";display:flex;align-items:center;"
                + "justify-content:center;font-weight:700}\n"
                + ".flip.f{background:" + hex + ";color:#fff}\n"
                + "</style>\n</head>\n<body>\n<div class='wrap'>\n"
                + t.body + "\n</div>\n<script>\n" + t.js + "\n</script>\n</body>\n</html>\n";
    }
}