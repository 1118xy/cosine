package top.cosine.editor;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 权限体检：把手机上装了哪些应用、各拿了几个「敏感权限」列出来。
 *
 * 能做的：读清单（PackageManager），按危险程度排序，点一下跳系统「应用详情」让你自己关。
 * 做不到的：替别的应用关权限、卸载、冻结——那需要系统签名，普通应用没有。
 * 安卓 11 起要能列全，靠清单里的 QUERY_ALL_PACKAGES。
 */
public class PermActivity extends Activity {

    /** Android 认定的危险权限，去掉 READ/WRITE 存储这类常见但要看上下文的，只留真正敏感的。 */
    private static final Set<String> DANGER = new HashSet<String>(Arrays.asList(
            "android.permission.CAMERA",
            "android.permission.RECORD_AUDIO",
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.ACCESS_BACKGROUND_LOCATION",
            "android.permission.READ_CONTACTS",
            "android.permission.WRITE_CONTACTS",
            "android.permission.READ_SMS",
            "android.permission.SEND_SMS",
            "android.permission.RECEIVE_SMS",
            "android.permission.READ_CALL_LOG",
            "android.permission.WRITE_CALL_LOG",
            "android.permission.CALL_PHONE",
            "android.permission.READ_PHONE_STATE",
            "android.permission.READ_PHONE_NUMBERS",
            "android.permission.BODY_SENSORS",
            "android.permission.READ_CALENDAR",
            "android.permission.WRITE_CALENDAR",
            "android.permission.SYSTEM_ALERT_WINDOW",
            "android.permission.REQUEST_INSTALL_PACKAGES",
            "android.permission.PACKAGE_USAGE_STATS",
            "android.permission.QUERY_ALL_PACKAGES",
            "android.permission.BIND_ACCESSIBILITY_SERVICE",
            "android.permission.WRITE_SECURE_SETTINGS"
    ));

    private LinearLayout page;

    private static class Row {
        String pkg;
        String label;
        int score;
        List<String> hits;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.loadAccent(this);
        Ui.fullScreen(this);
        page = Ui.column(this);
        page.setPadding(Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 30));
        ScrollView sv = new ScrollView(this);
        sv.addView(page);
        setContentView(sv);
        load();
    }

    private void load() {
        page.removeAllViews();
        page.addView(Ui.title(this, "权限体检"));
        TextView tip = Ui.text(this,
                "按「拿了几个敏感权限」从多到少排。点一个应用能跳到系统设置里关权限——\n"
                        + "关权限这一步只能你点，应用没有权力替别的应用改。", 12, Ui.TEXT3, false);
        tip.setLineSpacing(Ui.dp(this, 3), 1f);
        tip.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 14));
        page.addView(tip);

        List<Row> rows = new ArrayList<Row>();
        int total = 0;
        try {
            PackageManager pm = getPackageManager();
            List<PackageInfo> all = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS);
            total = all.size();
            for (PackageInfo pi : all) {
                if (pi == null || pi.requestedPermissions == null) continue;
                if (pi.applicationInfo == null) continue;
                String[] ps = pi.requestedPermissions;
                List<String> hits = new ArrayList<String>();
                for (String p : ps) {
                    if (p != null && DANGER.contains(p)) hits.add(shortName(p));
                }
                if (hits.isEmpty()) continue;
                Row r = new Row();
                r.pkg = pi.packageName;
                try {
                    CharSequence lb = pm.getApplicationLabel(pi.applicationInfo);
                    r.label = lb == null ? pi.packageName : lb.toString();
                } catch (Throwable t) {
                    r.label = pi.packageName;
                }
                boolean sys = (pi.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                r.score = hits.size() + (sys ? 0 : 1);
                r.hits = hits;
                rows.add(r);
            }
        } catch (Throwable t) {
            page.addView(Ui.text(this, "读不出应用列表：" + t.getMessage(), 13, Ui.DANGER, false));
        }

        Collections.sort(rows, new Comparator<Row>() {
            @Override public int compare(Row a, Row b) {
                if (a.score != b.score) return b.score - a.score;
                return a.label.compareTo(b.label);
            }
        });

        page.addView(Ui.text(this, "扫了 " + total + " 个应用，有 " + rows.size() + " 个拿了敏感权限",
                13, Ui.TEXT, true));
        page.addView(Ui.space(this, 0, Ui.dp(this, 10)));

        for (int i = 0; i < rows.size() && i < 60; i++) {
            final Row r = rows.get(i);
            LinearLayout box = Ui.column(this);
            box.setBackground(Ui.roundRect(0xFFF6F7F9, 12, this));
            box.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));

            LinearLayout head = Ui.row(this);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.addView(Ui.text(this, r.label, 14, Ui.TEXT, true), Ui.lp(0, -2, 1));
            head.addView(Ui.text(this, r.hits.size() + " 项", 12, Ui.ACCENT_DARK, true));
            box.addView(head);
            box.addView(Ui.text(this, r.pkg, 10, Ui.TEXT3, false));

            StringBuilder sb = new StringBuilder();
            for (int k = 0; k < r.hits.size() && k < 8; k++) {
                if (k > 0) sb.append(" · ");
                sb.append(r.hits.get(k));
            }
            if (r.hits.size() > 8) sb.append(" ……");
            TextView tl = Ui.text(this, sb.toString(), 11, Ui.TEXT2, false);
            tl.setPadding(0, Ui.dp(this, 6), 0, 0);
            box.addView(tl);

            TextView go = Ui.action(this, "去关掉 →", Ui.ACCENT);
            go.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openApp(r.pkg); }
            });
            box.addView(go);

            LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
            lp.bottomMargin = Ui.dp(this, 10);
            page.addView(box, lp);
        }

        page.addView(Ui.space(this, 0, Ui.dp(this, 10)));
        TextView self = Ui.text(this,
                "cosine 自己要了：存储（读写工程）、安装应用（装你打的包）、通知、无障碍（仅当你开了自动写代码）。"
                        + "不要的可以在这里关，功能会跟着关，但应用不会崩。", 11, Ui.TEXT3, false);
        self.setLineSpacing(Ui.dp(this, 3), 1f);
        page.addView(self);
    }

    private String shortName(String p) {
        String s = p.replace("android.permission.", "");
        if (s.startsWith("BIND_")) s = s.replace("BIND_", "");
        if (s.endsWith("_SERVICE")) s = s.replace("_SERVICE", "");
        return s.replace("_", " ").toLowerCase(Locale.ROOT);
    }

    private void openApp(String pkg) {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + pkg));
            startActivity(i);
        } catch (Throwable t) {
            Ui.toast(this, "跳不过去：" + t.getMessage());
        }
    }
}