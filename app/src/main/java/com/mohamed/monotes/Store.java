package com.mohamed.monotes;

import android.content.Context;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** All notes, kept as one JSON list on the phone. */
final class Store {
    static final String[] TAGS = {"General", "Work", "Study", "Medical", "Ideas", "Personal"};
    static final int[] COLORS = {0xFF00E5FF, 0xFFB388FF, 0xFFFF80AB, 0xFFFFD740, 0xFF69F0AE, 0xFFFF9E80};

    static final class Note {
        long id, edited, remind, deleted;
        String title = "", body = "", tag = TAGS[0];
        int color = COLORS[0];
        boolean pinned;

        String heading() {
            if (!title.trim().isEmpty()) return title.trim();
            String first = body.trim().split("\n", 2)[0];
            return first.isEmpty() ? "Untitled" : first;
        }

        String shareText() {
            return title.trim().isEmpty() ? body : title + "\n\n" + body;
        }

        boolean empty() {
            return title.trim().isEmpty() && body.trim().isEmpty();
        }

        JSONObject json() throws JSONException {
            return new JSONObject().put("id", id).put("edited", edited).put("remind", remind)
                    .put("deleted", deleted).put("title", title).put("body", body).put("tag", tag)
                    .put("color", color).put("pinned", pinned);
        }

        static Note from(JSONObject o) {
            Note n = new Note();
            n.id = o.optLong("id");
            n.edited = o.optLong("edited");
            n.remind = o.optLong("remind");
            n.deleted = o.optLong("deleted");
            n.title = o.optString("title");
            n.body = o.optString("body");
            n.tag = o.optString("tag", TAGS[0]);
            n.color = o.optInt("color", COLORS[0]);
            n.pinned = o.optBoolean("pinned");
            return n;
        }
    }

    static List<Note> all(Context c) {
        List<Note> list = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(c.getSharedPreferences("notes", 0).getString("list", "[]"));
            for (int i = 0; i < a.length(); i++) list.add(Note.from(a.getJSONObject(i)));
        } catch (JSONException ignored) {
        }
        return list;
    }

    private static void write(Context c, List<Note> list) {
        JSONArray a = new JSONArray();
        try {
            for (Note n : list) a.put(n.json());
        } catch (JSONException e) {
            return;
        }
        c.getSharedPreferences("notes", 0).edit().putString("list", a.toString()).apply();
    }

    static Note get(Context c, long id) {
        for (Note n : all(c)) if (n.id == id) return n;
        return null;
    }

    static Note create() {
        Note n = new Note();
        n.id = System.currentTimeMillis();
        n.edited = n.id;
        return n;
    }

    static void save(Context c, Note note) {
        List<Note> list = all(c);
        for (int i = list.size() - 1; i >= 0; i--) if (list.get(i).id == note.id) list.remove(i);
        list.add(note);
        write(c, list);
    }

    static void remove(Context c, long id) {
        List<Note> list = all(c);
        for (int i = list.size() - 1; i >= 0; i--) if (list.get(i).id == id) list.remove(i);
        write(c, list);
    }

    /** Pinned first, then the newest. Deleted notes only show in the bin. */
    static List<Note> find(Context c, String words, String tag, boolean bin) {
        List<Note> found = new ArrayList<>();
        String q = words.trim().toLowerCase();
        for (Note n : all(c)) {
            if ((n.deleted > 0) != bin) continue;
            if (tag != null && !tag.equals(n.tag)) continue;
            if (!q.isEmpty() && !(n.title + "\n" + n.body).toLowerCase().contains(q)) continue;
            found.add(n);
        }
        Collections.sort(found, (a, b) -> a.pinned != b.pinned ? (a.pinned ? -1 : 1) : Long.compare(b.edited, a.edited));
        return found;
    }

    static String backup(Context c) {
        return c.getSharedPreferences("notes", 0).getString("list", "[]");
    }

    /** Adds the notes of a backup; the newer copy of a note wins. */
    static int restore(Context c, String text) throws JSONException {
        JSONArray a = new JSONArray(text);
        List<Note> list = all(c);
        for (int i = 0; i < a.length(); i++) {
            Note in = Note.from(a.getJSONObject(i));
            boolean keep = false;
            for (int j = list.size() - 1; j >= 0; j--) {
                if (list.get(j).id != in.id) continue;
                if (list.get(j).edited > in.edited) keep = true;
                else list.remove(j);
            }
            if (!keep) list.add(in);
        }
        write(c, list);
        return a.length();
    }
}
