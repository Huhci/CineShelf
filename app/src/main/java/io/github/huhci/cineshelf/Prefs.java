package io.github.huhci.cineshelf;

import android.content.Context;
import android.content.SharedPreferences;

/** Private storage for the signed-in session and user interface preferences. */
public final class Prefs {

    private static final String NAME = "trakt_library_prefs";

    private static final String KEY_CLIENT_ID = "client_id";
    private static final String KEY_REDIRECT_URI = "redirect_uri";
    private static final String KEY_ACCESS_TOKEN = "access_token";
    private static final String KEY_REFRESH_TOKEN = "refresh_token";
    private static final String KEY_EXPIRES_AT = "expires_at";
    private static final String KEY_USERNAME = "username";
    private static final String KEY_USER_SLUG = "user_slug";
    private static final String KEY_VIP = "vip";
    private static final String KEY_DEMO = "demo";

    private static final String KEY_DARK_MODE = "ui_dark_mode";
    private static final String KEY_THEME_MODE = "ui_theme_mode";
    private static final String KEY_ACCENT = "ui_accent_index";
    private static final String KEY_NAV_AUTO_HIDE = "ui_nav_auto_hide";
    private static final String KEY_AVATAR_URL = "account_avatar_url";
    private static final String KEY_HERO_ITEM = "hero_item_key";
    private static final String KEY_HERO_IMAGE_PATH = "hero_image_path";
    private static final String KEY_HERO_POSTER_URL = "hero_poster_url";
    private static final String KEY_HERO_SEASON = "hero_season_number";
    private static final String KEY_HERO_FOCUS_X = "hero_focus_x";
    private static final String KEY_HERO_FOCUS_Y = "hero_focus_y";

    private final SharedPreferences sp;

    public Prefs(Context context) {
        Context app = context.getApplicationContext();
        if (app == null) {
            app = context;
        }
        sp = app.getSharedPreferences(NAME, Context.MODE_PRIVATE);
        // TMDB API Key support has been removed; discard any key saved by older builds.
        sp.edit().remove("tmdb_api_key").apply();
    }

    /** The app ships with its own Trakt application, so normally no stored value exists. */
    public String getClientId() {
        String stored = sp.getString(KEY_CLIENT_ID, "");
        return stored == null || stored.isEmpty() ? TraktClient.BUILT_IN_CLIENT_ID : stored;
    }

    public String getRedirectUri() {
        return sp.getString(KEY_REDIRECT_URI, TraktClient.DEFAULT_REDIRECT_URI);
    }

    public String getAccessToken() {
        return sp.getString(KEY_ACCESS_TOKEN, "");
    }

    public String getRefreshToken() {
        return sp.getString(KEY_REFRESH_TOKEN, "");
    }

    public long getExpiresAt() {
        return sp.getLong(KEY_EXPIRES_AT, 0L);
    }

    public String getUsername() {
        return sp.getString(KEY_USERNAME, "");
    }

    public String getUserSlug() {
        return sp.getString(KEY_USER_SLUG, "");
    }

    public boolean isVip() {
        return sp.getBoolean(KEY_VIP, false);
    }

    public String getAvatarUrl() { return sp.getString(KEY_AVATAR_URL, ""); }

    public String getHeroItemKey() { return sp.getString(KEY_HERO_ITEM, ""); }

    public void setHeroItemKey(String key) {
        sp.edit().putString(KEY_HERO_ITEM, key == null ? "" : key).apply();
    }

    public String getHeroImagePath() { return sp.getString(KEY_HERO_IMAGE_PATH, ""); }

    public void setHeroImagePath(String path) {
        sp.edit().putString(KEY_HERO_IMAGE_PATH, path == null ? "" : path).apply();
    }

    /** Poster URL chosen for the hero backdrop (the season poster for a TV show). */
    public String getHeroPosterUrl() { return sp.getString(KEY_HERO_POSTER_URL, ""); }

    public void setHeroPosterUrl(String url) {
        sp.edit().putString(KEY_HERO_POSTER_URL, url == null ? "" : url).apply();
    }

    /** Selected season number for TV shows; -1 when the selection is not a season. */
    public int getHeroSeasonNumber() { return sp.getInt(KEY_HERO_SEASON, -1); }

    public void setHeroSeasonNumber(int number) {
        sp.edit().putInt(KEY_HERO_SEASON, number).apply();
    }

    public float getHeroFocusX() { return clampFocus(sp.getFloat(KEY_HERO_FOCUS_X, 0.5f)); }

    public float getHeroFocusY() { return clampFocus(sp.getFloat(KEY_HERO_FOCUS_Y, 0.4f)); }

    public void setHeroFocus(float x, float y) {
        sp.edit()
                .putFloat(KEY_HERO_FOCUS_X, clampFocus(x))
                .putFloat(KEY_HERO_FOCUS_Y, clampFocus(y))
                .apply();
    }

    private static float clampFocus(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    public boolean isDemo() {
        return sp.getBoolean(KEY_DEMO, false);
    }

    public boolean hasSession() {
        return isDemo() || !getAccessToken().isEmpty();
    }

    /** Saves the result of a successful device login. */
    public void saveOAuth(String clientId, String redirectUri, TokenResponse token) {
        long now = System.currentTimeMillis() / 1000L;
        long base = token.createdAt > 0 ? Math.min(token.createdAt, now) : now;
        long expiresAt = token.expiresIn > 0 ? base + token.expiresIn : now + 7L * 24L * 3600L;
        sp.edit()
                .putString(KEY_CLIENT_ID, clientId == null ? "" : clientId)
                .putString(KEY_REDIRECT_URI, redirectUri == null ? "" : redirectUri)
                .putString(KEY_ACCESS_TOKEN, token.accessToken)
                .putString(KEY_REFRESH_TOKEN, token.refreshToken == null ? "" : token.refreshToken)
                .putLong(KEY_EXPIRES_AT, expiresAt)
                .putBoolean(KEY_DEMO, false)
                .apply();
    }

    /** Stores a rotated token pair. Refresh tokens are single-use, always overwrite both. */
    public void saveRefreshed(TokenResponse token) {
        long now = System.currentTimeMillis() / 1000L;
        long expiresAt = token.expiresIn > 0 ? now + token.expiresIn : 0L;
        sp.edit()
                .putString(KEY_ACCESS_TOKEN, token.accessToken)
                .putString(KEY_REFRESH_TOKEN, token.refreshToken)
                .putLong(KEY_EXPIRES_AT, expiresAt)
                .commit();
    }

    public void saveIdentity(String username, String slug, boolean vip) {
        saveIdentity(username, slug, vip, getAvatarUrl());
    }

    public void saveIdentity(String username, String slug, boolean vip, String avatarUrl) {
        sp.edit()
                .putString(KEY_USERNAME, username == null ? "" : username)
                .putString(KEY_USER_SLUG, slug == null ? "" : slug)
                .putBoolean(KEY_VIP, vip)
                .putString(KEY_AVATAR_URL, avatarUrl == null ? "" : avatarUrl)
                .apply();
    }

    public void setDemo(boolean demo) {
        sp.edit().putBoolean(KEY_DEMO, demo).apply();
    }

    /** Clears the account session only; appearance preferences survive logout. */
    public void clearSession() {
        sp.edit()
                .remove(KEY_CLIENT_ID)
                .remove(KEY_REDIRECT_URI)
                .remove(KEY_ACCESS_TOKEN)
                .remove(KEY_REFRESH_TOKEN)
                .remove(KEY_EXPIRES_AT)
                .remove(KEY_USERNAME)
                .remove(KEY_USER_SLUG)
                .remove(KEY_VIP)
                .remove(KEY_DEMO)
                .remove(KEY_AVATAR_URL)
                .apply();
    }

    // ---------------------------------------------------------------------
    // Appearance
    // ---------------------------------------------------------------------

    public static final int THEME_SYSTEM = 0;
    public static final int THEME_LIGHT = 1;
    public static final int THEME_DARK = 2;

    public int getThemeMode() {
        if (sp.contains(KEY_THEME_MODE)) {
            int mode = sp.getInt(KEY_THEME_MODE, THEME_SYSTEM);
            return mode < THEME_SYSTEM || mode > THEME_DARK ? THEME_SYSTEM : mode;
        }
        if (sp.contains(KEY_DARK_MODE)) {
            return sp.getBoolean(KEY_DARK_MODE, true) ? THEME_DARK : THEME_LIGHT;
        }
        return THEME_SYSTEM;
    }

    public void setThemeMode(int mode) {
        if (mode < THEME_SYSTEM || mode > THEME_DARK) {
            mode = THEME_SYSTEM;
        }
        sp.edit().putInt(KEY_THEME_MODE, mode).apply();
    }

    public boolean isDarkMode() {
        return getThemeMode() == THEME_DARK;
    }

    public void setDarkMode(boolean dark) {
        setThemeMode(dark ? THEME_DARK : THEME_LIGHT);
    }

    public int getAccentIndex() {
        int v = sp.getInt(KEY_ACCENT, 0);
        return v < 0 || v >= Palette.ACCENT_COUNT ? 0 : v;
    }

    public void setAccentIndex(int index) {
        sp.edit().putInt(KEY_ACCENT, index).apply();
    }

    public boolean isNavAutoHide() {
        return sp.getBoolean(KEY_NAV_AUTO_HIDE, true);
    }

    public void setNavAutoHide(boolean enabled) {
        sp.edit().putBoolean(KEY_NAV_AUTO_HIDE, enabled).apply();
    }
}
