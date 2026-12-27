package com.mohamed.motimer;

import android.content.Context;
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
    static final String[] SIZE_NAMES = {"Small", "Medium", "Large"};
    static final int[] SIZES = {62, 76, 96};

    static int theme(Context c) {
        return Math.max(0, Math.min(COLORS.length - 1, Store.prefs(c).getInt("theme", 0)));
    }

    static int size(Context c) {
        return Math.max(0, Math.min(SIZES.length - 1, Store.prefs(c).getInt("size", 1)));
    }

    static GradientDrawable round(int[] colors, float radius) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{colors[0], colors[1]});
        d.setCornerRadius(radius);
        d.setStroke(Math.max(2, (int) (radius / 14)), colors[3]);
        return d;
    }
}
