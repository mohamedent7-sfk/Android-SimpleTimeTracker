package com.mohamed.motimer;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/** Choose how the floating timer looks and sounds, with a live preview. */
public class StudioActivity extends Activity {
    private LinearLayout column;
    private boolean animate = true;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xFF0B0E26);
        getWindow().setNavigationBarColor(0xFF0B0E26);
        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(16), dp(16), dp(16), dp(32));
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF0B0E26);
        scroll.addView(column);
        setContentView(scroll);
        show();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private TextView text(String value, int size) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(0xFFFFFFFF);
        return view;
    }

    private void show() {
        column.removeAllViews();
        column.addView(text("Style Studio", 28));

        BubbleView preview = new BubbleView(this);
        preview.set("45:00", 0.7f, BubbleView.WORKING);
        if (Style.shows(this, "round")) preview.top = "1/4";
        if (Style.shows(this, "percent")) preview.percent = "30%";
        if (Style.shows(this, "end")) {
            preview.ends = "End at " + Style.clock(this, System.currentTimeMillis() + 45 * 60000);
        }
        preview.breathing = true;
        int size = dp(Style.size(this));
        LinearLayout stage = new LinearLayout(this);
        stage.setGravity(Gravity.CENTER);
        stage.addView(preview, new LinearLayout.LayoutParams(size, size));
        column.addView(stage, new LinearLayout.LayoutParams(-1, size + dp(24)));
        preview.setOnClickListener(v -> preview.celebrate());
        if (animate) {
            preview.setScaleX(0.6f);
            preview.setScaleY(0.6f);
            preview.animate().scaleX(1).scaleY(1).setDuration(350).setInterpolator(new OvershootInterpolator()).start();
        }

        column.addView(text("Colour", 16));
        LinearLayout colours = null;
        for (int i = 0; i < Style.NAMES.length; i++) {
            if (i % 6 == 0) {
                colours = new LinearLayout(this);
                column.addView(colours);
            }
            BubbleView dot = new BubbleView(this);
            dot.theme = i;
            dot.look = 0;
            dot.set(Style.theme(this) == i ? "✓" : "", 1f, BubbleView.WORKING);
            dot.setContentDescription(Style.NAMES[i]);
            int index = i;
            dot.setOnClickListener(v -> choose("theme", index));
            colours.addView(dot, new LinearLayout.LayoutParams(0, dp(52), 1));
        }

        column.addView(text("Shape", 16));
        LinearLayout shapes = null;
        for (int i = 0; i < Style.SHAPE_NAMES.length; i++) {
            if (i % 4 == 0) {
                shapes = new LinearLayout(this);
                column.addView(shapes);
            }
            BubbleView dot = new BubbleView(this);
            dot.shape = i;
            dot.look = 0;
            dot.set(Style.shape(this) == i ? "✓" : "", 1f, BubbleView.WORKING);
            dot.setContentDescription(Style.SHAPE_NAMES[i]);
            int index = i;
            dot.setOnClickListener(v -> choose("shape", index));
            shapes.addView(dot, new LinearLayout.LayoutParams(0, dp(64), 1));
        }

        chips("Look", "look", Style.LOOK_NAMES, Style.look(this), false);
        switches();
        chips("Font", "font", Style.FONT_NAMES, Style.fontIndex(this), true);
        sizes(preview, stage);
        chips("When resting", "fade", Style.FADE_NAMES, Style.fade(this), false);
        chips("Sound", "sound", Style.SOUND_NAMES, Style.sound(this), false);
        animate = false;
    }

    /** A slider for any size, with a few shortcuts. */
    private void sizes(BubbleView preview, LinearLayout stage) {
        int now = Style.size(this);
        TextView heading = text("Size  " + now, 16);
        heading.setPadding(0, dp(14), 0, dp(6));
        column.addView(heading);
        SeekBar bar = new SeekBar(this);
        bar.setMax(Style.LARGEST - Style.SMALLEST);
        bar.setProgress(now - Style.SMALLEST);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean user) {
                if (!user) return;
                int value = Style.SMALLEST + progress;
                heading.setText("Size  " + value);
                preview.getLayoutParams().width = dp(value);
                preview.getLayoutParams().height = dp(value);
                stage.getLayoutParams().height = dp(value + 24);
                preview.requestLayout();
                stage.requestLayout();
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                resize(Style.SMALLEST + s.getProgress());
            }
        });
        column.addView(bar);
        LinearLayout row = new LinearLayout(this);
        for (int i = 0; i < Style.SIZES.length; i++) {
            TextView chip = text(Style.SIZE_NAMES[i], 14);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(0, dp(10), 0, dp(10));
            GradientDrawable back = new GradientDrawable();
            back.setCornerRadius(dp(20));
            back.setColor(now == Style.SIZES[i] ? Style.COLORS[Style.theme(this)][3] : 0xFF1A1E45);
            chip.setBackground(back);
            int value = Style.SIZES[i];
            chip.setOnClickListener(v -> resize(value));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            p.setMarginEnd(dp(8));
            row.addView(chip, p);
        }
        column.addView(row);
    }

    private void resize(int value) {
        Store.prefs(this).edit().putInt("sizedp", value).apply();
        restyle();
        animate = false;
        show();
    }

    /** Which small labels the timer carries. */
    private void switches() {
        TextView heading = text("Show on timer", 16);
        heading.setPadding(0, dp(14), 0, dp(6));
        column.addView(heading);
        LinearLayout row = new LinearLayout(this);
        String[] keys = {"round", "percent", "end"};
        String[] names = {"Round 1/4", "Percent", "End time"};
        for (int i = 0; i < keys.length; i++) {
            boolean on = Style.shows(this, keys[i]);
            TextView chip = text((on ? "✓ " : "") + names[i], 14);
            chip.setPadding(dp(14), dp(10), dp(14), dp(10));
            GradientDrawable back = new GradientDrawable();
            back.setCornerRadius(dp(20));
            back.setColor(on ? Style.COLORS[Style.theme(this)][0] : 0xFF1A1E45);
            back.setStroke(dp(1), on ? Style.COLORS[Style.theme(this)][3] : 0xFF1A1E45);
            chip.setBackground(back);
            String key = "show_" + keys[i];
            chip.setOnClickListener(v -> {
                Store.prefs(this).edit().putBoolean(key, !on).apply();
                restyle();
                show();
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.setMarginEnd(dp(8));
            row.addView(chip, p);
        }
        column.addView(row);
    }

    private void restyle() {
        if (FloatService.shown) {
            startForegroundService(new Intent(this, FloatService.class).setAction(FloatService.STYLE));
        }
    }

    private void chips(String title, String key, String[] names, int chosen, boolean fonts) {
        TextView heading = text(title, 16);
        heading.setPadding(0, dp(14), 0, dp(6));
        column.addView(heading);
        LinearLayout row = new LinearLayout(this);
        for (int i = 0; i < names.length; i++) {
            TextView chip = text(names[i], 14);
            if (fonts) chip.setTypeface(Style.font(i));
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(16), dp(10), dp(16), dp(10));
            GradientDrawable back = new GradientDrawable();
            back.setCornerRadius(dp(20));
            back.setColor(chosen == i ? Style.COLORS[Style.theme(this)][3] : 0xFF1A1E45);
            chip.setBackground(back);
            int index = i;
            chip.setOnClickListener(v -> choose(key, index));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.setMarginEnd(dp(8));
            row.addView(chip, p);
        }
        View holder = row;
        HorizontalScrollView side = new HorizontalScrollView(this);
        side.setHorizontalScrollBarEnabled(false);
        side.addView(holder);
        column.addView(side);
    }

    private void choose(String key, int value) {
        Store.prefs(this).edit().putInt(key, value).apply();
        restyle();
        animate = !key.equals("sound") && !key.equals("fade");
        show();
    }
}
