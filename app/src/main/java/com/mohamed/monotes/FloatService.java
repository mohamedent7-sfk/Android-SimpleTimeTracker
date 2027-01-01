package com.mohamed.monotes;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** The bubble over other apps, and the small window it opens. */
public class FloatService extends Service {
    private static final int[] WIDTHS = {260, 310, 350};
    private static final int[] HEIGHTS = {320, 420, 540};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager windows;
    private SharedPreferences prefs;
    private TextView bubble;
    private WindowManager.LayoutParams at, panelAt;
    private LinearLayout panel;
    private Store.Note editing;
    private final Runnable dim = () -> {
        if (bubble != null) bubble.animate().alpha(0.5f).setDuration(400);
    };

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        windows = (WindowManager) getSystemService(WINDOW_SERVICE);
        prefs = getSharedPreferences("float", 0);
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("bubble", "Floating bubble", NotificationManager.IMPORTANCE_LOW));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, FloatService.class).setAction("stop"),
                PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open = PendingIntent.getActivity(this, 2, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "bubble").setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("MoNotes is floating").setContentText("Tap to open your notes")
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "Close bubble", stop).build()).build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);
        if ((intent != null && "stop".equals(intent.getAction())) || !Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (bubble == null) showBubble();
        return START_STICKY;
    }

    private WindowManager.LayoutParams window(int w, int h, int flags) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        return p;
    }

    private void showBubble() {
        bubble = Ui.text(this, "📝", 25, Ui.TEXT, false);
        bubble.setGravity(Gravity.CENTER);
        bubble.setBackground(Ui.box(this, 0xEE1B1440, 30, 0xFF00E5FF));
        at = window(dp(58), dp(58), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        at.x = prefs.getInt("x", 0);
        at.y = prefs.getInt("y", dp(180));
        int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        float[] down = new float[4];
        boolean[] moved = new boolean[2];
        Runnable hold = () -> {
            moved[1] = true;
            quick();
        };
        bubble.setOnTouchListener((v, e) -> {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    handler.removeCallbacks(dim);
                    bubble.animate().cancel();
                    bubble.setAlpha(1);
                    down[0] = e.getRawX();
                    down[1] = e.getRawY();
                    down[2] = at.x;
                    down[3] = at.y;
                    moved[0] = moved[1] = false;
                    handler.postDelayed(hold, 450);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - down[0], dy = e.getRawY() - down[1];
                    if (Math.abs(dx) > slop || Math.abs(dy) > slop) {
                        moved[0] = true;
                        handler.removeCallbacks(hold);
                    }
                    if (moved[0]) {
                        at.x = (int) (down[2] + dx);
                        at.y = (int) (down[3] + dy);
                        windows.updateViewLayout(bubble, at);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    handler.removeCallbacks(hold);
                    if (moved[0]) {
                        int wide = getResources().getDisplayMetrics().widthPixels;
                        at.x = at.x + dp(29) < wide / 2 ? 0 : wide - dp(58);
                        windows.updateViewLayout(bubble, at);
                        prefs.edit().putInt("x", at.x).putInt("y", at.y).apply();
                    } else if (!moved[1] && e.getAction() == MotionEvent.ACTION_UP) {
                        openList("");
                    }
                    handler.postDelayed(dim, 3000);
                    return true;
                default:
                    return false;
            }
        });
        windows.addView(bubble, at);
        handler.postDelayed(dim, 3000);
    }

    /** Long press on the bubble: straight into a new note. */
    private void quick() {
        bubble.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        edit(Store.create());
    }

    private void closePanel() {
        editing = null;
        if (panel != null) {
            windows.removeView(panel);
            panel = null;
        }
        if (bubble != null) {
            bubble.setVisibility(View.VISIBLE);
            handler.postDelayed(dim, 3000);
        }
    }

    /** A fresh window with its top bar; drag the bar to move it. */
    private LinearLayout newPanel(String name, int color) {
        closePanel();
        bubble.setVisibility(View.GONE);
        int size = prefs.getInt("size", 1);
        panel = new LinearLayout(this) {
            @Override
            public boolean dispatchKeyEvent(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.KEYCODE_BACK && e.getAction() == KeyEvent.ACTION_UP) {
                    closePanel();
                    return true;
                }
                return super.dispatchKeyEvent(e);
            }
        };
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Ui.box(this, 0xFF0B0F1F, 22, color));
        panel.setPadding(dp(11), dp(8), dp(11), dp(11));
        panel.setAlpha(prefs.getBoolean("glass", false) ? 0.82f : 1f);
        int wide = getResources().getDisplayMetrics().widthPixels;
        int w = Math.min(dp(WIDTHS[size]), wide - dp(10));
        panelAt = window(w, dp(HEIGHTS[size]), WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
        panelAt.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        panelAt.x = Math.max(0, Math.min(prefs.getInt("px", (wide - w) / 2), wide - w));
        panelAt.y = prefs.getInt("py", dp(90));

        LinearLayout bar = Ui.row(this);
        TextView head = Ui.text(this, "⠿ " + name, 16, color, true);
        head.setSingleLine();
        head.setPadding(0, dp(6), 0, dp(6));
        bar.addView(head, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(Ui.chip(this, "⤢", color, false, v -> {
            prefs.edit().putInt("size", (size + 1) % 3).apply();
            reopen();
        }));
        bar.addView(Ui.chip(this, "◐", color, false, v -> {
            prefs.edit().putBoolean("glass", !prefs.getBoolean("glass", false)).apply();
            panel.setAlpha(prefs.getBoolean("glass", false) ? 0.82f : 1f);
        }));
        bar.addView(Ui.chip(this, "—", color, false, v -> closePanel()));
        float[] down = new float[4];
        head.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                down[0] = e.getRawX();
                down[1] = e.getRawY();
                down[2] = panelAt.x;
                down[3] = panelAt.y;
            } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                panelAt.x = (int) (down[2] + e.getRawX() - down[0]);
                panelAt.y = (int) (down[3] + e.getRawY() - down[1]);
                windows.updateViewLayout(panel, panelAt);
            } else if (e.getAction() == MotionEvent.ACTION_UP) {
                prefs.edit().putInt("px", panelAt.x).putInt("py", panelAt.y).apply();
            }
            return true;
        });
        panel.addView(bar);
        return panel;
    }

    private void reopen() {
        if (editing != null) edit(editing);
        else openList("");
    }

    private void openList(String words) {
        LinearLayout p = newPanel("MoNotes", 0xFF00E5FF);
        EditText search = Ui.field(this, "🔍 Search", 15);
        search.setSingleLine();
        search.setBackground(Ui.box(this, Ui.CARD, 18, 0));
        search.setPadding(dp(13), dp(7), dp(13), dp(7));
        search.setText(words);
        p.addView(search);
        LinearLayout actions = Ui.row(this);
        actions.setPadding(0, dp(8), 0, dp(6));
        actions.addView(Ui.chip(this, "＋ New", 0xFF69F0AE, true, v -> edit(Store.create())));
        actions.addView(Ui.chip(this, "☑ List", 0xFFFFD740, false, v -> {
            Store.Note n = Store.create();
            n.body = Ui.OFF;
            edit(n);
        }));
        actions.addView(Ui.chip(this, "📋 Paste", 0xFFFF80AB, false, v -> pasteNew()));
        p.addView(actions);
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = Ui.column(this);
        scroll.addView(list);
        p.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        fill(list, words);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
                fill(list, s.toString());
            }

            public void afterTextChanged(Editable s) {
            }
        });
        windows.addView(p, panelAt);
    }

    private void fill(LinearLayout list, String words) {
        list.removeAllViews();
        for (Store.Note n : Store.find(this, words, null, false)) {
            LinearLayout row = Ui.row(this);
            row.setBackground(Ui.neon(this, n.color));
            row.setPadding(dp(11), dp(8), dp(8), dp(8));
            TextView t = Ui.text(this, (n.pinned ? "📌 " : "") + n.heading(), 15, Ui.TEXT, true);
            t.setMaxLines(2);
            row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(Ui.chip(this, "⧉", n.color, false, v -> Ui.copy(this, n.shareText())));
            row.setOnClickListener(v -> edit(n));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(0, 0, 0, dp(6));
            list.addView(row, lp);
        }
        if (list.getChildCount() == 0) {
            TextView none = Ui.text(this, "No notes here yet", 14, Ui.DIM, false);
            none.setGravity(Gravity.CENTER);
            none.setPadding(0, dp(30), 0, 0);
            list.addView(none);
        }
    }

    /** Android only lets a window with the keyboard focus read the clipboard. */
    private void pasteNew() {
        if (panel == null) return;
        ClipData clip = getSystemService(ClipboardManager.class).getPrimaryClip();
        CharSequence s = clip == null || clip.getItemCount() == 0 ? null : clip.getItemAt(0).coerceToText(this);
        if (s == null || s.length() == 0) {
            Ui.toast(this, "Nothing copied yet");
            return;
        }
        Store.Note n = Store.create();
        n.body = s.toString();
        Store.save(this, n);
        edit(n);
    }

    private void edit(Store.Note given) {
        Store.Note stored = Store.get(this, given.id);
        Store.Note n = stored == null ? given : stored;
        LinearLayout p = newPanel(n.empty() ? "New note" : n.heading(), n.color);
        editing = n;
        EditText title = Ui.field(this, "Title", 18);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setSingleLine();
        title.setText(n.title);
        EditText body = Ui.field(this, "Write here…", 16);
        body.setGravity(Gravity.TOP);
        body.setText(n.body);
        Ui.checklist(body);
        TextWatcher save = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void afterTextChanged(Editable s) {
                n.title = title.getText().toString();
                n.body = body.getText().toString();
                n.edited = System.currentTimeMillis();
                if (n.empty()) Store.remove(FloatService.this, n.id);
                else Store.save(FloatService.this, n);
            }
        };
        title.addTextChangedListener(save);
        body.addTextChangedListener(save);
        p.addView(title);
        p.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout tools = Ui.row(this);
        tools.addView(Ui.chip(this, "‹ All", n.color, true, v -> openList("")));
        tools.addView(Ui.chip(this, "☑", n.color, false, v -> Ui.toggleList(body)));
        tools.addView(Ui.chip(this, "📌", n.color, false, v -> {
            n.pinned = !n.pinned;
            if (!n.empty()) Store.save(this, n);
            Ui.toast(this, n.pinned ? "Pinned" : "Unpinned");
        }));
        tools.addView(Ui.chip(this, "⧉ Copy", n.color, false, v -> Ui.copy(this, n.shareText())));
        tools.addView(Ui.chip(this, "📋", n.color, false, v -> {
            ClipData clip = getSystemService(ClipboardManager.class).getPrimaryClip();
            if (clip != null && clip.getItemCount() > 0) {
                body.getText().insert(Math.max(0, body.getSelectionStart()), clip.getItemAt(0).coerceToText(this));
            }
        }));
        tools.addView(Ui.chip(this, "⤴ Full", n.color, false, v -> {
            if (n.empty()) {
                Ui.toast(this, "Write something first");
                return;
            }
            startActivity(new Intent(this, EditorActivity.class).putExtra("id", n.id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            closePanel();
        }));
        tools.addView(Ui.chip(this, "🗑", 0xFFFF6E6E, false, v -> {
            if (!n.empty()) {
                n.deleted = System.currentTimeMillis();
                Store.save(this, n);
                Reminder.set(this, n);
                Ui.toast(this, "Moved to bin");
            }
            openList("");
        }));
        HorizontalScrollView strip = new HorizontalScrollView(this);
        strip.setHorizontalScrollBarEnabled(false);
        strip.addView(tools);
        p.addView(strip);
        windows.addView(p, panelAt);
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (panel != null) windows.removeView(panel);
        if (bubble != null) windows.removeView(bubble);
        panel = null;
        bubble = null;
        super.onDestroy();
    }
}
