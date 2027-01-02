# -*- coding: utf-8 -*-
"""
cosine 增强 · 电脑被控端 (pc_agent.py)

在被控的那台电脑上跑，手机就能通过浏览器看到这台电脑的画面、点它、敲它。

只依赖 Python 3 标准库；想更流畅就再装 mss + Pillow（会更快更清晰）：
    pip install mss pillow

用法：
    python pc_agent.py --port 8770 --token 自定义口令

跑起来以后，窗口里会打印一行地址，例如：
    http://192.168.1.5:8770/?k=你的口令
把这行完整输进手机 App 的「操控电脑 → 打开网址」，或者在电脑/手机浏览器直接打开。

能做什么（都是真的执行在这台电脑上）：
    看画面（JPEG 连续抓屏，帧率可调）
    鼠标移动 / 左键右键 / 滚轮
    键盘输入 / 常用按键 / Ctrl 组合
    执行命令（cmd / powershell / bash，看得到输出）
    关机 / 重启 / 取消关机
    切换显示屏（多显示器时选哪一块）
    在电脑上打开手机的画面（把手机服务器网址塞进 iframe）

做不到什么（不装）：
    没装显卡驱动级的低延迟编码，30fps 是上限，局域网最舒服；
    手机不在同一个网络时，需要你自己做端口映射或内网穿透，App 变不出公网地址。
"""

import argparse
import base64
import io
import json
import os
import platform
import socket
import subprocess
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs, unquote

TOKEN = "cosine"
PORT = 8770
START = time.time()
LOCK = threading.Lock()
LAST_SHOT = {"t": 0.0, "n": 0}
FPS = {"cap": 0, "ts": time.time()}

IS_WIN = platform.system().lower().startswith("win")

# ---------------- 抓屏 ----------------

def _grab_with_mss(display=0):
    try:
        import mss  # noqa
        import mss.tools
    except Exception:
        return None
    try:
        with mss.mss() as sct:
            mons = sct.monitors
            idx = 1 + display if len(mons) > 1 + display else (1 if len(mons) > 1 else 0)
            shot = sct.grab(mons[idx])
            return ("raw", shot.width, shot.height, shot.rgb)
    except Exception:
        return None


def _grab_with_pil(display=0):
    try:
        from PIL import ImageGrab
    except Exception:
        return None
    try:
        img = ImageGrab.grab(bbox=None, all_screens=(display == 0))
        return ("pil", img.width, img.height, img)
    except Exception:
        return None


def _grab_with_windows(display=0):
    if not IS_WIN:
        return None
    try:
        import ctypes
        from ctypes import wintypes
        user32 = ctypes.windll.user32
        gdi32 = ctypes.windll.gdi32
        user32.SetProcessDPIAware()
        # 取第 display 块显示器
        mons = []

        MonitorEnumProc = ctypes.WINFUNCTYPE(
            ctypes.c_int, ctypes.c_ulong, ctypes.c_ulong,
            ctypes.POINTER(wintypes.RECT), ctypes.c_double)

        def _cb(hmon, hdc, rect, data):
            r = rect.contents
            mons.append((r.left, r.top, r.right - r.left, r.bottom - r.top))
            return 1

        user32.EnumDisplayMonitors(0, 0, MonitorEnumProc(_cb), 0)
        if not mons:
            w = user32.GetSystemMetrics(0)
            h = user32.GetSystemMetrics(1)
            mons = [(0, 0, w, h)]
        i = min(display, len(mons) - 1)
        x, y, w, h = mons[i]

        hdc_screen = user32.GetDC(0)
        hdc_mem = gdi32.CreateCompatibleDC(hdc_screen)
        hbmp = gdi32.CreateCompatibleBitmap(hdc_screen, w, h)
        gdi32.SelectObject(hdc_mem, hbmp)
        gdi32.BitBlt(hdc_mem, 0, 0, w, h, hdc_screen, x, y, 0x00CC0020)

        class BITMAPINFOHEADER(ctypes.Structure):
            _fields_ = [("biSize", wintypes.DWORD), ("biWidth", ctypes.c_long),
                        ("biHeight", ctypes.c_long), ("biPlanes", wintypes.WORD),
                        ("biBitCount", wintypes.WORD), ("biCompression", wintypes.DWORD),
                        ("biSizeImage", wintypes.DWORD), ("biXPelsPerMeter", ctypes.c_long),
                        ("biYPelsPerMeter", ctypes.c_long), ("biClrUsed", wintypes.DWORD),
                        ("biClrImportant", wintypes.DWORD)]

        bi = BITMAPINFOHEADER()
        bi.biSize = ctypes.sizeof(BITMAPINFOHEADER)
        bi.biWidth = w
        bi.biHeight = -h
        bi.biPlanes = 1
        bi.biBitCount = 32
        bi.biCompression = 0
        buf = ctypes.create_string_buffer(w * h * 4)
        gdi32.GetDIBits(hdc_mem, hbmp, 0, h, buf, ctypes.byref(bi), 0)
        gdi32.DeleteObject(hbmp)
        gdi32.DeleteDC(hdc_mem)
        user32.ReleaseDC(0, hdc_screen)
        # BGRA -> RGB
        raw = bytearray(buf.raw)
        raw[0::4], raw[1::4], raw[2::4] = raw[2::4], raw[1::4], raw[0::4]
        return ("raw", w, h, bytes(raw))
    except Exception:
        return None


def grab(display=0, max_w=1440, quality=60):
    """返回 JPEG bytes，失败返回 None。"""
    res = _grab_with_mss(display) or _grab_with_pil(display) or _grab_with_windows(display)
    if not res:
        return None
    kind, w, h, data = res
    try:
        from PIL import Image
        if kind == "raw":
            img = Image.frombytes("RGB", (w, h), data)
        else:
            img = data
        if w > max_w:
            nh = int(h * max_w / float(w))
            img = img.resize((max_w, nh))
        bio = io.BytesIO()
        img.convert("RGB").save(bio, format="JPEG", quality=quality, optimize=False)
        return bio.getvalue()
    except Exception:
        # 没有 Pillow 时，只有 mss 的 raw 能自己转 BMP（这里退化成一片灰）
        return None


def fake_jpeg(text="装 mss + Pillow 才会出画面\\npip install mss pillow"):
    """没有抓屏能力时画一张说明图（1x1 也行，页面会显示文字）。"""
    try:
        from PIL import Image, ImageDraw
        img = Image.new("RGB", (960, 300), (18, 20, 32))
        d = ImageDraw.Draw(img)
        d.text((24, 130), text, fill=(230, 240, 255))
        bio = io.BytesIO()
        img.save(bio, format="JPEG", quality=80)
        return bio.getvalue()
    except Exception:
        # 最小的合法 JPEG
        return base64.b64decode(
            "/9j/4AAQSkZJRgABAQEAYABgAAD/2wBDAAgGBgcGBQgHBwcJCQgKDBQNDAsLDBkSEw8UHRofHh0a"
            "HBwgJC4nICIsIxwcKDcpLDAxNDQ0Hyc5PTgyPDs0NDT/wAALCAABAAEBAREA/8QAFAABAAAAAAAA"
            "AAAAAAAAAAAACf/EABQQAQAAAAAAAAAAAAAAAAAAAAD/2gAIAQEAAD8AKp//2Q==")


# ---------------- 输入 ----------------

def _win_input(kind, x=0, y=0, btn="left", dy=0, key="", text=""):
    if not IS_WIN:
        return False, "不是 Windows"
    try:
        import ctypes
        from ctypes import wintypes
        user32 = ctypes.windll.user32
        PUL = ctypes.POINTER(ctypes.c_ulong)

        class MOUSEINPUT(ctypes.Structure):
            _fields_ = [("dx", ctypes.c_long), ("dy", ctypes.c_long),
                        ("mouseData", wintypes.DWORD), ("dwFlags", wintypes.DWORD),
                        ("time", wintypes.DWORD), ("dwExtraInfo", PUL)]

        class KEYBDINPUT(ctypes.Structure):
            _fields_ = [("wVk", wintypes.WORD), ("wScan", wintypes.WORD),
                        ("dwFlags", wintypes.DWORD), ("time", wintypes.DWORD),
                        ("dwExtraInfo", PUL)]

        class INPUT(ctypes.Structure):
            class _U(ctypes.Union):
                _fields_ = [("mi", MOUSEINPUT), ("ki", KEYBDINPUT)]
            _anonymous_ = ("u",)
            _fields_ = [("type", wintypes.DWORD), ("u", _U)]

        def send(inp):
            user32.SendInput(1, ctypes.byref(inp), ctypes.sizeof(inp))

        def mouse(flags, mx=0, my=0, data=0):
            i = INPUT()
            i.type = 0
            i.mi = MOUSEINPUT(mx, my, data, flags, 0, None)
            send(i)

        if kind == "move":
            user32.SetCursorPos(int(x), int(y))
            return True, ""
        if kind in ("click", "down", "up"):
            user32.SetCursorPos(int(x), int(y))
            if btn == "right":
                f = {"down": 0x0008, "up": 0x0010}.get(kind)
                if kind == "click":
                    mouse(0x0008); mouse(0x0010)
                else:
                    mouse(f)
            else:
                if kind == "click":
                    mouse(0x0002); mouse(0x0004)
                else:
                    mouse(0x0002 if kind == "down" else 0x0004)
            return True, ""
        if kind == "wheel":
            mouse(0x0800, 0, 0, int(dy * 120))
            return True, ""
        if kind == "key":
            vk = VK.get(key.lower())
            if vk is None and len(key) == 1:
                vk = user32.VkKeyScanW(ord(key)) & 0xFF
            if vk is None:
                return False, "不认识的键：" + key
            i = INPUT(); i.type = 1; i.ki = KEYBDINPUT(vk, 0, 0, 0, None); send(i)
            i = INPUT(); i.type = 1; i.ki = KEYBDINPUT(vk, 0, 2, 0, None); send(i)
            return True, ""
        if kind == "text":
            for ch in text:
                if ch == "\n":
                    user32.keybd_event(0x0D, 0, 0, 0); user32.keybd_event(0x0D, 0, 2, 0)
                else:
                    user32.VkKeyScanW(ord(ch))
                    vk = user32.VkKeyScanW(ord(ch)) & 0xFF
                    shift = (user32.VkKeyScanW(ord(ch)) >> 8) & 1
                    if shift:
                        user32.keybd_event(0x10, 0, 0, 0)
                    user32.keybd_event(vk, 0, 0, 0)
                    user32.keybd_event(vk, 0, 2, 0)
                    if shift:
                        user32.keybd_event(0x10, 0, 2, 0)
            return True, ""
        return False, "不支持的动作：" + kind
    except Exception as e:
        return False, str(e)


VK = {
    "enter": 0x0D, "esc": 0x1B, "escape": 0x1B, "backspace": 0x08, "tab": 0x09,
    "space": 0x20, "up": 0x26, "down": 0x28, "left": 0x25, "right": 0x27,
    "ctrl": 0x11, "alt": 0x12, "shift": 0x10, "win": 0x5B, "delete": 0x2E,
    "home": 0x24, "end": 0x23, "pageup": 0x21, "pagedown": 0x22,
    "f1": 0x70, "f2": 0x71, "f3": 0x72, "f4": 0x73, "f5": 0x74, "f6": 0x75,
}


def do_input(kind, x=0, y=0, btn="left", dy=0, key="", text=""):
    if IS_WIN:
        return _win_input(kind, x, y, btn, dy, key, text)
    # 非 Windows：能用 pynput 就用
    try:
        from pynput.mouse import Controller as MC, Button
        from pynput.keyboard import Controller as KC
        m = MC()
        if kind == "move":
            m.position = (int(x), int(y)); return True, ""
        if kind in ("click", "down", "up"):
            m.position = (int(x), int(y))
            b = Button.right if btn == "right" else Button.left
            if kind == "click":
                m.click(b)
            elif kind == "down":
                m.press(b)
            else:
                m.release(b)
            return True, ""
        if kind == "wheel":
            m.scroll(0, int(dy)); return True, ""
        if kind == "text":
            KC().type(text); return True, ""
        return False, "这个系统只支持鼠标和打字（装 pynput 才能按键）"
    except Exception as e:
        return False, "这台电脑没装 pynput，控制不了输入：" + str(e)


# ---------------- 显示器列表 ----------------

def displays():
    out = []
    if IS_WIN:
        try:
            import ctypes
            from ctypes import wintypes
            user32 = ctypes.windll.user32
            user32.SetProcessDPIAware()
            mons = []
            Proc = ctypes.WINFUNCTYPE(ctypes.c_int, ctypes.c_ulong, ctypes.c_ulong,
                                     ctypes.POINTER(wintypes.RECT), ctypes.c_double)

            def _cb(hmon, hdc, rect, data):
                r = rect.contents
                mons.append({"w": r.right - r.left, "h": r.bottom - r.top})
                return 1

            user32.EnumDisplayMonitors(0, 0, Proc(_cb), 0)
            for i, m in enumerate(mons):
                out.append({"id": i, "name": "显示器 %d" % (i + 1), "w": m["w"], "h": m["h"]})
        except Exception:
            pass
    if not out:
        try:
            from PIL import ImageGrab
            img = ImageGrab.grab()
            out.append({"id": 0, "name": "主屏", "w": img.width, "h": img.height})
        except Exception:
            out.append({"id": 0, "name": "主屏", "w": 0, "h": 0})
    return out


# ---------------- 命令 / 电源 ----------------

def run_cmd(cmd, timeout=20):
    try:
        if IS_WIN:
            p = subprocess.run(["cmd", "/c", cmd], capture_output=True, timeout=timeout)
        else:
            p = subprocess.run(["/bin/sh", "-c", cmd], capture_output=True, timeout=timeout)
        o = (p.stdout or b"").decode("utf-8", "replace")
        e = (p.stderr or b"").decode("utf-8", "replace")
        return {"ok": 1, "out": (o + e)[:8000], "code": p.returncode}
    except subprocess.TimeoutExpired:
        return {"ok": 0, "msg": "命令超过 %d 秒没结束，先停了" % timeout}
    except Exception as e:
        return {"ok": 0, "msg": str(e)}


def power(what):
    try:
        if IS_WIN:
            if what == "shutdown":
                subprocess.Popen(["shutdown", "/s", "/t", "8"], shell=False)
                return {"ok": 1, "msg": "8 秒后关机（shutdown /a 可以取消）"}
            if what == "reboot":
                subprocess.Popen(["shutdown", "/r", "/t", "8"], shell=False)
                return {"ok": 1, "msg": "8 秒后重启"}
            if what == "cancel":
                subprocess.Popen(["shutdown", "/a"], shell=False)
                return {"ok": 1, "msg": "已取消"}
        else:
            if what == "shutdown":
                subprocess.Popen(["shutdown", "-h", "+1"])
                return {"ok": 1, "msg": "1 分钟后关机"}
            if what == "reboot":
                subprocess.Popen(["shutdown", "-r", "+1"])
                return {"ok": 1, "msg": "1 分钟后重启"}
            if what == "cancel":
                subprocess.Popen(["shutdown", "-c"])
                return {"ok": 1, "msg": "已取消"}
        return {"ok": 0, "msg": "不认识的电源动作"}
    except Exception as e:
        return {"ok": 0, "msg": str(e)}


# ---------------- 页面 ----------------

PAGE = r"""<!doctype html>
<html lang="zh-CN"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
<title>cosine · 操控电脑</title>
<style>
*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
html,body{margin:0;height:100%;background:#070910;color:#EAF2FF;
 font-family:system-ui,-apple-system,"PingFang SC",sans-serif;overflow:hidden}
#bar{display:flex;align-items:center;gap:8px;padding:8px 10px;background:rgba(14,18,32,.9);
 border-bottom:1px solid rgba(255,255,255,.08);font-size:12px;flex-wrap:wrap}
#bar b{font-weight:800}#bar .sp{flex:1}
#bar button{font-size:11.5px;font-weight:700;padding:7px 11px;border-radius:10px;
 border:1px solid rgba(255,255,255,.14);background:rgba(255,255,255,.06);color:#DCE6F7}
#bar button.pri{background:linear-gradient(135deg,#37C6FF,#7A5CFF);border-color:transparent;color:#fff}
#wrap{position:absolute;inset:44px 0 0;display:flex;align-items:center;justify-content:center;overflow:hidden;background:#05070d}
#scr{max-width:100%;max-height:100%;touch-action:none;display:block}
#hint{position:absolute;left:50%;bottom:14px;transform:translateX(-50%);font-size:11.5px;
 background:rgba(10,14,26,.86);border:1px solid rgba(255,255,255,.12);border-radius:20px;padding:6px 12px;color:#9FB4D4}
#panel{position:absolute;left:0;right:0;bottom:0;background:rgba(12,16,28,.97);border-top:1px solid rgba(255,255,255,.12);
 padding:12px;display:none;gap:8px;flex-direction:column;font-size:12.5px}
#panel.on{display:flex}
#panel textarea{width:100%;height:80px;background:#0A0E1A;color:#DCE6F7;border:1px solid rgba(255,255,255,.14);
 border-radius:10px;padding:8px;font-family:ui-monospace,Consolas,monospace;font-size:12px}
#out{background:#070A12;border:1px solid rgba(255,255,255,.1);border-radius:10px;padding:8px;
 font-family:ui-monospace,Consolas,monospace;font-size:11.5px;color:#9FE6C0;max-height:130px;overflow:auto;white-space:pre-wrap}
#stat{font-size:11px;color:#7E8CA6}
</style></head>
<body>
<div id="bar">
  <b>操控电脑</b><span id="stat">连接中…</span><span class="sp"></span>
  <button onclick="tab(0)">画面</button>
  <button onclick="tab(1)" class="pri">命令</button>
  <button onclick="go('shutdown')">关机</button>
  <button onclick="go('reboot')">重启</button>
  <button onclick="switchDisp()">切换显示屏</button>
</div>
<div id="wrap"><img id="scr" alt=""></div>
<div id="hint">点一下 = 单击，按住拖动 = 移动鼠标，双指 = 滚轮</div>
<div id="panel">
  <textarea id="cmd" placeholder="在这里敲命令，回车执行。Windows 走 cmd，Mac/Linux 走 sh"></textarea>
  <div style="display:flex;gap:8px"><button class="pri" onclick="runCmd()">执行</button><button onclick="hidePanel()">收起</button></div>
  <div id="out">输出会显示在这</div>
</div>
<script>
var K = new URLSearchParams(location.search).get('k') || '';
var img = document.getElementById('scr');
var cur = 0, shows = [], fps = 0, lastT = 0, t0 = 0;
function api(p, body) {
  return fetch(p + (p.indexOf('?') >= 0 ? '&' : '?') + 'k=' + encodeURIComponent(K), body ? {
    method: 'POST', headers: {'Content-Type': 'application/json'}, body: JSON.stringify(body)
  } : undefined).then(function (r) { return r.json().catch(function () { return {}; }); });
}
function shoot() {
  var q = 55;
  var url = '/s.jpg?k=' + encodeURIComponent(K) + '&d=' + cur + '&q=' + q + '&t=' + Date.now();
  var n = new Image();
  n.onload = function () {
    img.src = n.src;
    var now = Date.now();
    if (lastT) fps = Math.round(1000 / Math.max(16, now - lastT));
    lastT = now;
    document.getElementById('stat').textContent = fps + ' fps · ' + n.width + '×' + n.height + ' · ' + (shows[cur] ? shows[cur].name : '主屏');
    setTimeout(shoot, 60);
  };
  n.onerror = function () { setTimeout(shoot, 900); };
  n.src = url;
}
api('/displays').then(function (r) { shows = r.list || []; }).catch(function(){});
shoot();
function pos(e) {
  var r = img.getBoundingClientRect();
  var t = e.touches && e.touches[0] ? e.touches[0] : e;
  var x = (t.clientX - r.left) / r.width;
  var y = (t.clientY - r.top) / r.height;
  return {x: Math.round(x * (img.naturalWidth || 1440)), y: Math.round(y * (img.naturalHeight || 900))};
}
var down = 0, lastMove = 0;
img.addEventListener('touchstart', function (e) {
  if (e.touches.length > 1) { return; }
  down = 1; var p = pos(e);
  api('/ev', {t: 'move', x: p.x, y: p.y});
}, {passive: true});
img.addEventListener('touchmove', function (e) {
  if (e.touches.length > 1) { return; }
  var now = Date.now(); if (now - lastMove < 60) return; lastMove = now;
  var p = pos(e); api('/ev', {t: 'move', x: p.x, y: p.y});
}, {passive: true});
img.addEventListener('touchend', function (e) {
  if (!down) return; down = 0; var p = pos(e.changedTouches ? e.changedTouches[0] : e);
  api('/ev', {t: 'click', x: p.x, y: p.y, btn: 'left'});
}, {passive: true});
img.addEventListener('mousedown', function (e) { var p = pos(e); api('/ev', {t: e.button === 2 ? 'down' : 'down', x: p.x, y: p.y, btn: e.button === 2 ? 'right' : 'left'}); });
img.addEventListener('mouseup', function (e) { var p = pos(e); api('/ev', {t: 'up', x: p.x, y: p.y, btn: e.button === 2 ? 'right' : 'left'}); });
img.addEventListener('mousemove', function (e) { var now = Date.now(); if (now - lastMove < 60) return; lastMove = now; var p = pos(e); api('/ev', {t: 'move', x: p.x, y: p.y}); });
img.addEventListener('wheel', function (e) { e.preventDefault(); api('/ev', {t: 'wheel', dy: e.deltaY > 0 ? -1 : 1}); }, {passive: false});
img.addEventListener('contextmenu', function (e) { e.preventDefault(); });
document.addEventListener('keydown', function (e) {
  if (document.activeElement && document.activeElement.id === 'cmd') return;
  if (e.key === 'Enter') api('/ev', {t: 'key', key: 'enter'});
  else if (e.key === 'Backspace') api('/ev', {t: 'key', key: 'backspace'});
  else if (e.key === 'Escape') api('/ev', {t: 'key', key: 'esc'});
  else if (e.key.length === 1) api('/ev', {t: 'text', text: e.key});
});
function tab(i) {
  document.getElementById('panel').className = i === 1 ? 'on' : '';
  if (i === 1) document.getElementById('cmd').focus();
}
function hidePanel() { document.getElementById('panel').className = ''; }
function runCmd() {
  var c = document.getElementById('cmd').value;
  document.getElementById('out').textContent = '执行中…';
  api('/cmd', {c: c}).then(function (r) {
    document.getElementById('out').textContent = r.ok ? r.out || '(没有输出)' : ('失败：' + r.msg);
  });
}
function go(what) {
  if (what !== 'cancel' && !confirm(what === 'shutdown' ? '确定让这台电脑关机？' : '确定重启？')) return;
  api('/power', {do: what}).then(function (r) { alert(r.msg || '已发送'); });
}
function switchDisp() {
  if (!shows.length) { alert('没读到显示器列表'); return; }
  cur = (cur + 1) % shows.length;
  alert('切到：' + (shows[cur] ? shows[cur].name : ('显示器 ' + (cur + 1))));
}
</script></body></html>
"""


class H(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):
        pass

    def _send(self, code, body, ctype="application/json; charset=utf-8", extra=None):
        if isinstance(body, str):
            body = body.encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("Access-Control-Allow-Origin", "*")
        if extra:
            for k, v in extra.items():
                self.send_header(k, v)
        self.end_headers()
        try:
            self.wfile.write(body)
        except Exception:
            pass

    def _json(self, obj, code=200):
        self._send(code, json.dumps(obj, ensure_ascii=False))

    def _auth(self, q):
        t = (q.get("k") or [""])[0]
        if t != TOKEN:
            self._send(401, json.dumps({"ok": 0, "msg": "口令不对"}, ensure_ascii=False))
            return False
        return True

    def do_GET(self):
        u = urlparse(self.path)
        q = parse_qs(u.query)
        p = u.path
        if p == "/":
            if (q.get("k") or [""])[0] != TOKEN:
                self._send(200, LOCKPAGE, "text/html; charset=utf-8")
                return
            self._send(200, PAGE, "text/html; charset=utf-8")
            return
        if p == "/health":
            self._json({"ok": 1, "host": platform.node(), "os": platform.platform(),
                        "up": int(time.time() - START)})
            return
        if not self._auth(q):
            return
        if p == "/s.jpg":
            d = int((q.get("d") or ["0"])[0] or 0)
            qual = int((q.get("q") or ["55"])[0] or 55)
            jpg = grab(d, 1440, max(30, min(90, qual)))
            if not jpg:
                jpg = fake_jpeg()
            self.send_response(200)
            self.send_header("Content-Type", "image/jpeg")
            self.send_header("Content-Length", str(len(jpg)))
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            try:
                self.wfile.write(jpg)
            except Exception:
                pass
            return
        if p == "/displays":
            self._json({"ok": 1, "list": displays()})
            return
        if p == "/stat":
            self._json({"ok": 1, "fps": FPS.get("last", 0), "up": int(time.time() - START),
                        "host": platform.node(), "os": platform.platform()})
            return
        if p == "/phone":
            # 电脑上显示手机的画面：电脑打开这个页，里面套手机服务器的网址
            target = (q.get("u") or [""])[0]
            self._send(200, phone_page(target), "text/html; charset=utf-8")
            return
        self._send(404, "not found", "text/plain; charset=utf-8")

    def do_POST(self):
        u = urlparse(self.path)
        q = parse_qs(u.query)
        if not self._auth(q):
            return
        try:
            n = int(self.headers.get("Content-Length") or 0)
            data = json.loads(self.rfile.read(n) or b"{}")
        except Exception:
            data = {}
        p = u.path
        if p == "/ev":
            ok, msg = do_input(data.get("t", "move"), data.get("x", 0), data.get("y", 0),
                               data.get("btn", "left"), data.get("dy", 0),
                               data.get("key", ""), data.get("text", ""))
            self._json({"ok": 1 if ok else 0, "msg": msg})
            return
        if p == "/cmd":
            self._json(run_cmd(data.get("c", "")))
            return
        if p == "/power":
            self._json(power(data.get("do", "")))
            return
        self._json({"ok": 0, "msg": "没有这个接口"}, 404)


LOCKPAGE = """<!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>要口令</title>
<style>body{margin:0;height:100vh;display:flex;align-items:center;justify-content:center;
background:#070910;color:#EAF2FF;font-family:system-ui,"PingFang SC",sans-serif;padding:20px}
.c{max-width:360px;background:rgba(255,255,255,.06);border:1px solid rgba(255,255,255,.14);
border-radius:18px;padding:20px}input{width:100%;padding:11px;border-radius:11px;margin-top:10px;
background:#0A0E1A;border:1px solid rgba(255,255,255,.16);color:#fff;font-size:14px;box-sizing:border-box}
button{margin-top:10px;width:100%;padding:11px;border:0;border-radius:11px;font-weight:700;
background:linear-gradient(135deg,#37C6FF,#7A5CFF);color:#fff}
</style></head><body><form class="c" onsubmit="go(event)"><b>这台电脑的入口要口令</b>
<p style="font-size:12px;color:#93A4BE">口令在被控端窗口里打印的那一行地址末尾。</p>
<input id="k" placeholder="粘贴 ?k= 后面的那串"><button>进入</button></form>
<script>function go(e){e.preventDefault();location.href='/?k='+encodeURIComponent(document.getElementById('k').value)}</script>
</body></html>"""


def phone_page(target):
    t = target.replace('"', "")
    return ("""<!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>手机画面</title>
<style>html,body{margin:0;height:100%;background:#05070d;color:#EAF2FF;font-family:system-ui,sans-serif}
#b{padding:8px 10px;font-size:12px;border-bottom:1px solid rgba(255,255,255,.1)}
iframe{width:100%;height:calc(100% - 34px);border:0}</style></head><body>
<div id="b">手机画面：%s</div><iframe src="%s"></iframe></body></html>""" % (t, t))


def lan_ip():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect(("8.8.8.8", 80))
        return s.getsockname()[0]
    except Exception:
        return "127.0.0.1"
    finally:
        s.close()


def main():
    global TOKEN, PORT
    ap = argparse.ArgumentParser()
    ap.add_argument("--port", type=int, default=8770)
    ap.add_argument("--token", default="")
    ap.add_argument("--host", default="0.0.0.0")
    a = ap.parse_args()
    PORT = a.port
    TOKEN = a.token or os.environ.get("COSINE_TOKEN") or ("cosine" + str(int(time.time()))[-6:])
    srv = ThreadingHTTPServer((a.host, PORT), H)
    ip = lan_ip()
    print("=" * 56)
    print(" cosine 增强 · 电脑被控端 已启动")
    print(" 手机打开：  http://%s:%d/?k=%s" % (ip, PORT, TOKEN))
    print(" 本机打开：  http://127.0.0.1:%d/?k=%s" % (PORT, TOKEN))
    print(" 口令：      %s" % TOKEN)
    print(" 关掉这个窗口就是停止被控（Ctrl+C）")
    print("=" * 56)
    try:
        srv.serve_forever()
    except KeyboardInterrupt:
        print("已停止")


if __name__ == "__main__":
    main()
