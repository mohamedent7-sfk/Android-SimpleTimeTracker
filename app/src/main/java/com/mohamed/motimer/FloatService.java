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
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONException;
import org.json.JSONObject;

/** The floating timer: rounds, breaks, plus and minus, and saving progress. */
public class FloatService extends Service {
    static final String START = "start";
    static final String TOGGLE = "toggle";
    static final String CLOSE = "close";
    private static final String CHANNEL = "timer";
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

    private WindowManager windows;
    private WindowManager.LayoutParams params;
    private LinearLayout root;
    private LinearLayout tools;
    private BubbleView bubble;
    private TextView label;
    private PowerManager.WakeLock wakeLock;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            while (running && System.currentTimeMillis() >= endAt) phaseEnded();
            if (running) remaining = endAt - System.currentTimeMillis();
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

    private void newPhase() {
        total = phaseLength();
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
        long done = total - remaining - counted;
        if (done >= MINUTE) {
            Store.log(this, preset.optString("name"), done, false);
            counted += done;
        }
    }

    private void park() {
        if (running) remaining = Math.max(0, endAt - System.currentTimeMillis());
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
        endAt = System.currentTimeMillis() + remaining;
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    private void toggle() {
        if (running) {
            remaining = Math.max(0, endAt - System.currentTimeMillis());
            running = false;
            handler.removeCallbacks(tick);
        } else {
            resume();
        }
        changed();
    }

    private void adjust(int minutes) {
        if (finished) return;
        if (running) remaining = Math.max(0, endAt - System.currentTimeMillis());
        long delta = Math.max(minutes * MINUTE, -remaining);
        remaining += delta;
        total += delta;
        if (running) endAt = System.currentTimeMillis() + remaining;
        changed();
    }

    /** Called when a round or a break reaches zero while running. */
    private void phaseEnded() {
        if (!rest) Store.log(this, preset.optString("name"), total - counted, true);
        alert();
        long from = endAt;
        advance();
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
        if (running) remaining = Math.max(0, endAt - System.currentTimeMillis());
        logWork();
        advance();
        if (running) endAt = System.currentTimeMillis() + remaining;
        changed();
    }

    private void reset() {
        if (finished) {
            round = 1;
            rest = false;
            finished = false;
        }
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
        if (running) wakeLock.acquire(remaining + 10000);
        else if (wakeLock.isHeld()) wakeLock.release();
        draw();
        foreground();
    }

    private void alert() {
        try {
            RingtoneManager.getRingtone(this,
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)).play();
            ((Vibrator) getSystemService(VIBRATOR_SERVICE)).vibrate(
                    VibrationEffect.createWaveform(new long[]{0, 500, 200, 500}, -1));
        } catch (RuntimeException ignored) {
        }
    }

    private void draw() {
        if (bubble == null || preset == null) return;
        String text = finished ? "Done ✓" : Store.time(remaining);
        float left = finished ? 1f : total > 0 ? (float) remaining / total : 0f;
        int color = finished || rest ? 0xFF34D399 : running ? 0xFF0A84FF : 0xFFFFB020;
        bubble.set(text, left, color);
        String rounds = round + "/" + preset.optInt("rounds", 1);
        label.setText(rest ? "Break " + rounds : rounds);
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
        GradientDrawable back = new GradientDrawable();
        back.setColor(0xE607124A);
        back.setCornerRadius(dp(18));
        back.setStroke(dp(1), 0xFFB38CFF);
        view.setBackground(back);
        view.setOnClickListener(click);
        view.setMinWidth(dp(36));
        view.setMinHeight(dp(36));
        return view;
    }

    private void showBubble() {
        if (root != null) return;
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);

        LinearLayout buttons = new LinearLayout(this);
        TextView plus = pill("+", v -> adjust(1));
        TextView minus = pill("−", v -> adjust(-1));
        plus.setOnLongClickListener(v -> {
            adjust(5);
            return true;
        });
        minus.setOnLongClickListener(v -> {
            adjust(-5);
            return true;
        });
        buttons.addView(plus, new LinearLayout.LayoutParams(dp(36), dp(36)));
        buttons.addView(new View(this), new LinearLayout.LayoutParams(dp(36), 1));
        buttons.addView(minus, new LinearLayout.LayoutParams(dp(36), dp(36)));
        root.addView(buttons);

        bubble = new BubbleView(this);
        root.addView(bubble, new LinearLayout.LayoutParams(dp(92), dp(92)));

        label = pill("", v -> toggleTools());
        label.setTextSize(13);
        label.setPadding(dp(12), dp(2), dp(12), dp(2));
        label.setMinHeight(dp(28));
        root.addView(label, new LinearLayout.LayoutParams(-2, dp(28)));

        tools = new LinearLayout(this);
        tools.addView(pill("↺", v -> reset()), new LinearLayout.LayoutParams(dp(36), dp(36)));
        tools.addView(pill("⏭", v -> skip()), new LinearLayout.LayoutParams(dp(36), dp(36)));
        tools.addView(pill("✕", v -> close()), new LinearLayout.LayoutParams(dp(36), dp(36)));
        tools.setVisibility(View.GONE);
        root.addView(tools);

        params = new WindowManager.LayoutParams(-2, -2,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = Store.prefs(this).getInt("x",
                getResources().getDisplayMetrics().widthPixels - dp(130));
        params.y = Store.prefs(this).getInt("y", dp(220));
        bubble.setOnTouchListener(new Drag());
        windows.addView(root, params);
    }

    private void toggleTools() {
        tools.setVisibility(tools.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
    }

    /** Tap: pause or go. Hold: more buttons. Move: drag. */
    private class Drag implements View.OnTouchListener {
        private float downX;
        private float downY;
        private int startX;
        private int startY;
        private boolean moved;
        private boolean held;
        private final Runnable hold = () -> {
            held = true;
            toggleTools();
        };

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX();
                    downY = e.getRawY();
                    startX = params.x;
                    startY = params.y;
                    moved = false;
                    held = false;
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
                        params.x = startX + (int) dx;
                        params.y = startY + (int) dy;
                        windows.updateViewLayout(root, params);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    handler.removeCallbacks(hold);
                    if (moved) Store.prefs(FloatService.this).edit().putInt("x", params.x).putInt("y", params.y).apply();
                    else if (!held) toggle();
                    return true;
                case MotionEvent.ACTION_CANCEL:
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
            builder.setWhen(endAt).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true);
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
        if (root != null) windows.removeView(root);
        root = null;
        bubble = null;
        if (wakeLock.isHeld()) wakeLock.release();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
