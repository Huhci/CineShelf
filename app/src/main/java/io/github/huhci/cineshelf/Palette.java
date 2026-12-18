package io.github.huhci.cineshelf;

import android.content.Context;
import android.graphics.Color;

/**
 * Resolved colour palette for the current appearance settings. Neutral surfaces come from
 * the resource system (values / values-night selected by the activity's UI mode); the accent
 * ramp is applied here so themes can change without rebuilding resources.
 */
public final class Palette {

    public static final int ACCENT_COUNT = 5;

    private static final int[] ACCENTS = {
            0xFF7866A8, 0xFF52799E, 0xFF638675, 0xFF4F8585, 0xFF997F58
    };
    private static final int[] ACCENT_LIGHTS = {
            0xFF9584C2, 0xFF7397B8, 0xFF83A18F, 0xFF74A2A0, 0xFFB29B76
    };
    private static final int[] ACCENT_ON = {
            0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF
    };

    public final boolean dark;
    public final int accentIndex;

    public final int bg;
    public final int bgTop;
    public final int bgMid;
    public final int card;
    public final int cardStroke;
    public final int inputBg;
    public final int textPrimary;
    public final int textSecondary;
    public final int textMuted;
    public final int accent;
    public final int accentLight;
    public final int accentOn;
    public final int accentSoft;
    public final int accentStroke;
    public final int showBlue;
    public final int gold;
    public final int error;
    public final int errorBg;
    public final int errorStroke;
    public final int chipBg;
    public final int chipStroke;
    public final int chipText;
    public final int navBg;
    public final int navStroke;
    public final int navText;
    public final int divider;
    public final int inverseText;
    public final int codeStart;
    public final int codeEnd;

    private Palette(Context c, boolean dark, int accentIndex) {
        this.dark = dark;
        this.accentIndex = accentIndex;
        bg = c.getColor(R.color.bg);
        bgTop = c.getColor(R.color.bg_top);
        bgMid = c.getColor(R.color.bg_mid);
        card = c.getColor(R.color.card);
        cardStroke = c.getColor(R.color.card_stroke);
        inputBg = c.getColor(R.color.input_bg);
        textPrimary = c.getColor(R.color.text_primary);
        textSecondary = c.getColor(R.color.text_secondary);
        textMuted = c.getColor(R.color.text_muted);
        accent = ACCENTS[accentIndex];
        accentLight = ACCENT_LIGHTS[accentIndex];
        accentOn = ACCENT_ON[accentIndex];
        accentSoft = mix(accent, dark ? bg : card, dark ? 0.78f : 0.84f);
        accentStroke = mix(accent, dark ? bg : card, 0.56f);
        showBlue = c.getColor(R.color.show_blue);
        gold = c.getColor(R.color.gold);
        error = c.getColor(R.color.error_red);
        errorBg = c.getColor(R.color.error_bg);
        errorStroke = c.getColor(R.color.error_stroke);
        chipBg = c.getColor(R.color.chip_bg);
        chipStroke = c.getColor(R.color.chip_stroke);
        chipText = c.getColor(R.color.chip_text);
        navBg = c.getColor(R.color.nav_bg);
        navStroke = c.getColor(R.color.nav_stroke);
        navText = c.getColor(R.color.nav_text);
        divider = c.getColor(R.color.divider);
        inverseText = c.getColor(R.color.inverse_text);
        codeStart = c.getColor(R.color.code_start);
        codeEnd = c.getColor(R.color.code_end);
    }

    public static Palette of(Context context) {
        Prefs p = new Prefs(context);
        return of(context, ThemeManager.isDark(context), p.getAccentIndex());
    }

    public static Palette of(Context context, boolean dark, int accentIndex) {
        if (accentIndex < 0 || accentIndex >= ACCENTS.length) {
            accentIndex = 0;
        }
        return new Palette(context, dark, accentIndex);
    }

    public static int accentColor(int index) {
        if (index < 0 || index >= ACCENTS.length) {
            index = 0;
        }
        return ACCENTS[index];
    }

    public static int accentLightColor(int index) {
        if (index < 0 || index >= ACCENTS.length) {
            index = 0;
        }
        return ACCENT_LIGHTS[index];
    }

    public static int accentOnColor(int index) {
        if (index < 0 || index >= ACCENTS.length) {
            index = 0;
        }
        return ACCENT_ON[index];
    }

    /** Blends {@code amount} (0..1) of color b into color a. */
    public static int mix(int a, int b, float amount) {
        float t = Math.max(0f, Math.min(1f, amount));
        int alpha = Math.round(Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * t);
        int red = Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t);
        int green = Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t);
        int blue = Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t);
        return Color.argb(alpha, red, green, blue);
    }

    public static int alpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }
}
