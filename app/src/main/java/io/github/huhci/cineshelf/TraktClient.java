package io.github.huhci.cineshelf;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Trakt API client: OAuth device flow, token refresh, watched lists, stats, favorites,
 * watchlist, trending and media details. All methods are blocking and must be called from
 * a background thread.
 */
public final class TraktClient {

    public static final String DEFAULT_REDIRECT_URI = "urn:ietf:wg:oauth:2.0:oob";

    /** CineShelf's own Trakt application (public client: device flow needs no secret). */
    public static final String BUILT_IN_CLIENT_ID = "9H7VuWll2S4giwxH_G5zcSE5GkbBi6SuEXSXbArM7xU";

    private static final int MOVIE_PAGE_LIMIT = 250;
    // extended=full,progress is capped at 100 items per page by Trakt.
    private static final int SHOW_PAGE_LIMIT = 100;
    private static final int LIST_PAGE_LIMIT = 100;
    private static final int TRENDING_PAGE_LIMIT = 15;
    private static final int MAX_PAGES = 200;

    public interface ProgressListener {
        void onProgress(String message);
    }

    public static final class UserInfo {
        public final String username;
        public final String slug;
        public final boolean vip;
        public final String avatarUrl;

        public UserInfo(String username, String slug, boolean vip, String avatarUrl) {
            this.username = username == null ? "" : username;
            this.slug = slug == null ? "" : slug;
            this.vip = vip;
            this.avatarUrl = avatarUrl == null ? "" : avatarUrl;
        }
    }

    /** One season together with the poster URL Trakt provides for it. */
    public static final class SeasonPoster {
        public final int number;
        public final String title;
        public final int episodeCount;
        public final String posterUrl;

        SeasonPoster(int number, String title, int episodeCount, String posterUrl) {
            this.number = number;
            this.title = title == null ? "" : title;
            this.episodeCount = episodeCount;
            this.posterUrl = posterUrl == null ? "" : posterUrl;
        }
    }

    private final Prefs prefs;

    public TraktClient(Prefs prefs) {
        this.prefs = prefs;
    }

    // ---------------------------------------------------------------------
    // OAuth: device flow
    // ---------------------------------------------------------------------

    public DeviceCode startDeviceAuth(String clientId) throws TraktApi.ApiException {
        JSONObject body = new JSONObject();
        try {
            body.put("client_id", clientId);
        } catch (Exception ignored) {
        }
        TraktApi.Response r = TraktApi.postJson(TraktApi.AUTH_BASE + "/oauth/device/code", body);
        if (r.code != 200) {
            if (r.code == 401 || r.code == 403) {
                throw new TraktApi.ApiException(r.code, "invalid_client",
                        I18n.s(R.string.auth_unavailable, r.code));
            }
            throw errorFrom(r);
        }
        JSONObject o = r.jsonObject();
        DeviceCode d = new DeviceCode();
        d.deviceCode = MediaItem.str(o, "device_code");
        d.userCode = MediaItem.str(o, "user_code");
        String url = MediaItem.str(o, "verification_url");
        d.verificationUrl = url.isEmpty() ? "https://auth.trakt.tv/activate" : url;
        d.expiresIn = o.optInt("expires_in", 600);
        d.interval = Math.max(1, o.optInt("interval", 5));
        if (d.deviceCode.isEmpty() || d.userCode.isEmpty()) {
            throw new TraktApi.ApiException(200, "parse_error", I18n.s(R.string.auth_incomplete));
        }
        return d;
    }

    public TokenResponse pollDeviceToken(String clientId, String deviceCode) throws TraktApi.ApiException {
        JSONObject body = new JSONObject();
        try {
            body.put("code", deviceCode);
            body.put("client_id", clientId);
        } catch (Exception ignored) {
        }
        TraktApi.Response r = TraktApi.postJson(TraktApi.AUTH_BASE + "/oauth/device/token", body);
        if (r.code == 200) {
            return parseToken(r.jsonObject());
        }
        switch (r.code) {
            case 400:
                throw new TraktApi.ApiException(400, "pending", I18n.s(R.string.auth_waiting));
            case 404:
                throw new TraktApi.ApiException(404, "invalid_code", I18n.s(R.string.auth_invalid_code));
            case 409:
                throw new TraktApi.ApiException(409, "already_used", I18n.s(R.string.auth_code_used));
            case 410:
                throw new TraktApi.ApiException(410, "expired", I18n.s(R.string.auth_expired));
            case 418:
                throw new TraktApi.ApiException(418, "denied", I18n.s(R.string.auth_denied));
            case 429:
                throw new TraktApi.ApiException(429, "slow_down", I18n.s(R.string.auth_rate_limited), 5);
            default:
                throw errorFrom(r);
        }
    }

    public TokenResponse refreshTokens(String clientId, String refreshToken, String redirectUri)
            throws TraktApi.ApiException {
        JSONObject body = new JSONObject();
        try {
            body.put("refresh_token", refreshToken);
            body.put("client_id", clientId);
            body.put("grant_type", "refresh_token");
            if (redirectUri != null && !redirectUri.isEmpty()) {
                body.put("redirect_uri", redirectUri);
            }
        } catch (Exception ignored) {
        }
        TraktApi.Response r = TraktApi.postJson(TraktApi.AUTH_BASE + "/oauth/token", body);
        if (r.code == 200) {
            return parseToken(r.jsonObject());
        }
        if (r.code == 400 || r.code == 401 || r.code == 403) {
            throw new TraktApi.ApiException(401, "session_expired", I18n.s(R.string.session_expired));
        }
        throw errorFrom(r);
    }

    public void revoke(String token, String clientId) {
        if (token == null || token.isEmpty() || clientId == null || clientId.isEmpty()) {
            return;
        }
        try {
            JSONObject body = new JSONObject();
            body.put("token", token);
            body.put("client_id", clientId);
            TraktApi.postJson(TraktApi.AUTH_BASE + "/oauth/revoke", body);
        } catch (Exception ignored) {
            // Revoking is best effort; local credentials are cleared either way.
        }
    }

    private TokenResponse parseToken(JSONObject o) throws TraktApi.ApiException {
        TokenResponse t = new TokenResponse();
        t.accessToken = MediaItem.str(o, "access_token");
        t.refreshToken = MediaItem.str(o, "refresh_token");
        t.tokenType = MediaItem.str(o, "token_type");
        t.scope = MediaItem.str(o, "scope");
        t.expiresIn = o.optLong("expires_in", 0L);
        t.createdAt = o.optLong("created_at", 0L);
        if (t.accessToken.isEmpty()) {
            throw new TraktApi.ApiException(200, "parse_error", I18n.s(R.string.missing_token));
        }
        return t;
    }

    // ---------------------------------------------------------------------
    // Authenticated requests with single-use refresh token handling
    // ---------------------------------------------------------------------

    private Map<String, String> apiHeaders(String clientId, String accessToken) {
        Map<String, String> h = new HashMap<>();
        h.put("Content-Type", "application/json");
        h.put("trakt-api-version", "2");
        h.put("trakt-api-key", clientId);
        if (accessToken != null && !accessToken.isEmpty()) {
            h.put("Authorization", "Bearer " + accessToken);
        }
        return h;
    }

    private synchronized String ensureFreshAccessToken() throws TraktApi.ApiException {
        String token = prefs.getAccessToken();
        if (token.isEmpty()) {
            throw new TraktApi.ApiException(401, "session_expired", I18n.s(R.string.session_expired));
        }
        long expiresAt = prefs.getExpiresAt();
        long now = System.currentTimeMillis() / 1000L;
        if (expiresAt > 0 && now + 3600L >= expiresAt) {
            if (!prefs.getRefreshToken().isEmpty()) {
                refreshSessionLocked();
                token = prefs.getAccessToken();
            } else if (now >= expiresAt) {
                throw new TraktApi.ApiException(401, "session_expired", I18n.s(R.string.session_expired));
            }
        }
        if (token.isEmpty()) {
            throw new TraktApi.ApiException(401, "session_expired", I18n.s(R.string.session_expired));
        }
        return token;
    }

    private void refreshSessionLocked() throws TraktApi.ApiException {
        String refresh = prefs.getRefreshToken();
        if (refresh.isEmpty()) {
            throw new TraktApi.ApiException(401, "session_expired", I18n.s(R.string.session_expired));
        }
        TokenResponse t = refreshTokens(prefs.getClientId(), refresh, prefs.getRedirectUri());
        if (t.refreshToken.isEmpty()) {
            t.refreshToken = refresh;
        }
        prefs.saveRefreshed(t);
    }

    private synchronized boolean refreshAfterUnauthorized(String usedToken) throws TraktApi.ApiException {
        if (prefs.getRefreshToken().isEmpty()) {
            return false;
        }
        if (!usedToken.equals(prefs.getAccessToken())) {
            // Another request already rotated the token pair.
            return true;
        }
        refreshSessionLocked();
        return true;
    }

    private TraktApi.Response authedGet(String path) throws TraktApi.ApiException {
        String token = ensureFreshAccessToken();
        TraktApi.Response r = TraktApi.get(TraktApi.API_BASE + path, apiHeaders(prefs.getClientId(), token));
        if (r.code == 401) {
            boolean refreshed = refreshAfterUnauthorized(token);
            if (refreshed) {
                r = TraktApi.get(TraktApi.API_BASE + path, apiHeaders(prefs.getClientId(), prefs.getAccessToken()));
            }
            if (r.code == 401) {
                throw new TraktApi.ApiException(401, "session_expired", I18n.s(R.string.session_expired));
            }
        }
        if (r.code < 200 || r.code >= 300) {
            throw errorFrom(r);
        }
        return r;
    }

    private TraktApi.ApiException errorFrom(TraktApi.Response r) {
        String serverMessage = "";
        try {
            JSONObject o = new JSONObject(r.body);
            serverMessage = MediaItem.str(o, "error_description");
            if (serverMessage.isEmpty()) {
                serverMessage = MediaItem.str(o, "message");
            }
            if (serverMessage.isEmpty()) {
                serverMessage = MediaItem.str(o, "error");
            }
        } catch (Exception ignored) {
        }

        String code;
        String msg;
        if (r.code == 401) {
            code = "unauthorized";
            msg = I18n.s(R.string.session_expired);
        } else if (r.code == 403) {
            code = "forbidden";
            msg = I18n.s(R.string.forbidden);
        } else if (r.code == 429) {
            code = "rate_limited";
            msg = I18n.s(R.string.rate_limited);
        } else if (r.code == 420) {
            code = "account_limit";
            msg = I18n.s(R.string.account_limit);
        } else if (r.code >= 500) {
            code = "server_error";
            msg = I18n.s(R.string.server_unavailable, r.code);
        } else if (!serverMessage.isEmpty()) {
            code = "http_" + r.code;
            msg = serverMessage;
        } else {
            code = "http_" + r.code;
            msg = I18n.s(R.string.http_failed, r.code);
        }

        int retryAfter = 0;
        String ra = r.header("retry-after");
        if (ra != null) {
            try {
                retryAfter = Integer.parseInt(ra.trim());
            } catch (Exception ignored) {
            }
        }
        return new TraktApi.ApiException(r.code, code, msg, retryAfter);
    }

    // ---------------------------------------------------------------------
    // Account & statistics
    // ---------------------------------------------------------------------

    public UserInfo fetchCurrentUser() throws TraktApi.ApiException {
        JSONObject settings = authedGet("/users/settings").jsonObject();
        return parseUser(settings);
    }

    private UserInfo parseUser(JSONObject settings) throws TraktApi.ApiException {
        JSONObject user = settings.optJSONObject("user");
        if (user == null) {
            throw new TraktApi.ApiException(200, "parse_error", I18n.s(R.string.parse_error));
        }
        String slug = "";
        JSONObject ids = user.optJSONObject("ids");
        if (ids != null) {
            slug = MediaItem.str(ids, "slug");
        }
        JSONObject images = user.optJSONObject("images");
        JSONObject avatar = images == null ? null : images.optJSONObject("avatar");
        return new UserInfo(MediaItem.str(user, "username"), slug, user.optBoolean("vip", false),
                avatar == null ? "" : MediaItem.str(avatar, "full"));
    }

    /** Reads the all-time play count visible in Trakt stats. */
    public long fetchStatsPlays() throws TraktApi.ApiException {
        JSONObject o = authedGet("/users/" + userId() + "/stats").jsonObject();
        long total = o.optLong("plays", 0L);
        JSONObject movies = o.optJSONObject("movies");
        JSONObject episodes = o.optJSONObject("episodes");
        if (total <= 0) {
            total = (movies == null ? 0L : movies.optLong("plays", 0L))
                    + (episodes == null ? 0L : episodes.optLong("plays", 0L));
        }
        return Math.max(0L, total);
    }

    private String userId() {
        String slug = prefs.getUserSlug();
        return slug == null || slug.isEmpty() ? "me" : urlEncode(slug);
    }

    // ---------------------------------------------------------------------
    // Watched lists (library)
    // ---------------------------------------------------------------------

    public List<MediaItem> fetchWatchedMovies(ProgressListener listener) throws TraktApi.ApiException {
        Map<String, MediaItem> unique = new LinkedHashMap<>();
        for (int page = 1; page <= MAX_PAGES; page++) {
            if (listener != null) {
                listener.onProgress(I18n.s(R.string.sync_movies_page, page));
            }
            String path = "/sync/watched/movies?extended=full&page=" + page + "&limit=" + MOVIE_PAGE_LIMIT;
            TraktApi.Response r = authedGet(path);
            JSONArray arr = parseArray(r);
            if (arr.length() == 0) {
                break;
            }
            boolean added = false;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject entry = arr.optJSONObject(i);
                if (entry == null) {
                    continue;
                }
                MediaItem m = parseMovieEntry(entry);
                if (m != null) {
                    unique.put(mediaKey(m), m);
                    added = true;
                }
            }
            int pageCount = intHeader(r, "x-pagination-page-count");
            if (pageCount > 0 && page >= pageCount) {
                break;
            }
            if (pageCount <= 0 && arr.length() < MOVIE_PAGE_LIMIT) {
                break;
            }
            if (!added) {
                break;
            }
        }
        return new ArrayList<>(unique.values());
    }

    public List<MediaItem> fetchWatchedShows(ProgressListener listener) throws TraktApi.ApiException {
        Map<String, MediaItem> unique = new LinkedHashMap<>();
        for (int page = 1; page <= MAX_PAGES; page++) {
            if (listener != null) {
                listener.onProgress(I18n.s(R.string.sync_shows_page, page));
            }
            // extended=full,progress returns metadata + season/episode progress; specials=true keeps season 0.
            String path = "/sync/watched/shows?extended=full,progress&specials=true&page=" + page
                    + "&limit=" + SHOW_PAGE_LIMIT;
            TraktApi.Response r = authedGet(path);
            JSONArray arr = parseArray(r);
            if (arr.length() == 0) {
                break;
            }
            boolean added = false;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject entry = arr.optJSONObject(i);
                if (entry == null) {
                    continue;
                }
                MediaItem s = parseShowEntry(entry);
                if (s != null) {
                    unique.put(mediaKey(s), s);
                    added = true;
                }
            }
            int pageCount = intHeader(r, "x-pagination-page-count");
            if (pageCount > 0 && page >= pageCount) {
                break;
            }
            if (pageCount <= 0 && arr.length() < SHOW_PAGE_LIMIT) {
                break;
            }
            if (!added) {
                break;
            }
        }
        return new ArrayList<>(unique.values());
    }

    // ---------------------------------------------------------------------
    // Favorites, watchlist & trending (Lists screen)
    // ---------------------------------------------------------------------

    public List<MediaItem> fetchFavorites(ProgressListener listener) throws TraktApi.ApiException {
        return fetchUserList("/users/" + userId() + "/favorites?extended=full", I18n.s(R.string.sync_favorites), listener);
    }

    public List<MediaItem> fetchWatchlist(ProgressListener listener) throws TraktApi.ApiException {
        return fetchUserList("/users/" + userId() + "/watchlist?extended=full", I18n.s(R.string.sync_watchlist), listener);
    }

    /**
     * Fetches a paginated mixed list (movies + shows). Newer Trakt responses return both media
     * types from the untyped favorites/watchlist endpoints, so each entry's "movie"/"show" key
     * decides the type.
     */
    private List<MediaItem> fetchUserList(String basePath, String label, ProgressListener listener)
            throws TraktApi.ApiException {
        Map<String, MediaItem> unique = new LinkedHashMap<>();
        for (int page = 1; page <= MAX_PAGES; page++) {
            if (listener != null) {
                listener.onProgress(I18n.s(R.string.sync_page, label, page));
            }
            String sep = basePath.contains("?") ? "&" : "?";
            String path = basePath + sep + "page=" + page + "&limit=" + LIST_PAGE_LIMIT;
            TraktApi.Response r = authedGet(path);
            JSONArray arr = parseArray(r);
            if (arr.length() == 0) {
                break;
            }
            boolean added = false;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject entry = arr.optJSONObject(i);
                if (entry == null) {
                    continue;
                }
                MediaItem item = parseListEntry(entry);
                if (item != null) {
                    String key = (item.isShow() ? "s:" : "m:") + mediaKey(item);
                    if (!unique.containsKey(key)) {
                        unique.put(key, item);
                    }
                    added = true;
                }
            }
            int pageCount = intHeader(r, "x-pagination-page-count");
            if (pageCount > 0 && page >= pageCount) {
                break;
            }
            if (pageCount <= 0 && arr.length() < LIST_PAGE_LIMIT) {
                break;
            }
            if (!added) {
                break;
            }
        }
        return new ArrayList<>(unique.values());
    }

    public static final class TrendingBatch {
        public final List<MediaItem> items;
        public final int nextMoviePage;
        public final int nextShowPage;
        public final boolean hasMore;

        TrendingBatch(List<MediaItem> items, int nextMoviePage, int nextShowPage, boolean hasMore) {
            this.items = items;
            this.nextMoviePage = nextMoviePage;
            this.nextShowPage = nextShowPage;
            this.hasMore = hasMore;
        }
    }

    /** Fetches a small page from each Trakt trending feed and merges it by watcher count. */
    public List<MediaItem> fetchTrending(ProgressListener listener) throws TraktApi.ApiException {
        return fetchTrendingBatch(1, 1, listener).items;
    }

    public TrendingBatch fetchTrendingBatch(int moviePage, int showPage, ProgressListener listener)
            throws TraktApi.ApiException {
        Map<String, MediaItem> unique = new LinkedHashMap<>();
        if (listener != null) {
            listener.onProgress(I18n.s(R.string.sync_trending));
        }
        boolean moreMovies = collectTrendingPage("/movies/trending?extended=full", moviePage, unique, listener);
        boolean moreShows = collectTrendingPage("/shows/trending?extended=full", showPage, unique, listener);
        List<MediaItem> merged = new ArrayList<>(unique.values());
        Collections.sort(merged, new Comparator<MediaItem>() {
            @Override
            public int compare(MediaItem a, MediaItem b) {
                int c = Long.compare(b.watchers, a.watchers);
                if (c != 0) {
                    return c;
                }
                return Double.compare(b.rating, a.rating);
            }
        });
        return new TrendingBatch(merged, moreMovies ? moviePage + 1 : moviePage,
                moreShows ? showPage + 1 : showPage, moreMovies || moreShows);
    }

    private boolean collectTrendingPage(String basePath, int page, Map<String, MediaItem> out,
                                        ProgressListener listener) throws TraktApi.ApiException {
        if (listener != null) listener.onProgress(I18n.s(R.string.trending_page, page));
        String path = basePath + "&page=" + page + "&limit=" + TRENDING_PAGE_LIMIT;
        TraktApi.Response response = authedGet(path);
        JSONArray entries = parseArray(response);
        for (int i = 0; i < entries.length(); i++) {
            JSONObject entry = entries.optJSONObject(i);
            if (entry == null) continue;
            long watchers = entry.optLong("watchers", 0L);
            JSONObject movie = entry.optJSONObject("movie");
            JSONObject show = entry.optJSONObject("show");
            MediaItem item = null;
            if (movie != null) {
                item = new MediaItem();
                item.type = MediaItem.TYPE_MOVIE;
                fillBase(item, movie);
            } else if (show != null) {
                item = new MediaItem();
                item.type = MediaItem.TYPE_SHOW;
                fillBase(item, show);
            }
            if (item != null) {
                item.watchers = watchers;
                String key = (item.isShow() ? "s:" : "m:") + mediaKey(item);
                if (!out.containsKey(key)) out.put(key, item);
            }
        }
        int pageCount = intHeader(response, "x-pagination-page-count");
        return pageCount > 0 ? page < pageCount : entries.length() == TRENDING_PAGE_LIMIT;
    }

    private MediaItem parseListEntry(JSONObject entry) {
        JSONObject movie = entry.optJSONObject("movie");
        JSONObject show = entry.optJSONObject("show");
        MediaItem item = null;
        if (movie != null) {
            item = new MediaItem();
            item.type = MediaItem.TYPE_MOVIE;
            fillBase(item, movie);
        } else if (show != null) {
            item = new MediaItem();
            item.type = MediaItem.TYPE_SHOW;
            fillBase(item, show);
        }
        return item;
    }

    // ---------------------------------------------------------------------
    // Parsing helpers
    // ---------------------------------------------------------------------

    private JSONArray parseArray(TraktApi.Response r) throws TraktApi.ApiException {
        try {
            return new JSONArray(r.body);
        } catch (Exception e) {
            throw new TraktApi.ApiException(r.code, "parse_error", I18n.s(R.string.parse_error));
        }
    }

    private static int intHeader(TraktApi.Response r, String name) {
        String v = r.header(name);
        if (v == null) {
            return -1;
        }
        try {
            return Integer.parseInt(v.trim());
        } catch (Exception e) {
            return -1;
        }
    }

    private static String mediaKey(MediaItem m) {
        if (m.traktId > 0) {
            return "id:" + m.traktId;
        }
        if (!m.slug.isEmpty()) {
            return "slug:" + m.slug;
        }
        return "title:" + m.title + ":" + m.year;
    }

    private MediaItem parseMovieEntry(JSONObject entry) {
        JSONObject movie = entry.optJSONObject("movie");
        if (movie == null) {
            return null;
        }
        MediaItem m = new MediaItem();
        m.type = MediaItem.TYPE_MOVIE;
        fillBase(m, movie);
        m.plays = entry.optInt("plays", 1);
        m.lastWatchedAt = MediaItem.str(entry, "last_watched_at");
        return m;
    }

    private MediaItem parseShowEntry(JSONObject entry) {
        JSONObject show = entry.optJSONObject("show");
        if (show == null) {
            return null;
        }
        MediaItem s = new MediaItem();
        s.type = MediaItem.TYPE_SHOW;
        fillBase(s, show);
        s.plays = entry.optInt("plays", 0);
        s.lastWatchedAt = MediaItem.str(entry, "last_watched_at");

        // Since the 2026 watched API changes, seasons are a sibling of "show" in each entry.
        // Fall back to show.seasons for compatibility with the older payload shape.
        JSONArray seasons = entry.optJSONArray("seasons");
        if (seasons == null) {
            seasons = show.optJSONArray("seasons");
        }
        int episodes = 0;
        int seasonsWatched = 0;
        if (seasons != null) {
            for (int i = 0; i < seasons.length(); i++) {
                JSONObject season = seasons.optJSONObject(i);
                if (season == null) {
                    continue;
                }
                JSONArray eps = season.optJSONArray("episodes");
                if (eps == null) {
                    continue;
                }
                int watchedInSeason = 0;
                for (int j = 0; j < eps.length(); j++) {
                    JSONObject ep = eps.optJSONObject(j);
                    if (ep != null && ep.optInt("plays", 0) > 0) {
                        episodes++;
                        watchedInSeason++;
                    }
                }
                if (watchedInSeason > 0) {
                    seasonsWatched++;
                }
            }
        }
        s.episodesWatched = episodes;
        s.seasonsWatched = seasonsWatched;
        return s;
    }

    private void fillBase(MediaItem m, JSONObject obj) {
        m.title = MediaItem.str(obj, "title");
        m.year = obj.optInt("year", 0);
        m.overview = MediaItem.str(obj, "overview");
        m.rating = safeRating(obj.optDouble("rating", 0d));
        m.runtime = obj.optInt("runtime", 0);
        m.status = MediaItem.str(obj, "status");
        m.network = MediaItem.str(obj, "network");
        m.certification = MediaItem.str(obj, "certification");
        m.airedEpisodes = obj.optInt("aired_episodes", 0);

        JSONObject ids = obj.optJSONObject("ids");
        if (ids != null) {
            m.traktId = ids.optLong("trakt", 0L);
            m.slug = MediaItem.str(ids, "slug");
            m.imdbId = MediaItem.str(ids, "imdb");
        }

        m.genres.clear();
        JSONArray genres = obj.optJSONArray("genres");
        if (genres != null) {
            for (int i = 0; i < genres.length(); i++) {
                String g = genres.optString(i, "");
                if (!g.isEmpty()) {
                    m.genres.add(g);
                }
            }
        }

        String poster = extractPoster(obj.optJSONObject("images"));
        if (!poster.isEmpty()) {
            m.posterPath = poster;
        }
    }

    private static double safeRating(double r) {
        return Double.isNaN(r) || Double.isInfinite(r) ? 0d : r;
    }

    // ---------------------------------------------------------------------
    // Details & posters
    // ---------------------------------------------------------------------

    public JSONObject fetchMediaDetail(MediaItem item) throws TraktApi.ApiException {
        String key;
        if (item.traktId > 0) {
            key = String.valueOf(item.traktId);
        } else {
            key = urlEncode(item.slug);
        }
        if (key.isEmpty()) {
            throw new TraktApi.ApiException(400, "bad_request", I18n.s(R.string.missing_trakt_id));
        }
        String path = (item.isShow() ? "/shows/" : "/movies/") + key + "?extended=full";
        return authedGet(path).jsonObject();
    }

    public JSONObject fetchMediaTranslation(MediaItem item) throws TraktApi.ApiException {
        String key = item.traktId > 0 ? String.valueOf(item.traktId) : urlEncode(item.slug);
        String language = I18n.traktLanguage();
        String path = (item.isShow() ? "/shows/" : "/movies/") + key + "/translations?language=" + language;
        TraktApi.Response response = authedGet(path);
        try {
            JSONArray translations = new JSONArray(response.body);
            JSONObject fallback = null;
            for (int i = 0; i < translations.length(); i++) {
                JSONObject translation = translations.optJSONObject(i);
                if (translation == null || !language.equalsIgnoreCase(MediaItem.str(translation, "language"))) continue;
                String country = MediaItem.str(translation, "country");
                if (I18n.chinese() && "cn".equalsIgnoreCase(country)) return translation;
                if (!I18n.chinese() && ("us".equalsIgnoreCase(country) || "gb".equalsIgnoreCase(country))) {
                    return translation;
                }
                if (fallback == null) fallback = translation;
            }
            return fallback;
        } catch (Exception e) {
            throw new TraktApi.ApiException(response.code, "parse_error", I18n.s(R.string.parse_error));
        }
    }

    /**
     * Reads every season of a show from Trakt and keeps the ones that ship a poster.
     * The seasons endpoint is public, so it works with only the API key (including demo mode).
     */
    public List<SeasonPoster> fetchShowSeasons(MediaItem show) throws TraktApi.ApiException {
        if (show == null) {
            throw new TraktApi.ApiException(400, "bad_request", I18n.s(R.string.missing_trakt_id));
        }
        // Prefer the canonical Trakt slug: it is reliable for both real data and the demo
        // library's sample shows (whose numeric IDs are placeholders).
        String slug = show.slug == null ? "" : show.slug.trim();
        String key;
        if (!slug.isEmpty() && !slug.startsWith("demo-")) {
            key = urlEncode(slug);
        } else {
            key = show.traktId > 0 ? String.valueOf(show.traktId) : "";
        }
        if (key.isEmpty()) {
            throw new TraktApi.ApiException(400, "bad_request", I18n.s(R.string.missing_trakt_id));
        }
        String clientId = prefs.getClientId();
        if (clientId == null || clientId.trim().isEmpty()) {
            clientId = BUILT_IN_CLIENT_ID;
        }
        TraktApi.Response response = TraktApi.get(
                TraktApi.API_BASE + "/shows/" + key + "/seasons?extended=full",
                apiHeaders(clientId, ""));
        if (response.code < 200 || response.code >= 300) {
            throw errorFrom(response);
        }
        List<SeasonPoster> seasons = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(response.body);
            for (int i = 0; i < array.length(); i++) {
                JSONObject season = array.optJSONObject(i);
                if (season == null) {
                    continue;
                }
                int number = season.optInt("number", -1);
                if (number < 0) {
                    continue;
                }
                String poster = extractPoster(season.optJSONObject("images"));
                if (poster.isEmpty()) {
                    continue;
                }
                seasons.add(new SeasonPoster(number, MediaItem.str(season, "title"),
                        season.optInt("episode_count", 0), poster));
            }
        } catch (Exception e) {
            throw new TraktApi.ApiException(response.code, "parse_error", I18n.s(R.string.parse_error));
        }
        Collections.sort(seasons, new Comparator<SeasonPoster>() {
            @Override
            public int compare(SeasonPoster a, SeasonPoster b) {
                return Integer.compare(a.number, b.number);
            }
        });
        return seasons;
    }

    /** Merges a full movie/show detail payload into an existing item. */
    public static void applyDetailJson(MediaItem item, JSONObject detail) {
        if (item == null || detail == null) {
            return;
        }
        String title = MediaItem.str(detail, "title");
        if (!title.isEmpty()) {
            item.title = title;
        }
        String overview = MediaItem.str(detail, "overview");
        if (!overview.isEmpty()) {
            item.overview = overview;
        }
        double rating = safeRating(detail.optDouble("rating", 0d));
        if (rating > 0) {
            item.rating = rating;
        }
        int runtime = detail.optInt("runtime", 0);
        if (runtime > 0) {
            item.runtime = runtime;
        }
        int year = detail.optInt("year", 0);
        if (year > 0) {
            item.year = year;
        }
        String status = MediaItem.str(detail, "status");
        if (!status.isEmpty()) {
            item.status = status;
        }
        String network = MediaItem.str(detail, "network");
        if (!network.isEmpty()) {
            item.network = network;
        }
        String cert = MediaItem.str(detail, "certification");
        if (!cert.isEmpty()) {
            item.certification = cert;
        }
        int aired = detail.optInt("aired_episodes", 0);
        if (aired > 0) {
            item.airedEpisodes = aired;
        }
        JSONArray genres = detail.optJSONArray("genres");
        if (genres != null && genres.length() > 0) {
            List<String> list = new ArrayList<>();
            for (int i = 0; i < genres.length(); i++) {
                String g = genres.optString(i, "");
                if (!g.isEmpty()) {
                    list.add(g);
                }
            }
            if (!list.isEmpty()) {
                item.genres = list;
            }
        }
        String poster = extractPoster(detail.optJSONObject("images"));
        if (!poster.isEmpty()) {
            item.posterPath = poster;
        }
        item.detailLoaded = true;
        item.detailFailed = false;
    }

    private static String extractPoster(JSONObject images) {
        if (images == null) {
            return "";
        }
        JSONArray posters = images.optJSONArray("poster");
        if (posters == null || posters.length() == 0) {
            return "";
        }
        String fallback = "";
        for (int i = 0; i < posters.length(); i++) {
            String raw = posters.optString(i, "");
            if (raw == null || raw.trim().isEmpty()) {
                continue;
            }
            String normalized = normalizeImageUrl(raw);
            if (fallback.isEmpty()) {
                fallback = normalized;
            }
            if (raw.contains("/medium/")) {
                return normalized;
            }
        }
        return fallback;
    }

    private static String normalizeImageUrl(String raw) {
        String u = raw.trim();
        if (u.startsWith("//")) {
            return "https:" + u;
        }
        if (!u.startsWith("http://") && !u.startsWith("https://")) {
            return "https://" + u;
        }
        return u;
    }

    private static String urlEncode(String s) {
        if (s == null) {
            return "";
        }
        try {
            return URLEncoder.encode(s, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            return s;
        }
    }
}
