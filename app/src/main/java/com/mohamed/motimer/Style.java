package com.mohamed.motimer;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;

/** Colour theme and circle size chosen in the app. */
final class Style {
    static final String[] NAMES = {"Ocean", "Violet", "Emerald", "Sunset", "Rose", "Gold"};
    /** Fill top, fill bottom, ring start, ring end. */
    static final int[][] COLORS = {
            {0xFF14266E, 0xFF060B2E, 0xFF22D3EE, 0xFF3B82F6},
            {0xFF3B1A6E, 0xFF14082E, 0xFFF0ABFC, 0xFF8B5CF6},
            {0xFF0B4A3A, 0xFF03201A, 0xFFA7F3D0, 0xFF10B981},
            {0xFF6A2614, 0xFF2A0D07, 0xFFFDE047, 0xFFF97316},
            {0xFF6B1640, 0xFF2B0719, 0xFFFDA4AF, 0xFFEC4899},
            {0xFF2B2A2A, 0xFF0C0C0D, 0xFFFDF0B0, 0xFFD4A017},
    };
    static final String[] SIZE_NAMES = {"XS", "S", "M", "L", "XL"};
    static final int[] SIZES = {52, 62, 76, 96, 120};
    static final String[] SHAPE_NAMES = {"Circle", "Square", "Hexagon", "Flower"};
    static final String[] FONT_NAMES = {"Modern", "Thin", "Serif", "Digital", "Narrow", "Hand"};
    static final String[] FADE_NAMES = {"Solid", "75%", "55%", "35%"};
    static final float[] FADES = {1f, 0.75f, 0.55f, 0.35f};
    static final String[] SOUND_NAMES = {"Chime", "Alarm", "Vibrate", "Silent"};

    static Typeface font(int index) {
        String[] families = {"sans-serif-medium", "sans-serif-thin", "serif", "monospace",
                "sans-serif-condensed", "casual"};
        boolean bold = index == 2 || index == 4;
        return Typeface.create(families[index], bold ? Typeface.BOLD : Typeface.NORMAL);
    }

    private static int pick(Context c, String key, int fallback, int count) {
        return Math.max(0, Math.min(count - 1, Store.prefs(c).getInt(key, fallback)));
    }

    static int theme(Context c) {
        return pick(c, "theme", 0, COLORS.length);
    }

    static int size(Context c) {
        return pick(c, "size2", 2, SIZES.length);
    }

    static int shape(Context c) {
        return pick(c, "shape", 0, SHAPE_NAMES.length);
    }

    static int fontIndex(Context c) {
        return pick(c, "font", 0, FONT_NAMES.length);
    }

    static int fade(Context c) {
        return pick(c, "fade", 2, FADES.length);
    }

    static int sound(Context c) {
        return pick(c, "sound", 0, SOUND_NAMES.length);
    }

    static GradientDrawable round(int[] colors, float radius) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{colors[0], colors[1]});
        d.setCornerRadius(radius);
        d.setStroke(Math.max(2, (int) (radius / 14)), colors[3]);
        return d;
    }
}
