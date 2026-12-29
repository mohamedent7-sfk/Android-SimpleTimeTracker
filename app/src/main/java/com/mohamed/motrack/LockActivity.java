package com.mohamed.motrack;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;

/** Clock and activities, shown on the lock screen. */
public class LockActivity extends Activity {
    static boolean dismissed;
    private LinearLayout body;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true);
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(Ui.dp(this, 16), Ui.dp(this, 40), Ui.dp(this, 16), Ui.dp(this, 16));
        column.setBackground(Ui.night());
        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("h:mm");
        clock.setFormat24Hour("HH:mm");
        clock.setTextSize(52);
        clock.setTextColor(0xFFFFFFFF);
        clock.setGravity(Gravity.CENTER);
        column.addView(clock);
        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEEE, d MMMM");
        date.setFormat24Hour("EEEE, d MMMM");
        date.setTextColor(0xB3FFFFFF);
        date.setGravity(Gravity.CENTER);
        column.addView(date);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);
        column.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        Ui.add(column, Ui.button(this, "Dismiss", 0x26FFFFFF, v -> close()), 8);
        setContentView(column);
    }

    @Override
    protected void onResume() {
        super.onResume();
        show();
    }

    private void close() {
        dismissed = true;
        finish();
    }

    private void done() {
        Lock.refresh(this);
        close();
    }

    private void show() {
        body.removeAllViews();
        Db db = Db.get(this);
        long now = System.currentTimeMillis();
        Db.Rec running = db.running();
        long last = db.lastEnd(now);
        boolean gap = running == null && last > 0 && now - last >= Time.MINUTE && now - last < Time.DAY;
        String question = running != null ? "Switch, or tap it again to stop"
                : gap ? "What have you been doing for " + Time.amount(now - last) + "?" : "What are you doing now?";
        TextView title = Ui.text(this, question, 17);
        title.setGravity(Gravity.CENTER);
        Ui.add(body, title, 16);
        if (gap) Ui.add(body, Ui.button(this, "✂  Divide this time", 0xFF5B5FEF,
                v -> Ui.fill(this, last, System.currentTimeMillis(), this::show)), 10);
        Ui.add(body, Ui.tiles(this, running == null ? 0 : running.act, act -> {
            if (running != null && running.act == act.id) {
                db.stop(System.currentTimeMillis());
                done();
            } else {
                Ui.tag(this, act, note -> {
                    // Tapping after a gap gives the whole gap to the activity.
                    if (gap) db.add(act.id, last, System.currentTimeMillis(), note);
                    else db.start(act.id, note);
                    done();
                });
            }
        }, act -> Ui.tag(this, act, note -> {
            db.start(act.id, note);
            done();
        })), 8);
    }
}
