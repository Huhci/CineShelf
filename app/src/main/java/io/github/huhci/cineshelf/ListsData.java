package io.github.huhci.cineshelf;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Favorites, watchlist and trending titles shown on the Lists screen. */
public class ListsData {

    public final List<MediaItem> favorites = new ArrayList<>();
    public final List<MediaItem> watchlist = new ArrayList<>();
    public final List<MediaItem> trending = new ArrayList<>();
    public long savedAt;
    public boolean demo;
    public int trendingMoviePage = 1;
    public int trendingShowPage = 1;
    public boolean hasMoreTrending;

    public boolean isEmpty() {
        return favorites.isEmpty() && watchlist.isEmpty() && trending.isEmpty();
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("savedAt", savedAt);
            o.put("favorites", toArray(favorites));
            o.put("watchlist", toArray(watchlist));
            o.put("trending", toArray(trending));
            o.put("trendingMoviePage", trendingMoviePage);
            o.put("trendingShowPage", trendingShowPage);
            o.put("hasMoreTrending", hasMoreTrending);
        } catch (Exception ignored) {
        }
        return o;
    }

    private static JSONArray toArray(List<MediaItem> items) {
        JSONArray arr = new JSONArray();
        for (MediaItem item : items) {
            arr.put(item.toJson());
        }
        return arr;
    }

    private static void fillFromArray(JSONArray arr, List<MediaItem> out) {
        if (arr == null) {
            return;
        }
        for (int i = 0; i < arr.length(); i++) {
            JSONObject item = arr.optJSONObject(i);
            if (item != null) {
                out.add(MediaItem.fromJson(item));
            }
        }
    }

    public static ListsData fromJson(JSONObject o) {
        ListsData d = new ListsData();
        d.savedAt = o.optLong("savedAt", 0L);
        d.trendingMoviePage = Math.max(1, o.optInt("trendingMoviePage", 1));
        d.trendingShowPage = Math.max(1, o.optInt("trendingShowPage", 1));
        d.hasMoreTrending = o.optBoolean("hasMoreTrending", false);
        fillFromArray(o.optJSONArray("favorites"), d.favorites);
        fillFromArray(o.optJSONArray("watchlist"), d.watchlist);
        fillFromArray(o.optJSONArray("trending"), d.trending);
        return d;
    }
}
