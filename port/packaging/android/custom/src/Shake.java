package io.github.summers_aaron.halo3;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.media.AudioAttributes;
import android.os.*;
import android.util.Log;

/** The device's own vibration motor, along with the game. Only while the game is in front. */
final class Shake {
    private static final String TAG = "Halo3Shake";
    /** How hard to vibrate now, 0 to 255; -1 while the setting is off. */
    static native int wanted();
    /** This device has a motor. */
    static native void found();

    private static final long LASTS = 600, RENEW = 450, APART = 40; // ms. Should we ever fail to stop it, it ends by itself.
    private static final int LEAST = 40; // where motors that only know on and off come on
    private static final AudioAttributes GAME = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
    private static Shake only;

    static void start(Activity a) {
        try {
            Vibrator v = (Vibrator)a.getSystemService(Context.VIBRATOR_SERVICE);
            if (only != null) return;
            if (v == null || !v.hasVibrator()) { Log.i(TAG, "This device has no vibration motor"); return; }
            found();
            only = new Shake(a, v);
        } catch (RuntimeException e) { Log.w(TAG, "No device vibration", e); }
    }

    private final Activity activity;
    private final Vibrator motor;
    private final boolean levels;
    private boolean front; // these are for whoever holds `this`
    private int last;
    private long when;

    private Shake(Activity a, Vibrator v) {
        activity = a;
        motor = v;
        levels = v.hasAmplitudeControl();
        a.getApplication().registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityResumed(Activity b) { if (b == activity) front(true); }
            @Override public void onActivityPaused(Activity b) { if (b == activity) front(false); }
            @Override public void onActivityDestroyed(Activity b) { if (b == activity) front(false); }
            @Override public void onActivityCreated(Activity b, Bundle s) {}
            @Override public void onActivityStarted(Activity b) {}
            @Override public void onActivityStopped(Activity b) {}
            @Override public void onActivitySaveInstanceState(Activity b, Bundle s) {}
        });
        Thread t = new Thread("Halo3Shake") { @Override public void run() { follow(); } };
        t.setDaemon(true);
        t.start();
    }
    private synchronized void front(boolean is) {
        front = is;
        if (!is) set(0, SystemClock.uptimeMillis());
        notifyAll();
    }
    private void follow() {
        try {
            for (;;) {
                int now;
                synchronized (this) {
                    while (!front) wait();
                    now = wanted();
                    int to = now <= 0 || !activity.hasWindowFocus() ? 0 : levels ? now : now >= LEAST ? 255 : 0;
                    long time = SystemClock.uptimeMillis();
                    // Every change starts the motor anew, so small ones are left out and the rest are kept apart. Off is at once.
                    if (to == 0 ? last != 0 : last == 0 || time - when >= RENEW || Math.abs(to - last) > 12 && time - when >= APART) set(to, time);
                }
                Thread.sleep(now < 0 ? 50 : 10);
            }
        } catch (InterruptedException e) { /* nobody does */
        } catch (RuntimeException e) { Log.w(TAG, "Device vibration stopped working", e); }
    }
    private void set(int to, long time) {
        if (to == 0 && last == 0) return;
        last = to;
        when = time;
        try {
            if (to == 0) motor.cancel();
            else motor.vibrate(VibrationEffect.createOneShot(LASTS, levels ? to : VibrationEffect.DEFAULT_AMPLITUDE), GAME);
        } catch (RuntimeException e) { Log.w(TAG, "The motor did not take it", e); }
    }
}
