package com.mohamed.motimer;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

public class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout list;
    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            show();
            handler.postDelayed(this, 3000);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xFF0B0E26);
        getWindow().setNavigationBarColor(0xFF0B0E26);
        FrameLayout root = new FrameLayout(this);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF0B0E26, 0xFF241D55}));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), dp(16), dp(16), dp(100));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        root.addView(scroll);

        TextView add = text("+", 32, 0xFFFFFFFF);
        add.setGravity(Gravity.CENTER);
        add.setBackground(back(0xFFFF6F9F, 32));
        add.setElevation(dp(6));
        add.setOnClickListener(v -> edit(null));
        FrameLayout.LayoutParams corner = new FrameLayout.LayoutParams(dp(64), dp(64), Gravity.BOTTOM | Gravity.END);
        corner.setMargins(0, 0, dp(20), dp(24));
        root.addView(add, corner);
        setContentView(root);

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        show();
        enter();
        handler.postDelayed(refresh, 3000);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refresh);
        super.onPause();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable back(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private void addSpaced(View view) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(12);
        list.addView(view, p);
    }

    private void show() {
        list.removeAllViews();
        list.addView(header());

        addSpaced(hero());

        if (!Settings.canDrawOverlays(this)) {
            TextView allow = text("Tap here to allow “Display over other apps”", 16, 0xFFFFFFFF);
            allow.setPadding(dp(18), dp(18), dp(18), dp(18));
            allow.setBackground(back(0xFFB4536B, 20));
            allow.setOnClickListener(v -> askOverlay());
            addSpaced(allow);
        }

        addSpaced(quickRow());
        JSONArray presets = Store.presets(this);
        for (int i = 0; i < presets.length(); i++) addSpaced(card(presets.optJSONObject(i)));
        addSpaced(text("Tap a timer to float it. Hold it to edit or delete.\n"
                + "On the floating circle: tap = pause, hold = buttons.", 12, 0x99FFFFFF));
        addWeek();


    }

    private View header() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(text("MoTimer", 30, 0xFFFFFFFF));
        words.addView(text(hour >= 4 && hour < 12 ? "Good morning ☀️" : hour >= 12 && hour < 17
                ? "Good afternoon 🌤" : "Good evening 🌙", 13, 0xB3FFFFFF));
        row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        TextView studio = text("🎨 Style", 15, 0xFFFFFFFF);
        studio.setPadding(dp(18), dp(10), dp(18), dp(10));
        studio.setBackground(back(0x26FFFFFF, 22));
        studio.setOnClickListener(v -> startActivity(new Intent(this, StudioActivity.class)));
        row.addView(studio);
        return row;
    }

    /** Cards slide in and the goal ring fills, once each time the app is opened. */
    private void enter() {
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            child.setAlpha(0f);
            child.setTranslationY(dp(30));
            child.animate().alpha(1f).translationY(0).setStartDelay(Math.min(i, 8) * 45L).setDuration(280).start();
        }
    }

    private String amount(long minutes) {
        return minutes < 60 ? minutes + "m" : minutes / 60 + "h " + minutes % 60 + "m";
    }

    /** Days in a row with at least one minute recorded; today does not break it until it is over. */
    private int streak() {
        int days = 0;
        for (int back = 0; back < 3650; back++) {
            Calendar c = Calendar.getInstance();
            c.add(Calendar.DAY_OF_MONTH, -back);
            if (Store.totals(this, Store.day(c.getTimeInMillis()))[0] > 0) days++;
            else if (back > 0) break;
        }
        return days;
    }

    private View hero() {
        long[] today = Store.totals(this, Store.day(System.currentTimeMillis()));
        int goal = Store.prefs(this).getInt("goal", 180);
        LinearLayout card = new LinearLayout(this);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        card.setBackground(Style.round(Style.COLORS[Style.theme(this)], dp(28)));
        BubbleView ring = new BubbleView(this);
        long percent = today[0] * 100 / goal;
        ring.look = 0;
        ring.set(percent + "%", Math.min(1f, today[0] / (float) goal),
                percent >= 100 ? BubbleView.BREAK : BubbleView.WORKING);
        card.addView(ring, new LinearLayout.LayoutParams(dp(120), dp(120)));
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(dp(14), 0, 0, 0);
        words.addView(text(amount(today[0]), 30, 0xFFFFFFFF));
        words.addView(text("of " + amount(goal) + " goal today", 13, 0xCCFFFFFF));
        words.addView(text("✅ " + today[1] + " rounds    🔥 " + streak() + " day streak", 14, 0xFFFFFFFF));
        words.addView(text(percent >= 100 ? "Goal reached! 🎉" : "Tap to change the goal", 12, 0x99FFFFFF));
        card.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        card.setOnClickListener(v -> editGoal());
        return card;
    }

    private void editGoal() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(24), dp(12), dp(24), 0);
        EditText input = field(form, "Minutes per day", "" + Store.prefs(this).getInt("goal", 180), true);
        new AlertDialog.Builder(this)
                .setTitle("Daily goal")
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    Store.prefs(this).edit().putInt("goal", number(input, 5, 1440, 180)).apply();
                    show();
                })
                .show();
    }

    private View quickRow() {
        LinearLayout row = new LinearLayout(this);
        long[] ids = {-5, -15, -25, -45, Store.STOPWATCH};
        for (long id : ids) {
            TextView chip = text(id == Store.STOPWATCH ? "⏱" : -id + "m", 15, 0xFFFFFFFF);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(0, dp(14), 0, dp(14));
            chip.setBackground(back(0xFF1A1E45, 22));
            chip.setOnClickListener(v -> start(id));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            p.setMargins(dp(3), 0, dp(3), 0);
            row.addView(chip, p);
        }
        return row;
    }

    /** Friday to Thursday, with the average of the finished days that have work. */
    private void addWeek() {
        Calendar day = Calendar.getInstance();
        int today = (day.get(Calendar.DAY_OF_WEEK) - Calendar.FRIDAY + 7) % 7;
        day.add(Calendar.DAY_OF_MONTH, -today);
        long[] minutes = new long[7];
        long max = 1;
        long week = 0;
        long finished = 0;
        int count = 0;
        for (int i = 0; i < 7; i++) {
            minutes[i] = Store.totals(this, Store.day(day.getTimeInMillis()))[0];
            day.add(Calendar.DAY_OF_MONTH, 1);
            max = Math.max(max, minutes[i]);
            week += minutes[i];
            if (i < today && minutes[i] > 0) {
                finished += minutes[i];
                count++;
            }
        }
        addSpaced(text("This week", 18, 0xFFFFFFFF));
        addSpaced(text("Total " + amount(week) + "   •   Average "
                + (count > 0 ? amount(finished / count) : "—"), 13, 0xB3FFFFFF));
        LinearLayout chart = new LinearLayout(this);
        chart.setGravity(Gravity.BOTTOM);
        chart.setPadding(dp(8), dp(12), dp(8), dp(8));
        chart.setBackground(back(0xFF141738, 22));
        String[] names = {"Fri", "Sat", "Sun", "Mon", "Tue", "Wed", "Thu"};
        for (int i = 0; i < 7; i++) {
            LinearLayout column = new LinearLayout(this);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setGravity(Gravity.CENTER_HORIZONTAL);
            column.addView(text(minutes[i] > 0 ? amount(minutes[i]) : "", 9, 0xCCFFFFFF));
            View bar = new View(this);
            bar.setBackground(back(minutes[i] > 0 ? Style.COLORS[Style.theme(this)][3] : 0x22FFFFFF, 7));
            column.addView(bar, new LinearLayout.LayoutParams(dp(18), dp(6) + (int) (dp(90) * minutes[i] / max)));
            column.addView(text(names[i], 11, i == today ? 0xFFFFFFFF : 0x80FFFFFF));
            chart.addView(column, new LinearLayout.LayoutParams(0, -2, 1));
        }
        addSpaced(chart);
    }

    private View card(JSONObject preset) {
        LinearLayout card = new LinearLayout(this);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        int theme = preset.optInt("theme", Style.theme(this));
        card.setBackground(Style.round(Style.COLORS[theme], dp(22)));

        JSONObject state = preset.optJSONObject("state");
        long total = preset.optInt("minutes") * 60000L;
        long left = total;
        int round = 1;
        if (state != null) {
            total = state.optLong("total", total);
            left = state.optLong("remaining", total);
            round = state.optInt("round", 1);
        }
        BubbleView bubble = new BubbleView(this);
        bubble.theme = theme;
        bubble.look = 0;
        bubble.set(Store.time(left), total > 0 ? (float) left / total : 0, BubbleView.WORKING);
        card.addView(bubble, new LinearLayout.LayoutParams(dp(76), dp(76)));

        int rest = preset.optInt("rest");
        String details = preset.optInt("minutes") + " min × " + preset.optInt("rounds")
                + (rest > 0 ? "  •  break " + rest : "")
                + "\nRound " + round + "/" + preset.optInt("rounds");
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(dp(14), 0, 0, 0);
        words.addView(text(preset.optString("name"), 20, 0xFFFFFFFF));
        words.addView(text(details, 13, 0xB3FFFFFF));
        card.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(text("▶", 24, 0xFFFF6F9F));

        card.setOnClickListener(v -> start(preset.optLong("id")));
        card.setOnLongClickListener(v -> {
            new AlertDialog.Builder(this)
                    .setTitle(preset.optString("name"))
                    .setItems(new String[]{"Edit", "Start again from round 1", "Delete"}, (d, which) -> {
                        if (which == 0) {
                            edit(preset);
                            return;
                        }
                        stopTimer();
                        if (which == 1) {
                            preset.remove("state");
                            Store.put(this, preset.optLong("id"), preset);
                        } else {
                            Store.put(this, preset.optLong("id"), null);
                        }
                        show();
                    })
                    .show();
            return true;
        });
        return card;
    }

    private void askOverlay() {
        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())));
    }

    private void start(long id) {
        if (!Settings.canDrawOverlays(this)) {
            askOverlay();
            return;
        }
        startForegroundService(new Intent(this, FloatService.class)
                .setAction(FloatService.START).putExtra("id", id));
        moveTaskToBack(true);
    }

    private void stopTimer() {
        stopService(new Intent(this, FloatService.class));
        Store.prefs(this).edit().remove("active").apply();
    }

    private EditText field(LinearLayout form, String title, String value, boolean number) {
        form.addView(text(title, 13, 0xB3FFFFFF));
        EditText input = new EditText(this);
        input.setText(value);
        input.setSingleLine();
        if (number) input.setInputType(InputType.TYPE_CLASS_NUMBER);
        form.addView(input);
        return input;
    }

    private static int number(EditText input, int min, int max, int fallback) {
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(input.getText().toString().trim())));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private void edit(JSONObject old) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(24), dp(12), dp(24), 0);
        JSONObject v = old != null ? old : Store.preset(System.currentTimeMillis(), "Timer", 45, 4, 5, true);
        EditText name = field(form, "Name", v.optString("name"), false);
        EditText minutes = field(form, "Minutes", "" + v.optInt("minutes"), true);
        EditText rounds = field(form, "Rounds (4 shows 1/4)", "" + v.optInt("rounds"), true);
        EditText rest = field(form, "Break minutes (0 = no break)", "" + v.optInt("rest"), true);
        CheckBox auto = new CheckBox(this);
        auto.setText("Start the next one automatically");
        auto.setChecked(v.optBoolean("auto", true));
        form.addView(auto);
        form.addView(text("Colour of this timer", 13, 0xB3FFFFFF));
        int[] colour = {v.optInt("theme", Style.theme(this))};
        LinearLayout dots = new LinearLayout(this);
        dots.setOrientation(LinearLayout.VERTICAL);
        LinearLayout dotRow = null;
        BubbleView[] views = new BubbleView[Style.NAMES.length];
        for (int i = 0; i < views.length; i++) {
            int index = i;
            views[i] = new BubbleView(this);
            views[i].theme = i;
            views[i].look = 0;
            views[i].set(colour[0] == i ? "✓" : "", 1f, BubbleView.WORKING);
            views[i].setOnClickListener(x -> {
                colour[0] = index;
                for (int j = 0; j < views.length; j++) {
                    views[j].set(j == index ? "✓" : "", 1f, BubbleView.WORKING);
                }
            });
            if (i % 6 == 0) {
                dotRow = new LinearLayout(this);
                dots.addView(dotRow);
            }
            dotRow.addView(views[i], new LinearLayout.LayoutParams(0, dp(44), 1));
        }
        form.addView(dots);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        new AlertDialog.Builder(this)
                .setTitle(old == null ? "New timer" : "Edit timer")
                .setView(scroll)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    if (old != null) stopTimer();
                    long id = v.optLong("id");
                    JSONObject saved = Store.preset(id, name.getText().toString().trim(),
                            number(minutes, 1, 600, 45), number(rounds, 1, 99, 4),
                            number(rest, 0, 120, 0), auto.isChecked());
                    try {
                        saved.put("theme", colour[0]);
                    } catch (JSONException ignored) {
                    }
                    Store.put(this, id, saved);
                    show();
                })
                .show();
    }
}
