package io.github.huhci.cineshelf;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;

/** Programmatic drawables tinted with the active palette. */
public final class Skin {

    private Skin() {
    }

    private static float dp(Context c, float value) {
        return value * c.getResources().getDisplayMetrics().density;
    }

    private static GradientDrawable shape(int fill, int strokeColor, float strokeDp, float radiusDp, Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        if (strokeDp > 0) {
            g.setStroke(Math.max(1, Math.round(dp(c, strokeDp))), strokeColor);
        }
        return g;
    }

    private static GradientDrawable gradient(int[] colors, GradientDrawable.Orientation orientation,
                                             int strokeColor, float strokeDp, float radiusDp, Context c) {
        GradientDrawable g = new GradientDrawable(orientation, colors);
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(c, radiusDp));
        if (strokeDp > 0) {
            g.setStroke(Math.max(1, Math.round(dp(c, strokeDp))), strokeColor);
        }
        return g;
    }

    private static Drawable ripple(Drawable content, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, null);
    }

    public static Drawable screenBg(Palette p, Context c) {
        int top = Palette.mix(p.bgTop, p.accent, p.dark ? 0.05f : 0.035f);
        return gradient(new int[]{top, p.bgMid, p.bg}, GradientDrawable.Orientation.TOP_BOTTOM,
                0, 0, 0, c);
    }

    public static Drawable card(Palette p, Context c) {
        return shape(p.card, p.cardStroke, 0.65f, 18f, c);
    }

    public static Drawable statCard(Palette p, Context c) {
        int top = Palette.mix(p.card, p.accent, p.dark ? 0.07f : 0.045f);
        int bottom = Palette.mix(p.card, p.bg, 0.35f);
        return gradient(new int[]{top, bottom}, GradientDrawable.Orientation.TL_BR,
                p.cardStroke, 0.65f, 20f, c);
    }

    public static Drawable primaryButton(Palette p, Context c) {
        GradientDrawable body = gradient(new int[]{p.accentLight, p.accent}, GradientDrawable.Orientation.LEFT_RIGHT,
                0, 0, 14f, c);
        return ripple(body, 0x55FFFFFF);
    }

    public static Drawable ghostButton(Palette p, Context c) {
        return ripple(shape(p.chipBg, p.chipStroke, 0.65f, 14f, c), 0x22FFFFFF);
    }

    public static Drawable iconButton(Palette p, Context c) {
        return ripple(shape(p.card, p.cardStroke, 0.65f, 13f, c), 0x22FFFFFF);
    }

    public static Drawable chip(Palette p, boolean selected, Context c) {
        GradientDrawable body = selected
                ? shape(p.accent, 0, 0, 12f, c)
                : shape(p.chipBg, p.chipStroke, 0.65f, 12f, c);
        return ripple(body, selected ? 0x44FFFFFF : 0x22FFFFFF);
    }

    public static Drawable softBadge(Palette p, Context c) {
        return shape(p.accentSoft, p.accentStroke, 0.65f, 10f, c);
    }

    public static Drawable neutralBadge(Palette p, Context c) {
        return shape(p.chipBg, p.chipStroke, 0.65f, 10f, c);
    }

    public static Drawable pill(int color, float radiusDp, Context c) {
        return shape(color, 0, 0, radiusDp, c);
    }

    public static Drawable logo(Palette p, float radiusDp, Context c) {
        return gradient(new int[]{p.accentLight, p.accent}, GradientDrawable.Orientation.TL_BR,
                0, 0, radiusDp, c);
    }

    public static Drawable codeBox(Palette p, Context c) {
        return gradient(new int[]{p.codeStart, p.codeEnd}, GradientDrawable.Orientation.TL_BR,
                p.chipStroke, 1f, 18f, c);
    }

    public static Drawable navBar(Palette p, Context c) {
        int top = Palette.mix(p.navBg, p.accent, p.dark ? 0.05f : 0.025f);
        return gradient(new int[]{top, p.navBg}, GradientDrawable.Orientation.TOP_BOTTOM,
                p.navStroke, 0.65f, 22f, c);
    }

    public static Drawable navItemSelected(Palette p, Context c) {
        return shape(p.accentSoft, p.accentStroke, 0.65f, 14f, c);
    }

    public static Drawable avatar(Palette p, Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(p.accentSoft);
        g.setStroke(Math.max(1, Math.round(dp(c, 1.2f))), p.accentStroke);
        return g;
    }

    public static Drawable swatch(Palette p, Context c, int accentColor, boolean selected) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(accentColor);
        if (selected) {
            g.setStroke(Math.max(2, Math.round(dp(c, 2.5f))), p.textPrimary);
        } else {
            g.setStroke(Math.max(1, Math.round(dp(c, 1f))), Palette.alpha(p.textPrimary, 0x33));
        }
        return ripple(g, 0x44FFFFFF);
    }

    public static Drawable circle(int fill, int strokeColor, float strokeDp, Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(fill);
        if (strokeDp > 0) {
            g.setStroke(Math.max(1, Math.round(dp(c, strokeDp))), strokeColor);
        }
        return g;
    }

    public static Drawable sectionBar(Palette p, Context c) {
        return shape(p.accent, 0, 0, 2f, c);
    }
}
