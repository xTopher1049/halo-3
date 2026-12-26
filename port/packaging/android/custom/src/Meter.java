package io.github.summers_aaron.halo3;

import android.app.Activity;
import android.app.Application;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.os.*;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

/** The FPS meter: the frames the game has shown over the last second, in a small window of its own over the game's. */
final class Meter {
    private static final String TAG = "Halo3Meter";
    /** Frames shown so far; -1 while the setting is off. */
    static native int frames();

    private static final long EVERY = 500;
    private static Meter only;

    static void start(Activity a) {
        try { if (only == null) only = new Meter(a); } catch (RuntimeException e) { Log.w(TAG, "No FPS meter", e); }
    }

    private final Activity activity;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final int[] count = new int[2]; // half a second and a second ago
    private final long[] when = new long[2];
    private int known; // how many of those there are
    private TextView view;
    private boolean failed;
    private final Runnable look = new Runnable() {
        @Override public void run() {
            try { look(); } catch (RuntimeException e) { failed = true; Log.w(TAG, "The FPS meter stopped working", e); hide(); }
            if (!failed) main.postDelayed(this, EVERY);
        }
    };

    private Meter(Activity a) {
        activity = a;
        a.getApplication().registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityResumed(Activity b) { if (b == activity && !failed) { known = 0; main.removeCallbacks(look); main.postDelayed(look, EVERY); } }
            @Override public void onActivityPaused(Activity b) { if (b == activity) { main.removeCallbacks(look); hide(); } }
            @Override public void onActivityDestroyed(Activity b) { if (b == activity) { main.removeCallbacks(look); hide(); } }
            @Override public void onActivityCreated(Activity b, Bundle s) {}
            @Override public void onActivityStarted(Activity b) {}
            @Override public void onActivityStopped(Activity b) {}
            @Override public void onActivitySaveInstanceState(Activity b, Bundle s) {}
        });
    }
    private void look() {
        int now = frames();
        long time = SystemClock.uptimeMillis();
        if (now < 0) { known = 0; hide(); return; }
        if (known > 0) {
            int from = known - 1;
            long past = time - when[from];
            int shown = now - count[from];
            if (past > 0 && shown >= 0 && show()) view.setText(Math.round(shown * 1000f / past) + " FPS");
        }
        count[1] = count[0]; when[1] = when[0];
        count[0] = now; when[0] = time;
        if (known < 2) known++;
    }
    private boolean show() {
        if (view != null) return true;
        IBinder window = activity.getWindow().getDecorView().getWindowToken();
        if (window == null || activity.isFinishing()) return false;
        float dp = activity.getResources().getDisplayMetrics().density;
        TextView t = new TextView(activity);
        t.setTextSize(14);
        t.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        t.setTextColor(Color.WHITE);
        t.setBackgroundColor(0x80000000);
        t.setPadding((int)(6 * dp), (int)(2 * dp), (int)(6 * dp), (int)(2 * dp));
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        // Takes no touches and no focus: the game stays in front, and its controller with it.
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_PANEL, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
        p.token = window;
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.x = (int)(28 * dp); // clear of rounded corners
        p.y = (int)(6 * dp);
        activity.getWindowManager().addView(t, p);
        view = t;
        return true;
    }
    private void hide() {
        TextView t = view;
        view = null;
        if (t != null) try { activity.getWindowManager().removeViewImmediate(t); } catch (RuntimeException e) { /* it went with the game's window */ }
    }
}
