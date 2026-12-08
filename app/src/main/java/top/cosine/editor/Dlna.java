package top.cosine.editor;

import android.content.Context;
import android.net.wifi.WifiManager;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * 真的投屏：DLNA / UPnP AVTransport。
 *
 * 流程就是电视厂商那套标准：
 *   1) 手机往 239.255.255.250:1900 发 M-SEARCH，问谁家能当 MediaRenderer；
 *   2) 拿到设备描述 XML，取 friendlyName 和 AVTransport 的 controlURL；
 *   3) 手机起一个局域网 HTTP 服务，把要放的视频挂成 http://手机IP:端口/名字；
 *   4) 对 controlURL 发 SetAVTransportURI + Play，电视自己去那个地址拉流。
 *
 * 不需要电视装 App，只要它支持 DLNA（大部分智能电视、投屏盒子、小米电视的「投屏」都支持）。
 */
public final class Dlna {

    public static class Device {
        public String name = "电视";
        public String location = "";
        public String controlUrl = "";
        public String host = "";
        public String toString() { return name; }
    }

    /** 扫描局域网里的投屏设备。阻塞，调用方放子线程。 */
    public static List<Device> discover(int timeoutMs) {
        List<Device> out = new ArrayList<>();
        DatagramSocket sock = null;
        try {
            InetAddress group = InetAddress.getByName("239.255.255.250");
            sock = new DatagramSocket();
            sock.setSoTimeout(1200);
            String[] sts = {
                    "urn:schemas-upnp-org:device:MediaRenderer:1",
                    "ssdp:all"
            };
            for (int round = 0; round < 2; round++) {
                for (String st : sts) {
                    String msg = "M-SEARCH * HTTP/1.1\r\n"
                            + "HOST: 239.255.255.250:1900\r\n"
                            + "MAN: \"ssdp:discover\"\r\n"
                            + "MX: 2\r\n"
                            + "ST: " + st + "\r\n\r\n";
                    byte[] b = msg.getBytes("UTF-8");
                    sock.send(new DatagramPacket(b, b.length,
                            new InetSocketAddress(group, 1900)));
                }
            }
            long end = System.currentTimeMillis() + timeoutMs;
            byte[] buf = new byte[2048];
            while (System.currentTimeMillis() < end) {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                try {
                    sock.receive(p);
                } catch (Throwable te) {
                    continue;
                }
                String r = new String(p.getData(), 0, p.getLength(), "UTF-8");
                String loc = header(r, "LOCATION");
                if (loc == null) continue;
                boolean dup = false;
                for (Device d : out) if (d.location.equals(loc)) dup = true;
                if (dup) continue;
                Device d = describe(loc);
                if (d != null && d.controlUrl != null && !d.controlUrl.isEmpty()) out.add(d);
            }
        } catch (Throwable ignored) {
        } finally {
            try { if (sock != null) sock.close(); } catch (Throwable ignored) { }
        }
        return out;
    }

    private static String header(String resp, String key) {
        if (resp == null) return null;
        String[] lines = resp.split("\r\n");
        for (String l : lines) {
            int c = l.indexOf(':');
            if (c <= 0) continue;
            if (l.substring(0, c).trim().equalsIgnoreCase(key)) return l.substring(c + 1).trim();
        }
        return null;
    }

    /** 拉设备描述，找 AVTransport 的控制地址。 */
    private static Device describe(String location) {
        try {
            String xml = fetch(location);
            if (xml == null) return null;
            Device d = new Device();
            d.location = location;
            try {
                URL u = new URL(location);
                d.host = u.getHost();
            } catch (Throwable ignored) { }
            XmlPullParserFactory f = XmlPullParserFactory.newInstance();
            XmlPullParser p = f.newPullParser();
            p.setInput(new StringReader(xml));
            String curService = null;
            String ctrl = null;
            int ev = p.getEventType();
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) {
                    String tag = p.getName();
                    if (tag.equalsIgnoreCase("friendlyName") && d.name.equals("电视")) {
                        String v = p.nextText();
                        if (v != null && !v.trim().isEmpty()) d.name = v.trim();
                    } else if (tag.equalsIgnoreCase("serviceType")) {
                        curService = p.nextText();
                    } else if (tag.equalsIgnoreCase("controlURL")) {
                        String v = p.nextText();
                        if (curService != null && curService.toLowerCase().contains("avtransport")) {
                            ctrl = v == null ? null : v.trim();
                        }
                    }
                }
                ev = p.next();
            }
            if (ctrl != null) d.controlUrl = absolute(location, ctrl);
            return d;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String absolute(String base, String rel) {
        if (rel == null) return null;
        if (rel.startsWith("http://") || rel.startsWith("https://")) return rel;
        try {
            URL b = new URL(base);
            String root = b.getProtocol() + "://" + b.getHost()
                    + (b.getPort() > 0 ? ":" + b.getPort() : "");
            if (rel.startsWith("/")) return root + rel;
            String path = b.getPath();
            int slash = path.lastIndexOf('/');
            String dir = slash >= 0 ? path.substring(0, slash + 1) : "/";
            return root + dir + rel;
        } catch (Throwable t) {
            return rel;
        }
    }

    private static String fetch(String url) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(2500);
            c.setReadTimeout(2500);
            c.setRequestProperty("Connection", "close");
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            return new String(bo.toByteArray(), "UTF-8");
        } catch (Throwable t) {
            return null;
        }
    }

    /** 让电视放这个地址。 */
    public static String play(Device d, String mediaUrl, String title) {
        String meta = "<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\""
                + " xmlns:dc=\"http://purl.org/dc/elements/1.1/\""
                + " xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\">"
                + "<item id=\"0\" parentID=\"-1\" restricted=\"1\">"
                + "<dc:title>" + esc(title) + "</dc:title>"
                + "<upnp:class>object.item.videoItem</upnp:class>"
                + "<res protocolInfo=\"http-get:*:video/mp4:*\">" + esc(mediaUrl) + "</res>"
                + "</item></DIDL-Lite>";
        String setUri = "<?xml version=\"1.0\" encoding=\"utf-8\"?>"
                + "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\""
                + " s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body>"
                + "<u:SetAVTransportURI xmlns:u=\"urn:schemas-upnp-org:service:AVTransport:1\">"
                + "<InstanceID>0</InstanceID>"
                + "<CurrentURI>" + esc(mediaUrl) + "</CurrentURI>"
                + "<CurrentURIMetaData>" + esc(meta) + "</CurrentURIMetaData>"
                + "</u:SetAVTransportURI></s:Body></s:Envelope>";
        String play = "<?xml version=\"1.0\" encoding=\"utf-8\"?>"
                + "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\""
                + " s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body>"
                + "<u:Play xmlns:u=\"urn:schemas-upnp-org:service:AVTransport:1\">"
                + "<InstanceID>0</InstanceID><Speed>1</Speed>"
                + "</u:Play></s:Body></s:Envelope>";
        String r1 = soap(d.controlUrl, "SetAVTransportURI", setUri);
        String r2 = soap(d.controlUrl, "Play", play);
        if (r2 == null) return "电视没有响应播放指令（可能只支持部分协议）";
        return r1 == null ? "已发送，但设置地址时电视报错，画面可能出不来" : "已在电视上播放";
    }

    public static String stop(Device d) {
        String body = "<?xml version=\"1.0\" encoding=\"utf-8\"?>"
                + "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\""
                + " s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body>"
                + "<u:Stop xmlns:u=\"urn:schemas-upnp-org:service:AVTransport:1\">"
                + "<InstanceID>0</InstanceID></u:Stop></s:Body></s:Envelope>";
        return soap(d.controlUrl, "Stop", body);
    }

    private static String soap(String url, String action, String body) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setRequestMethod("POST");
            c.setConnectTimeout(3500);
            c.setReadTimeout(3500);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"");
            c.setRequestProperty("SOAPACTION", "\"urn:schemas-upnp-org:service:AVTransport:1#" + action + "\"");
            OutputStream os = c.getOutputStream();
            os.write(body.getBytes("UTF-8"));
            os.close();
            int code = c.getResponseCode();
            if (code >= 200 && code < 300) return "";
            InputStream in = c.getErrorStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            if (in != null) {
                byte[] buf = new byte[2048];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                in.close();
            }
            String s = new String(bo.toByteArray(), "UTF-8");
            return s.isEmpty() ? null : s;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    // ---------------- 本机 HTTP，把文件挂出去 --------------

    private ServerSocket server;
    private File file;
    private volatile boolean running;

    public int start(File f) throws Exception {
        stopServer();
        file = f;
        server = new ServerSocket(0);
        running = true;
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                while (running) {
                    try {
                        final Socket s = server.accept();
                        new Thread(new Runnable() {
                            @Override public void run() { handle(s); }
                        }).start();
                    } catch (Throwable ignored) { }
                }
            }
        });
        t.setDaemon(true);
        t.start();
        return server.getLocalPort();
    }

    public void stopServer() {
        running = false;
        try { if (server != null) server.close(); } catch (Throwable ignored) { }
        server = null;
    }

    public String urlFor(int port) {
        return "http://" + localIp() + ":" + port + "/" + uri(file.getName());
    }

    private static String uri(String name) {
        try {
            return java.net.URLEncoder.encode(name, "UTF-8").replace("+", "%20");
        } catch (Throwable t) {
            return "media";
        }
    }

    /** 本机在 WiFi 上的地址。 */
    public static String localIp() {
        try {
            java.util.Enumeration<java.net.NetworkInterface> en =
                    java.net.NetworkInterface.getNetworkInterfaces();
            while (en.hasMoreElements()) {
                java.net.NetworkInterface ni = en.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                String n = ni.getName();
                if (n == null || !(n.startsWith("wlan") || n.startsWith("ap") || n.startsWith("eth"))) continue;
                java.util.Enumeration<InetAddress> as = ni.getInetAddresses();
                while (as.hasMoreElements()) {
                    InetAddress a = as.nextElement();
                    if (!a.isLoopbackAddress()) return a.getHostAddress();
                }
            }
        } catch (Throwable ignored) { }
        return "127.0.0.1";
    }

    /** 极简 HTTP：支持 HEAD 和 Range，电视拉流基本都靠 Range。 */
    private void handle(Socket s) {
        try {
            s.setSoTimeout(8000);
            InputStream in = s.getInputStream();
            OutputStream out = s.getOutputStream();
            StringBuilder head = new StringBuilder();
            int c;
            while ((c = in.read()) != -1) {
                head.append((char) c);
                if (head.length() >= 4 && head.substring(head.length() - 4).equals("\r\n\r\n")) break;
                if (head.length() > 4096) break;
            }
            String first = head.toString().split("\r\n")[0];
            long total = file.length();
            long start = 0, end = total - 1;
            int code = 200;
            String rng = null;
            for (String line : head.toString().split("\r\n")) {
                if (line.toLowerCase().startsWith("range:")) rng = line.substring(6).trim();
            }
            if (rng != null) {
                try {
                    String[] part = rng.replace("bytes=", "").split("-");
                    start = Long.parseLong(part[0].trim());
                    if (part.length > 1 && !part[1].trim().isEmpty()) end = Long.parseLong(part[1].trim());
                    if (end >= total) end = total - 1;
                    code = 206;
                } catch (Throwable ignored) { }
            }
            String ct = Saver.mimeOf(file.getName());
            StringBuilder h = new StringBuilder();
            h.append("HTTP/1.1 ").append(code == 206 ? "206 Partial Content" : "200 OK").append("\r\n");
            h.append("Content-Type: ").append(ct).append("\r\n");
            h.append("Accept-Ranges: bytes\r\n");
            h.append("Content-Length: ").append(end - start + 1).append("\r\n");
            if (code == 206) {
                h.append("Content-Range: bytes ").append(start).append("-").append(end)
                        .append("/").append(total).append("\r\n");
            }
            h.append("Connection: close\r\n\r\n");
            out.write(h.toString().getBytes("UTF-8"));
            if (!first.startsWith("HEAD")) {
                FileInputStream fi = new FileInputStream(file);
                fi.skip(start);
                byte[] buf = new byte[64 * 1024];
                long left = end - start + 1;
                while (left > 0) {
                    int n = fi.read(buf, 0, (int) Math.min(buf.length, left));
                    if (n <= 0) break;
                    out.write(buf, 0, n);
                    left -= n;
                }
                fi.close();
            }
            out.flush();
            s.close();
        } catch (Throwable ignored) {
            try { s.close(); } catch (Throwable ignored2) { }
        }
    }

    /** WiFi 是否连着。 */
    public static boolean onWifi(Context c) {
        try {
            WifiManager wm = (WifiManager) c.getApplicationContext()
                    .getSystemService(Context.WIFI_SERVICE);
            return wm != null && wm.isWifiEnabled()
                    && wm.getConnectionInfo() != null
                    && wm.getConnectionInfo().getNetworkId() >= 0;
        } catch (Throwable t) {
            return false;
        }
    }
}
