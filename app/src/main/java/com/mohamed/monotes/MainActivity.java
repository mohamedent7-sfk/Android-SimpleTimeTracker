package com.mohamed.monotes;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final int VOICE = 1, BACKUP = 2, RESTORE = 3;
    private static final String[][] TEMPLATES = {
            {"Blank note", "", ""},
            {"Checklist", "To do", "☐ "},
            {"Clinical case", "Case", "Complaint:\n\nSymptoms:\n\nSigns:\n\nDifferential:\n\nInvestigations:\n\nTreatment:\n\nPrognosis:\n\nPatient handout:\n"},
            {"Meeting", "Meeting", "Date:\nPeople:\n\nPoints:\n\nTo do:\n☐ "},
            {"Study", "Topic", "Key ideas:\n\nDetails:\n\nQuestions:\n"},
            {"Daily plan", "Today", "☐ Fajr\n☐ Morning azkar\n☐ Qur'an\n☐ Work\n☐ "}};

    private LinearLayout tags, cards;
    private String words = "";
    private String tag;
    private boolean bin, single;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        single = getSharedPreferences("ui", 0).getBoolean("single", false);

        FrameLayout page = new FrameLayout(this);
        page.setBackgroundColor(Ui.BG);
        page.setFitsSystemWindows(true);
        LinearLayout root = Ui.column(this);
        root.setPadding(dp(14), dp(14), dp(14), 0);

        LinearLayout top = Ui.row(this);
        TextView name = Ui.text(this, "MoNotes", 30, Ui.TEXT, true);
        name.setShadowLayer(dp(10), 0, 0, 0xFF7C4DFF);
        top.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(Ui.chip(this, "◉ Float", 0xFF00E5FF, false, v -> startFloating()));
        top.addView(Ui.chip(this, "⋮", 0xFFB388FF, false, v -> menu()));
        root.addView(top);

        EditText search = Ui.field(this, "🔍  Search your notes", 16);
        search.setSingleLine();
        search.setBackground(Ui.box(this, Ui.CARD, 24, 0xFF2B3566));
        search.setPadding(dp(18), dp(11), dp(18), dp(11));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
                words = s.toString();
                draw();
            }

            public void afterTextChanged(Editable s) {
            }
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.setMargins(0, dp(12), 0, dp(10));
        root.addView(search, sp);

        HorizontalScrollView strip = new HorizontalScrollView(this);
        strip.setHorizontalScrollBarEnabled(false);
        tags = Ui.row(this);
        strip.addView(tags);
        root.addView(strip);

        ScrollView scroll = new ScrollView(this);
        cards = Ui.column(this);
        cards.setPadding(0, dp(10), 0, dp(100));
        scroll.addView(cards);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        page.addView(root);

        LinearLayout actions = Ui.row(this);
        TextView voice = round("🎤", 0xFFFF80AB, v -> voice());
        TextView add = round("＋", 0xFF00E5FF, v -> newNote());
        actions.addView(voice);
        actions.addView(add);
        FrameLayout.LayoutParams ap = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        ap.setMargins(0, 0, dp(16), dp(20));
        page.addView(actions, ap);
        setContentView(page);

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 0);
        }
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private TextView round(String s, int color, View.OnClickListener click) {
        TextView t = Ui.text(this, s, 26, Ui.BG, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.box(this, color, 32, 0));
        t.setElevation(dp(8));
        t.setOnClickListener(click);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(60), dp(60));
        p.setMargins(dp(10), 0, 0, 0);
        t.setLayoutParams(p);
        return t;
    }

    @Override
    protected void onResume() {
        super.onResume();
        draw();
    }

    private void draw() {
        tags.removeAllViews();
        tags.addView(Ui.chip(this, "All", 0xFFB388FF, tag == null && !bin, v -> show(null, false)));
        for (int i = 0; i < Store.TAGS.length; i++) {
            String t = Store.TAGS[i];
            tags.addView(Ui.chip(this, t, Store.COLORS[i], t.equals(tag), v -> show(t, false)));
        }
        tags.addView(Ui.chip(this, "🗑 Bin", 0xFFFF6E6E, bin, v -> show(null, true)));

        cards.removeAllViews();
        List<Store.Note> notes = Store.find(this, words, tag, bin);
        if (notes.isEmpty()) {
            TextView none = Ui.text(this, bin ? "The bin is empty" : "✨\nNo notes yet\nTap ＋ to write the first one", 17, Ui.DIM, false);
            none.setGravity(Gravity.CENTER);
            none.setPadding(0, dp(80), 0, 0);
            cards.addView(none);
            return;
        }
        int count = single ? 1 : 2;
        LinearLayout both = Ui.row(this);
        both.setGravity(Gravity.TOP);
        LinearLayout[] cols = new LinearLayout[count];
        for (int i = 0; i < count; i++) {
            cols[i] = Ui.column(this);
            both.addView(cols[i], new LinearLayout.LayoutParams(0, -2, 1));
        }
        for (int i = 0; i < notes.size(); i++) cols[i % count].addView(card(notes.get(i)));
        cards.addView(both);
    }

    private void show(String t, boolean deleted) {
        tag = t;
        bin = deleted;
        draw();
    }

    private View card(Store.Note n) {
        LinearLayout box = Ui.column(this);
        box.setBackground(Ui.neon(this, n.color));
        box.setPadding(dp(13), dp(12), dp(13), dp(12));
        TextView head = Ui.text(this, (n.pinned ? "📌 " : "") + n.heading(), 17, Ui.TEXT, true);
        head.setMaxLines(2);
        box.addView(head);
        String body = n.title.trim().isEmpty() && n.body.contains("\n")
                ? n.body.substring(n.body.indexOf('\n') + 1) : n.title.trim().isEmpty() ? "" : n.body;
        if (!body.trim().isEmpty()) {
            TextView b = Ui.text(this, body.trim(), 14, 0xFFC9CFEA, false);
            b.setMaxLines(7);
            b.setPadding(0, dp(6), 0, 0);
            box.addView(b);
        }
        String foot = n.tag + " · " + DateUtils.getRelativeTimeSpanString(n.edited);
        if (n.remind > System.currentTimeMillis()) foot = "⏰ " + foot;
        int done = count(n.body, Ui.ON), all = done + count(n.body, Ui.OFF);
        if (all > 0) foot = "☑ " + done + "/" + all + (done == all ? " 🏆" : "") + " · " + foot;
        TextView f = Ui.text(this, foot, 11, n.color, false);
        f.setPadding(0, dp(8), 0, 0);
        box.addView(f);
        box.setOnClickListener(v -> {
            if (bin) options(n);
            else open(n.id);
        });
        box.setOnLongClickListener(v -> {
            options(n);
            return true;
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(dp(4), dp(4), dp(4), dp(4));
        box.setLayoutParams(p);
        return box;
    }

    private static int count(String s, String part) {
        return (s.length() - s.replace(part, "").length()) / part.length();
    }

    private void open(long id) {
        startActivity(new Intent(this, EditorActivity.class).putExtra("id", id));
    }

    private AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert);
    }

    private void options(Store.Note n) {
        String[] items = bin ? new String[]{"Restore", "Delete forever"}
                : new String[]{n.pinned ? "Unpin" : "Pin to top", "Copy", "Share", "Duplicate", "Move to bin"};
        dialog().setTitle(n.heading()).setItems(items, (d, which) -> {
            if (bin) {
                if (which == 0) {
                    n.deleted = 0;
                    Store.save(this, n);
                    Reminder.set(this, n);
                } else {
                    Store.remove(this, n.id);
                }
            } else if (which == 0) {
                n.pinned = !n.pinned;
                Store.save(this, n);
            } else if (which == 1) {
                Ui.copy(this, n.shareText());
            } else if (which == 2) {
                startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, n.shareText()), "Share"));
            } else if (which == 3) {
                n.id = System.currentTimeMillis();
                n.edited = n.id;
                n.remind = 0;
                Store.save(this, n);
            } else {
                n.deleted = System.currentTimeMillis();
                Store.save(this, n);
                Reminder.set(this, n);
            }
            draw();
        }).show();
    }

    private void newNote() {
        String[] names = new String[TEMPLATES.length];
        for (int i = 0; i < names.length; i++) names[i] = TEMPLATES[i][0];
        dialog().setTitle("New").setItems(names, (d, i) -> {
            Store.Note n = Store.create();
            n.title = TEMPLATES[i][1];
            n.body = TEMPLATES[i][2];
            if (tag != null) n.tag = tag;
            else if (i == 2) n.tag = "Medical";
            n.color = Store.COLORS[(int) (n.id % Store.COLORS.length)];
            Store.save(this, n);
            open(n.id);
        }).show();
    }

    private void voice() {
        dialog().setTitle("Speak in").setItems(new String[]{"العربية", "English"}, (d, i) -> {
            Intent in = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, i == 0 ? "ar-EG" : "en-US");
            try {
                startActivityForResult(in, VOICE);
            } catch (android.content.ActivityNotFoundException e) {
                Ui.toast(this, "This phone has no voice typing");
            }
        }).show();
    }

    private void menu() {
        String[] items = {single ? "Two columns" : "One column", "Back up notes", "Restore a backup", "Stop floating bubble"};
        dialog().setItems(items, (d, i) -> {
            if (i == 0) {
                single = !single;
                getSharedPreferences("ui", 0).edit().putBoolean("single", single).apply();
                draw();
            } else if (i == 1) {
                startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/json").putExtra(Intent.EXTRA_TITLE, "MoNotes-backup.json"), BACKUP);
            } else if (i == 2) {
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("*/*"), RESTORE);
            } else {
                stopService(new Intent(this, FloatService.class));
            }
        }).show();
    }

    private void startFloating() {
        if (!Settings.canDrawOverlays(this)) {
            Ui.toast(this, "Allow \"Display over other apps\" for MoNotes, then tap Float again");
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
            return;
        }
        startForegroundService(new Intent(this, FloatService.class));
        moveTaskToBack(true);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (result != RESULT_OK || data == null) return;
        try {
            if (request == VOICE) {
                ArrayList<String> said = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (said == null || said.isEmpty()) return;
                Store.Note n = Store.create();
                n.body = said.get(0);
                if (tag != null) n.tag = tag;
                Store.save(this, n);
                open(n.id);
            } else if (request == BACKUP) {
                try (OutputStream out = getContentResolver().openOutputStream(data.getData(), "wt")) {
                    out.write(Store.backup(this).getBytes(StandardCharsets.UTF_8));
                }
                Ui.toast(this, "Backup saved");
            } else if (request == RESTORE) {
                ByteArrayOutputStream all = new ByteArrayOutputStream();
                try (InputStream in = getContentResolver().openInputStream(data.getData())) {
                    byte[] buffer = new byte[8192];
                    for (int len; (len = in.read(buffer)) > 0; ) all.write(buffer, 0, len);
                }
                int count = Store.restore(this, new String(all.toByteArray(), StandardCharsets.UTF_8));
                Ui.toast(this, "Restored " + count + " notes");
                draw();
            }
        } catch (Exception e) {
            Ui.toast(this, "Could not do that: the file is not a MoNotes backup or cannot be opened");
        }
    }
}
