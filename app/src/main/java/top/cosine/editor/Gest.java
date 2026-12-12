package top.cosine.editor;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;

/**
 * 手势派发单独放一个类。
 *
 * GestureDescription / dispatchGesture 都是安卓 7.0（API 24）才有的，
 * 放进 AutoService 里，老机器加载那个类时就会因为缺类报错。
 * 挪出来以后，只有 SDK >= 24 才会碰到这个类，安卓 5/6 根本不会加载它。
 */
@android.annotation.TargetApi(24)
final class Gest {

    private Gest() {}

    static boolean tap(AccessibilityService s, float x, float y) {
        Path p = new Path();
        p.moveTo(x, y);
        GestureDescription.Builder b = new GestureDescription.Builder();
        b.addStroke(new GestureDescription.StrokeDescription(p, 0, 60));
        return s.dispatchGesture(b.build(), null, null);
    }

    static boolean swipe(AccessibilityService s, float x1, float y1, float x2, float y2, long ms) {
        Path p = new Path();
        p.moveTo(x1, y1);
        p.lineTo(x2, y2);
        GestureDescription.Builder b = new GestureDescription.Builder();
        b.addStroke(new GestureDescription.StrokeDescription(p, 0, Math.max(60, ms)));
        return s.dispatchGesture(b.build(), null, null);
    }
}
