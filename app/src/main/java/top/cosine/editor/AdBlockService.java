package top.cosine.editor;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 广告拦截 = 一个只接管 DNS 的本地 VPN。
 *
 * 做法：自己起一个 tun，把系统 DNS 指到 10.111.0.2，只把去这个地址的包路由进来。
 * 进来的 DNS 查询先看域名在不在黑名单里：
 *   命中 → 直接回一个「域名不存在」，页面就加载不到广告；
 *   没命中 → 用受保护的 socket 转发给上游 DNS，把答案写回 tun。
 *
 * 边界（界面里也写着）：
 * - 只挡「按域名解析」的广告；同一个域名下的广告位挡不住（那是页面内容，不是 DNS）。
 * - HTTPS 内容看不到，也不解密，别指望它能「过滤网页里的广告图片」。
 * - 应用自己写死 IP、不走 DNS 的，拦不住。
 */
public class AdBlockService extends VpnService implements Runnable {

    public static final String ACTION_START = "top.cosine.editor.ADBLOCK_START";
    public static final String ACTION_STOP = "top.cosine.editor.ADBLOCK_STOP";
    public static final String PREF = "adblock";
    public static final String K_ON = "on";
    public static final String K_MODE = "mode";   // 0 推荐 1 严厉 2 严肃
    public static final String K_LEVEL = "level"; // 0 低 1 中 2 高 3 自动
    public static final String K_BLOCKED = "blocked";

    private static final String VPN_ADDR = "10.111.0.1";
    private static final String DNS_ADDR = "10.111.0.2";
    private static final byte[] DNS_IP = {10, 111, 0, 2};

    private Thread worker;
    private ParcelFileDescriptor tun;
    private volatile boolean running = false;
    private final Set<String> block = new HashSet<String>();
    private int mode = 0, level = 1;
    private long blocked = 0;

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        SharedPreferences sp = getSharedPreferences(PREF, MODE_PRIVATE);
        mode = sp.getInt(K_MODE, 0);
        level = sp.getInt(K_LEVEL, 1);
        blocked = sp.getLong(K_BLOCKED, 0);
        loadList();
        start();
        return START_STICKY;
    }

    private void start() {
        if (running) return;
        try {
            Builder b = new Builder();
            b.setSession("cosine 广告拦截");
            b.addAddress(VPN_ADDR, 32);
            b.addDnsServer(DNS_ADDR);
            b.addRoute(DNS_ADDR, 32);
            if (Build.VERSION.SDK_INT >= 29) b.setMetered(false);
            b.setBlocking(true);
            tun = b.establish();
            if (tun == null) {
                toast("VPN 没建起来（可能被别的 VPN 占着）");
                return;
            }
            running = true;
            worker = new Thread(this, "adblock-dns");
            worker.start();
            notifyOn();
            getSharedPreferences(PREF, MODE_PRIVATE).edit().putBoolean(K_ON, true).apply();
        } catch (Throwable t) {
            toast("开不起来：" + t.getMessage());
            getSharedPreferences(PREF, MODE_PRIVATE).edit().putBoolean(K_ON, false).apply();
        }
    }

    private void loadList() {
        block.clear();
        try {
            java.io.BufferedReader r = new java.io.BufferedReader(
                    new java.io.InputStreamReader(getAssets().open("adblock.txt"), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim().toLowerCase(Locale.ROOT);
                if (line.length() == 0 || line.startsWith("#")) continue;
                block.add(line);
            }
            r.close();
        } catch (Throwable ignored) { }
    }

    private void toast(final String s) {
        new android.os.Handler(getMainLooper()).post(new Runnable() {
            @Override public void run() {
                android.widget.Toast.makeText(AdBlockService.this, s, android.widget.Toast.LENGTH_SHORT).show();
            }
        });
    }

    /** 严厉 / 严肃 模式额外按关键词挡。 */
    private boolean isBlocked(String host) {
        String h = host.toLowerCase(Locale.ROOT);
        if (block.contains(h)) return true;
        // 子域也算：ads.example.com 命中 example.com 这条
        int dot = h.indexOf('.');
        while (dot > 0) {
            if (block.contains(h.substring(dot + 1))) return true;
            dot = h.indexOf('.', dot + 1);
        }
        if (mode >= 1) {
            String[] nasty = {"doubleclick", "googlesyndication", "adservice", "admaster",
                    "umeng", "cnzz", "talkingdata", "applovin", "unityads", "vungle",
                    "chartboost", "ironsrc", "mintegral", "pangle", "bytedance.com"};
            for (String s : nasty) if (h.contains(s)) return true;
        }
        if (mode >= 2) {
            // 严肃：域名里带 ad / ads / track / stat / analytic 这类词的都挡
            String[] words = {"ad.", "ads.", "advert", "track", "stat", "analytic", "banner"};
            if (level != 0) {
                for (String s : words) if (h.contains(s)) return true;
            }
        }
        return false;
    }

    @Override public void run() {
        FileInputStream in = new FileInputStream(tun.getFileDescriptor());
        FileOutputStream out = new FileOutputStream(tun.getFileDescriptor());
        byte[] pkt = new byte[32767];
        DatagramSocket up = null;
        try {
            up = new DatagramSocket();
            protect(up);
            up.setSoTimeout(4000);
        } catch (Throwable t) {
            up = null;
        }
        while (running) {
            try {
                int len = in.read(pkt);
                if (len <= 0) continue;
                if ((pkt[0] >> 4) != 4) continue;         // 只管 IPv4
                int ihl = (pkt[0] & 0x0f) * 4;
                if (len < ihl + 8) continue;
                if (pkt[9] != 17) continue;                // 只管 UDP
                int totalLen = ((pkt[2] & 0xff) << 8) | (pkt[3] & 0xff);
                int udpOff = ihl;
                int srcPort = ((pkt[udpOff] & 0xff) << 8) | (pkt[udpOff + 1] & 0xff);
                int dstPort = ((pkt[udpOff + 2] & 0xff) << 8) | (pkt[udpOff + 3] & 0xff);
                if (dstPort != 53) continue;
                int udpLen = ((pkt[udpOff + 4] & 0xff) << 8) | (pkt[udpOff + 5] & 0xff);
                int dnsLen = udpLen - 8;
                if (dnsLen <= 12 || udpOff + 8 + dnsLen > totalLen) continue;
                byte[] dns = new byte[dnsLen];
                System.arraycopy(pkt, udpOff + 8, dns, 0, dnsLen);
                String host = qname(dns);
                if (host == null) continue;

                if (isBlocked(host)) {
                    blocked++;
                    if (blocked % 5 == 0) saveBlocked();
                    byte[] resp = nxdomain(dns);
                    write(out, DNS_IP, srcIp(pkt), 53, srcPort, resp);
                    continue;
                }
                if (up == null) continue;
                // 转发给上游
                byte[] upIp = {(byte) 223, (byte) 5, (byte) 5, (byte) 5};
                byte[] q = dns;
                DatagramPacket dq = new DatagramPacket(q, q.length, InetAddress.getByAddress(upIp), 53);
                up.send(dq);
                byte[] buf = new byte[1500];
                DatagramPacket dr = new DatagramPacket(buf, buf.length);
                try { up.receive(dr); } catch (Throwable te) { continue; }
                byte[] ans = new byte[dr.getLength()];
                System.arraycopy(dr.getData(), 0, ans, 0, ans.length);
                write(out, DNS_IP, srcIp(pkt), 53, srcPort, ans);
            } catch (Throwable t) {
                if (!running) break;
                try { Thread.sleep(60); } catch (Throwable ignored) { }
            }
        }
        try { in.close(); } catch (Throwable ignored) { }
        try { out.close(); } catch (Throwable ignored) { }
        if (up != null) up.close();
    }

    private void saveBlocked() {
        getSharedPreferences(PREF, MODE_PRIVATE).edit().putLong(K_BLOCKED, blocked).apply();
    }

    private byte[] srcIp(byte[] pkt) {
        return new byte[]{pkt[12], pkt[13], pkt[14], pkt[15]};
    }

    /** 把 DNS 响应包成 IP+UDP 写回 tun。 */
    private void write(FileOutputStream out, byte[] src, byte[] dst, int sp, int dp, byte[] dns) {
        try {
            int udpLen = 8 + dns.length;
            int total = 20 + udpLen;
            byte[] p = new byte[total];
            p[0] = 0x45;
            p[1] = 0;
            p[2] = (byte) (total >> 8);
            p[3] = (byte) total;
            p[4] = 0; p[5] = 0;
            p[6] = 0x40; p[7] = 0;
            p[8] = 64;
            p[9] = 17;
            p[10] = 0; p[11] = 0;
            System.arraycopy(src, 0, p, 12, 4);
            System.arraycopy(dst, 0, p, 16, 4);
            int ipSum = checksum(p, 0, 20);
            p[10] = (byte) (ipSum >> 8);
            p[11] = (byte) ipSum;
            p[20] = (byte) (sp >> 8); p[21] = (byte) sp;
            p[22] = (byte) (dp >> 8); p[23] = (byte) dp;
            p[24] = (byte) (udpLen >> 8); p[25] = (byte) udpLen;
            p[26] = 0; p[27] = 0;
            System.arraycopy(dns, 0, p, 28, dns.length);
            // UDP 校验和（带伪首部）
            byte[] ph = new byte[12 + udpLen];
            System.arraycopy(src, 0, ph, 0, 4);
            System.arraycopy(dst, 0, ph, 4, 4);
            ph[9] = 17;
            ph[10] = (byte) (udpLen >> 8);
            ph[11] = (byte) udpLen;
            System.arraycopy(p, 20, ph, 12, udpLen);
            int us = checksum(ph, 0, ph.length);
            if (us == 0) us = 0xffff;
            p[26] = (byte) (us >> 8);
            p[27] = (byte) us;
            out.write(p, 0, total);
        } catch (Throwable ignored) { }
    }

    private int checksum(byte[] d, int off, int len) {
        long sum = 0;
        for (int i = 0; i < len; i += 2) {
            int hi = d[off + i] & 0xff;
            int lo = (i + 1 < len) ? (d[off + i + 1] & 0xff) : 0;
            sum += (hi << 8) | lo;
        }
        while ((sum >> 16) != 0) sum = (sum & 0xffff) + (sum >> 16);
        return (int) (~sum) & 0xffff;
    }

    /** 从 DNS 查询里抠出域名。 */
    private String qname(byte[] dns) {
        try {
            int i = 12;
            StringBuilder sb = new StringBuilder();
            while (i < dns.length) {
                int n = dns[i] & 0xff;
                if (n == 0) break;
                if ((n & 0xc0) != 0) return null;
                i++;
                if (i + n > dns.length) return null;
                if (sb.length() > 0) sb.append('.');
                sb.append(new String(dns, i, n, "ISO-8859-1"));
                i += n;
            }
            return sb.length() == 0 ? null : sb.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    /** 造一个「域名不存在」的应答：把问题原样抄回去，RCODE 设 3。 */
    private byte[] nxdomain(byte[] q) {
        int i = 12;
        while (i < q.length) {
            int n = q[i] & 0xff;
            if (n == 0) { i++; break; }
            if ((n & 0xc0) != 0) break;
            i += n + 1;
        }
        int end = Math.min(q.length, i + 4);
        byte[] r = new byte[end];
        System.arraycopy(q, 0, r, 0, end);
        r[2] = (byte) ((r[2] | 0x80) & 0xff);
        r[3] = (byte) 0x83;
        r[6] = 0; r[7] = 0;
        r[8] = 0; r[9] = 0;
        r[10] = 0; r[11] = 0;
        return r;
    }

    private void notifyOn() {
        try {
            Intent i = new Intent(this, AdBlockActivity.class);
            PendingIntent pi = PendingIntent.getActivity(this, 0, i,
                    Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(this, "adblock")
                    : new Notification.Builder(this);
            b.setContentTitle("广告拦截在跑")
                    .setContentText("只接管 DNS，关掉它就从通知栏关")
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentIntent(pi)
                    .setOngoing(true);
            if (Build.VERSION.SDK_INT >= 26) {
                android.app.NotificationChannel ch = new android.app.NotificationChannel(
                        "adblock", "广告拦截", android.app.NotificationManager.IMPORTANCE_MIN);
                ((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE))
                        .createNotificationChannel(ch);
            }
            startForeground(4711, b.build());
        } catch (Throwable ignored) { }
    }

    @Override public void onRevoke() {
        stopSelf();
    }

    @Override public void onDestroy() {
        running = false;
        saveBlocked();
        getSharedPreferences(PREF, MODE_PRIVATE).edit().putBoolean(K_ON, false).apply();
        try { if (tun != null) tun.close(); } catch (Throwable ignored) { }
        tun = null;
        try { if (worker != null) worker.interrupt(); } catch (Throwable ignored) { }
        try { stopForeground(true); } catch (Throwable ignored) { }
        super.onDestroy();
    }
}