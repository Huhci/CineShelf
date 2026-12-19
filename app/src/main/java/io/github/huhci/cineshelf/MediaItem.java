package io.github.huhci.cineshelf;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** One watched movie or TV show. */
public class MediaItem {

    public static final int TYPE_MOVIE = 0;
    public static final int TYPE_SHOW = 1;

    public int type = TYPE_MOVIE;
    public long traktId;
    public String slug = "";
    public String imdbId = "";
    public String title = "";
    public String overview = "";
    public String status = "";
    public String network = "";
    public String certification = "";
    public String lastWatchedAt = "";
    public volatile String posterPath = "";
    public volatile boolean translationLoaded;
    public volatile boolean translationRequested;
    public volatile String translationLanguage = "";
    public transient volatile long translationLastFailedAt;
    public int year;
    public int runtime;
    public int plays;
    public int episodesWatched;
    public int airedEpisodes;
    public int seasonsWatched;
    public long watchers;
    public double rating;
    public List<String> genres = new ArrayList<>();

    public transient volatile boolean detailLoaded;
    public transient volatile boolean detailRequested;
    public transient volatile boolean detailFailed;

    public boolean isShow() {
        return type == TYPE_SHOW;
    }

    public String getPosterUrl() {
        String p = posterPath;
        return p == null || p.isEmpty() ? null : p;
    }

    public String getTraktWebUrl() {
        String key = slug == null || slug.isEmpty() ? String.valueOf(traktId) : slug;
        return "https://trakt.tv/" + (isShow() ? "shows/" : "movies/") + key;
    }

    public String getGenresText() {
        if (genres == null || genres.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int added = 0;
        for (int i = 0; i < genres.size() && added < 4; i++) {
            String g = localizeGenre(genres.get(i));
            if (g.isEmpty()) {
                continue;
            }
            if (added > 0) {
                sb.append(" · ");
            }
            sb.append(g);
            added++;
        }
        return sb.toString();
    }

    /** Trakt extended=full returns genre slugs; resolve them from localized resources. */
    public static String localizeGenre(String raw) {
        if (raw == null) {
            return "";
        }
        String key = raw.trim().toLowerCase(java.util.Locale.US).replace('_', '-');
        if (key.isEmpty()) {
            return "";
        }
        if ("anime".equals(key)) key = "animation";
        if ("musical".equals(key)) key = "music";
        String[] keys = I18n.array(R.array.genre_keys);
        String[] names = I18n.array(R.array.genre_names);
        for (int i = 0; i < keys.length && i < names.length; i++) {
            if (key.equals(keys[i])) return names[i];
        }
        return raw.trim();
    }

    /** Full serialization for the offline library cache. */
    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("type", type);
            o.put("traktId", traktId);
            o.put("slug", safe(slug));
            o.put("imdbId", safe(imdbId));
            o.put("title", safe(title));
            o.put("overview", safe(overview));
            o.put("status", safe(status));
            o.put("network", safe(network));
            o.put("certification", safe(certification));
            o.put("lastWatchedAt", safe(lastWatchedAt));
            o.put("posterPath", safe(posterPath));
            o.put("translationLoaded", translationLoaded);
            o.put("translationLanguage", safe(translationLanguage));
            o.put("year", year);
            o.put("runtime", runtime);
            o.put("plays", plays);
            o.put("episodesWatched", episodesWatched);
            o.put("airedEpisodes", airedEpisodes);
            o.put("seasonsWatched", seasonsWatched);
            o.put("watchers", watchers);
            o.put("rating", rating);
            o.put("detailLoaded", detailLoaded);
            JSONArray g = new JSONArray();
            if (genres != null) {
                for (String s : genres) {
                    g.put(s);
                }
            }
            o.put("genres", g);
        } catch (Exception ignored) {
        }
        return o;
    }

    public static MediaItem fromJson(JSONObject o) {
        MediaItem m = new MediaItem();
        m.type = o.optInt("type", TYPE_MOVIE);
        m.traktId = o.optLong("traktId", 0L);
        m.slug = str(o, "slug");
        m.imdbId = str(o, "imdbId");
        m.title = str(o, "title");
        m.overview = str(o, "overview");
        m.status = str(o, "status");
        m.network = str(o, "network");
        m.certification = str(o, "certification");
        m.lastWatchedAt = str(o, "lastWatchedAt");
        m.posterPath = str(o, "posterPath");
        m.translationLoaded = o.optBoolean("translationLoaded", false);
        m.translationLanguage = str(o, "translationLanguage");
        m.year = o.optInt("year", 0);
        m.runtime = o.optInt("runtime", 0);
        m.plays = o.optInt("plays", 0);
        m.episodesWatched = o.optInt("episodesWatched", 0);
        m.airedEpisodes = o.optInt("airedEpisodes", 0);
        m.seasonsWatched = o.optInt("seasonsWatched", 0);
        m.watchers = o.optLong("watchers", 0L);
        m.rating = o.optDouble("rating", 0d);
        if (Double.isNaN(m.rating) || Double.isInfinite(m.rating)) {
            m.rating = 0d;
        }
        m.detailLoaded = o.optBoolean("detailLoaded", false);
        JSONArray g = o.optJSONArray("genres");
        if (g != null) {
            for (int i = 0; i < g.length(); i++) {
                String s = g.optString(i, "");
                if (!s.isEmpty()) {
                    m.genres.add(s);
                }
            }
        }
        return m;
    }

    /** Compact metadata cached per title after a detail lookup (poster, overview, ...). */
    public JSONObject toDetailCacheJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("overview", safe(overview));
            o.put("title", safe(title));
            o.put("posterPath", safe(posterPath));
            o.put("translationLoaded", translationLoaded);
            o.put("translationLanguage", safe(translationLanguage));
            o.put("language", I18n.traktLanguage());
            o.put("runtime", runtime);
            o.put("rating", rating);
            o.put("network", safe(network));
            o.put("status", safe(status));
            o.put("certification", safe(certification));
            o.put("airedEpisodes", airedEpisodes);
            JSONArray g = new JSONArray();
            if (genres != null) {
                for (String s : genres) {
                    g.put(s);
                }
            }
            o.put("genres", g);
        } catch (Exception ignored) {
        }
        return o;
    }

    public void applyDetailCacheJson(JSONObject o) {
        String translatedTitle = str(o, "title");
        if (!translatedTitle.isEmpty()) title = translatedTitle;
        String ov = str(o, "overview");
        if (!ov.isEmpty()) {
            overview = ov;
        }
        String poster = str(o, "posterPath");
        if (!poster.isEmpty()) {
            posterPath = poster;
        }
        translationLoaded = o.optBoolean("translationLoaded", false);
        String cachedLanguage = str(o, "language");
        if (!cachedLanguage.isEmpty() && !I18n.traktLanguage().equals(cachedLanguage)) {
            return;
        }
        String cachedTranslationLanguage = str(o, "translationLanguage");
        translationLanguage = cachedTranslationLanguage.isEmpty() ? cachedLanguage : cachedTranslationLanguage;
        int rt = o.optInt("runtime", 0);
        if (rt > 0) {
            runtime = rt;
        }
        double r = o.optDouble("rating", 0d);
        if (r > 0 && !Double.isNaN(r)) {
            rating = r;
        }
        String net = str(o, "network");
        if (!net.isEmpty()) {
            network = net;
        }
        String st = str(o, "status");
        if (!st.isEmpty()) {
            status = st;
        }
        String cert = str(o, "certification");
        if (!cert.isEmpty()) {
            certification = cert;
        }
        int aired = o.optInt("airedEpisodes", 0);
        if (aired > 0) {
            airedEpisodes = aired;
        }
        JSONArray g = o.optJSONArray("genres");
        if (g != null && g.length() > 0) {
            List<String> list = new ArrayList<>();
            for (int i = 0; i < g.length(); i++) {
                String s = g.optString(i, "");
                if (!s.isEmpty()) {
                    list.add(s);
                }
            }
            if (!list.isEmpty()) {
                genres = list;
            }
        }
        detailLoaded = true;
    }

    public static String str(JSONObject o, String key) {
        if (o == null || !o.has(key) || o.isNull(key)) {
            return "";
        }
        String v = o.optString(key, "");
        return "null".equals(v) ? "" : v;
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }
}
