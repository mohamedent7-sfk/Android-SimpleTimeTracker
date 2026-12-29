package com.mohamed.motrack;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

final class Time {
    static final long MINUTE = 60000;
    static final long DAY = 24 * 60 * MINUTE;

    static long dayStart(int offset) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        c.add(Calendar.DATE, offset);
        return c.getTimeInMillis();
    }

    /** Days since the last Friday, 0 on a Friday. */
    static int sinceFriday() {
        return (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - Calendar.FRIDAY + 7) % 7;
    }

    static String format(String pattern, long time) {
        return new SimpleDateFormat(pattern, Locale.US).format(new Date(time));
    }

    static String clock(long time) {
        return format("HH:mm", time);
    }

    static String amount(long millis) {
        long m = millis / MINUTE;
        return m < 60 ? m + "m" : m / 60 + "h " + m % 60 + "m";
    }

    static String live(long millis) {
        long s = millis / 1000;
        return String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
    }

    /** Time inside [from, to) of one activity, or of everything when act is 0. */
    static long sum(List<Db.Rec> records, long act, long from, long to) {
        long now = System.currentTimeMillis();
        long total = 0;
        for (Db.Rec r : records) {
            if (act != 0 && r.act != act) continue;
            total += Math.max(0, Math.min(r.endOr(now), Math.min(to, now)) - Math.max(r.start, from));
        }
        return total;
    }
}
