package com.mohamed.monotes;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayDeque;
import java.util.Calendar;
import java.util.Date;

public class EditorActivity extends Activity {
    private Store.Note note;
    private LinearLayout root, colors, tags, tools;
    private EditText title, body;
    private TextView info;
    private float size;
    private boolean quiet;
    private final ArrayDeque<String> undo = new ArrayDeque<>();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        note = Store.get(this, getIntent().getLongExtra("id", 0));
        if (note == null) {
            finish();
            return;
        }
        size = getSharedPreferences("ui", 0).getFloat("size", 17);
        root = Ui.column(this);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(Ui.BG);

        tags = Ui.row(this);
        colors = Ui.row(this);
        tools = Ui.row(this);
        root.addView(strip(tags));
        root.addView(strip(colors));

        LinearLayout paper = Ui.column(this);
        paper.setPadding(dp(10), dp(6), dp(10), dp(6));
        title = Ui.field(this, "Title", 23);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        body = Ui.field(this, "Write here…", size);
        body.setGravity(Gravity.TOP);
        body.setMinLines(14);
        paper.addView(title);
        paper.addView(body);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(paper);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, 0, 1);
        p.setMargins(dp(10), dp(4), dp(10), dp(4));
        root.addView(scroll, p);
        info = Ui.text(this, "", 12, Ui.DIM, false);
        info.setPadding(dp(18), 0, dp(18), 0);
        root.addView(info);
        root.addView(strip(tools));
        setContentView(root);

        title.setText(note.title);
        body.setText(note.body);
        Ui.checklist(body);
        TextWatcher watch = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                if (!quiet && s == body.getText()) remember(s.toString());
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void afterTextChanged(Editable s) {
                count();
            }
        };
        title.addTextChangedListener(watch);
        body.addTextChangedListener(watch);
        paint();
        count();
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private HorizontalScrollView strip(LinearLayout row) {
        HorizontalScrollView s = new HorizontalScrollView(this);
        s.setHorizontalScrollBarEnabled(false);
        row.setPadding(dp(12), dp(6), dp(12), dp(6));
        s.addView(row);
        return s;
    }

    private void remember(String s) {
        if (!s.equals(undo.peek())) undo.push(s);
        if (undo.size() > 200) undo.removeLast();
    }

    private void count() {
        String s = body.getText().toString().trim();
        int words = s.isEmpty() ? 0 : s.split("\\s+").length;
        String text = words + " words · " + s.length() + " letters · saved automatically";
        if (note.remind > System.currentTimeMillis()) {
            text = "⏰ " + DateFormat.format("d MMM, h:mm a", new Date(note.remind)) + " · " + text;
        }
        info.setText(text);
    }

    private void paint() {
        tags.removeAllViews();
        for (String t : Store.TAGS) {
            tags.addView(Ui.chip(this, t, note.color, t.equals(note.tag), v -> {
                note.tag = t;
                paint();
            }));
        }
        colors.removeAllViews();
        for (int c : Store.COLORS) {
            TextView dot = Ui.text(this, c == note.color ? "✓" : "", 16, Ui.BG, true);
            dot.setGravity(Gravity.CENTER);
            dot.setBackground(Ui.box(this, c, 17, 0));
            dot.setOnClickListener(v -> {
                note.color = c;
                paint();
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(34), dp(34));
            p.setMargins(0, 0, dp(12), 0);
            colors.addView(dot, p);
        }
        ((android.view.View) title.getParent().getParent()).setBackground(Ui.neon(this, note.color));

        tools.removeAllViews();
        tool("☑ List", () -> Ui.toggleList(body));
        tool("↶ Undo", () -> {
            if (undo.isEmpty()) return;
            quiet = true;
            body.setText(undo.pop());
            body.setSelection(body.length());
            quiet = false;
        });
        tool(note.pinned ? "📌 Pinned" : "📌 Pin", () -> {
            note.pinned = !note.pinned;
            paint();
        });
        tool(note.remind > System.currentTimeMillis() ? "⏰ Cancel" : "⏰ Remind", this::remind);
        tool("A−", () -> zoom(-2));
        tool("A+", () -> zoom(2));
        tool("🕒 Time", () -> body.getText().insert(Math.max(0, body.getSelectionStart()),
                DateFormat.format("d MMM yyyy, h:mm a", new Date())));
        tool("⧉ Copy", () -> {
            save();
            Ui.copy(this, note.shareText());
        });
        tool("➤ Share", () -> {
            save();
            startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, note.shareText()), "Share"));
        });
        tool("🗑 Delete", () -> {
            save();
            note.deleted = System.currentTimeMillis();
            Store.save(this, note);
            Reminder.set(this, note);
            note = null;
            finish();
        });
    }

    private void tool(String name, Runnable run) {
        tools.addView(Ui.chip(this, name, note.color, false, v -> run.run()));
    }

    private void zoom(int by) {
        size = Math.max(13, Math.min(31, size + by));
        body.setTextSize(size);
        getSharedPreferences("ui", 0).edit().putFloat("size", size).apply();
    }

    private void remind() {
        if (note.remind > System.currentTimeMillis()) {
            note.remind = 0;
            save();
            Reminder.set(this, note);
            paint();
            count();
            return;
        }
        Calendar c = Calendar.getInstance();
        new DatePickerDialog(this, (d, y, m, day) -> new TimePickerDialog(this, (t, h, min) -> {
            c.set(y, m, day, h, min, 0);
            if (c.getTimeInMillis() <= System.currentTimeMillis()) {
                Ui.toast(this, "That time has passed");
                return;
            }
            note.remind = c.getTimeInMillis();
            save();
            Reminder.set(this, note);
            paint();
            count();
        }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), false).show(),
                c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void save() {
        if (note == null) return;
        note.title = title.getText().toString();
        note.body = body.getText().toString();
        note.edited = System.currentTimeMillis();
        Store.save(this, note);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (note == null) return;
        Store.Note old = Store.get(this, note.id);
        note.title = title.getText().toString();
        note.body = body.getText().toString();
        if (note.empty()) {
            Store.remove(this, note.id);
        } else if (old == null || !old.title.equals(note.title) || !old.body.equals(note.body)
                || !old.tag.equals(note.tag) || old.color != note.color || old.pinned != note.pinned) {
            save();
        }
    }
}
