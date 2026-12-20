package top.cosine.editor;

import android.content.Context;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.TrafficStats;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/** WiFi 版的后台逻辑：扫描、连接、热点、测速、流量、卫星。全部用系统公开能力，不 root、不 adb。 */
public final class NetCore {

    private NetCore() {}

    public static WifiManager wifi(Context c) {
        return (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
    }

    public static ConnectivityManager cm(Context c) {
        return (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
    }

    // ---------------- 当前连接 ----------------

    public static String currentSsid(Context c) {
        try {
            WifiManager w = wifi(c);
            if (w == null) return "—";
            if (!w.isWifiEnabled()) return "WiFi 已关闭";
            String s = w.getConnectionInfo() == null ? null : w.getConnectionInfo().getSSID();
            if (s == null) return "未连接";
            return s.replace("\"", "");
        } catch (Throwable t) {
            return "读不到（缺定位权限，安卓 10 起读 SSID 需要）";
        }
    }

    public static String localIp(Context c) {
        try {
            java.net.NetworkInterface it = java.net.NetworkInterface.getByName("wlan0");
            if (it == null) {
                java.util.Enumeration<java.net.NetworkInterface> all = java.net.NetworkInterface.getNetworkInterfaces();
                while (all.hasMoreElements()) {
                    java.net.NetworkInterface ni = all.nextElement();
                    if (!ni.isUp()) continue;
                    java.util.Enumeration<java.net.InetAddress> as = ni.getInetAddresses();
                    while (as.hasMoreElements()) {
                        java.net.InetAddress a = as.nextElement();
                        if (!a.isLoopbackAddress() && a instanceof java.net.Inet4Address) return a.getHostAddress();
                    }
                }
                return "—";
            }
            java.util.Enumeration<java.net.InetAddress> as = it.getInetAddresses();
            while (as.hasMoreElements()) {
                java.net.InetAddress a = as.nextElement();
                if (a instanceof java.net.Inet4Address && !a.isLoopbackAddress()) return a.getHostAddress();
            }
            return "—";
        } catch (Throwable t) {
            return "—";
        }
    }

    /** 上行 / 下行累计流量，给「节省流量」那块用。 */
    public static String traffic(Context c) {
        long up = TrafficStats.getTotalTxBytes();
        long down = TrafficStats.getTotalRxBytes();
        if (up <= 0 && down <= 0) return "系统没给流量统计（部分 ROM 会封掉）";
        return "本机累计 下行 " + human(down) + " · 上行 " + human(up)
                + "\n本应用 下行 " + human(TrafficStats.getUidRxBytes(android.os.Process.myUid()))
                + " · 上行 " + human(TrafficStats.getUidTxBytes(android.os.Process.myUid()));
    }

    public static String human(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return String.format("%.1f KB", b / 1024.0);
        if (b < 1024L * 1024 * 1024) return String.format("%.1f MB", b / 1048576.0);
        return String.format("%.2f GB", b / 1073741824.0);
    }

    // ---------------- 扫描 ----------------

    public static final class Ap {
        public String ssid;
        public int level;      // 0-4
        public String cap;     // 加密方式
        public boolean open;
        public int freq;
    }

    public static List<Ap> lastScan(Context c) {
        List<Ap> out = new ArrayList<Ap>();
        try {
            WifiManager w = wifi(c);
            if (w == null) return out;
            List<ScanResult> rs = w.getScanResults();
            if (rs == null) return out;
            for (ScanResult r : rs) {
                Ap a = new Ap();
                a.ssid = r.SSID == null || r.SSID.isEmpty() ? "(隐藏网络)" : r.SSID;
                a.level = WifiManager.calculateSignalLevel(r.level, 5);
                a.freq = r.frequency;
                a.cap = r.capabilities == null ? "" : r.capabilities;
                a.open = a.cap.isEmpty() || a.cap.contains("ESS") && !a.cap.contains("WPA")
                        && !a.cap.contains("WEP");
                out.add(a);
            }
        } catch (Throwable ignored) {
        }
        // 信号强的排前面
        java.util.Collections.sort(out, new java.util.Comparator<Ap>() {
            @Override public int compare(Ap x, Ap y) { return y.level - x.level; }
        });
        return out;
    }

    /** 百分比信号，进度条用。 */
    public static int pct(int level) {
        return Math.max(0, Math.min(100, level * 25));
    }

    // ---------------- 连接 ----------------

    public interface Cb {
        void done(boolean ok, String msg);
    }

    /** 连一个 WiFi。安卓 10 起用 NetworkSpecifier（系统弹「是否连接」），之前用旧接口。 */
    public static void connect(Context c, final String ssid, final String pwd, final Cb cb) {
        final Handler h = new Handler(Looper.getMainLooper());
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                android.net.wifi.WifiNetworkSpecifier.Builder b =
                        new android.net.wifi.WifiNetworkSpecifier.Builder().setSsid(ssid);
                if (pwd != null && !pwd.isEmpty()) b.setWpa2Passphrase(pwd);
                android.net.NetworkRequest req = new android.net.NetworkRequest.Builder()
                        .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                        .setNetworkSpecifier(b.build())
                        .build();
                final ConnectivityManager.NetworkCallback ncb = new ConnectivityManager.NetworkCallback() {
                    @Override public void onAvailable(Network n) {
                        h.post(new Runnable() {
                            @Override public void run() { cb.done(true, "连上了：" + ssid + "（系统会记住这次选择）"); }
                        });
                    }
                    @Override public void onUnavailable() {
                        h.post(new Runnable() {
                            @Override public void run() { cb.done(false, "系统没连上，可能密码错或信号太弱"); }
                        });
                    }
                };
                cm(c).requestNetwork(req, ncb);
                h.postDelayed(new Runnable() {
                    @Override public void run() { cb.done(false, "等了 20 秒没结果，弹窗是不是被你取消了？"); }
                }, 20000);
            } catch (Throwable t) {
                cb.done(false, "发起连接失败：" + t);
            }
            return;
        }
        // 老系统
        try {
            WifiManager w = wifi(c);
            android.net.wifi.WifiConfiguration cf = new android.net.wifi.WifiConfiguration();
            cf.SSID = "\"" + ssid + "\"";
            if (pwd == null || pwd.isEmpty()) {
                cf.allowedKeyManagement.set(android.net.wifi.WifiConfiguration.KeyMgmt.NONE);
            } else {
                cf.preSharedKey = "\"" + pwd + "\"";
            }
            int id = w.addNetwork(cf);
            if (id < 0) {
                cb.done(false, "系统拒绝了这个配置（可能已存在同名网络）");
                return;
            }
            w.disconnect();
            boolean ok = w.enableNetwork(id, true);
            w.reconnect();
            cb.done(ok, ok ? "已发起连接：" + ssid : "连接失败");
        } catch (Throwable t) {
            cb.done(false, "连接出错：" + t);
        }
    }

    // ---------------- 热点 ----------------

    private static Object hotspot;

    /** 安卓 8 起可以开「本机热点」，系统会给随机 SSID 和密码。 */
    @android.annotation.TargetApi(26)
    public static void hotspotOn(Context c, final Cb cb) {
        if (Build.VERSION.SDK_INT < 26) {
            cb.done(false, "自动开热点要安卓 8.0 以上，这台机器只能去系统设置里手动开");
            return;
        }
        try {
            WifiManager w = wifi(c);
            w.startLocalOnlyHotspot(new WifiManager.LocalOnlyHotspotCallback() {
                @Override public void onStarted(WifiManager.LocalOnlyHotspotReservation r) {
                    hotspot = r;
                    String ssid = r.getWifiConfiguration() == null ? "?" : r.getWifiConfiguration().SSID;
                    String pass = r.getWifiConfiguration() == null ? "?" : r.getWifiConfiguration().preSharedKey;
                    cb.done(true, "热点已开\n名称：" + ssid + "\n密码：" + pass);
                }
                @Override public void onStopped() { hotspot = null; }
                @Override public void onFailed(int reason) { cb.done(false, "开热点失败，原因码 " + reason); }
            }, new Handler(Looper.getMainLooper()));
        } catch (Throwable t) {
            cb.done(false, "开热点出错：" + t);
        }
    }

    @android.annotation.TargetApi(26)
    public static void hotspotOff() {
        try {
            if (hotspot != null) {
                ((WifiManager.LocalOnlyHotspotReservation) hotspot).close();
                hotspot = null;
            }
        } catch (Throwable ignored) {
        }
    }

    // ---------------- 测速 ----------------

    /** 先测延迟（TCP 握手），再下 1MB 算速度。放后台线程。 */
    public static String speedTest() {
        StringBuilder sb = new StringBuilder();
        String[] hosts = {"www.baidu.com", "github.com", "8.8.8.8"};
        for (String hst : hosts) {
            long t0 = System.currentTimeMillis();
            boolean ok = false;
            try {
                ok = InetAddress.getByName(hst).isReachable(1500);
            } catch (Throwable ignored) {
            }
            long dt = System.currentTimeMillis() - t0;
            sb.append(hst).append("：").append(ok ? dt + " ms" : "不通").append('\n');
        }
        // 下载测速
        long t0 = System.currentTimeMillis();
        long got = 0;
        try {
            URL u = new URL("https://github.com/1118xy/cosine/releases/download/v1.22.0/cosine-1.22.0-guide.txt");
            HttpURLConnection c = (HttpURLConnection) u.openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            InputStream in = c.getInputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                got += n;
                if (System.currentTimeMillis() - t0 > 6000) break;
            }
            in.close();
        } catch (Throwable t) {
            sb.append("下载测试失败：").append(t.getMessage()).append('\n');
        }
        long dt = Math.max(1, System.currentTimeMillis() - t0);
        double kbps = got / 1024.0 / (dt / 1000.0);
        sb.append("下载 ").append(human(got)).append(" / ").append(dt).append(" ms ≈ ")
                .append(String.format("%.0f", kbps)).append(" KB/s");
        return sb.toString();
    }
}