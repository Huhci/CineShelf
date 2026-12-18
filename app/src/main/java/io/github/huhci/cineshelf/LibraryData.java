package io.github.huhci.cineshelf;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Everything shown on the library screen, including viewing statistics. */
public class LibraryData {

    public final List<MediaItem> movies = new ArrayList<>();
    public final List<MediaItem> shows = new ArrayList<>();
    public long savedAt;
    public boolean demo;
    public String username = "";
    public String userSlug = "";
    public boolean vip;
    /** Trakt plays total, when available. Older caches omit this field and use local totals. */
    public long plays;
    public boolean playsOfficial;

    public int movieCount() {
        return movies.size();
    }

    public int showCount() {
        return shows.size();
    }

    /** Unique episodes marked as watched, summed from each show's season progress. */
    public int episodeCount() {
        int n = 0;
        for (MediaItem s : shows) {
            n += Math.max(0, s.episodesWatched);
        }
        return n;
    }

    public long playCount() {
        if (plays > 0) {
            return plays;
        }
        long total = 0;
        for (MediaItem m : movies) {
            total += Math.max(0, m.plays);
        }
        for (MediaItem s : shows) {
            total += Math.max(0, s.plays);
        }
        return total;
    }

    public List<MediaItem> allItems() {
        List<MediaItem> all = new ArrayList<>(movies.size() + shows.size());
        all.addAll(movies);
        all.addAll(shows);
        return all;
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("savedAt", savedAt);
            o.put("username", username == null ? "" : username);
            o.put("userSlug", userSlug == null ? "" : userSlug);
            o.put("vip", vip);
            o.put("plays", plays);
            o.put("playsOfficial", playsOfficial);
            JSONArray m = new JSONArray();
            for (MediaItem item : movies) {
                m.put(item.toJson());
            }
            JSONArray s = new JSONArray();
            for (MediaItem item : shows) {
                s.put(item.toJson());
            }
            o.put("movies", m);
            o.put("shows", s);
        } catch (Exception ignored) {
        }
        return o;
    }

    public static LibraryData fromJson(JSONObject o) {
        LibraryData d = new LibraryData();
        d.savedAt = o.optLong("savedAt", 0L);
        d.username = MediaItem.str(o, "username");
        d.userSlug = MediaItem.str(o, "userSlug");
        d.vip = o.optBoolean("vip", false);
        d.plays = o.optLong("plays", 0L);
        d.playsOfficial = o.optBoolean("playsOfficial", false);
        JSONArray m = o.optJSONArray("movies");
        if (m != null) {
            for (int i = 0; i < m.length(); i++) {
                JSONObject item = m.optJSONObject(i);
                if (item != null) {
                    d.movies.add(MediaItem.fromJson(item));
                }
            }
        }
        JSONArray s = o.optJSONArray("shows");
        if (s != null) {
            for (int i = 0; i < s.length(); i++) {
                JSONObject item = s.optJSONObject(i);
                if (item != null) {
                    d.shows.add(MediaItem.fromJson(item));
                }
            }
        }
        return d;
    }
}
