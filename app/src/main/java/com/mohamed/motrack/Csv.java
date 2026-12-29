package com.mohamed.motrack;

import android.content.Context;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Same columns as Simple Time Tracker: activity, started, ended, comment. */
final class Csv {
    static List<List<String>> read(InputStream in) throws IOException {
        StringBuilder all = new StringBuilder();
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        int ch;
        while ((ch = reader.read()) != -1) all.append((char) ch);
        String s = all.toString().replace("\uFEFF", "");
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (quoted) {
                if (c != '"') cell.append(c);
                else if (i + 1 < s.length() && s.charAt(i + 1) == '"') {
                    cell.append('"');
                    i++;
                } else quoted = false;
            } else if (c == '"') quoted = true;
            else if (c == ',') {
                row.add(cell.toString());
                cell.setLength(0);
            } else if (c == '\n') {
                row.add(cell.toString());
                cell.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
            } else if (c != '\r') cell.append(c);
        }
        if (cell.length() > 0 || !row.isEmpty()) {
            row.add(cell.toString());
            rows.add(row);
        }
        return rows;
    }

    private static long parse(String value) {
        String[] patterns = {"yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd HH:mm:ss"};
        for (String pattern : patterns) {
            SimpleDateFormat f = new SimpleDateFormat(pattern, Locale.US);
            if (pattern.endsWith("'Z'")) f.setTimeZone(TimeZone.getTimeZone("UTC"));
            ParsePosition at = new ParsePosition(0);
            Date date = f.parse(value.trim(), at);
            if (date != null && at.getIndex() == value.trim().length()) return date.getTime();
        }
        return 0;
    }

    /** Returns how many records were added. */
    static int load(Context c, InputStream in) throws IOException {
        Db db = Db.get(c);
        int added = 0;
        List<Db.Act> acts = db.acts(true);
        for (List<String> row : read(in)) {
            if (row.size() < 3) continue;
            String name = row.get(0).trim();
            long start = parse(row.get(1));
            long end = parse(row.get(2));
            if (name.isEmpty() || start == 0 || end <= start) continue;
            Db.Act act = null;
            for (Db.Act a : acts) if (a.name.equalsIgnoreCase(name)) act = a;
            if (act == null) {
                act = new Db.Act();
                act.name = name;
                act.color = Db.PALETTE[acts.size() % Db.PALETTE.length];
                db.save(act);
                acts.add(act);
            }
            if (db.exists(act.id, start)) continue;
            String note = row.size() > 3 ? row.get(3) : "";
            if (note.isEmpty() && row.size() > 5) note = row.get(5);
            db.add(act.id, start, end, note);
            added++;
        }
        if (added > 0) db.removeUnusedPresets();
        return added;
    }

    private static String quote(String s) {
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    static void save(Context c, OutputStream out) throws IOException {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        StringBuilder all = new StringBuilder("\uFEFFactivity name,time started,time ended,comment\r\n");
        List<Db.Act> acts = Db.get(c).acts(true);
        for (Db.Rec r : Db.get(c).all()) {
            if (r.end == 0) continue;
            for (Db.Act a : acts) {
                if (a.id != r.act) continue;
                all.append(quote(a.name)).append(',').append(f.format(new Date(r.start))).append(',')
                        .append(f.format(new Date(r.end))).append(',').append(quote(r.note)).append("\r\n");
            }
        }
        out.write(all.toString().getBytes(StandardCharsets.UTF_8));
    }
}
