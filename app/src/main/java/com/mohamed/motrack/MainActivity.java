package com.mohamed.motrack;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class MainActivity extends Activity {
    private static final String[] TABS = {"⏱ Now", "🗓 Day", "📊 Week", "⚙ More"};
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int tab;
    /** Day shown on the Day tab, 0 is today. */
    private int day;
    private int week;
    private LinearLayout body;
    private LinearLayout bar;
    private ScrollView scroll;
    private DialView live;
    private long shownMinute;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            long minute = System.currentTimeMillis() / Time.MINUTE;
            if (minute != shownMinute) show(false);
            else if (live != null) centre();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) tab = state.getInt("tab");
        getWindow().setStatusBarColor(0xFF0B0E26);
        getWindow().setNavigationBarColor(0xFF15123A);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.night());
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(16), dp(16), dp(24));
        scroll = new ScrollView(this);
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        bar = new LinearLayout(this);
        bar.setPadding(dp(8), dp(6), dp(8), dp(8));
        bar.setBackgroundColor(0xFF15123A);
        root.addView(bar);
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putInt("tab", tab);
        super.onSaveInstanceState(state);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Lock.refresh(this);
        show(true);
        handler.postDelayed(tick, 1000);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(tick);
        super.onPause();
    }

    private int dp(int v) {
        return Ui.dp(this, v);
    }

    private void changed() {
        Lock.refresh(this);
        show(false);
    }

    private void add(View v, int top) {
        Ui.add(body, v, top);
    }

    private TextView text(String s, int size) {
        return Ui.text(this, s, size);
    }

    private void show(boolean animate) {
        shownMinute = System.currentTimeMillis() / Time.MINUTE;
        int at = scroll.getScrollY();
        body.removeAllViews();
        live = null;
        if (tab == 0) now(animate);
        else if (tab == 1) day(animate);
        else if (tab == 2) week();
        else more();
        bar.removeAllViews();
        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            TextView b = Ui.button(this, TABS[i], tab == i ? 0xFF5B5FEF : Color.TRANSPARENT, v -> {
                tab = index;
                day = 0;
                week = 0;
                scroll.scrollTo(0, 0);
                show(true);
            });
            b.setTextSize(13);
            b.setPadding(0, dp(10), 0, dp(10));
            bar.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        }
        if (animate) {
            body.setAlpha(0f);
            body.setTranslationY(dp(24));
            body.animate().alpha(1f).translationY(0).setDuration(260).start();
        } else {
            scroll.post(() -> scroll.scrollTo(0, at));
        }
    }

    private DialView dial(long start, boolean animate) {
        DialView dial = new DialView(this);
        List<Db.Act> acts = Db.get(this).acts(true);
        long now = System.currentTimeMillis();
        for (Db.Rec r : Db.get(this).between(start, start + Time.DAY)) {
            for (Db.Act a : acts) if (a.id == r.act) dial.arc(start, r.start, r.endOr(now), a.color);
        }
        dial.now(start);
        if (animate) dial.grow();
        return dial;
    }

    private void centre() {
        Db.Rec r = Db.get(this).running();
        long today = Time.dayStart(0);
        long total = Time.sum(Db.get(this).between(today, today + Time.DAY), 0, today, today + Time.DAY);
        if (r == null) {
            live.words("Today", Time.amount(total), "tap an activity");
            return;
        }
        String name = "";
        for (Db.Act a : Db.get(this).acts(true)) if (a.id == r.act) name = a.emoji + " " + a.name;
        live.words(name, Time.live(System.currentTimeMillis() - r.start), "today " + Time.amount(total));
    }

    private void now(boolean animate) {
        Db db = Db.get(this);
        long now = System.currentTimeMillis();
        Db.Rec running = db.running();
        live = dial(Time.dayStart(0), animate);
        centre();
        body.addView(live, new LinearLayout.LayoutParams(-1, dp(250)));
        long last = db.lastEnd(now);
        if (running != null) {
            add(Ui.button(this, "■  Stop", 0xFFE5484D, v -> {
                db.stop(System.currentTimeMillis());
                changed();
            }), 4);
        } else if (last > 0 && now - last >= Time.MINUTE && now - last < Time.DAY) {
            add(Ui.button(this, "✂  Fill the last " + Time.amount(now - last), 0xFF5B5FEF,
                    v -> Ui.fill(this, last, System.currentTimeMillis(), this::changed)), 4);
        }
        add(Ui.tiles(this, running == null ? 0 : running.act, act -> {
            if (running != null && running.act == act.id) {
                db.stop(System.currentTimeMillis());
                changed();
            } else {
                Ui.tag(this, act, note -> {
                    db.start(act.id, note);
                    changed();
                });
            }
        }, this::editAct), 10);
        TextView hint = text("Tap to start or stop  •  Hold to edit, set a goal or add tags", 11);
        hint.setAlpha(0.6f);
        hint.setGravity(Gravity.CENTER);
        add(hint, 8);
    }

    private View pager(String title, View.OnClickListener back, View.OnClickListener next) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(Ui.button(this, "‹", 0x1FFFFFFF, back), new LinearLayout.LayoutParams(dp(52), -2));
        TextView t = text(title, 17);
        t.setGravity(Gravity.CENTER);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(Ui.button(this, "›", 0x1FFFFFFF, next), new LinearLayout.LayoutParams(dp(52), -2));
        return row;
    }

    private void day(boolean animate) {
        long start = Time.dayStart(day);
        long end = Time.dayStart(day + 1);
        long now = System.currentTimeMillis();
        add(pager(day == 0 ? "Today" : Time.format("EEE, d MMM", start), v -> {
            day--;
            show(true);
        }, v -> {
            if (day < 0) day++;
            show(true);
        }), 0);
        List<Db.Rec> records = Db.get(this).between(start, end);
        DialView dial = dial(start, animate);
        dial.words("Recorded", Time.amount(Time.sum(records, 0, start, end)), "");
        body.addView(dial, new LinearLayout.LayoutParams(-1, dp(230)));
        List<Db.Act> acts = Db.get(this).acts(true);
        long cursor = start;
        for (Db.Rec r : records) {
            if (r.start - cursor >= Time.MINUTE) add(gap(cursor, r.start), 6);
            for (Db.Act a : acts) if (a.id == r.act) add(row(a, r), 6);
            cursor = Math.max(cursor, r.endOr(now));
        }
        if (Math.min(end, now) - cursor >= Time.MINUTE && Db.get(this).running() == null) {
            add(gap(cursor, Math.min(end, now)), 6);
        }
    }

    private View gap(long from, long to) {
        TextView v = Ui.button(this, "＋  Untracked " + Time.clock(from) + " – " + Time.clock(to)
                + "  (" + Time.amount(to - from) + ")", 0x0FFFFFFF, x -> Ui.fill(this, from, to, this::changed));
        v.setAlpha(0.8f);
        return v;
    }

    private View row(Db.Act a, Db.Rec r) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(10), dp(14), dp(10));
        row.setBackground(Ui.box(this, (a.color & 0xFFFFFF) | 0x55000000, 18));
        TextView emoji = text(a.emoji, 18);
        emoji.setGravity(Gravity.CENTER);
        emoji.setBackground(Ui.box(this, a.color, 18));
        row.addView(emoji, new LinearLayout.LayoutParams(dp(36), dp(36)));
        String times = Time.clock(r.start) + " – " + (r.end == 0 ? "now" : Time.clock(r.end));
        TextView words = text(a.name + (r.note.isEmpty() ? "" : "  · " + r.note) + "\n" + times, 14);
        words.setPadding(dp(12), 0, dp(8), 0);
        row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(text(Time.amount(r.endOr(System.currentTimeMillis()) - r.start), 15));
        row.setOnClickListener(v -> editRec(a, r));
        return row;
    }

    private void editRec(Db.Act a, Db.Rec r) {
        List<String> items = new ArrayList<>();
        items.add("Change activity");
        items.add("Start: " + Time.format("d MMM HH:mm", r.start));
        items.add("End: " + (r.end == 0 ? "running" : Time.format("d MMM HH:mm", r.end)));
        items.add("Note / tag");
        items.add("✂ Split in two halves");
        items.add("Delete");
        new AlertDialog.Builder(this)
                .setTitle(a.emoji + " " + a.name)
                .setItems(items.toArray(new String[0]), (d, i) -> {
                    Db db = Db.get(this);
                    if (i == 0) chooseAct(act -> {
                        r.act = act.id;
                        db.save(r);
                        changed();
                    });
                    else if (i == 1) pickTime(r.start, time -> setTimes(r, time, r.end));
                    else if (i == 2) pickTime(r.endOr(System.currentTimeMillis()), time -> setTimes(r, r.start, time));
                    else if (i == 3) {
                        EditText input = new EditText(this);
                        input.setText(r.note);
                        new AlertDialog.Builder(this).setTitle("Note / tag").setView(input)
                                .setPositiveButton("Save", (x, y) -> {
                                    r.note = input.getText().toString().trim();
                                    db.save(r);
                                    changed();
                                }).show();
                    } else if (i == 4) {
                        long end = r.endOr(System.currentTimeMillis());
                        long middle = r.start + (end - r.start) / 2;
                        db.add(r.act, middle, r.end, r.note);
                        r.end = middle;
                        db.save(r);
                        changed();
                        Toast.makeText(this, "Split. Tap a half to change it.", Toast.LENGTH_SHORT).show();
                    } else {
                        new AlertDialog.Builder(this).setTitle("Delete this record?")
                                .setNegativeButton("Cancel", null)
                                .setPositiveButton("Delete", (x, y) -> {
                                    db.delete(r.id);
                                    changed();
                                }).show();
                    }
                }).show();
    }

    private void setTimes(Db.Rec r, long start, long end) {
        long now = System.currentTimeMillis();
        if (start > now || end > now || (end != 0 && end <= start)) {
            Toast.makeText(this, "The end must be after the start, and not in the future.", Toast.LENGTH_LONG).show();
            return;
        }
        r.start = start;
        r.end = end;
        Db.get(this).save(r);
        changed();
    }

    private interface Moment {
        void chosen(long time);
    }

    private void pickTime(long current, Moment done) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(current);
        new DatePickerDialog(this, (d, year, month, date) -> new TimePickerDialog(this, (t, hour, minute) -> {
            c.set(year, month, date, hour, minute, 0);
            done.chosen(c.getTimeInMillis());
        }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true).show(),
                c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void chooseAct(Ui.Pick pick) {
        List<Db.Act> acts = Db.get(this).acts(false);
        String[] names = new String[acts.size()];
        for (int i = 0; i < names.length; i++) names[i] = acts.get(i).emoji + " " + acts.get(i).name;
        new AlertDialog.Builder(this).setItems(names, (d, i) -> pick.picked(acts.get(i))).show();
    }

    private void week() {
        int back = Time.sinceFriday();
        int first = week * 7 - back;
        int today = week == 0 ? back : 7;
        add(pager((week == 0 ? "This week\n" : "") + Time.format("d MMM", Time.dayStart(first)) + " – "
                + Time.format("d MMM", Time.dayStart(first + 6)), v -> {
            week--;
            show(true);
        }, v -> {
            if (week < 0) week++;
            show(true);
        }), 0);
        List<Db.Rec> records = Db.get(this).between(Time.dayStart(first - 7), Time.dayStart(first + 7));
        List<Db.Act> acts = Db.get(this).acts(true);
        long[] totals = new long[7];
        long max = 1;
        long total = 0;
        long before = 0;
        List<Integer> finished = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            totals[i] = Time.sum(records, 0, Time.dayStart(first + i), Time.dayStart(first + i + 1));
            max = Math.max(max, totals[i]);
            total += totals[i];
            if (i <= Math.min(today, 6)) {
                before += Time.sum(records, 0, Time.dayStart(first - 7 + i), Time.dayStart(first - 6 + i));
            }
            if (i < today && totals[i] > 0) finished.add(i);
        }
        TextView hero = text(Time.amount(total), 34);
        hero.setGravity(Gravity.CENTER);
        add(hero, 8);
        String change = before > 0 ? "   " + (total >= before ? "▲ " : "▼ ")
                + Math.abs((total - before) * 100 / before) + "% vs last week" : "";
        TextView sub = text("recorded" + change, 13);
        sub.setGravity(Gravity.CENTER);
        add(sub, 0);

        LinearLayout chart = new LinearLayout(this);
        chart.setGravity(Gravity.BOTTOM);
        chart.setPadding(dp(8), dp(12), dp(8), dp(8));
        chart.setBackground(Ui.box(this, 0x14FFFFFF, 22));
        String[] names = {"Fri", "Sat", "Sun", "Mon", "Tue", "Wed", "Thu"};
        for (int i = 0; i < 7; i++) {
            LinearLayout column = new LinearLayout(this);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView value = text(totals[i] > 0 ? String.format(java.util.Locale.US, "%.1f", totals[i] / 3600000f) : "", 10);
            column.addView(value);
            for (int k = acts.size() - 1; k >= 0; k--) {
                long time = Time.sum(records, acts.get(k).id, Time.dayStart(first + i), Time.dayStart(first + i + 1));
                if (time <= 0) continue;
                View piece = new View(this);
                piece.setBackgroundColor(acts.get(k).color);
                column.addView(piece, new LinearLayout.LayoutParams(dp(22), Math.max(1, (int) (dp(150) * time / max))));
            }
            TextView name = text(names[i], 11);
            name.setAlpha(week == 0 && i == today ? 1f : 0.55f);
            column.addView(name);
            chart.addView(column, new LinearLayout.LayoutParams(0, -2, 1));
        }
        add(chart, 10);

        TextView note = text("Average = finished days since Friday. Today is not counted.", 11);
        note.setAlpha(0.6f);
        add(note, 10);
        for (Db.Act a : acts) {
            long sum = Time.sum(records, a.id, Time.dayStart(first), Time.dayStart(first + 7));
            if (sum <= 0) continue;
            long finishedSum = 0;
            for (int i : finished) {
                finishedSum += Time.sum(records, a.id, Time.dayStart(first + i), Time.dayStart(first + i + 1));
            }
            int reached = 0;
            for (int i = 0; i < 7 && a.goal > 0; i++) {
                if (Time.sum(records, a.id, Time.dayStart(first + i), Time.dayStart(first + i + 1))
                        >= a.goal * Time.MINUTE) reached++;
            }
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            row.setBackground(Ui.box(this, (a.color & 0xFFFFFF) | 0x40000000, 18));
            row.addView(text(a.emoji + "  " + a.name + (a.goal > 0 ? "\n🎯 goal reached " + reached + " days" : ""), 14),
                    new LinearLayout.LayoutParams(0, -2, 1));
            TextView values = text(Time.amount(sum) + "\navg "
                    + (finished.isEmpty() ? "—" : Time.amount(finishedSum / finished.size())), 13);
            values.setGravity(Gravity.END);
            row.addView(values);
            add(row, 6);
        }
    }

    private void more() {
        add(text("More", 26), 0);
        boolean on = Lock.enabled(this) && Settings.canDrawOverlays(this);
        add(Ui.button(this, on ? "🔒 Lock screen is ON (tap to turn off)" : "🔒 Turn on the lock screen",
                on ? 0xFF2E7D5B : 0xFF5B5FEF, v -> {
                    if (!Settings.canDrawOverlays(this)) {
                        Lock.set(this, true);
                        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + getPackageName())));
                    } else {
                        Lock.set(this, !on);
                        show(false);
                    }
                }), 14);
        add(Ui.button(this, "📥 Import history (CSV from MoTime)", 0x26FFFFFF, v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            startActivityForResult(i, 1);
        }), 10);
        add(Ui.button(this, "📤 Export a backup (CSV)", 0x26FFFFFF, v -> {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("text/csv").putExtra(Intent.EXTRA_TITLE,
                            "MoTrack-" + Time.format("yyyy-MM-dd", System.currentTimeMillis()) + ".csv");
            startActivityForResult(i, 2);
        }), 10);
        add(text("Activities", 18), 20);
        for (Db.Act a : Db.get(this).acts(false)) {
            add(Ui.button(this, a.emoji + "  " + a.name, (a.color & 0xFFFFFF) | 0x80000000, v -> editAct(a)), 6);
        }
        add(Ui.button(this, "＋ New activity", 0xFFEC407A, v -> editAct(new Db.Act())), 10);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        try {
            if (request == 1) {
                try (InputStream in = getContentResolver().openInputStream(data.getData())) {
                    int added = Csv.load(this, in);
                    Toast.makeText(this, "Added " + added + " records", Toast.LENGTH_LONG).show();
                }
            } else {
                try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
                    Csv.save(this, out);
                    Toast.makeText(this, "Backup saved", Toast.LENGTH_SHORT).show();
                }
            }
        } catch (Exception e) {
            Toast.makeText(this, "Could not read or write that file", Toast.LENGTH_LONG).show();
        }
        changed();
    }

    private EditText field(LinearLayout form, String title, String value) {
        form.addView(text(title, 12));
        EditText input = new EditText(this);
        input.setText(value);
        input.setSingleLine();
        form.addView(input);
        return input;
    }

    private void editAct(Db.Act a) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(10), dp(20), 0);
        EditText name = field(form, "Name", a.name);
        EditText emoji = field(form, "Icon (any emoji)", a.emoji);
        EditText goal = field(form, "Daily goal in minutes (0 = none)", "" + a.goal);
        goal.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        EditText tags = field(form, "Tags, separated by commas", a.tags);
        form.addView(text("Colour", 12));
        int[] color = {a.id == 0 ? Db.PALETTE[0] : a.color};
        View[] dots = new View[Db.PALETTE.length];
        LinearLayout line = null;
        for (int i = 0; i < dots.length; i++) {
            if (i % 6 == 0) {
                line = new LinearLayout(this);
                form.addView(line);
            }
            int c = Db.PALETTE[i];
            TextView dot = Ui.button(this, color[0] == c ? "✓" : " ", c, v -> {
                color[0] = c;
                for (int j = 0; j < dots.length; j++) ((TextView) dots[j]).setText(Db.PALETTE[j] == c ? "✓" : " ");
            });
            dots[i] = dot;
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            p.setMargins(dp(3), dp(3), dp(3), dp(3));
            line.addView(dot, p);
        }
        ScrollView s = new ScrollView(this);
        s.addView(form);
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
                .setTitle(a.id == 0 ? "New activity" : "Edit activity")
                .setView(s)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    String title = name.getText().toString().trim();
                    if (title.isEmpty()) return;
                    a.name = title;
                    String icon = emoji.getText().toString().trim();
                    a.emoji = icon.isEmpty() ? "⭐" : icon;
                    try {
                        a.goal = Math.min(1440, Integer.parseInt(goal.getText().toString().trim()));
                    } catch (NumberFormatException e) {
                        a.goal = 0;
                    }
                    a.tags = tags.getText().toString().trim();
                    a.color = color[0];
                    Db.get(this).save(a);
                    changed();
                });
        if (a.id != 0) {
            dialog.setNeutralButton("Remove", (d, w) -> {
                Db.Rec r = Db.get(this).running();
                if (r != null && r.act == a.id) Db.get(this).stop(System.currentTimeMillis());
                Db.get(this).hide(a.id);
                changed();
            });
        }
        dialog.show();
    }
}
