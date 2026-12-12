package top.cosine.editor;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothServerSocket;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.os.Build;
import android.os.Handler;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 蓝牙：列已配对、扫描、接收文件。
 *
 * 不碰隐藏 API。安卓 12 起要 BLUETOOTH_CONNECT / BLUETOOTH_SCAN，
 * 没给就返回空列表 + 一句说明，不崩。
 */
public final class BtCore {

    private BtCore() {}

    public static BluetoothAdapter adapter() {
        try {
            return BluetoothAdapter.getDefaultAdapter();
        } catch (Throwable t) {
            return null;
        }
    }

    public static String state() {
        BluetoothAdapter a = adapter();
        if (a == null) return "这台设备没有蓝牙";
        if (!a.isEnabled()) return "蓝牙已关闭";
        return "蓝牙已开：" + safeName(a);
    }

    private static String safeName(BluetoothAdapter a) {
        try {
            String n = a.getName();
            return n == null ? "未命名" : n;
        } catch (Throwable t) {
            return "读不到名字（缺蓝牙权限）";
        }
    }

    public static final class Dev {
        public String name;
        public String addr;
        public boolean bonded;
    }

    public static List<Dev> bonded() {
        List<Dev> out = new ArrayList<Dev>();
        try {
            BluetoothAdapter a = adapter();
            if (a == null || !a.isEnabled()) return out;
            Set<BluetoothDevice> set = a.getBondedDevices();
            if (set == null) return out;
            for (BluetoothDevice d : set) {
                Dev v = new Dev();
                v.name = d.getName() == null ? "未命名" : d.getName();
                v.addr = d.getAddress();
                v.bonded = true;
                out.add(v);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public interface Find {
        void onDevice(Dev d);
        void onEnd(String msg);
    }

    /** 开始经典蓝牙扫描（会弹出位置/附近设备权限）。 */
    public static boolean startScan(final Context ctx, final Find cb, final Handler h) {
        final BluetoothAdapter a = adapter();
        if (a == null || !a.isEnabled()) {
            cb.onEnd("蓝牙没开");
            return false;
        }
        try {
            a.startDiscovery();
            final android.content.BroadcastReceiver[] rr =
                    new android.content.BroadcastReceiver[1];
            rr[0] = new android.content.BroadcastReceiver() {
                @Override public void onReceive(final Context c, android.content.Intent i) {
                    try {
                        if (BluetoothDevice.ACTION_FOUND.equals(i.getAction())) {
                            BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                            if (d == null) return;
                            final Dev v = new Dev();
                            v.name = d.getName() == null ? "未命名设备" : d.getName();
                            v.addr = d.getAddress();
                            h.post(new Runnable() {
                                @Override public void run() { cb.onDevice(v); }
                            });
                        } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(i.getAction())) {
                            h.post(new Runnable() {
                                @Override public void run() { cb.onEnd("扫描结束"); }
                            });
                            try { ctx.unregisterReceiver(rr[0]); } catch (Throwable ignored) { }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            };
            android.content.IntentFilter f = new android.content.IntentFilter();
            f.addAction(BluetoothDevice.ACTION_FOUND);
            f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
            ctx.registerReceiver(rr[0], f);
            return true;
        } catch (Throwable t) {
            cb.onEnd("扫描起不来：" + t.getMessage());
            return false;
        }
    }

    // ---------------- 蓝牙收文件 ----------------

    private static BluetoothServerSocket server;
    private static volatile boolean receiving;

    public static boolean receiving() { return receiving; }

    /** 开一个蓝牙收文件的通道，等对面发。文件落到 dir 里。 */
    public static void startReceive(final File dir, final Handler h, final Find cb) {
        final BluetoothAdapter a = adapter();
        if (a == null || !a.isEnabled()) {
            cb.onEnd("蓝牙没开");
            return;
        }
        if (receiving) {
            cb.onEnd("已经在等了");
            return;
        }
        Store.ensure(dir);
        receiving = true;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    server = a.listenUsingRfcommWithServiceRecord("cosine",
                            java.util.UUID.fromString("8ce255c0-200a-11e0-ac64-0800200c9a66"));
                    h.post(new Runnable() {
                        @Override public void run() { cb.onEnd("等对面发文件…（对方用蓝牙分享选本机）"); }
                    });
                    BluetoothSocket s = server.accept();
                    InputStream in = s.getInputStream();
                    File out = new File(dir, "bt-" + System.currentTimeMillis() + ".bin");
                    FileOutputStream fo = new FileOutputStream(out);
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) fo.write(buf, 0, n);
                    fo.close();
                    s.close();
                    final long size = out.length();
                    h.post(new Runnable() {
                        @Override public void run() { cb.onEnd("收到文件 " + NetCore.human(size)); }
                    });
                } catch (Throwable t) {
                    final String m = t.getMessage();
                    h.post(new Runnable() {
                        @Override public void run() { cb.onEnd("接收结束：" + m); }
                    });
                } finally {
                    receiving = false;
                    try { if (server != null) server.close(); } catch (Throwable ignored) { }
                    server = null;
                }
            }
        }).start();
    }

    public static void stopReceive() {
        receiving = false;
        try { if (server != null) server.close(); } catch (Throwable ignored) { }
        server = null;
    }

    public static boolean needsNewPermission() {
        return Build.VERSION.SDK_INT >= 31;
    }
}