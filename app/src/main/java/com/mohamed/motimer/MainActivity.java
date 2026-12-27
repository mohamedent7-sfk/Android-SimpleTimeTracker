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
        root.setBackgroundColor(0xFF0B0E26);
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
        handler.post(refresh);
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
        list.addView(text("MoTimer", 30, 0xFFFFFFFF));

        long[] today = Store.totals(this, Store.day(System.currentTimeMillis()));
        TextView summary = text("Today:  " + today[1] + " rounds  •  " + today[0] + " min", 18, 0xFFFFFFFF);
        summary.setPadding(dp(18), dp(18), dp(18), dp(18));
        summary.setBackground(back(0xFF2A2463, 20));
        addSpaced(summary);

        if (!Settings.canDrawOverlays(this)) {
            TextView allow = text("Tap here to allow “Display over other apps”", 16, 0xFFFFFFFF);
            allow.setPadding(dp(18), dp(18), dp(18), dp(18));
            allow.setBackground(back(0xFFB4536B, 20));
            allow.setOnClickListener(v -> askOverlay());
            addSpaced(allow);
        }

        JSONArray presets = Store.presets(this);
        for (int i = 0; i < presets.length(); i++) addSpaced(card(presets.optJSONObject(i)));
        addSpaced(text("Tap a timer to float it. Hold it to edit or delete.\n"
                + "On the floating circle: tap = pause, hold = show + − reset skip close, hold + or − = 5 min.", 12, 0x99FFFFFF));

        addStyle();

        addSpaced(text("Last 7 days", 18, 0xFFFFFFFF));
        long[] minutes = new long[7];
        long[] rounds = new long[7];
        String[] names = new String[7];
        long max = 1;
        for (int i = 0; i < 7; i++) {
            Calendar c = Calendar.getInstance();
            c.add(Calendar.DAY_OF_MONTH, -i);
            long[] t = Store.totals(this, Store.day(c.getTimeInMillis()));
            minutes[i] = t[0];
            rounds[i] = t[1];
            names[i] = new SimpleDateFormat("EEE", Locale.US).format(c.getTime());
            max = Math.max(max, t[0]);
        }
        for (int i = 0; i < 7; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(text(names[i], 13, 0xB3FFFFFF), new LinearLayout.LayoutParams(dp(44), -2));
            LinearLayout track = new LinearLayout(this);
            track.setWeightSum(max);
            View bar = new View(this);
            bar.setBackground(back(0xFF0A84FF, 6));
            track.addView(bar, new LinearLayout.LayoutParams(0, dp(12), minutes[i]));
            row.addView(track, new LinearLayout.LayoutParams(0, -2, 1));
            TextView value = text(minutes[i] + " min · " + rounds[i], 12, 0xB3FFFFFF);
            value.setGravity(Gravity.END);
            row.addView(value, new LinearLayout.LayoutParams(dp(90), -2));
            addSpaced(row);
        }
    }

    private void addStyle() {
        addSpaced(text("Colour", 18, 0xFFFFFFFF));
        LinearLayout colors = new LinearLayout(this);
        for (int i = 0; i < Style.NAMES.length; i++) {
            int index = i;
            BubbleView dot = new BubbleView(this);
            dot.theme = i;
            dot.set(Style.theme(this) == i ? "✓" : "", 1f, BubbleView.WORKING);
            dot.setContentDescription(Style.NAMES[i]);
            dot.setOnClickListener(v -> choose("theme", index));
            colors.addView(dot, new LinearLayout.LayoutParams(0, dp(52), 1));
        }
        addSpaced(colors);
        addSpaced(text("Size", 18, 0xFFFFFFFF));
        LinearLayout sizes = new LinearLayout(this);
        for (int i = 0; i < Style.SIZES.length; i++) {
            int index = i;
            TextView chip = text(Style.SIZE_NAMES[i], 14, 0xFFFFFFFF);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(0, dp(12), 0, dp(12));
            chip.setBackground(back(Style.size(this) == i ? Style.COLORS[Style.theme(this)][3] : 0xFF1A1E45, 20));
            chip.setOnClickListener(v -> choose("size", index));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            p.setMargins(dp(4), 0, dp(4), 0);
            sizes.addView(chip, p);
        }
        addSpaced(sizes);
    }

    private void choose(String key, int value) {
        Store.prefs(this).edit().putInt(key, value).apply();
        if (FloatService.shown) {
            startForegroundService(new Intent(this, FloatService.class).setAction(FloatService.STYLE));
        }
        show();
    }

    private View card(JSONObject preset) {
        LinearLayout card = new LinearLayout(this);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        card.setBackground(Style.round(Style.COLORS[Style.theme(this)], dp(22)));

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
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        new AlertDialog.Builder(this)
                .setTitle(old == null ? "New timer" : "Edit timer")
                .setView(scroll)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    if (old != null) stopTimer();
                    long id = v.optLong("id");
                    Store.put(this, id, Store.preset(id, name.getText().toString().trim(),
                            number(minutes, 1, 600, 45), number(rounds, 1, 99, 4),
                            number(rest, 0, 120, 0), auto.isChecked()));
                    show();
                })
                .show();
    }
}
