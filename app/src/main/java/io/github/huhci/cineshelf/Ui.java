package io.github.huhci.cineshelf;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;

import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Edge-to-edge helpers and shared formatters that work from API 26 through Android 16. */
public final class Ui {

    private Ui() {
    }

    public static void edgeToEdge(Activity activity, final View root, boolean lightSystemBars) {
        Window window = activity.getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
        } else {
            window.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
        }
        if (Build.VERSION.SDK_INT >= 29) {
            window.setNavigationBarContrastEnforced(false);
            window.setStatusBarContrastEnforced(false);
        }
        ThemeManager.applySystemBars(activity, lightSystemBars);

        final int baseLeft = root.getPaddingLeft();
        final int baseTop = root.getPaddingTop();
        final int baseRight = root.getPaddingRight();
        final int baseBottom = root.getPaddingBottom();

        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int top;
                int bottom;
                if (Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets bars = insets.getInsets(
                            WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                    top = bars.top;
                    bottom = bars.bottom;
                } else {
                    top = insets.getSystemWindowInsetTop();
                    bottom = insets.getSystemWindowInsetBottom();
                }
                v.setPadding(baseLeft, baseTop + top, baseRight, baseBottom + bottom);
                return insets;
            }
        });
        root.requestApplyInsets();
    }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    /** Formats a Trakt ISO-8601 timestamp in the device time zone. */
    public static String formatWatchedAt(String iso) {
        if (iso == null || iso.trim().isEmpty()) {
            return "";
        }
        String text = iso.trim();
        try {
            Instant instant = Instant.parse(text);
            return watchedFormatter().format(instant.atZone(ZoneId.systemDefault()));
        } catch (Exception ignored) {
        }
        try {
            OffsetDateTime odt = OffsetDateTime.parse(text);
            return watchedFormatter().format(odt.atZoneSameInstant(ZoneId.systemDefault()));
        } catch (Exception ignored) {
        }
        try {
            LocalDateTime ldt = LocalDateTime.parse(text);
            return watchedFormatter().format(ldt);
        } catch (Exception ignored) {
        }
        try {
            LocalDate d = LocalDate.parse(text.length() > 10 ? text.substring(0, 10) : text);
            return DateTimeFormatter.ofPattern(I18n.chinese() ? "yyyy年M月d日" : "MMM d, yyyy",
                    I18n.locale()).format(d);
        } catch (Exception ignored) {
        }
        return text;
    }

    /** Formats a local epoch-millis timestamp in the active UI language. */
    public static String formatSyncTime(long millis) {
        if (millis <= 0) {
            return "";
        }
        return syncFormatter().format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()));
    }

    public static String formatInt(long value) {
        return NumberFormat.getIntegerInstance(I18n.locale()).format(Math.max(0L, value));
    }

    /** Compact watcher count for trending cards. */
    public static String formatWatchers(long watchers) {
        if (watchers <= 0) {
            return "";
        }
        if (watchers >= 10000) {
            return String.format(I18n.locale(), I18n.chinese() ? "%.1f万" : "%.1fk",
                    I18n.chinese() ? watchers / 10000.0 : watchers / 1000.0);
        }
        if (watchers >= 1000) {
            return String.format(I18n.locale(), "%.1fk", watchers / 1000.0);
        }
        return NumberFormat.getIntegerInstance(I18n.locale()).format(watchers);
    }

    private static DateTimeFormatter watchedFormatter() {
        return DateTimeFormatter.ofPattern(I18n.chinese() ? "yyyy年M月d日 HH:mm" : "MMM d, yyyy h:mm a",
                I18n.locale());
    }

    private static DateTimeFormatter syncFormatter() {
        return DateTimeFormatter.ofPattern(I18n.chinese() ? "M月d日 HH:mm" : "MMM d, h:mm a",
                I18n.locale());
    }
}
