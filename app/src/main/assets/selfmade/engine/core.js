/* core.js — 3D 小游戏公共引擎（基于 three.js r140） */
(function () {
  'use strict';
  const T = window.THREE;
  const G = (window.G = { THREE: T });

  const clamp = (v, a, b) => (v < a ? a : v > b ? b : v);
  G.clamp = clamp;
  G.rnd = (a, b) => a + Math.random() * (b - a);
  G.pick = (a) => a[Math.floor(Math.random() * a.length)];
  G.dist2 = (ax, az, bx, bz) => Math.hypot(ax - bx, az - bz);

  /* ---------------- 样式 ---------------- */
  const css = `
  *{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
  html,body{margin:0;padding:0;height:100%;overflow:hidden;background:#0b1020;
    font-family:-apple-system,BlinkMacSystemFont,"PingFang SC","Microsoft YaHei",sans-serif;user-select:none}
  #app{position:fixed;inset:0;overflow:hidden;touch-action:none}
  #app canvas{display:block;width:100%;height:100%}
  #hud{position:absolute;top:0;left:0;right:0;padding:10px 74px 10px 12px;color:#fff;font-size:13px;font-weight:700;
    text-shadow:0 2px 6px rgba(0,0,0,.5);pointer-events:none;display:flex;gap:8px;flex-wrap:wrap;align-items:center}
  #hud .pill{background:rgba(15,23,42,.45);border:1px solid rgba(255,255,255,.2);border-radius:999px;padding:5px 11px;white-space:nowrap}
  #ov{position:absolute;inset:0;display:none;align-items:center;justify-content:center;background:rgba(8,12,24,.68);padding:18px;z-index:20}
  #ov.show{display:flex}
  #ov .card{background:linear-gradient(160deg,#1e293b,#0f172a);border:1px solid rgba(255,255,255,.14);
    border-radius:18px;padding:22px 24px;color:#fff;text-align:center;max-width:430px;box-shadow:0 20px 60px rgba(0,0,0,.55)}
  #ov .card h1{margin:0 0 10px;font-size:22px}
  #ov .card p{margin:0 0 16px;font-size:14px;line-height:1.65;color:#cbd5e1;white-space:pre-line}
  #ov .btn{cursor:pointer;border:0;border-radius:12px;padding:11px 20px;font-size:15px;font-weight:700;
    color:#06121f;background:linear-gradient(135deg,#5eead4,#38bdf8);margin:4px}
  #ov .btn.ghost{background:rgba(255,255,255,.12);color:#e2e8f0;border:1px solid rgba(255,255,255,.2)}
  .g-stick{position:absolute;bottom:16px;width:118px;height:118px;border-radius:50%;
    background:rgba(255,255,255,.14);border:2px solid rgba(255,255,255,.3);touch-action:none;z-index:5}
  .g-stick.left{left:14px}
  .g-stick.right{right:14px}
  .g-knob{position:absolute;left:50%;top:50%;width:52px;height:52px;margin:-26px 0 0 -26px;border-radius:50%;
    background:rgba(255,255,255,.78);box-shadow:0 4px 12px rgba(0,0,0,.35);will-change:transform}
  .g-act{position:absolute;right:24px;bottom:34px;width:92px;height:92px;border-radius:50%;
    background:linear-gradient(135deg,#fb7185,#f97316);border:2px solid rgba(255,255,255,.5);color:#fff;
    font-weight:800;font-size:15px;display:flex;align-items:center;justify-content:center;
    touch-action:none;z-index:6;box-shadow:0 8px 22px rgba(0,0,0,.4);text-shadow:0 1px 3px rgba(0,0,0,.4)}
  .g-act.press{transform:scale(.94);filter:brightness(1.2)}
  .g-act.center{right:auto;left:50%;margin-left:-46px;bottom:22px;width:78px;height:78px;font-size:13px}
  .g-fs{position:absolute;top:9px;right:9px;z-index:8;background:rgba(15,23,42,.5);
    border:1px solid rgba(255,255,255,.28);color:#fff;border-radius:10px;padding:6px 10px;
    font-size:12px;font-weight:700;cursor:pointer}
  `;
  const styleEl = document.createElement('style');
  styleEl.textContent = css;
  document.head.appendChild(styleEl);

  /* ---------------- 初始化 ---------------- */
  G.setup = function (opt) {
    opt = opt || {};
    const app = document.getElementById('app');

    const renderer = new T.WebGLRenderer({ antialias: true, powerPreference: 'high-performance' });
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    renderer.shadowMap.enabled = !!opt.shadow;
    renderer.shadowMap.type = T.PCFSoftShadowMap;
    app.appendChild(renderer.domElement);

    const scene = new T.Scene();
    scene.background = new T.Color(opt.bg !== undefined ? opt.bg : 0x8ecdf7);
    if (opt.fog) scene.fog = new T.Fog(opt.fog[0], opt.fog[1], opt.fog[2]);

    const camera = new T.PerspectiveCamera(opt.fov || 58, 1, 0.1, 800);
    camera.position.set(0, 10, 14);
    camera.lookAt(0, 0, 0);

    scene.add(new T.HemisphereLight(0xffffff, 0x3a4256, opt.hemi !== undefined ? opt.hemi : 0.95));
    const sun = new T.DirectionalLight(0xffffff, opt.sun !== undefined ? opt.sun : 0.9);
    sun.position.set(14, 24, 10);
    if (opt.shadow) {
      sun.castShadow = true;
      sun.shadow.mapSize.width = 1024;
      sun.shadow.mapSize.height = 1024;
      const c = sun.shadow.camera;
      c.left = -30; c.right = 30; c.top = 30; c.bottom = -30; c.near = 1; c.far = 120;
      c.updateProjectionMatrix();
    }
    scene.add(sun);

    G.renderer = renderer;
    G.scene = scene;
    G.camera = camera;
    G.app = app;

    function resize() {
      const w = app.clientWidth || window.innerWidth;
      const h = app.clientHeight || window.innerHeight;
      renderer.setSize(w, h, false);
      camera.aspect = w / h;
      camera.updateProjectionMatrix();
      if (G.onResize) G.onResize(w, h);
    }
    window.addEventListener('resize', resize);
    window.addEventListener('orientationchange', () => setTimeout(resize, 200));
    resize();
    G.resize = resize;

    /* ------- 键盘 ------- */
    const keys = {};
    const block = ['ArrowUp', 'ArrowDown', 'ArrowLeft', 'ArrowRight', 'Space'];
    window.addEventListener('keydown', (e) => {
      keys[e.code] = true;
      if (block.indexOf(e.code) >= 0) e.preventDefault();
    }, { passive: false });
    window.addEventListener('keyup', (e) => { keys[e.code] = false; });
    window.addEventListener('blur', () => { for (const k in keys) keys[k] = false; });
    G.keys = keys;
    G.key = (c) => !!keys[c];
    G.tapped = (c) => !!keys[c] && !(G._prevKeys && G._prevKeys[c]);

    /* ------- 触屏摇杆 ------- */
    function makeStick(cls) {
      const wrap = document.createElement('div');
      wrap.className = 'g-stick ' + cls;
      const knob = document.createElement('div');
      knob.className = 'g-knob';
      wrap.appendChild(knob);
      app.appendChild(wrap);
      const st = { x: 0, y: 0, active: false, el: wrap };
      let pid = null, cx = 0, cy = 0;
      const R = 46;
      function move(e) {
        let dx = e.clientX - cx, dy = e.clientY - cy;
        const d = Math.hypot(dx, dy) || 1;
        if (d > R) { dx *= R / d; dy *= R / d; }
        knob.style.transform = 'translate(' + dx + 'px,' + dy + 'px)';
        st.x = dx / R;
        st.y = -dy / R;
      }
      wrap.addEventListener('pointerdown', (e) => {
        pid = e.pointerId;
        st.active = true;
        const r = wrap.getBoundingClientRect();
        cx = r.left + r.width / 2;
        cy = r.top + r.height / 2;
        move(e);
        if (wrap.setPointerCapture) wrap.setPointerCapture(pid);
        e.preventDefault();
      });
      wrap.addEventListener('pointermove', (e) => {
        if (e.pointerId !== pid) return;
        move(e);
        e.preventDefault();
      });
      function up(e) {
        if (e.pointerId !== pid) return;
        pid = null; st.active = false; st.x = 0; st.y = 0;
        knob.style.transform = '';
      }
      wrap.addEventListener('pointerup', up);
      wrap.addEventListener('pointercancel', up);
      wrap.addEventListener('pointerleave', up);
      return st;
    }

    const dual = !!opt.dual;
    if (opt.touch !== 'none') {
      G.stick1 = makeStick('left');
      if (dual) G.stick2 = makeStick('right');
    } else {
      G.stick1 = { x: 0, y: 0, active: false };
      G.stick2 = { x: 0, y: 0, active: false };
    }

    /* ------- 动作按钮 ------- */
    G.btnDown = false;
    if (opt.touch !== 'none' && opt.button !== false) {
      const btn = document.createElement('div');
      btn.className = 'g-act' + (dual ? ' center' : '');
      btn.textContent = opt.btnLabel || '跳跃';
      app.appendChild(btn);
      const on = (e) => { G.btnDown = true; btn.classList.add('press'); e.preventDefault(); };
      const off = () => { G.btnDown = false; btn.classList.remove('press'); };
      btn.addEventListener('pointerdown', on);
      btn.addEventListener('pointerup', off);
      btn.addEventListener('pointercancel', off);
      btn.addEventListener('pointerleave', off);
      G.btnEl = btn;
      G.setButton = (t) => { btn.textContent = t; };
      // 点击画面也可作为动作（方便手机）
      if (opt.tapAction !== false) {
        const cv = renderer.domElement;
        cv.addEventListener('pointerdown', on);
        cv.addEventListener('pointerup', off);
        cv.addEventListener('pointercancel', off);
      }
    } else {
      G.setButton = () => {};
    }
    G.actTapped = () => G.btnDown && !G._prevBtn;

    /* ------- 输入合成 ------- */
    G.in1 = function () {
      let x = 0, y = 0;
      if (keys['KeyW'] || keys['ArrowUp']) y += 1;
      if (keys['KeyS'] || keys['ArrowDown']) y -= 1;
      if (keys['KeyA'] || keys['ArrowLeft']) x -= 1;
      if (keys['KeyD'] || keys['ArrowRight']) x += 1;
      if (G.stick1 && G.stick1.active) { x += G.stick1.x; y += G.stick1.y; }
      return { x: clamp(x, -1, 1), y: clamp(y, -1, 1) };
    };
    G.inA = function () { // 仅 WASD/左摇杆
      let x = 0, y = 0;
      if (keys['KeyW']) y += 1;
      if (keys['KeyS']) y -= 1;
      if (keys['KeyA']) x -= 1;
      if (keys['KeyD']) x += 1;
      if (G.stick1 && G.stick1.active) { x += G.stick1.x; y += G.stick1.y; }
      return { x: clamp(x, -1, 1), y: clamp(y, -1, 1) };
    };
    G.inB = function () { // 仅方向键/右摇杆
      let x = 0, y = 0;
      if (keys['ArrowUp']) y += 1;
      if (keys['ArrowDown']) y -= 1;
      if (keys['ArrowLeft']) x -= 1;
      if (keys['ArrowRight']) x += 1;
      if (G.stick2 && G.stick2.active) { x += G.stick2.x; y += G.stick2.y; }
      return { x: clamp(x, -1, 1), y: clamp(y, -1, 1) };
    };

    /* ------- HUD / 弹窗 ------- */
    const hudEl = document.getElementById('hud');
    G.hud = function (html) { hudEl.innerHTML = html; };
    G.pill = function (label, val) {
      return '<span class="pill">' + label + ' <b>' + val + '</b></span>';
    };
    const ov = document.getElementById('ov');
    G.paused = false;
    G.screen = function (title, text, buttons) {
      G.paused = true;
      let html = '<div class="card"><h1>' + title + '</h1><p>' + (text || '') + '</p>';
      (buttons || []).forEach(function (b, i) {
        html += '<button class="btn' + (b.ghost ? ' ghost' : '') + '" data-i="' + i + '">' + b.text + '</button>';
      });
      html += '</div>';
      ov.innerHTML = html;
      ov.classList.add('show');
      ov.querySelectorAll('button').forEach(function (el) {
        el.addEventListener('click', function () {
          const b = buttons[+el.dataset.i];
          if (b.fn) b.fn();
        });
      });
    };
    G.hideScreen = function () {
      ov.classList.remove('show');
      ov.innerHTML = '';
      G.paused = false;
    };

    /* ------- 全屏 ------- */
    const fs = document.createElement('div');
    fs.className = 'g-fs';
    fs.textContent = '⛶ 全屏';
    app.appendChild(fs);
    fs.addEventListener('click', function (e) {
      e.stopPropagation();
      const d = document, el = d.documentElement;
      if (!d.fullscreenElement && !d.webkitFullscreenElement) {
        (el.requestFullscreen || el.webkitRequestFullscreen || function () { }).call(el);
        if (screen.orientation && screen.orientation.lock) {
          screen.orientation.lock('landscape').catch(function () { });
        }
      } else {
        (d.exitFullscreen || d.webkitExitFullscreen || function () { }).call(d);
      }
    });

    /* ------- 主循环 ------- */
    let last = performance.now();
    function frame(now) {
      requestAnimationFrame(frame);
      let dt = (now - last) / 1000;
      last = now;
      dt = Math.min(dt, 1 / 20);
      if (G.paused || document.hidden) dt = 0;
      if (G.update) G.update(dt, now / 1000);
      G._prevKeys = Object.assign({}, keys);
      G._prevBtn = G.btnDown;
      renderer.render(scene, camera);
    }
    requestAnimationFrame(frame);
    return G;
  };

  /* ---------------- 竖屏自适应相机 ---------------- */
  // 用法：G.portraitFit([camX,camY,camZ], [lookX,lookY,lookZ])
  G.portraitFit = function (pos, target) {
    function apply() {
      const a = G.camera.aspect || 1;
      const k = a < 1 ? Math.min(2.3, 1 / Math.max(0.45, a)) : 1;
      const cx = target[0] + (pos[0] - target[0]) * k;
      const cy = target[1] + (pos[1] - target[1]) * k;
      const cz = target[2] + (pos[2] - target[2]) * k;
      G.camera.position.set(cx, cy, cz);
      G.camera.lookAt(target[0], target[1], target[2]);
    }
    G.onResize = apply;
    apply();
  };

  /* ---------------- 几何 / 材质 ---------------- */
  G.mat = (color, obj) => Object.assign(new T.MeshLambertMaterial({ color: color }), obj || {});
  G.box = function (w, h, d, color, x, y, z) {
    const m = new T.Mesh(new T.BoxGeometry(w, h, d), new T.MeshLambertMaterial({ color: color }));
    m.position.set(x || 0, y || 0, z || 0);
    return m;
  };
  G.sphere = function (r, color, x, y, z, seg) {
    const m = new T.Mesh(new T.SphereGeometry(r, seg || 20, (seg || 20) / 2 | 0),
      new T.MeshLambertMaterial({ color: color }));
    m.position.set(x || 0, y || 0, z || 0);
    return m;
  };
  G.cyl = function (rt, rb, h, color, x, y, z, seg) {
    const m = new T.Mesh(new T.CylinderGeometry(rt, rb, h, seg || 16),
      new T.MeshLambertMaterial({ color: color }));
    m.position.set(x || 0, y || 0, z || 0);
    return m;
  };
  G.cone = function (r, h, color, x, y, z) {
    const m = new T.Mesh(new T.ConeGeometry(r, h, 16), new T.MeshLambertMaterial({ color: color }));
    m.position.set(x || 0, y || 0, z || 0);
    return m;
  };
  G.ground = function (size, color, y) {
    const m = new T.Mesh(new T.PlaneGeometry(size, size),
      new T.MeshLambertMaterial({ color: color === undefined ? 0x9bd47a : color }));
    m.rotation.x = -Math.PI / 2;
    m.position.y = y || 0;
    m.receiveShadow = true;
    return m;
  };

  G.dispose = function (obj) {
    obj.traverse(function (c) {
      if (c.geometry) c.geometry.dispose();
      if (c.material) {
        if (Array.isArray(c.material)) c.material.forEach((m) => m.dispose());
        else c.material.dispose();
      }
    });
  };

  /* ---------------- 开局 / 重开 ---------------- */
  G.start = function (init) {
    G._init = init;
    G.world = new T.Group();
    G.scene.add(G.world);
    G.restart();
  };

  G.restart = function () {
    if (G._prevWorld) {
      G.scene.remove(G._prevWorld);
      G.dispose(G._prevWorld);
    }
    G._prevWorld = new T.Group();
    G.scene.add(G._prevWorld);
    G.world = G._prevWorld;
    G.paused = false;
    if (G._cleanupDown) { G._cleanupDown(); G._cleanupDown = null; }
    if (G.hideScreen) G.hideScreen();
    G._init(G.world);
  };

  /* ---------------- 常用工具 ---------------- */
  // 3D 文字贴图（简单数字/字母）
  G.label = function (text, size, color) {
    const cv = document.createElement('canvas');
    const s = 256;
    cv.width = s; cv.height = s;
    const ctx = cv.getContext('2d');
    ctx.fillStyle = color || '#ffffff';
    ctx.font = 'bold ' + (s * 0.55) + 'px sans-serif';
    ctx.textAlign = 'center';
    ctx.textBaseline = 'middle';
    ctx.fillText(text, s / 2, s / 2 + s * 0.03);
    const tex = new T.CanvasTexture(cv);
    const mat = new T.SpriteMaterial({ map: tex, transparent: true });
    const sp = new T.Sprite(mat);
    sp.scale.set(size || 2, size || 2, 1);
    return sp;
  };
})();