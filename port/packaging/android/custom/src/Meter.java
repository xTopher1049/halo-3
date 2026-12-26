package io.github.summers_aaron.halo3;

import android.app.Activity;
import android.app.Application;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.os.*;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The FPS meter: the frames the game has shown over the last second, and if wanted how long each took over the last three, in a
 *  small window of its own over the game's. */
final class Meter {
    private static final String TAG = "Halo3Meter";
    /** Frames shown so far; -1 while the setting is off. */
    static native int frames();
    /** How long the last three seconds' frames took, in microseconds, the newest first. How many; -1 while the graph is off. */
    static native int times(int[] out);

    private static final long EVERY = 500, DRAW = 33;
    private static Meter only;

    static void start(Activity a) {
        try { if (only == null) only = new Meter(a); } catch (RuntimeException e) { Log.w(TAG, "No FPS meter", e); }
    }

    private final Activity activity;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final int[] count = new int[2]; // half a second and a second ago
    private final long[] when = new long[2];
    private int known; // how many of those there are
    private LinearLayout view;
    private TextView text;
    private Graph graph;
    private final int[] times = new int[1024];
    private String fps = "";
    private boolean failed;
    private final Runnable look = new Runnable() {
        @Override public void run() {
            try { look(); } catch (RuntimeException e) { failed = true; Log.w(TAG, "The FPS meter stopped working", e); hide(); }
            if (!failed) main.postDelayed(this, EVERY);
        }
    };
    private final Runnable draw = new Runnable() {
        @Override public void run() {
            try {
                if (view == null) return;
                int n = times(times);
                graph.setVisibility(n < 0 ? View.GONE : View.VISIBLE);
                if (n < 0) return; // look() starts it again
                graph.set(n);
                int worst = 0;
                for (int i = 0; i < n; i++) worst = Math.max(worst, times[i]);
                String words = fps + "  worst " + Math.round(worst / 1000f) + " ms";
                if (!words.contentEquals(text.getText())) text.setText(words);
                main.postDelayed(this, DRAW);
            } catch (RuntimeException e) { failed = true; Log.w(TAG, "The graph stopped working", e); hide(); }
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
            if (past > 0 && shown >= 0 && show()) {
                fps = Math.round(shown * 1000f / past) + " FPS";
                if (graph.getVisibility() != View.VISIBLE) text.setText(fps);
                main.removeCallbacks(draw);
                draw.run();
            }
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
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(0x80000000);
        box.setPadding((int)(6 * dp), (int)(2 * dp), (int)(6 * dp), (int)(2 * dp));
        box.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        box.addView(t);
        Graph g = new Graph(activity, times, dp);
        g.setVisibility(View.GONE);
        box.addView(g, new LinearLayout.LayoutParams((int)(210 * dp), (int)(56 * dp)));
        // Takes no touches and no focus: the game stays in front, and its controller with it.
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_PANEL, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
        p.token = window;
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.x = (int)(28 * dp); // clear of rounded corners
        p.y = (int)(6 * dp);
        activity.getWindowManager().addView(box, p);
        view = box;
        text = t;
        graph = g;
        return true;
    }
    private void hide() {
        LinearLayout t = view;
        view = null;
        main.removeCallbacks(draw);
        if (t != null) try { activity.getWindowManager().removeViewImmediate(t); } catch (RuntimeException e) { /* it went with the game's window */ }
    }

    /** One bar a frame, as wide and as tall as the time it took, the newest at the right edge. */
    static final class Graph extends View {
        static final int ALL = 3000000, TOP = 50000; // microseconds across, and up
        private final int[] times;
        private final float dp;
        private final Paint paint = new Paint();
        private int count;
        Graph(android.content.Context c, int[] times, float dp) { super(c); this.times = times; this.dp = dp; }
        void set(int n) { count = n; invalidate(); }
        static int color(int time) { return time <= 18000 ? 0xff5fd36a : time <= 35000 ? 0xffffc83d : 0xffff5a4d; } // a little room for a steady 60 or 30
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), right = w;
            for (int i = 0; i < count && right > 0; i++) {
                float left = right - w * times[i] / ALL;
                paint.setColor(color(times[i]));
                c.drawRect(Math.max(left, 0), h - h * Math.min(times[i], TOP) / TOP, right, h, paint);
                right = left;
            }
            paint.setColor(0xa0ffffff);
            for (int line = 1; line <= 2; line++) { // 60 and 30 frames a second
                float y = h - h * line * 16667 / TOP;
                c.drawRect(0, y, w, y + dp, paint);
            }
        }
    }
}
