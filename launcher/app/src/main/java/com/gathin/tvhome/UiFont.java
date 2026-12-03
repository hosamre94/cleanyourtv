package com.gathin.tvhome;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Typeface;
import android.graphics.fonts.Font;
import android.graphics.fonts.FontFamily;
import android.os.Build;
import android.util.SparseArray;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.Locale;

/**
 * The typeface behind one of the font_* strings in res/values/fonts.xml, for views built in code.
 * In Arabic mode on Android 10+ (API 29+), composes Outfit as the primary font (so English text and
 * digits never use Thmanyah) with Thmanyah as the Arabic glyph fallback.
 */
final class UiFont {
    private static final SparseArray<Typeface> ARABIC_HYBRID_CACHE = new SparseArray<>();

    private UiFont() {}

    static Typeface get(Context context, int fontString) {
        if (Build.VERSION.SDK_INT >= 29 && isArabic(context)) {
            return arabicHybrid(context, weightForString(fontString));
        }
        Resources res = context.getResources();
        TypedValue value = new TypedValue();
        res.getValue(fontString, value, true);
        String name = String.valueOf(value.string);
        if (name.startsWith("res/")) return res.getFont(value.resourceId);
        return Typeface.create(name, Typeface.NORMAL);
    }

    /** Applies the Outfit-primary / Thmanyah-Arabic-fallback typeface across a view tree when in Arabic. */
    static void applyTree(Context context, View view) {
        if (view == null || Build.VERSION.SDK_INT < 29 || !isArabic(context)) return;
        if (view instanceof TextView) {
            TextView tv = (TextView) view;
            Typeface current = tv.getTypeface();
            int weight = current != null ? current.getWeight() : 400;
            tv.setTypeface(arabicHybrid(context, normalizeWeight(weight)));
        }
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                applyTree(context, vg.getChildAt(i));
            }
        }
    }

    private static boolean isArabic(Context context) {
        Locale loc = context.getResources().getConfiguration().getLocales().get(0);
        return loc != null && "ar".equals(loc.getLanguage());
    }

    private static int weightForString(int fontString) {
        if (fontString == R.string.font_light || fontString == R.string.font_extralight) return 300;
        if (fontString == R.string.font_medium) return 500;
        if (fontString == R.string.font_bold) return 700;
        return 400;
    }

    private static int normalizeWeight(int weight) {
        if (weight <= 350) return 300;
        if (weight >= 650) return 700;
        if (weight >= 450) return 500;
        return 400;
    }

    private static Typeface arabicHybrid(Context context, int weight) {
        Typeface cached = ARABIC_HYBRID_CACHE.get(weight);
        if (cached != null) return cached;
        if (Build.VERSION.SDK_INT < 29) {
            return context.getResources().getFont(R.font.outfit);
        }
        try {
            Resources res = context.getResources();
            Font outfit = new Font.Builder(res, R.font.outfit)
                    .setFontVariationSettings("'wght' " + weight)
                    .build();
            int arRes = weight <= 300 ? R.font.thmanyah_light
                    : (weight >= 700 ? R.font.thmanyah_bold
                    : (weight >= 500 ? R.font.thmanyah_medium : R.font.thmanyah_regular));
            Font thmanyah = new Font.Builder(res, arRes).build();
            Typeface built = new Typeface.CustomFallbackBuilder(new FontFamily.Builder(outfit).build())
                    .addCustomFallback(new FontFamily.Builder(thmanyah).build())
                    .setSystemFallback("sans-serif")
                    .build();
            ARABIC_HYBRID_CACHE.put(weight, built);
            return built;
        } catch (Exception e) {
            return context.getResources().getFont(R.font.outfit);
        }
    }
}
