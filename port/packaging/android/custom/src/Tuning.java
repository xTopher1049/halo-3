package io.github.summers_aaron.halo3;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.Application;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.hardware.*;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.system.Os;
import android.text.SpannableString;
import android.text.method.LinkMovementMethod;
import android.text.style.URLSpan;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.io.*;
import java.util.*;

/** Stick dead zones, field of view and louder guns for the patched build. */
public final class Tuning {
    private static final int CYAN = 0xff9ddcef, GOLD = 0xffefc477, TEXT = 0xffedf4f8, MUTED = 0xffb2c2cf;
    static final int MAX_DEAD_ZONE = 50, MIN_FOV = 60, MAX_FOV = 120;
    private static Spinner left, right, fov, weapon, guns, tap, aim, flash, sprint, distance, sights, recoil, music, voices, footsteps, gyroX, gyroY, rumble, device, vibration, meter, reticle, growth, center, armor, gyroWhen, flipGyro;
    private static Switch intro;
    private static File file;

    static native int apply(String settings, String maps, int left, int right, int fov, int weapon, int guns, int tap, int aim, int flash, int sprint, int distance, int sights, int recoil);
    static native void levels(int music, int voices, int footsteps, int gyroX, int gyroY, int rumble, int device, int meter);
    static native void vibration(int by);
    static native void reticle(int size, int growth);
    static native void extras(int center, int armor, int level);
    static native void aiming(int when, int gyro);
    static native void tilt(boolean gravity, int rotation, long time, float x, float y, float z);
    static native boolean back();
    static native boolean menu();
    static native void prepare();

    // The launcher's own choices. The game rewrites tuning.properties with just the settings it knows.
    private static File own(Context c) { return new File(c.getFilesDir(), "launcher.properties"); }
    static native boolean leaving();
    /** Whether Buy Me a Coffee was chosen in Settings since the last call. */
    static native boolean tip();
    private static File file(Context c) { return new File(c.getFilesDir(), "tuning.properties"); }
    // Kept as a percentage, 100 to 1000; steps between whole multiples come from earlier builds.
    private static int guns(Properties p) { return Math.max(100, Math.min(1000, (value(p, "guns", 500, 100, 1000) + 50) / 100 * 100)); }
    // A volume in percent, by tens.
    private static int level(Properties p, String key) { return (value(p, key, 100, 0, 200) + 5) / 10 * 10; }
    private static Spinner level(Activity a, LinearLayout form, String title, int now) {
        String[] items = new String[21];
        for (int i = 0; i < items.length; i++) items[i] = i == 0 ? "Off" : i * 10 + (i == 10 ? "% (standard)" : "%");
        return spinner(a, form, title, items, now / 10);
    }
    // 0 off, 1 on. Earlier builds kept a delay in ticks: 3 was off, 4 to 12 on.
    private static int tap(Properties p) { int t = value(p, "tap", 1, 0, 12); return t == 0 || t == 3 ? 0 : 1; }
    // 0 original, 1 realistic. Earlier builds had a wider 2.
    private static int flash(Properties p) { return value(p, "flash", 1, 0, 1); }
    private static Properties load(File f) {
        Properties p = new Properties();
        try (InputStream in = new FileInputStream(f)) { p.load(in); }
        catch (IOException | IllegalArgumentException e) { p.clear(); }
        // Files from before the defaults went up to 5x hold every setting, chosen or not: the old defaults count as not.
        if (p.getProperty("version") == null) {
            if ("200".equals(p.getProperty("guns"))) p.remove("guns");
            if ("1".equals(p.getProperty("distance"))) p.remove("distance");
        }
        return p;
    }
    /** By 25%. It was one setting for both ways before, "gyro": 0 off, then 50% and 25% more for each. */
    private static int gyro(Properties p, String key) {
        int both = value(p, "gyro", 3, 0, 11);
        return value(p, key, both == 0 ? 0 : both + 1, 0, 12);
    }
    /** What vibrates (0 off, 1 the device, 2 the controller, 3 both), then how hard each does, by 25%. Before there was this setting, the
     *  game's own switch was over both, and each could be at 0. The device's was at first, so that does not count as chosen. */
    private static int[] vibration(Properties p, Activity a) {
        int device = value(p, "device", 4, 0, 4), pad = value(p, "rumble", 4, 0, 8), by = pad == 0 ? 1 : 3;
        try {
            String own = new GameIni(new File(a.getFilesDir(), "halo3.ini")).get("input", "controller_rumble", "1").trim();
            if (own.equals("0") || own.equalsIgnoreCase("off") || own.equalsIgnoreCase("false") || own.equalsIgnoreCase("no")) by = 0;
        } catch (IOException | RuntimeException e) { Log.w("Halo3Tuning", "The game's settings cannot be read", e); }
        return new int[] {value(p, "vibration", by, 0, 3), device == 0 ? 4 : device, pad == 0 ? 4 : pad};
    }
    /** When it works (0 off, 1 while aiming, 2 always), then how far sideways and up. Before there was an Off, it was both ways at 0. */
    private static int[] gyro(Properties p) {
        int x = gyro(p, "gyrox"), y = gyro(p, "gyroy");
        boolean off = p.getProperty("gyroaim") == null && x == 0 && y == 0;
        return new int[] {off ? 0 : value(p, "gyroaim", 1, 0, 2), off ? 4 : x, off ? 4 : y};
    }
    /** The weapon's size: 0 goes with the field of view, else tenths, from 5. It was once 1 for the standard size. */
    private static int weapon(Properties p) {
        int w = value(p, "weapon", 0, 0, 15);
        return w > 0 && w < 5 ? 10 : w;
    }
    private static int value(Properties p, String key, int fallback, int low, int high) {
        try { return Math.max(low, Math.min(high, Integer.parseInt(p.getProperty(key, "").trim()))); }
        catch (NumberFormatException e) { return fallback; }
    }
    // Every map the game may load, one path a line: the disc's, and drop-in map packs.
    private static void maps(File dir, int depth, StringBuilder out) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory()) { if (depth > 0) maps(f, depth - 1, out); }
            else if (f.getName().toLowerCase(Locale.ROOT).endsWith(".map") && out.length() < 30000)
                out.append(f.getAbsolutePath()).append('\n');
        }
    }
    private static String maps(Activity a) throws IOException {
        StringBuilder out = new StringBuilder();
        File root = a.getExternalFilesDir(null);
        String set = new GameIni(new File(a.getFilesDir(), "halo3.ini")).get("paths", "maps_dir", "");
        if (!set.isEmpty()) {
            File dir = new File(set);
            if (!dir.isAbsolute()) dir = new File(a.getFilesDir(), set);
            maps(dir, 1, out);
        }
        if (root != null) maps(new File(root, "maps"), 0, out);
        String data = a.getIntent().getStringExtra("userData");
        File user = data != null ? new File(data) : a.getFilesDir();
        maps(new File(user, "dlc"), 3, out);
        maps(new File(user, "dlc_cache"), 3, out);
        return out.toString();
    }

    /** Called by Halo3GameActivity before NativeActivity starts the game thread. */
    public static void start(Activity a) {
        try {
            // The game's own switch for its opening movie. Read before the game starts, so set it first.
            Os.setenv("HALO3_SKIP_INTRO", "" + value(load(own(a)), "skipintro", 0, 0, 1), true);
        } catch (Throwable t) { Log.e("Halo3Tuning", "The intro will play", t); }
        try { Os.setenv("HALO3_UPDATE_CHECK", "0", true); } // the game's own check looks at the original project; see news()
        catch (Throwable t) { Log.e("Halo3Tuning", "The original project's updates will show", t); }
        try {
            Properties p = load(file(a));
            int l = value(p, "left", 5, 0, MAX_DEAD_ZONE), r = value(p, "right", 5, 0, MAX_DEAD_ZONE);
            int f = value(p, "fov", 85, MIN_FOV, MAX_FOV);
            int w = weapon(p), g = guns(p);
            String list = "";
            try { list = maps(a); } catch (IOException | RuntimeException e) { Log.w("Halo3Tuning", "No map list", e); }
            System.loadLibrary("halo3");
            System.loadLibrary("halo3tuning");
            int[] gyro = gyro(p), shake = vibration(p, a);
            vibration(shake[0]);
            reticle(10 * Math.round(value(p, "reticle", 100, 50, 200) / 10f), value(p, "growth", 1, 0, 1));
            extras(value(p, "center", 0, 0, 1), value(p, "armor", 1, 0, 1), value(p, "botlevel", 3, 0, 7));
            levels(level(p, "music"), level(p, "voices"), level(p, "footsteps"), gyro[1], gyro[2], shake[2], shake[1], value(p, "meter", 0, 0, 2));
            aiming(gyro[0], value(p, "flipgyro", 0, 0, 3));
            int result = apply(file(a).getPath(), list, l, r, f, w, g, tap(p), value(p, "aim", 0, 0, 1), flash(p),
                    value(p, "sprint", 1, 0, 1), value(p, "distance", 5, 0, 10), value(p, "sights", 1, 0, 1), value(p, "recoil", 1, 0, 1));
            if (result == 0 || result == 4) { watch(a); news(a); sounds(); motion(a); UsbPad.start(a); Shake.start(a); Meter.start(a); }
            Log.i("Halo3Tuning", "left " + l + "% right " + r + "% fov " + f + " result " + result);
        } catch (Throwable t) { Log.e("Halo3Tuning", "Settings not applied; using the built-in defaults", t); }
    }

    /** Passes on how the device turns, for gyro aiming, while the game is in front. */
    private static void motion(final Activity a) {
        try {
            final SensorManager all = (SensorManager)a.getSystemService(Context.SENSOR_SERVICE);
            final Sensor gyroscope = all == null ? null : all.getDefaultSensor(Sensor.TYPE_GYROSCOPE), gravity = all == null ? null : all.getDefaultSensor(Sensor.TYPE_GRAVITY);
            if (gyroscope == null) { Log.i("Halo3Tuning", "No gyroscope: no gyro aiming"); return; }
            HandlerThread t = new HandlerThread("Halo3Motion", android.os.Process.THREAD_PRIORITY_DISPLAY);
            t.start();
            final Handler there = new Handler(t.getLooper());
            final SensorEventListener listener = new SensorEventListener() {
                private int rotation, until;
                @Override public void onSensorChanged(SensorEvent e) {
                    // The screen can turn upside down without the game being told.
                    if (--until < 0) { until = 50; rotation = a.getWindowManager().getDefaultDisplay().getRotation(); }
                    tilt(e.sensor.getType() == Sensor.TYPE_GRAVITY, rotation, e.timestamp, e.values[0], e.values[1], e.values[2]);
                }
                @Override public void onAccuracyChanged(Sensor s, int accuracy) {}
            };
            a.getApplication().registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                @Override public void onActivityResumed(Activity b) {
                    if (b != a) return;
                    all.registerListener(listener, gyroscope, 5000, there); // 200 times a second, the most without a permission
                    if (gravity != null) all.registerListener(listener, gravity, 20000, there);
                }
                @Override public void onActivityPaused(Activity b) { if (b == a) all.unregisterListener(listener); }
                @Override public void onActivityCreated(Activity b, Bundle s) {}
                @Override public void onActivityStarted(Activity b) {}
                @Override public void onActivityStopped(Activity b) {}
                @Override public void onActivitySaveInstanceState(Activity b, Bundle s) {}
                @Override public void onActivityDestroyed(Activity b) {}
            });
        } catch (RuntimeException e) { Log.w("Halo3Tuning", "No gyro aiming", e); }
    }

    /** Reads what sprinting adds to the sound out of the game's files, while the game starts. */
    private static void sounds() {
        Thread t = new Thread("Halo3Sounds") {
            @Override public void run() {
                try { prepare(); } catch (Throwable e) { Log.w("Halo3Tuning", "No rattle while sprinting", e); }
            }
        };
        t.setDaemon(true);
        t.start();
    }

    private static final String LAUNCHER = "io.github.summers_aaron.halo3.Halo3LauncherActivity", SETUP = "io.github.summers_aaron.halo3.SETUP";
    private static final String UPDATE = "update"; // on the launcher's intent: install what there is
    /** The launcher's update check, for those who skip the launcher: asks in the main menu whether to install a newer release.
     *  "Later" holds until the game is started again, "Skip this version" until there is a newer one still. */
    private static void news(final Activity a) {
        final Context app = a.getApplicationContext();
        Thread t = new Thread("Halo3News") {
            @Override public void run() {
                try {
                    Updates u = new Updates(app);
                    boolean pre = u.includePrereleases();
                    Release r = new Release(Release.text(Release.url(u.endpoint())), pre);
                    final String tag = r.tag;
                    if (r.apk == null || !Release.newer(tag, u.version, pre)) return;
                    if (tag.equals(app.getSharedPreferences("update", Context.MODE_PRIVATE).getString("skip", ""))) return;
                    final String page = page(u.endpoint(), tag);
                    for (int there = 0; there < 5; there = menu() ? there + 1 : 0) sleep(250); // the main menu, settled
                    a.runOnUiThread(new Runnable() {
                        @Override public void run() {
                            try { if (!a.isFinishing() && !a.isDestroyed()) ask(a, tag, page); }
                            catch (RuntimeException e) { Log.w("Halo3Tuning", "Could not ask about the update", e); }
                        }
                    });
                } catch (Throwable e) { Log.i("Halo3Tuning", "No news of updates: " + e); } // offline, or nothing released yet
            }
        };
        t.setDaemon(true);
        t.start();
    }
    /** The release's own page, with what changed, from the address the launcher asks for releases; null if that is not GitHub's. */
    static String page(String feed, String tag) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("https://api\\.github\\.com/repos/([\\w.-]+/[\\w.-]+)/releases\\b.*").matcher(feed);
        return m.matches() && tag.matches("[\\w.-]+") ? "https://github.com/" + m.group(1) + "/releases/tag/" + tag : null;
    }
    private static void ask(final Activity a, final String tag, final String page) {
        String about = "Halo3 - Topher's Mod " + tag + " is out. Updating closes the game and keeps your saves and settings.", more = "See what changed on GitHub";
        SpannableString text = new SpannableString(page == null ? about : about + "\n\n" + more);
        if (page != null) text.setSpan(new URLSpan(page), text.length() - more.length(), text.length(), 0);
        final AlertDialog d = new AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert).setTitle("Update available")
                .setMessage(text)
                .setPositiveButton("Update now", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        // The same way in as the app icon's Launcher Settings, which closes the game first.
                        a.startActivity(new Intent(SETUP).setClassName(a.getPackageName(), LAUNCHER).putExtra(UPDATE, tag)
                                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                    }
                })
                .setNegativeButton("Later", null)
                .setNeutralButton("Skip this version", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        a.getSharedPreferences("update", Context.MODE_PRIVATE).edit().putString("skip", tag).apply();
                    }
                }).create();
        drive(d, page, 0, DialogInterface.BUTTON_NEUTRAL, DialogInterface.BUTTON_NEGATIVE, DialogInterface.BUTTON_POSITIVE);
    }
    private static final String COFFEE = "https://buymeacoffee.com/xtopher", TIP = "Like my work? Buy me a coffee! \u2615\nGot an idea to make it better? I'm open to suggestions.";
    private static AlertDialog thanks;
    /** After Buy Me a Coffee in the game's Settings: opening the page leaves the game, so it asks first. */
    private static void thank(final Activity a) {
        try {
            if (a.isFinishing() || a.isDestroyed() || thanks != null && thanks.isShowing()) return;
            thanks = new AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert).setTitle("Buy me a coffee").setMessage(TIP)
                    .setPositiveButton("Open page", new DialogInterface.OnClickListener() { @Override public void onClick(DialogInterface dialog, int which) { open(a, COFFEE); } })
                    .setNegativeButton("Not now", null).create();
            drive(thanks, null, 700, DialogInterface.BUTTON_NEGATIVE, DialogInterface.BUTTON_POSITIVE);
        } catch (RuntimeException e) { Log.w("Halo3Tuning", "Could not ask", e); }
    }
    private static void open(Activity a, String page) {
        try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(page))); }
        catch (RuntimeException e) { Toast.makeText(a, page, Toast.LENGTH_LONG).show(); } // no browser
    }
    /** Shows a dialog that a controller can use too; the last of `buttons` starts out chosen. For the first `deaf` ms it leaves out presses:
     *  a USB controller comes back to Android just then, and the A that opened the dialog may look like a new one. */
    private static void drive(final AlertDialog d, final String page, final int deaf, int... buttons) {
        final long since = SystemClock.uptimeMillis();
        d.setCanceledOnTouchOutside(false);
        // A and B, for controllers that Android does not translate. Only a press that began here counts.
        d.setOnKeyListener(new DialogInterface.OnKeyListener() {
            private int down;
            @Override public boolean onKey(DialogInterface dialog, int key, KeyEvent e) {
                if (key != KeyEvent.KEYCODE_BUTTON_A && key != KeyEvent.KEYCODE_BUTTON_B) return false;
                if (e.getAction() == KeyEvent.ACTION_DOWN) { if (e.getRepeatCount() == 0 && SystemClock.uptimeMillis() - since >= deaf) down = key; return true; }
                if (e.getAction() != KeyEvent.ACTION_UP || down != key || e.isCanceled()) return true;
                down = 0;
                View on = d.getCurrentFocus();
                if (key == KeyEvent.KEYCODE_BUTTON_B) d.cancel();
                else if (on instanceof Button) on.performClick();
                else if (on instanceof TextView && page != null) new URLSpan(page).onClick(on);
                return true;
            }
        });
        d.show();
        TextView words = (TextView)d.findViewById(android.R.id.message);
        if (page != null && words != null) words.setMovementMethod(LinkMovementMethod.getInstance()); // makes the link work
        // Focusable by touch, a button would take the first tap only to be chosen.
        View.OnTouchListener tap = new View.OnTouchListener() {
            @Override public boolean onTouch(View v, android.view.MotionEvent e) {
                if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) v.requestFocus();
                return false;
            }
        };
        for (int which : buttons) {
            View button = d.getButton(which);
            button.setFocusableInTouchMode(true);
            button.setOnTouchListener(tap);
            button.requestFocus(); // the last one keeps it
        }
    }
    private static final String HOME = "https://github.com/xTopher1049/Halo3-TophersMod";
    private static Button action(final Activity a, LinearLayout box, String title, final String page) throws ReflectiveOperationException {
        java.lang.reflect.Method action = a.getClass().getDeclaredMethod("action", LinearLayout.class, String.class, boolean.class, Runnable.class);
        action.setAccessible(true);
        return (Button)action.invoke(a, box, title, false, new Runnable() {
            @Override public void run() { open(a, page); }
        });
    }
    private static LinearLayout pair(Activity a, LinearLayout box) {
        LinearLayout both = new LinearLayout(a);
        box.addView(both, new LinearLayout.LayoutParams(-1, -2));
        return both;
    }
    /** In the launcher's Updates box, whose last button is `last`: one like it that opens the mod's page, beside it on an upright screen. */
    public static void link(Activity a, Button last) {
        try {
            LinearLayout box = (LinearLayout)last.getParent();
            if (((LinearLayout)((View)box.getParent()).getParent()).getOrientation() == LinearLayout.HORIZONTAL) { action(a, box, "View on GitHub", HOME); return; }
            LinearLayout.LayoutParams at = (LinearLayout.LayoutParams)last.getLayoutParams();
            box.removeView(last);
            LinearLayout both = pair(a, box);
            at.width = 0; at.height = -1; at.weight = 1; // as the launcher does with buttons side by side
            both.addView(last, at);
            if ("Check for updates".contentEquals(last.getText())) last.setText("Check");
            action(a, both, "GitHub", HOME);
        } catch (ReflectiveOperationException | RuntimeException e) { Log.w("Halo3Tuning", "No link", e); }
    }
    /** The launcher's page, drawn smaller when it would not fit on the screen, down to SMALLEST; what is left over scrolls. */
    private static final class Fit extends ViewGroup {
        private static final float SMALLEST = 0.75f, STEP = 0.01f;
        int room; // the height to fit into
        Fit(Context c) { super(c); }
        @Override protected void onMeasure(int width, int height) {
            View page = getChildAt(0);
            int wide = MeasureSpec.getSize(width), any = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
            float size = 1;
            for (;; size = Math.max(SMALLEST, size - STEP)) { // text wraps differently on a wider page, so each size is tried
                page.measure(MeasureSpec.makeMeasureSpec(Math.round(wide / size), MeasureSpec.EXACTLY), any);
                if (size <= SMALLEST || page.getMeasuredHeight() * size <= room) break;
            }
            page.setPivotX(0);
            page.setPivotY(0);
            page.setScaleX(size);
            page.setScaleY(size);
            setMeasuredDimension(wide, (int)Math.ceil(page.getMeasuredHeight() * size));
        }
        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            View page = getChildAt(0);
            page.layout(0, 0, page.getMeasuredWidth(), page.getMeasuredHeight());
        }
    }
    /** Each time the launcher has laid out its page. */
    public static void fit(Activity a) {
        try {
            final View page = (View)field(a, "content"), scroll = (View)field(a, "scroll");
            LinearLayout center = (LinearLayout)page.getParent();
            final Fit fit = new Fit(a);
            ViewGroup.LayoutParams at = page.getLayoutParams();
            center.removeView(page);
            fit.addView(page, new ViewGroup.LayoutParams(-1, -2));
            center.addView(fit, at);
            // The one place that knows the height of the screen before the page is measured.
            FrameLayout all = new FrameLayout(a) {
                @Override protected void onMeasure(int width, int height) {
                    int room = MeasureSpec.getSize(height) - scroll.getPaddingTop() - scroll.getPaddingBottom();
                    if (room != fit.room) { fit.room = room; fit.requestLayout(); }
                    super.onMeasure(width, height);
                }
            };
            ((ViewGroup)scroll.getParent()).removeView(scroll);
            all.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
            a.setContentView(all);
            scroll.requestApplyInsets();
        } catch (ReflectiveOperationException | RuntimeException e) { Log.w("Halo3Tuning", "Not made to fit", e); }
    }
    /** Once the launcher's boxes are there: Settings goes above Updates, and a last box is for tips and ideas. Across, that is the left column. */
    public static void arrange(Activity a) {
        try {
            LinearLayout first = (LinearLayout)field(a, "primary"), second = (LinearLayout)field(a, "secondary");
            View updates = second.getChildAt(0);
            second.removeView(updates);
            second.addView(updates);
            java.lang.reflect.Method card = a.getClass().getDeclaredMethod("card", LinearLayout.class, boolean.class);
            java.lang.reflect.Method label = a.getClass().getDeclaredMethod("label", LinearLayout.class, String.class, int.class, int.class);
            card.setAccessible(true);
            label.setAccessible(true);
            LinearLayout box = (LinearLayout)card.invoke(a, ((LinearLayout)first.getParent()).getOrientation() == LinearLayout.HORIZONTAL ? first : second, false);
            ((android.graphics.drawable.GradientDrawable)box.getBackground()).setStroke(Math.max(1, Math.round(a.getResources().getDisplayMetrics().density)), GOLD);
            label.invoke(a, box, "Support the mod", 19, TEXT);
            LinearLayout both = pair(a, box);
            action(a, both, "Buy me a coffee", COFFEE);
            action(a, both, "Suggest an idea", HOME + "/issues/new");
        } catch (ReflectiveOperationException | RuntimeException e) { Log.w("Halo3Tuning", "No support box", e); }
    }
    private static Object field(Object of, String name) throws ReflectiveOperationException {
        java.lang.reflect.Field f = of.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(of);
    }
    /** In the launcher, after "Update now": presses its Install button as soon as it is there. */
    private static void update(final Activity a) {
        Intent i = a.getIntent();
        if (i == null || !i.hasExtra(UPDATE)) return;
        i.removeExtra(UPDATE);
        final long since = SystemClock.uptimeMillis();
        final Handler main = new Handler(Looper.getMainLooper());
        main.postDelayed(new Runnable() {
            @Override public void run() {
                if (a.isFinishing() || a.isDestroyed()) return;
                try {
                    Object model = field(a, "model");
                    if (model != null && (Boolean)field(a, "resumed") && (Boolean)field(model, "prepared") && !(Boolean)field(model, "busy")
                            && !(Boolean)field(model, "installing") && field(model, "available") != null) {
                        java.lang.reflect.Method install = a.getClass().getDeclaredMethod("install");
                        install.setAccessible(true);
                        install.invoke(a);
                        return;
                    }
                } catch (ReflectiveOperationException | RuntimeException e) { Log.w("Halo3Tuning", "Update by hand", e); return; }
                if (SystemClock.uptimeMillis() - since < 60000) main.postDelayed(this, 250);
            }
        }, 250);
    }

    /** Exit Game in the main menu: let it fade, then close the game and the launcher under it, and take both off the recents. */
    private static void watch(final Activity a) {
        Thread t = new Thread("Halo3Exit") {
            @Override public void run() {
                try {
                    while (!leaving()) {
                        if (tip()) a.runOnUiThread(new Runnable() { @Override public void run() { thank(a); } });
                        sleep(150);
                    }
                    sleep(600);
                    ActivityManager all = (ActivityManager)a.getSystemService(Context.ACTIVITY_SERVICE);
                    for (ActivityManager.AppTask task : all.getAppTasks()) task.finishAndRemoveTask();
                    sleep(1000); // the game saves and shuts its window when its screen closes
                    int me = android.os.Process.myPid();
                    List<ActivityManager.RunningAppProcessInfo> ours = all.getRunningAppProcesses();
                    if (ours != null) for (ActivityManager.RunningAppProcessInfo p : ours)
                        if (p.pid != me && p.uid == android.os.Process.myUid()) android.os.Process.killProcess(p.pid);
                    android.os.Process.killProcess(me);
                } catch (InterruptedException | RuntimeException e) { Log.e("Halo3Tuning", "Could not close", e); }
            }
        };
        t.setDaemon(true);
        t.start();
    }

    /** Called by the launcher's Settings dialog. */
    public static void add(Activity a, final LinearLayout form) {
        file = file(a);
        Properties p = load(file);
        final int[] shake = vibration(p, a);
        String[] shakes = new String[8];
        for (int i = 0; i < shakes.length; i++) shakes[i] = 25 * (i + 1) + "%";
        final android.os.Vibrator motor = (android.os.Vibrator)a.getSystemService(Context.VIBRATOR_SERVICE);
        final boolean moves = motor != null && motor.hasVibrator();
        vibration = spinner(a, form, "Vibration", new String[] {"Off", "Device", "Controller", "Both"}, shake[0]);
        device = spinner(a, form, moves ? "Device strength" : "Device strength (no vibration motor found)", Arrays.copyOf(shakes, 4), shake[1] - 1);
        device.setEnabled(moves);
        rumble = spinner(a, form, "Controller strength (USB controllers in Xbox mode)", shakes, shake[2] - 1);
        under(a, form, device, rumble);
        shakeRows(form, shake[0]);
        AdapterView.OnItemSelectedListener feel = new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> list, View v, int at, long id) {
                int which = list == vibration ? 0 : 1, now = which == 0 ? at : at + 1;
                if (which == 0) shakeRows(form, at);
                if (shake[which] == now) return; // it also comes when the list is first shown
                shake[which] = now;
                if (moves && (shake[0] & 1) != 0) try {
                    motor.cancel();
                    motor.vibrate(android.os.VibrationEffect.createOneShot(350, motor.hasAmplitudeControl() ? 255 * shake[1] / 4 : android.os.VibrationEffect.DEFAULT_AMPLITUDE), null);
                } catch (RuntimeException e) { Log.w("Halo3Tuning", "No buzz", e); }
            }
            @Override public void onNothingSelected(AdapterView<?> list) {}
        };
        vibration.setOnItemSelectedListener(feel);
        device.setOnItemSelectedListener(feel);
        left = row(a, form, "Left stick dead zone", 0, MAX_DEAD_ZONE, "%", value(p, "left", 5, 0, MAX_DEAD_ZONE));
        right = row(a, form, "Right stick dead zone", 0, MAX_DEAD_ZONE, "%", value(p, "right", 5, 0, MAX_DEAD_ZONE));
        String[] flips = {"Off", "Vertical", "Horizontal", "Both"};
        fov = row(a, form, "Field of view (70\u00b0 is standard)", MIN_FOV, MAX_FOV, "\u00b0", value(p, "fov", 85, MIN_FOV, MAX_FOV));
        String[] weapons = new String[12];
        for (int i = 0; i < weapons.length; i++) weapons[i] = i == 0 ? "Scales with FOV" : 10 * (i + 4) + "%";
        weapon = spinner(a, form, "Weapon size on screen (100% is standard)", weapons, Math.max(0, weapon(p) - 4));
        String[] volumes = new String[10];
        for (int i = 0; i < volumes.length; i++) volumes[i] = (i + 1) + "x";
        guns = spinner(a, form, "Louder weapons (1x is standard)", volumes, guns(p) / 100 - 1);
        String[] distances = new String[11];
        for (int i = 0; i < distances.length; i++) distances[i] = i == 0 ? "Off (original sound)" : i + "x";
        distance = spinner(a, form, "Enhanced weapon effects (starts at 15 m)", distances, value(p, "distance", 5, 0, 10));
        music = level(a, form, "Music volume", level(p, "music"));
        voices = level(a, form, "Dialogue volume", level(p, "voices"));
        footsteps = level(a, form, "Footsteps volume", level(p, "footsteps"));
        tap = spinner(a, form, "Improve AR single shot delay", new String[] {"Off (standard)", "On"}, tap(p));
        aim = spinner(a, form, "Aim style (everyone in a game must match)", new String[] {"Halo 3 (standard)", "Halo CE"}, value(p, "aim", 0, 0, 1));
        flash = spinner(a, form, "Flashlight", new String[] {"Original", "Realistic"}, flash(p));
        String[] sizes = new String[16];
        for (int i = 0; i < sizes.length; i++) sizes[i] = 50 + 10 * i + "%";
        reticle = spinner(a, form, "Reticle size (100% is standard)", sizes, Math.round((value(p, "reticle", 100, 50, 200) - 50) / 10f));
        growth = spinner(a, form, "Reticle growth (as shots stray)", new String[] {"Off", "On"}, value(p, "growth", 1, 0, 1));
        center = spinner(a, form, "Centered crosshair", new String[] {"Off (standard)", "On"}, value(p, "center", 0, 0, 1));
        armor = spinner(a, form, "Unlock all armor", new String[] {"Off (standard)", "On"}, value(p, "armor", 1, 0, 1));
        meter = spinner(a, form, "FPS meter (top left corner)", new String[] {"Off", "FPS", "FPS + Graph"}, value(p, "meter", 0, 0, 2));
        sprint = spinner(a, form, "Sprint (click the left stick while running)", new String[] {"Off (standard)", "On"}, value(p, "sprint", 1, 0, 1));
        sights = spinner(a, form, "Aim down sights (hold the left trigger)", new String[] {"Off (standard)", "On (grenades on the left bumper)"}, value(p, "sights", 1, 0, 1));
        String[] speeds = new String[13];
        for (int i = 0; i < speeds.length; i++) speeds[i] = i == 0 ? "Off" : 25 * i + "%";
        int[] gyro = gyro(p);
        gyroWhen = spinner(a, form, "Gyro aiming", new String[] {"Off", "While aiming down sights", "Always"}, gyro[0]);
        gyroX = spinner(a, form, "Gyro horizontal", speeds, gyro[1]);
        gyroY = spinner(a, form, "Gyro vertical", speeds, gyro[2]);
        flipGyro = spinner(a, form, "Invert gyro", flips, value(p, "flipgyro", 0, 0, 3));
        under(a, form, gyroX, gyroY, flipGyro);
        gyroRows(form, gyro[0] != 0);
        gyroWhen.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> list, View v, int at, long id) { gyroRows(form, at != 0); }
            @Override public void onNothingSelected(AdapterView<?> list) {}
        });
        recoil = spinner(a, form, "Recoil", new String[] {"Off (standard)", "On (your aim climbs)"}, value(p, "recoil", 1, 0, 1));
        TextView note = new TextView(a);
        note.setText("These apply the next time the game starts. You can also change them while playing, in the in-game settings: Game Controls, Display, Graphics, and Audio & Network.");
        note.setTextSize(14);
        note.setTextColor(MUTED);
        form.addView(note);
    }
    /** Called by the launcher's Settings dialog, just above its own switch for skipping the launcher. */
    public static void addIntro(Activity a, LinearLayout form) {
        intro = new Switch(a);
        intro.setText("Skip intro videos");
        intro.setMinHeight((int)(56 * a.getResources().getDisplayMetrics().density));
        intro.setChecked(value(load(own(a)), "skipintro", 0, 0, 1) == 1);
        form.addView(intro);
    }
    /** Android's own Back, over the game: true when the main menu takes it. */
    public static boolean pressed() {
        try { return back(); } catch (Throwable t) { return false; }
    }
    private static final int ICON = 0x7f030000, NAVY = 0xff0b121a; // the app's icon, which it starts with, and what is behind it
    private static final long SPLASH = 2000;
    private static View splash;
    private static long since;
    private static void splash(Activity a) {
        if (splash != null && splash.getContext() == a) return;
        FrameLayout cover = new FrameLayout(a);
        cover.setBackgroundColor(NAVY);
        cover.setClickable(true);
        ImageView mark = new ImageView(a);
        mark.setImageDrawable(a.getDrawable(ICON)); // cut to the phone's own shape
        int size = (int)(192 * a.getResources().getDisplayMetrics().density); // as large as Android has just shown it
        cover.addView(mark, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
        ((ViewGroup)a.getWindow().getDecorView()).addView(cover, new ViewGroup.LayoutParams(-1, -1));
        splash = cover;
        since = SystemClock.uptimeMillis();
    }
    private static void uncover(View content) {
        if (splash != null && splash.getParent() != null) ((ViewGroup)splash.getParent()).removeView(splash);
        splash = null;
        content.setVisibility(View.VISIBLE);
    }
    /** In place of the launcher's startActivity for the game: not before the splash has been up for two seconds. */
    public static void launch(final Activity a, final Intent game) {
        long wait = splash == null ? 0 : since + SPLASH - SystemClock.uptimeMillis();
        if (wait <= 0) { a.startActivity(game); return; }
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override public void run() { if (!a.isFinishing() && !a.isDestroyed()) a.startActivity(game); }
        }, wait);
    }
    /** Called as the launcher opens. When it is only passing through on the way to the game, it stays out of sight; it shows
     *  itself if the game has not covered it after a moment: shaders to prepare, files missing, an error. */
    public static void boot(Activity a) {
        try {
            update(a);
            final View content = a.findViewById(android.R.id.content);
            Intent i = a.getIntent();
            boolean setup = i != null && "io.github.summers_aaron.halo3.SETUP".equals(i.getAction());
            boolean hide = !setup && a.getSharedPreferences("launcher", Context.MODE_PRIVATE).getBoolean("auto", false);
            if (!hide) { uncover(content); return; }
            content.setVisibility(View.INVISIBLE);
            splash(a);
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                @Override public void run() { uncover(content); }
            }, SPLASH + 3000);
        } catch (RuntimeException e) { Log.w("Halo3Tuning", "Launcher shown", e); }
    }
    /** Sets lists in, below the one they belong to; the name of each comes just before it. */
    private static void under(Activity a, LinearLayout form, Spinner... lists) {
        for (Spinner s : lists)
            for (View v : new View[] {form.getChildAt(form.indexOfChild(s) - 1), s}) {
                LinearLayout.LayoutParams at = (LinearLayout.LayoutParams)v.getLayoutParams();
                at.setMarginStart((int)(24 * a.getResources().getDisplayMetrics().density));
                v.setLayoutParams(at);
            }
    }
    /** They are only there while they matter. */
    private static void show(LinearLayout form, boolean on, Spinner... lists) {
        for (Spinner s : lists) {
            s.setVisibility(on ? View.VISIBLE : View.GONE);
            form.getChildAt(form.indexOfChild(s) - 1).setVisibility(on ? View.VISIBLE : View.GONE);
        }
    }
    private static void gyroRows(LinearLayout form, boolean on) { show(form, on, gyroX, gyroY, flipGyro); }
    private static void shakeRows(LinearLayout form, int by) { show(form, (by & 1) != 0, device); show(form, (by & 2) != 0, rumble); }
    private static Spinner row(Activity a, LinearLayout form, String title, int low, int high, String unit, int now) {
        String[] items = new String[high - low + 1];
        for (int i = 0; i < items.length; i++) items[i] = (low + i) + unit;
        return spinner(a, form, title, items, now - low);
    }
    private static Spinner spinner(Activity a, LinearLayout form, String title, String[] items, int selected) {
        float dp = a.getResources().getDisplayMetrics().density;
        TextView label = new TextView(a);
        label.setText(title);
        label.setTextSize(14);
        label.setTextColor(CYAN);
        label.setPadding(0, (int)(12 * dp), 0, 0);
        form.addView(label);
        Spinner s = new Spinner(a);
        s.setId(View.generateViewId());
        label.setLabelFor(s.getId());
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(a, android.R.layout.simple_spinner_item, items);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(adapter);
        s.setSelection(selected);
        s.setMinimumHeight((int)(48 * dp));
        form.addView(s);
        return s;
    }
    public static void save() throws IOException {
        if (file == null || left == null) return;
        Properties p = new Properties();
        p.setProperty("left", "" + left.getSelectedItemPosition());
        p.setProperty("right", "" + right.getSelectedItemPosition());
        p.setProperty("fov", "" + (MIN_FOV + fov.getSelectedItemPosition()));
        p.setProperty("weapon", "" + (weapon.getSelectedItemPosition() == 0 ? 0 : 4 + weapon.getSelectedItemPosition()));
        p.setProperty("guns", "" + (100 + 100 * guns.getSelectedItemPosition()));
        p.setProperty("tap", "" + tap.getSelectedItemPosition());
        p.setProperty("aim", "" + aim.getSelectedItemPosition());
        p.setProperty("flash", "" + flash.getSelectedItemPosition());
        p.setProperty("sprint", "" + sprint.getSelectedItemPosition());
        p.setProperty("distance", "" + distance.getSelectedItemPosition());
        p.setProperty("music", "" + 10 * music.getSelectedItemPosition());
        p.setProperty("voices", "" + 10 * voices.getSelectedItemPosition());
        p.setProperty("footsteps", "" + 10 * footsteps.getSelectedItemPosition());
        p.setProperty("sights", "" + sights.getSelectedItemPosition());
        p.setProperty("gyrox", "" + gyroX.getSelectedItemPosition());
        p.setProperty("gyroy", "" + gyroY.getSelectedItemPosition());
        p.setProperty("gyroaim", "" + gyroWhen.getSelectedItemPosition());
        p.setProperty("flipgyro", "" + flipGyro.getSelectedItemPosition());
        p.setProperty("vibration", "" + vibration.getSelectedItemPosition());
        p.setProperty("rumble", "" + (1 + rumble.getSelectedItemPosition()));
        p.setProperty("device", "" + (1 + device.getSelectedItemPosition()));
        p.setProperty("reticle", "" + (50 + 10 * reticle.getSelectedItemPosition()));
        p.setProperty("growth", "" + growth.getSelectedItemPosition());
        p.setProperty("center", "" + center.getSelectedItemPosition());
        p.setProperty("armor", "" + armor.getSelectedItemPosition());
        p.setProperty("botlevel", "" + value(load(file), "botlevel", 3, 0, 7)); // chosen in the lobby, not here
        p.setProperty("meter", "" + meter.getSelectedItemPosition());
        p.setProperty("version", "2");
        p.setProperty("recoil", "" + recoil.getSelectedItemPosition());
        store(p, file);
        if (intro == null) return;
        Properties mine = new Properties();
        mine.setProperty("skipintro", intro.isChecked() ? "1" : "0");
        store(mine, new File(file.getParentFile(), "launcher.properties"));
    }
    private static void store(Properties p, File to) throws IOException {
        File tmp = new File(to.getPath() + ".tmp");
        try (OutputStream out = new FileOutputStream(tmp)) { p.store(out, null); }
        if (!tmp.renameTo(to)) throw new IOException("Could not save the settings.");
    }
}
