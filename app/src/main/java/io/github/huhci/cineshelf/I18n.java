package io.github.huhci.cineshelf;

import android.content.Context;
import android.content.res.Resources;
import java.util.Locale;

/** Resolves strings on demand, including after a system language change. */
public final class I18n {
    private static Context app;

    private I18n() { }

    static void init(Context context) { app = context.getApplicationContext(); }

    private static Resources resources() { return app.getResources(); }

    public static String s(int id, Object... args) {
        return args.length == 0 ? resources().getString(id)
                : String.format(locale(), resources().getString(id), args);
    }

    public static String quantity(int id, int count) {
        int value = Math.max(0, count);
        return String.format(locale(), resources().getQuantityString(id, value), value);
    }

    public static String[] array(int id) {
        return resources().getStringArray(id);
    }

    public static boolean chinese() { return resources().getBoolean(R.bool.language_chinese); }

    /** Trakt accepts Chinese or English translations; all other UI locales use English. */
    public static String traktLanguage() { return chinese() ? "zh" : "en"; }

    public static Locale locale() {
        if (chinese()) return Locale.SIMPLIFIED_CHINESE;
        Locale system = resources().getConfiguration().getLocales().get(0);
        return "en".equals(system.getLanguage()) ? system : Locale.ENGLISH;
    }
}
