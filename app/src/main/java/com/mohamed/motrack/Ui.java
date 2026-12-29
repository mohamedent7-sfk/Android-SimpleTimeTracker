package com.mohamed.motrack;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Small building blocks shared by the app and the lock screen. */
final class Ui {
    static int dp(Context c, int value) {
        return (int) (value * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable box(Context c, int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radius));
        return d;
    }

    static GradientDrawable night() {
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF0B0E26, 0xFF241D55});
    }

    static TextView text(Context c, String value, int size) {
        TextView v = new TextView(c);
        v.setText(value);
        v.setTextSize(size);
        v.setTextColor(Color.WHITE);
        return v;
    }

    static TextView button(Context c, String value, int color, View.OnClickListener click) {
        TextView v = text(c, value, 15);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(c, 14), dp(c, 13), dp(c, 14), dp(c, 13));
        v.setBackground(box(c, color, 22));
        v.setOnClickListener(click);
        return v;
    }

    static void add(LinearLayout column, View view, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(column.getContext(), top);
        column.addView(view, p);
    }

    interface Pick {
        void picked(Db.Act act);
    }

    /** Two columns of activity tiles with today's time and the goal bar. */
    static GridLayout tiles(Context c, long running, Pick tap, Pick hold) {
        GridLayout grid = new GridLayout(c);
        grid.setColumnCount(2);
        long today = Time.dayStart(0);
        List<Db.Rec> records = Db.get(c).between(today, today + Time.DAY);
        int width = (c.getResources().getDisplayMetrics().widthPixels - dp(c, 32)) / 2 - dp(c, 8);
        for (Db.Act act : Db.get(c).acts(false)) {
            long time = Time.sum(records, act.id, today, today + Time.DAY);
            LinearLayout tile = new LinearLayout(c);
            tile.setGravity(Gravity.CENTER_VERTICAL);
            tile.setPadding(dp(c, 10), dp(c, 10), dp(c, 10), dp(c, 10));
            GradientDrawable back = box(c, running == act.id ? act.color : 0x17FFFFFF, 20);
            back.setStroke(dp(c, running == act.id ? 2 : 1), running == act.id ? Color.WHITE : (act.color & 0xFFFFFF) | 0xAA000000);
            tile.setBackground(back);
            TextView emoji = text(c, act.emoji, 20);
            emoji.setGravity(Gravity.CENTER);
            emoji.setBackground(box(c, (act.color & 0xFFFFFF) | 0x66000000, 20));
            tile.addView(emoji, new LinearLayout.LayoutParams(dp(c, 40), dp(c, 40)));
            LinearLayout words = new LinearLayout(c);
            words.setOrientation(LinearLayout.VERTICAL);
            words.setPadding(dp(c, 8), 0, 0, 0);
            TextView name = text(c, act.name, 14);
            name.setSingleLine();
            words.addView(name);
            String goal = act.goal > 0 ? " / " + Time.amount(act.goal * Time.MINUTE) : "";
            TextView amount = text(c, (running == act.id ? "● " : "") + Time.amount(time) + goal, 12);
            amount.setAlpha(0.75f);
            words.addView(amount);
            if (act.goal > 0) {
                LinearLayout track = new LinearLayout(c);
                track.setWeightSum(1f);
                track.setBackground(box(c, 0x33FFFFFF, 2));
                View fill = new View(c);
                fill.setBackground(box(c, running == act.id ? Color.WHITE : act.color, 2));
                track.addView(fill, new LinearLayout.LayoutParams(0, -1,
                        Math.min(1f, time / (float) (act.goal * Time.MINUTE))));
                words.addView(track, new LinearLayout.LayoutParams(-1, dp(c, 4)));
            }
            tile.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
            GridLayout.LayoutParams p = new GridLayout.LayoutParams();
            p.width = width;
            p.setMargins(dp(c, 4), dp(c, 4), dp(c, 4), dp(c, 4));
            grid.addView(tile, p);
            tile.setOnTouchListener((v, e) -> {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(70).start();
                else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL)
                    v.animate().scaleX(1).scaleY(1).setDuration(120).start();
                return false;
            });
            tile.setOnClickListener(v -> tap.picked(act));
            tile.setOnLongClickListener(v -> {
                hold.picked(act);
                return true;
            });
        }
        return grid;
    }

    interface Note {
        void chosen(String note);
    }

    /** Asks which tag, only for activities that have tags. */
    static void tag(Activity a, Db.Act act, Note done) {
        List<String> tags = new ArrayList<>();
        for (String t : act.tags.split("[,،]")) if (!t.trim().isEmpty()) tags.add(t.trim());
        if (tags.isEmpty()) {
            done.chosen("");
            return;
        }
        tags.add("No tag");
        new AlertDialog.Builder(a)
                .setTitle(act.emoji + " " + act.name)
                .setItems(tags.toArray(new String[0]),
                        (d, i) -> done.chosen(i == tags.size() - 1 ? "" : tags.get(i)))
                .show();
    }

    /** Lets part or all of an empty stretch of time be given to an activity. */
    static void fill(Activity a, long from, long to, Runnable changed) {
        int minutes = (int) ((to - from) / Time.MINUTE);
        if (minutes < 1) return;
        LinearLayout column = new LinearLayout(a);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(a, 12), dp(a, 8), dp(a, 12), dp(a, 8));
        TextView label = text(a, "", 16);
        label.setGravity(Gravity.CENTER);
        SeekBar bar = new SeekBar(a);
        bar.setMax(minutes);
        Runnable show = () -> label.setText(Time.clock(from) + " → " + Time.clock(from + bar.getProgress() * Time.MINUTE)
                + "   (" + Time.amount(bar.getProgress() * Time.MINUTE) + ")");
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (progress < 1) s.setProgress(1);
                show.run();
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
            }
        });
        bar.setProgress(minutes);
        show.run();
        column.addView(label);
        add(column, bar, 8);
        LinearLayout chips = new LinearLayout(a);
        String[] names = {"All", "½", "⅓", "¼", "15m", "30m"};
        int[] values = {minutes, minutes / 2, minutes / 3, minutes / 4, 15, 30};
        for (int i = 0; i < names.length; i++) {
            int value = Math.max(1, Math.min(minutes, values[i]));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            p.setMargins(dp(a, 2), 0, dp(a, 2), 0);
            TextView chip = button(a, names[i], 0x33FFFFFF, v -> bar.setProgress(value));
            chip.setPadding(0, dp(a, 8), 0, dp(a, 8));
            chips.addView(chip, p);
        }
        add(column, chips, 8);
        AlertDialog[] dialog = new AlertDialog[1];
        android.widget.ScrollView scroll = new android.widget.ScrollView(a);
        Pick pick = act -> tag(a, act, note -> {
            long end = bar.getProgress() >= minutes ? to : from + bar.getProgress() * Time.MINUTE;
            Db.get(a).add(act.id, from, end, note);
            dialog[0].dismiss();
            changed.run();
            if (to - end >= Time.MINUTE) fill(a, end, to, changed);
        });
        add(column, tiles(a, 0, pick, pick), 8);
        scroll.addView(column);
        dialog[0] = new AlertDialog.Builder(a, android.R.style.Theme_Material_NoActionBar)
                .setView(scroll).setNegativeButton("Close", null).create();
        dialog[0].show();
    }
}
