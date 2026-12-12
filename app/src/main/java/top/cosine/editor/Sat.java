package top.cosine.editor;

import android.annotation.TargetApi;
import android.content.Context;
import android.location.GnssStatus;
import android.location.LocationManager;
import android.os.Build;
import android.os.Handler;

/**
 * 卫星状态。GnssStatus 要安卓 7.0，单独放一类，低版本根本不加载。
 */
@TargetApi(24)
public final class Sat {

    private static GnssStatus.Callback live;

    private Sat() {}

    public interface Cb {
        void onCount(String text);
    }

    public static void read(Context c, Handler h, final Cb cb) {
        if (Build.VERSION.SDK_INT < 24) {
            cb.onCount("卫星状态要安卓 7.0 以上。");
            return;
        }
        try {
            final LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
            stop(c);
            GnssStatus.Callback s = new GnssStatus.Callback() {
                @Override public void onSatelliteStatusChanged(GnssStatus st) {
                    int n = st.getSatelliteCount();
                    int used = 0;
                    float best = 0;
                    for (int i = 0; i < n; i++) {
                        if (st.usedInFix(i)) used++;
                        if (st.getCn0DbHz(i) > best) best = st.getCn0DbHz(i);
                    }
                    cb.onCount("收到 " + n + " 颗，参与定位 " + used + " 颗，最强 "
                            + String.format(java.util.Locale.CHINA, "%.0f", best) + " dBHz");
                }
            };
            live = s;
            lm.registerGnssStatusCallback(s, h);
            h.postDelayed(new Runnable() {
                @Override public void run() {
                    try {
                        if (live != null) lm.unregisterGnssStatusCallback(live);
                    } catch (Throwable ignored) { }
                    live = null;
                }
            }, 8000);
        } catch (Throwable t) {
            cb.onCount("读不到：" + t.getMessage());
        }
    }

    public static void stop(Context c) {
        try {
            if (live != null) {
                LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
                lm.unregisterGnssStatusCallback(live);
            }
        } catch (Throwable ignored) { }
        live = null;
    }
}