package io.github.summers_aaron.halo3;

import android.app.Activity;
import android.app.Application;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.input.InputManager;
import android.hardware.usb.*;
import android.os.*;
import android.util.Log;
import android.view.InputDevice;
import android.view.ViewTreeObserver;
import java.nio.ByteBuffer;
import java.util.*;

/**
 * A controller in Xbox (XInput) mode on the USB port, read and made to rumble without Android's own driver, which has no rumble. It
 * is ours only while the game is in front; at any other time, and whenever something does not work out, it is left to Android.
 *
 * Wired XInput: interface ff/5d/01. In: 00 14, buttons (2 bytes), triggers (2), sticks (4 x 16 bits, low byte first, up is more).
 * Out: 00 08 00, strong motor, weak motor, 00 00 00; and 01 03 06 for the light.
 */
final class UsbPad {
    private static final String TAG = "Halo3Pad";
    static native void take(int[] androidIds);
    static native void give(boolean gone);
    static native boolean says(int buttons, int triggers, int left, int right);
    static native int motors();
    static native void gone(int androidId);
    static native int back(int fd, int number);

    private static UsbPad only;
    /** Called by Tuning once the game's side is ready. */
    static void start(Activity a) {
        try { if (only == null) only = new UsbPad(a); } catch (RuntimeException e) { Log.w(TAG, "No USB controllers", e); }
    }

    private final Activity activity;
    private final UsbManager manager;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final String permission;
    private final Set<Integer> ids = new LinkedHashSet<Integer>(); // what Android has called it so far
    private boolean resumed, focused, listening;
    private String asked = ""; // the plugged-in device the player was last asked about
    private Link link;

    private UsbPad(Activity a) {
        activity = a;
        manager = (UsbManager)a.getSystemService(Context.USB_SERVICE);
        permission = a.getPackageName() + ".USB_PERMISSION";
        // Android numbers a controller anew each time it comes back, and in each mode. The old number has to go, or it would be a second player.
        ((InputManager)a.getSystemService(Context.INPUT_SERVICE)).registerInputDeviceListener(new InputManager.InputDeviceListener() {
            @Override public void onInputDeviceRemoved(int id) { gone(id); }
            @Override public void onInputDeviceAdded(int id) {}
            @Override public void onInputDeviceChanged(int id) {}
        }, main);
        if (manager == null) return;
        a.getApplication().registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityResumed(Activity b) {
                if (b != activity) return;
                resumed = true;
                if (!listening) listen();
                focused = activity.hasWindowFocus();
                refresh();
            }
            @Override public void onActivityPaused(Activity b) { if (b == activity) { resumed = false; refresh(); } }
            @Override public void onActivityDestroyed(Activity b) {
                if (b != activity) return;
                resumed = false;
                refresh();
                try { activity.getApplicationContext().unregisterReceiver(news); } catch (RuntimeException e) { /* it was not registered */ }
            }
            @Override public void onActivityCreated(Activity b, Bundle s) {}
            @Override public void onActivityStarted(Activity b) {}
            @Override public void onActivityStopped(Activity b) {}
            @Override public void onActivitySaveInstanceState(Activity b, Bundle s) {}
        });
    }
    private void listen() {
        listening = true;
        // A question or the notifications over the game: they need the controller through Android.
        activity.getWindow().getDecorView().getViewTreeObserver().addOnWindowFocusChangeListener(new ViewTreeObserver.OnWindowFocusChangeListener() {
            @Override public void onWindowFocusChanged(boolean has) { focused = has; refresh(); }
        });
        IntentFilter f = new IntentFilter(permission);
        f.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED);
        f.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
        Context app = activity.getApplicationContext();
        if (Build.VERSION.SDK_INT >= 33) {
            try { Context.class.getMethod("registerReceiver", BroadcastReceiver.class, IntentFilter.class, int.class).invoke(app, news, f, 4); } // RECEIVER_NOT_EXPORTED
            catch (ReflectiveOperationException e) { Log.w(TAG, "No news of USB devices", e); }
        } else app.registerReceiver(news, f);
    }
    private final BroadcastReceiver news = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            UsbDevice d = i.getParcelableExtra(UsbManager.EXTRA_DEVICE);
            if (UsbManager.ACTION_USB_DEVICE_DETACHED.equals(i.getAction())) {
                if (d != null && link != null && d.getDeviceName().equals(link.device.getDeviceName())) { link.stop(true); link = null; }
                else if (d != null && link == null && xinput(d) != null) give(true);
                if (d != null && d.getDeviceName().equals(asked)) asked = "";
            } else if (UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(i.getAction())) later(600); // Android sets it up first
            else later(0);
        }
    };
    private final Runnable again = new Runnable() { @Override public void run() { refresh(); } };
    private void later(long ms) { main.removeCallbacks(again); main.postDelayed(again, ms); }

    static UsbInterface xinput(UsbDevice d) {
        for (int i = 0; i < d.getInterfaceCount(); i++) {
            UsbInterface f = d.getInterface(i);
            if (f.getInterfaceClass() == 0xff && f.getInterfaceSubclass() == 0x5d && f.getInterfaceProtocol() == 1 && end(f, UsbConstants.USB_DIR_IN) != null) return f;
        }
        return null;
    }
    private static UsbEndpoint end(UsbInterface f, int direction) {
        for (int i = 0; i < f.getEndpointCount(); i++) if (f.getEndpoint(i).getDirection() == direction) return f.getEndpoint(i);
        return null;
    }
    private void refresh() {
        boolean front = resumed && focused;
        if (link != null && (!front || link.dead)) { boolean dead = link.dead; link.stop(false); link = null; if (dead) { later(1500); return; } }
        if (!front || link != null) return;
        try {
            for (UsbDevice d : manager.getDeviceList().values()) {
                UsbInterface f = xinput(d);
                if (f == null) continue;
                if (!manager.hasPermission(d)) {
                    if (d.getDeviceName().equals(asked)) continue; // once for each time it is plugged in
                    asked = d.getDeviceName();
                    int mutable = Build.VERSION.SDK_INT >= 31 ? 1 << 25 : 0; // FLAG_MUTABLE: Android adds the answer
                    manager.requestPermission(d, PendingIntent.getBroadcast(activity, 0, new Intent(permission).setPackage(activity.getPackageName()), mutable));
                    return;
                }
                // Under each mode it is another device to Android, and again after each time it was ours.
                for (int id : InputDevice.getDeviceIds()) {
                    InputDevice was = InputDevice.getDevice(id);
                    if (was != null && was.getVendorId() == d.getVendorId() && was.getProductId() == d.getProductId()) ids.add(id);
                }
                Link l = new Link(d, f);
                if (l.open()) { link = l; return; }
            }
        } catch (RuntimeException e) { Log.w(TAG, "USB controller left to Android", e); }
    }

    /** One stretch of having the controller. */
    private final class Link {
        final UsbDevice device;
        private final UsbInterface face;
        private final UsbEndpoint in, out;
        private UsbDeviceConnection wire;
        private Thread reader, shaker;
        private UsbRequest listening, telling; // `telling`: for phones that refuse the simpler way out
        private boolean refused;
        private final Object turn = new Object(); // for `telling`
        private boolean told = true;
        volatile boolean over, dead;
        private volatile boolean read;

        Link(UsbDevice d, UsbInterface f) { device = d; face = f; in = end(f, UsbConstants.USB_DIR_IN); out = end(f, UsbConstants.USB_DIR_OUT); }
        boolean open() {
            wire = manager.openDevice(device);
            if (wire == null) return false;
            if (!wire.claimInterface(face, true)) { wire.close(); return false; }
            listening = new UsbRequest();
            if (!listening.initialize(wire, in)) { leave(); return false; }
            if (out != null) { telling = new UsbRequest(); if (!telling.initialize(wire, out)) telling = null; }
            int[] all = new int[Math.min(32, ids.size())];
            int skip = ids.size() - all.length, n = 0;
            for (int id : ids) if (skip-- <= 0) all[n++] = id;
            take(all);
            reader = new Thread("Halo3PadIn") { @Override public void run() { read(); } };
            shaker = new Thread("Halo3PadOut") { @Override public void run() { shake(); } };
            reader.setDaemon(true);
            shaker.setDaemon(true);
            reader.start();
            shaker.start();
            Log.i(TAG, "Reading " + device.getProductName() + " over USB, rumble " + (out != null));
            return true;
        }
        private void read() {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY);
            ByteBuffer b = ByteBuffer.allocateDirect(Math.max(32, in.getMaxPacketSize()));
            int failed = 0;
            try {
                boolean waiting = false;
                while (!over) {
                    if (!waiting) {
                        b.clear();
                        if (!listening.queue(b, b.capacity())) break;
                        waiting = true;
                    }
                    UsbRequest r = wire.requestWait();
                    if (over) break;
                    if (r == null) { if (++failed > 5) break; continue; }
                    if (r == telling) { synchronized (turn) { told = true; turn.notifyAll(); } continue; }
                    if (r != listening) continue;
                    waiting = false;
                    int n = b.position();
                    if (n < 14 || b.get(0) != 0 || (b.get(1) & 0xff) < 14) { if (n > 0) failed = 0; else if (++failed > 20) break; continue; }
                    failed = 0;
                    if (!says(b.get(2) & 0xff | (b.get(3) & 0xff) << 8, b.get(4) & 0xff | (b.get(5) & 0xff) << 8, word(b, 6), word(b, 10))) break;
                }
            } catch (RuntimeException e) { if (!over) Log.w(TAG, "Reading stopped", e); }
            read = true;
            if (over) return;
            dead = true; // unplugged, most likely; the main thread clears up and tries again
            later(0);
        }
        private int word(ByteBuffer b, int at) { return b.get(at) & 0xff | (b.get(at + 1) & 0xff) << 8 | (b.get(at + 2) & 0xff) << 16 | b.get(at + 3) << 24; }

        private void shake() {
            if (out == null) return;
            send(new byte[] {1, 3, 6});
            int last = 0;
            long when = 0;
            while (!over && !dead) {
                int now = motors();
                long time = SystemClock.uptimeMillis();
                // On and off at once; in between, small changes are not worth it and 40 a second are plenty.
                boolean turns = (now == 0) != (last == 0);
                boolean much = Math.abs((now & 255) - (last & 255)) > 5 || Math.abs((now >> 8) - (last >> 8)) > 5 || (now & 255) == 0 != ((last & 255) == 0) || now >> 8 == 0 != (last >> 8 == 0);
                if ((turns || much && time - when >= 25) && motors(now)) { last = now; when = time; }
                SystemClock.sleep(8);
            }
        }
        private boolean motors(int m) { return send(new byte[] {0, 8, 0, (byte)m, (byte)(m >> 8), 0, 0, 0}); }
        private boolean motors0() { return motors(0); }
        private int motors() { return UsbPad.motors(); }
        private synchronized boolean send(byte[] what) {
            if (out == null) return false;
            if (!refused) {
                if (wire.bulkTransfer(out, what, what.length, 100) == what.length) return true;
                if (telling == null) return false;
                refused = true;
                Log.i(TAG, "Rumble by request");
            }
            synchronized (turn) {
                long until = SystemClock.uptimeMillis() + 100;
                while (!told && SystemClock.uptimeMillis() < until) try { turn.wait(20); } catch (InterruptedException e) { return false; }
                if (!told) return false;
                ByteBuffer b = ByteBuffer.allocateDirect(what.length);
                b.put(what);
                b.clear();
                told = false;
                if (telling.queue(b, what.length)) return true;
                told = true;
                return false;
            }
        }
        /** On the main thread. Motors off, threads ended, and the controller back with Android. */
        void stop(boolean gone) {
            boolean lost = gone || dead;
            over = true;
            join(shaker, 300);
            if (!lost) {
                try {
                    motors0();
                    if (refused) synchronized (turn) { if (!told) turn.wait(60); } // it has to be out before the wire is cut
                } catch (InterruptedException | RuntimeException e) { Log.w(TAG, "Motors", e); }
            }
            give(gone);
            try { listening.cancel(); } catch (RuntimeException e) { /* it had ended */ }
            join(reader, 300);
            if (!read) Log.w(TAG, "The reader is still waiting");
            leave();
        }
        private void leave() {
            try {
                if (listening != null) listening.close();
                if (telling != null) telling.close();
                wire.releaseInterface(face);
                back(wire.getFileDescriptor(), face.getId());
            } catch (RuntimeException e) { Log.w(TAG, "Letting go", e); }
            wire.close();
        }
        private void join(Thread t, long ms) { if (t != null) try { t.join(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
    }
}
