package com.mohamed.motrack;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;

/** Activities and records. A record with end 0 is still running. */
final class Db extends SQLiteOpenHelper {
    static final class Act {
        long id;
        String name = "";
        String emoji = "⭐";
        int color = 0xFF3B82F6;
        int goal;
        String tags = "";
    }

    static final class Rec {
        long id;
        long act;
        long start;
        long end;
        String note = "";

        long endOr(long now) {
            return end == 0 ? now : end;
        }
    }

    static final int[] PALETTE = {0xFF2E7D32, 0xFF1E88E5, 0xFF7E57C2, 0xFFE53935, 0xFF3949AB, 0xFF8D6E63,
            0xFFFB8C00, 0xFF546E7A, 0xFFEC407A, 0xFF00897B, 0xFFC0A000, 0xFF00ACC1};

    private static Db instance;

    static synchronized Db get(Context c) {
        if (instance == null) instance = new Db(c.getApplicationContext());
        return instance;
    }

    private Db(Context c) {
        super(c, "motrack.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE act(id INTEGER PRIMARY KEY, name TEXT, emoji TEXT, color INTEGER,"
                + " goal INTEGER, tags TEXT, preset INTEGER DEFAULT 0, hidden INTEGER DEFAULT 0)");
        db.execSQL("CREATE TABLE rec(id INTEGER PRIMARY KEY, act INTEGER, start INTEGER, stop INTEGER, note TEXT)");
        db.execSQL("CREATE INDEX rec_start ON rec(start)");
        String[][] first = {{"Azkar", "📿"}, {"Azkar With", "🤲"}, {"Essential", "🧍"}, {"Free", "🎮"},
                {"Learn", "🧠"}, {"Others", "🧩"}, {"Outdoors", "🚌"}, {"Sleep", "😴"}};
        for (int i = 0; i < first.length; i++) {
            ContentValues v = new ContentValues();
            v.put("name", first[i][0]);
            v.put("emoji", first[i][1]);
            v.put("color", PALETTE[i]);
            v.put("goal", 0);
            v.put("tags", "");
            v.put("preset", 1);
            db.insert("act", null, v);
        }
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int from, int to) {
    }

    List<Act> acts(boolean withHidden) {
        List<Act> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id,name,emoji,color,goal,tags FROM act"
                + (withHidden ? "" : " WHERE hidden=0") + " ORDER BY id", null)) {
            while (c.moveToNext()) {
                Act a = new Act();
                a.id = c.getLong(0);
                a.name = c.getString(1);
                a.emoji = c.getString(2);
                a.color = c.getInt(3);
                a.goal = c.getInt(4);
                a.tags = c.getString(5);
                list.add(a);
            }
        }
        return list;
    }

    long save(Act a) {
        ContentValues v = new ContentValues();
        v.put("name", a.name);
        v.put("emoji", a.emoji);
        v.put("color", a.color);
        v.put("goal", a.goal);
        v.put("tags", a.tags);
        if (a.id == 0) a.id = getWritableDatabase().insert("act", null, v);
        else getWritableDatabase().update("act", v, "id=" + a.id, null);
        return a.id;
    }

    /** Keeps the history of a removed activity. */
    void hide(long id) {
        getWritableDatabase().execSQL("UPDATE act SET hidden=1 WHERE id=" + id);
    }

    void removeUnusedPresets() {
        getWritableDatabase().execSQL("DELETE FROM act WHERE preset=1 AND id NOT IN (SELECT act FROM rec)");
    }

    private List<Rec> query(String where) {
        List<Rec> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,act,start,stop,note FROM rec WHERE " + where + " ORDER BY start", null)) {
            while (c.moveToNext()) {
                Rec r = new Rec();
                r.id = c.getLong(0);
                r.act = c.getLong(1);
                r.start = c.getLong(2);
                r.end = c.getLong(3);
                r.note = c.getString(4);
                list.add(r);
            }
        }
        return list;
    }

    List<Rec> between(long from, long to) {
        return query("start<" + to + " AND (stop=0 OR stop>" + from + ")");
    }

    List<Rec> all() {
        return query("1");
    }

    Rec running() {
        List<Rec> list = query("stop=0");
        return list.isEmpty() ? null : list.get(list.size() - 1);
    }

    /** End of the latest finished record, 0 if there is none. */
    long lastEnd(long now) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT MAX(stop) FROM rec WHERE stop>0 AND stop<=" + now, null)) {
            return c.moveToFirst() ? c.getLong(0) : 0;
        }
    }

    void save(Rec r) {
        ContentValues v = new ContentValues();
        v.put("act", r.act);
        v.put("start", r.start);
        v.put("stop", r.end);
        v.put("note", r.note);
        if (r.id == 0) r.id = getWritableDatabase().insert("rec", null, v);
        else getWritableDatabase().update("rec", v, "id=" + r.id, null);
    }

    void add(long act, long start, long end, String note) {
        Rec r = new Rec();
        r.act = act;
        r.start = start;
        r.end = end;
        r.note = note;
        save(r);
    }

    void delete(long id) {
        getWritableDatabase().delete("rec", "id=" + id, null);
    }

    boolean exists(long act, long start) {
        return !query("act=" + act + " AND start/1000=" + start / 1000).isEmpty();
    }

    /** Ends what is running; very short slips are dropped. */
    void stop(long now) {
        Rec r = running();
        while (r != null) {
            if (now - r.start < 5000) {
                delete(r.id);
            } else {
                r.end = now;
                save(r);
            }
            r = running();
        }
    }

    void start(long act, String note) {
        long now = System.currentTimeMillis();
        stop(now);
        add(act, now, 0, note);
    }
}
