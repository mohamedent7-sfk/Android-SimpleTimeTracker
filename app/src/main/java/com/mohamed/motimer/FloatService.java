package com.mohamed.motimer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONException;
import org.json.JSONObject;

/** The floating timer: rounds, breaks, plus and minus, and saving progress. */
public class FloatService extends Service {
    static final String START = "start";
    static final String TOGGLE = "toggle";
    static final String CLOSE = "close";
    static final String STYLE = "style";
    static boolean shown;
    private static final String CHANNEL = "timer";
    private static final String ALERTS = "alerts";
    private static final long MINUTE = 60000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private JSONObject preset;
    private int round = 1;
    private boolean rest;
    private boolean running;
    private boolean finished;
    private long total;
    private long remaining;
    private long endAt;
    /** Time of this round that is already in the log. */
    private long counted;
    /** Counting up instead of down; "remaining" then holds the time passed. */
    private boolean up;
    private final Runnable fade = this::fadeNow;

    private WindowManager windows;
    private WindowManager.LayoutParams params;
    private LinearLayout root;
    private LinearLayout buttons;
    private LinearLayout tools;
    private boolean open;
    /** Tucked into the side of the screen as a small tab. */
    private boolean docked;
    /** Where the circle itself is, whether or not the buttons are showing. */
    private int bubbleX;
    private int bubbleY;
    private final Runnable autoHide = () -> showControls(false);
    private BubbleView bubble;
    private PowerManager.WakeLock wakeLock;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            while (running && !up && System.currentTimeMillis() >= endAt) phaseEnded();
            if (running) remaining = current();
            draw();
            if (running) handler.postDelayed(this, 250);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        windows = (WindowManager) getSystemService(WINDOW_SERVICE);
        wakeLock = ((PowerManager) getSystemService(POWER_SERVICE))
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "motimer:run");
        wakeLock.setReferenceCounted(false);
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, "Timer", NotificationManager.IMPORTANCE_LOW));
        NotificationChannel alerts = new NotificationChannel(ALERTS, "Round finished",
                NotificationManager.IMPORTANCE_HIGH);
        // The service already rings and vibrates.
        alerts.setSound(null, null);
        alerts.enableVibration(false);
        getSystemService(NotificationManager.class).createNotificationChannel(alerts);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        foreground();
        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        String action = intent == null ? null : intent.getAction();
        if (START.equals(action)) {
            long id = intent.getLongExtra("id", 0);
            if (preset == null || preset.optLong("id") != id) {
                if (preset != null) park();
                removeBubble();
                load(id);
            }
        } else if (preset == null) {
            // Restarted by Android, or a button of an old notification.
            restore();
        }
        if (preset == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (STYLE.equals(action)) removeBubble();
        showBubble();
        if (START.equals(action)) resume();
        else if (TOGGLE.equals(action)) toggle();
        else if (CLOSE.equals(action)) close();
        else if (running) handler.post(tick);
        if (preset != null) changed();
        return START_STICKY;
    }

    private long phaseLength() {
        return preset.optInt(rest ? "rest" : "minutes", 1) * MINUTE;
    }

    private long current() {
        long now = System.currentTimeMillis();
        return up ? now - endAt : Math.max(0, endAt - now);
    }

    private long anchor() {
        long now = System.currentTimeMillis();
        return up ? now - remaining : now + remaining;
    }

    private void newPhase() {
        up = preset.optInt("minutes") == 0;
        total = up ? 0 : phaseLength();
        remaining = total;
        counted = 0;
    }

    private void load(long id) {
        running = false;
        finished = false;
        preset = Store.find(this, id);
        if (preset == null) return;
        round = 1;
        rest = false;
        newPhase();
        apply(preset.optJSONObject("state"));
    }

    private void apply(JSONObject state) {
        if (state == null) return;
        round = state.optInt("round", 1);
        rest = state.optBoolean("rest");
        total = state.optLong("total", total);
        remaining = state.optLong("remaining", total);
        counted = state.optLong("counted");
    }

    private void restore() {
        try {
            JSONObject active = new JSONObject(Store.prefs(this).getString("active", ""));
            load(active.optLong("id"));
            if (preset == null) return;
            apply(active);
            finished = active.optBoolean("finished");
            running = active.optBoolean("running");
            endAt = active.optLong("endAt");
        } catch (JSONException e) {
            preset = null;
        }
    }

    private JSONObject state() throws JSONException {
        return new JSONObject().put("round", round).put("rest", rest).put("total", total)
                .put("remaining", remaining).put("counted", counted);
    }

    /** Remembers where this preset stopped. */
    private void savePreset() {
        if (preset.optLong("id") < 0) return;
        JSONObject saved = Store.find(this, preset.optLong("id"));
        if (saved == null) return;
        try {
            if (finished) saved.remove("state");
            else saved.put("state", state());
        } catch (JSONException ignored) {
        }
        Store.put(this, saved.optLong("id"), saved);
    }

    private void logWork() {
        if (rest || finished) return;
        long done = (up ? remaining : total - remaining) - counted;
        if (done >= MINUTE) {
            Store.log(this, preset.optString("name"), done, false);
            counted += done;
        }
    }

    private void park() {
        if (running) remaining = current();
        running = false;
        handler.removeCallbacks(tick);
        logWork();
        savePreset();
    }

    private void resume() {
        if (finished) {
            finished = false;
            round = 1;
            rest = false;
            newPhase();
        }
        running = true;
        endAt = anchor();
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    private void toggle() {
        if (running) {
            remaining = current();
            running = false;
            handler.removeCallbacks(tick);
        } else {
            resume();
        }
        changed();
    }

    private void adjust(int minutes) {
        if (finished) return;
        if (running) remaining = current();
        long delta = Math.max(minutes * MINUTE, -remaining);
        remaining += delta;
        if (!up) total += delta;
        if (running) endAt = anchor();
        changed();
    }

    /** Called when a round or a break reaches zero while running. */
    private void phaseEnded() {
        if (!rest) Store.log(this, preset.optString("name"), total - counted, true);
        alert();
        long from = endAt;
        boolean wasBreak = rest;
        int done = round;
        advance();
        String[] tips = {"💧 Drink some water", "🧍 Stand up and stretch", "👀 Look far away for 20 seconds",
                "🫁 Take five slow breaths", "🤲 A moment of dhikr"};
        announce(finished ? "🎉 All rounds done. Well done!"
                : wasBreak ? "Break over. Round " + round + " starts"
                : "Round " + done + " done ✓ " + (rest ? tips[done % tips.length] : ""));
        wake();
        undock();
        if (!wasBreak && bubble != null) bubble.celebrate();
        if (running && preset.optBoolean("auto", true)) {
            endAt = from + remaining;
        } else {
            running = false;
        }
        changed();
    }

    private void advance() {
        if (!rest && round >= preset.optInt("rounds", 1)) {
            finished = true;
            running = false;
            remaining = 0;
            return;
        }
        if (!rest && preset.optInt("rest") > 0) {
            rest = true;
        } else {
            rest = false;
            round++;
        }
        newPhase();
    }

    private void skip() {
        if (finished) return;
        if (running) remaining = current();
        logWork();
        if (up) newPhase();
        else advance();
        if (running) endAt = anchor();
        changed();
    }

    private void reset() {
        if (finished) {
            round = 1;
            rest = false;
            finished = false;
        }
        if (running) remaining = current();
        if (up) logWork();
        running = false;
        handler.removeCallbacks(tick);
        newPhase();
        changed();
    }

    private void close() {
        park();
        Store.prefs(this).edit().remove("active").apply();
        preset = null;
        stopSelf();
    }

    private void changed() {
        if (preset == null) return;
        try {
            Store.save(this, "active", state().put("id", preset.optLong("id"))
                    .put("running", running).put("finished", finished).put("endAt", endAt));
        } catch (JSONException ignored) {
        }
        savePreset();
        if (running && !up) wakeLock.acquire(remaining + 10000);
        else if (wakeLock.isHeld()) wakeLock.release();
        draw();
        foreground();
    }

    private void alert() {
        int sound = Style.sound(this);
        if (sound == 3) return;
        try {
            if (sound != 2) {
                Ringtone tone = RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(
                        sound == 1 ? RingtoneManager.TYPE_ALARM : RingtoneManager.TYPE_NOTIFICATION));
                tone.play();
                handler.postDelayed(tone::stop, 4000);
            }
            ((Vibrator) getSystemService(VIBRATOR_SERVICE)).vibrate(
                    VibrationEffect.createWaveform(new long[]{0, 500, 200, 500}, -1));
        } catch (RuntimeException ignored) {
        }
    }

    private void announce(String text) {
        getSystemService(NotificationManager.class).notify(8, new Notification.Builder(this, ALERTS)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(preset.optString("name"))
                .setContentText(text)
                .setTimeoutAfter(5 * MINUTE)
                .setAutoCancel(true)
                .build());
    }

    private int theme() {
        return preset == null ? Style.theme(this) : preset.optInt("theme", Style.theme(this));
    }

    private void fadeNow() {
        if (root != null && !open && !docked) root.animate().alpha(Style.FADES[Style.fade(this)]).setDuration(600).start();
    }

    /** Fades the circle when it has been left alone. */
    private void wake() {
        handler.removeCallbacks(fade);
        if (root == null) return;
        root.animate().cancel();
        root.setAlpha(1f);
        handler.postDelayed(fade, 8000);
    }

    private void draw() {
        if (bubble == null || preset == null) return;
        String text = finished ? "Done ✓" : Store.time(remaining);
        float left = finished ? 1f : up ? (remaining % MINUTE) / (float) MINUTE
                : total > 0 ? (float) remaining / total : 0f;
        int mode = finished || rest ? BubbleView.BREAK : !running ? BubbleView.PAUSED
                : !up && remaining <= MINUTE ? BubbleView.URGENT : BubbleView.WORKING;
        bubble.breathing = running;
        bubble.set(text, left, mode);
        String rounds = round + "/" + preset.optInt("rounds", 1);
        bubble.top = !Style.shows(this, "round") ? "" : up ? "⏱" : rest ? "☕ " + rounds : rounds;
        boolean counting = !up && !finished && total > 0;
        bubble.percent = counting && Style.shows(this, "percent")
                ? Math.round(100 * (1 - left)) + "%" : "";
        bubble.ends = counting && Style.shows(this, "end")
                ? (running ? "" : "❚❚ ") + "End at " + Style.clock(this, System.currentTimeMillis() + remaining) : "";
        bubble.invalidate();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private TextView pill(String text, View.OnClickListener click) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(0xFFFFFFFF);
        view.setTextSize(18);
        view.setGravity(Gravity.CENTER);
        view.setIncludeFontPadding(false);
        view.setBackground(Style.round(Style.COLORS[theme()], dp(19)));
        view.setOnClickListener(v -> {
            click.onClick(v);
            keepOpen();
        });
        return view;
    }

    private void addButton(LinearLayout row, TextView button) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(38), dp(38));
        p.setMargins(dp(3), dp(3), dp(3), dp(3));
        row.addView(button, p);
    }

    private int bubbleSize() {
        return dp(Style.size(this));
    }

    private int viewWidth() {
        return docked ? dp(36) : bubbleSize();
    }

    private int viewHeight() {
        return docked ? dp(60) : bubbleSize();
    }

    private void showBubble() {
        if (root != null) return;
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);

        buttons = new LinearLayout(this);
        buttons.setGravity(Gravity.CENTER);
        TextView minus = pill("−", v -> adjust(-1));
        TextView plus = pill("+", v -> adjust(1));
        plus.setOnLongClickListener(v -> {
            adjust(5);
            keepOpen();
            return true;
        });
        minus.setOnLongClickListener(v -> {
            adjust(-5);
            keepOpen();
            return true;
        });
        addButton(buttons, plus);
        buttons.addView(new View(this), new LinearLayout.LayoutParams(dp(38), 1));
        addButton(buttons, minus);
        root.addView(buttons, new LinearLayout.LayoutParams(-2, dp(44)));

        bubble = new BubbleView(this);
        bubble.theme = theme();
        root.addView(bubble, new LinearLayout.LayoutParams(bubbleSize(), bubbleSize()));

        tools = new LinearLayout(this);
        tools.setGravity(Gravity.CENTER);
        addButton(tools, pill("↺", v -> reset()));
        addButton(tools, pill("⏭", v -> skip()));
        addButton(tools, pill("⇥", v -> dock(bubbleX + bubbleSize() / 2
                >= getResources().getDisplayMetrics().widthPixels / 2)));
        addButton(tools, pill("✕", v -> close()));
        root.addView(tools, new LinearLayout.LayoutParams(-2, dp(44)));

        open = false;
        buttons.setVisibility(View.GONE);
        tools.setVisibility(View.GONE);

        params = new WindowManager.LayoutParams(-2, -2,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        bubbleX = Store.prefs(this).getInt("x",
                getResources().getDisplayMetrics().widthPixels - dp(100));
        bubbleY = Store.prefs(this).getInt("y", dp(220));
        place();
        docked = Store.prefs(this).getBoolean("docked", false);
        shape();
        place();
        bubble.setOnTouchListener(new Drag());
        windows.addView(root, params);
        shown = true;
        bubble.setScaleX(0.3f);
        bubble.setScaleY(0.3f);
        bubble.animate().scaleX(1).scaleY(1).setDuration(400).setInterpolator(new OvershootInterpolator()).start();
        wake();
    }

    private void removeBubble() {
        handler.removeCallbacks(autoHide);
        handler.removeCallbacks(fade);
        if (root != null) windows.removeView(root);
        root = null;
        bubble = null;
        shown = false;
    }

    /** Gives the view the size and drawing of the circle or of the tab. */
    private void shape() {
        bubble.tab = docked;
        bubble.tabRight = bubbleX > 0;
        LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) bubble.getLayoutParams();
        p.width = viewWidth();
        p.height = viewHeight();
        bubble.setLayoutParams(p);
        bubble.invalidate();
    }

    private void dock(boolean right) {
        if (root == null) return;
        showControls(false);
        docked = true;
        bubbleX = right ? getResources().getDisplayMetrics().widthPixels : 0;
        place();
        shape();
        windows.updateViewLayout(root, params);
        saveSpot();
    }

    private void undock() {
        if (root == null || !docked) return;
        docked = false;
        place();
        shape();
        windows.updateViewLayout(root, params);
        saveSpot();
        wake();
    }

    private void saveSpot() {
        Store.prefs(this).edit().putInt("x", bubbleX).putInt("y", bubbleY)
                .putBoolean("docked", docked).apply();
    }

    /** Keeps the circle on screen, and the buttons too when they are showing. */
    private void place() {
        int screen = getResources().getDisplayMetrics().widthPixels;
        int size = viewWidth();
        bubbleX = Math.max(0, Math.min(screen - size, bubbleX));
        bubbleY = Math.max(0, bubbleY);
        if (open) {
            int width = Math.max(size, dp(176));
            params.x = Math.max(0, Math.min(screen - width, bubbleX + size / 2 - width / 2));
            params.y = Math.max(0, bubbleY - dp(44));
        } else {
            params.x = bubbleX;
            params.y = bubbleY;
        }
    }

    private void showControls(boolean show) {
        handler.removeCallbacks(autoHide);
        if (root == null) return;
        open = show;
        buttons.setVisibility(show ? View.VISIBLE : View.GONE);
        tools.setVisibility(show ? View.VISIBLE : View.GONE);
        place();
        windows.updateViewLayout(root, params);
        wake();
        keepOpen();
    }

    /** The buttons hide by themselves after a few seconds without use. */
    private void keepOpen() {
        handler.removeCallbacks(autoHide);
        if (open) handler.postDelayed(autoHide, 5000);
    }

    /** Tap: pause or go. Hold: more buttons. Move: drag. */
    private class Drag implements View.OnTouchListener {
        private float downX;
        private float downY;
        private int startX;
        private int startY;
        private boolean moved;
        private boolean held;
        /** Dragged past the side of the screen: -1 left, 1 right. */
        private int pushed;
        private final Runnable hold = () -> {
            held = true;
            if (docked) undock();
            else showControls(!open);
        };

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX();
                    downY = e.getRawY();
                    startX = bubbleX;
                    startY = bubbleY;
                    moved = false;
                    held = false;
                    pushed = 0;
                    v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(80).start();
                    wake();
                    handler.postDelayed(hold, ViewConfiguration.getLongPressTimeout());
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - downX;
                    float dy = e.getRawY() - downY;
                    if (!moved && Math.hypot(dx, dy) > ViewConfiguration.get(FloatService.this).getScaledTouchSlop()) {
                        moved = true;
                        handler.removeCallbacks(hold);
                    }
                    if (moved && root != null) {
                        int screen = getResources().getDisplayMetrics().widthPixels;
                        // Pulling the tab inward brings the circle back.
                        if (docked && Math.abs(dx) > dp(30)) {
                            undock();
                            startX = (int) e.getRawX() - bubbleSize() / 2;
                            downX = e.getRawX();
                            dx = 0;
                        }
                        int wanted = startX + (int) dx;
                        pushed = docked ? 0 : wanted < -bubbleSize() / 5 ? -1
                                : wanted > screen - bubbleSize() * 4 / 5 ? 1 : 0;
                        v.setAlpha(pushed != 0 ? 0.55f : 1f);
                        bubbleX = wanted;
                        bubbleY = startY + (int) dy;
                        place();
                        windows.updateViewLayout(root, params);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    v.animate().scaleX(1).scaleY(1).setDuration(220).setInterpolator(new OvershootInterpolator()).start();
                    handler.removeCallbacks(hold);
                    wake();
                    v.setAlpha(1f);
                    if (moved && pushed != 0) {
                        dock(pushed > 0);
                        return true;
                    }
                    if (moved && root != null) {
                        // Rest against the nearer side of the screen.
                        int screen = getResources().getDisplayMetrics().widthPixels;
                        bubbleX = bubbleX + viewWidth() / 2 < screen / 2 ? 0 : screen - viewWidth();
                        if (docked) shape();
                        place();
                        windows.updateViewLayout(root, params);
                    }
                    if (moved) saveSpot();
                    else if (docked) undock();
                    else if (!held) {
                        // A tap on the round number at the top opens the buttons.
                        if (e.getY() < v.getHeight() * 0.33f) showControls(!open);
                        else toggle();
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1).scaleY(1).setDuration(100).start();
                    handler.removeCallbacks(hold);
                    return true;
                default:
                    return false;
            }
        }
    }

    private PendingIntent command(String action, int code) {
        return PendingIntent.getForegroundService(this, code,
                new Intent(this, FloatService.class).setAction(action), PendingIntent.FLAG_IMMUTABLE);
    }

    private void foreground() {
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(preset == null ? "MoTimer" : preset.optString("name")
                        + "  " + round + "/" + preset.optInt("rounds", 1))
                .setContentIntent(open)
                .setOnlyAlertOnce(true)
                .setOngoing(true);
        if (running) {
            builder.setWhen(endAt).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(!up);
        }
        if (preset != null) {
            builder.addAction(new Notification.Action.Builder(null, running ? "Pause" : "Start", command(TOGGLE, 1)).build());
            builder.addAction(new Notification.Action.Builder(null, "Close", command(CLOSE, 2)).build());
        }
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(7, builder.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(7, builder.build());
        }
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        removeBubble();
        if (wakeLock.isHeld()) wakeLock.release();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
