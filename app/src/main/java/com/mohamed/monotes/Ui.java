package com.mohamed.monotes;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.Layout;
import android.text.TextWatcher;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

final class Ui {
    static final int BG = 0xFF0B0F1F;
    static final int CARD = 0xFF151B33;
    static final int TEXT = 0xFFF2F4FF;
    static final int DIM = 0xFF8D96B8;
    static final String OFF = "☐ ";
    static final String ON = "☑ ";

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable box(Context c, int fill, float radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(c, radius));
        if (stroke != 0) d.setStroke(dp(c, 1.5f), stroke);
        return d;
    }

    /** A dark card with a soft glow of the note's colour. */
    static GradientDrawable neon(Context c, int color) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{mix(CARD, color, 0.28f), CARD, CARD});
        d.setCornerRadius(dp(c, 18));
        d.setStroke(dp(c, 1.5f), color);
        return d;
    }

    static int mix(int a, int b, float k) {
        int r = (int) (((a >> 16) & 255) * (1 - k) + ((b >> 16) & 255) * k);
        int g = (int) (((a >> 8) & 255) * (1 - k) + ((b >> 8) & 255) * k);
        int l = (int) ((a & 255) * (1 - k) + (b & 255) * k);
        return 0xFF000000 | r << 16 | g << 8 | l;
    }

    static TextView text(Context c, String s, float size, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    static TextView chip(Context c, String s, int color, boolean on, View.OnClickListener click) {
        TextView t = text(c, s, 14, on ? BG : TEXT, true);
        t.setPadding(dp(c, 13), dp(c, 7), dp(c, 13), dp(c, 7));
        t.setBackground(box(c, on ? color : CARD, 20, color));
        t.setOnClickListener(click);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.setMargins(0, 0, dp(c, 7), 0);
        t.setLayoutParams(p);
        return t;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(android.view.Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static EditText field(Context c, String hint, float size) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setTextSize(size);
        e.setTextColor(TEXT);
        e.setHintTextColor(DIM);
        e.setBackground(null);
        e.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        return e;
    }

    static void toast(Context c, String s) {
        Toast.makeText(c, s, Toast.LENGTH_SHORT).show();
    }

    static void copy(Context c, String s) {
        c.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("note", s));
        toast(c, "Copied");
    }

    /** Puts a box before the current line, or takes it away. */
    static void toggleList(EditText e) {
        Editable t = e.getText();
        int at = Math.max(0, e.getSelectionStart());
        int start = t.toString().lastIndexOf('\n', at - 1) + 1;
        if (at == 0) start = 0;
        String rest = t.toString().substring(start);
        if (rest.startsWith(OFF) || rest.startsWith(ON)) t.delete(start, start + 2);
        else t.insert(start, OFF);
    }

    /** Tap a box to tick it; Enter continues the list. */
    static void checklist(EditText e) {
        e.setOnTouchListener((v, ev) -> {
            if (ev.getAction() != MotionEvent.ACTION_UP || ev.getEventTime() - ev.getDownTime() > 300) return false;
            Layout l = e.getLayout();
            if (l == null) return false;
            float x = ev.getX() - e.getTotalPaddingLeft() + e.getScrollX();
            int y = (int) ev.getY() - e.getTotalPaddingTop() + e.getScrollY();
            int line = l.getLineForVertical(y);
            int start = l.getLineStart(line);
            String all = e.getText().toString();
            if (start + 2 > all.length() || (start > 0 && all.charAt(start - 1) != '\n')) return false;
            boolean off = all.startsWith(OFF, start);
            if (!off && !all.startsWith(ON, start)) return false;
            if (Math.abs(x - l.getPrimaryHorizontal(start)) > dp(e.getContext(), 34)) return false;
            e.getText().replace(start, start + 2, off ? ON : OFF);
            return true;
        });
        e.addTextChangedListener(new TextWatcher() {
            private int enter = -1;

            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                enter = count == before + 1 && s.charAt(start + count - 1) == '\n' ? start + count - 1 : -1;
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (enter < 0 || enter >= s.length()) return;
                int at = enter;
                enter = -1;
                int start = s.toString().lastIndexOf('\n', at - 1) + 1;
                if (at == 0) start = 0;
                String line = s.toString().substring(start, at);
                if (line.startsWith(OFF) || line.startsWith(ON)) s.insert(at + 1, OFF);
            }
        });
    }
}
