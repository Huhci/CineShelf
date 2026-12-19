package io.github.huhci.cineshelf;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/** Coordinates Trakt syncs, caches and lazy per-title detail loading. */
public final class Repository {

    private static volatile Repository instance;
    private static volatile long lastLibrarySyncAt = 0L;
    private static volatile long lastListsSyncAt = 0L;

    private final Context app;
    private final Prefs prefs;
    private final TraktClient client;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newCachedThreadPool(namedFactory("trakt-io"));
    private final ExecutorService detailExecutor = Executors.newSingleThreadExecutor(namedFactory("trakt-detail"));
    // Translations run on their own small pool so a wall of poster cells cannot starve
    // detail fetches (and vice versa) behind one single thread.
    private final ExecutorService translationExecutor = Executors.newFixedThreadPool(3, namedFactory("trakt-translation"));
    private final Map<String, List<DetailsCallback>> detailWaiters = new HashMap<>();
    private final Map<String, List<Object[]>> translationWaiters = new HashMap<>();
    private final Map<String, List<TraktClient.SeasonPoster>> seasonCache = new HashMap<>();
    private final AtomicInteger sessionGeneration = new AtomicInteger(0);
    private final Object cacheLock = new Object();
    private volatile LibraryData lastLibraryData;

    public interface LibraryCallback {
        void onSuccess(LibraryData data);

        void onError(Exception e, LibraryData cached);
    }

    public interface ListsCallback {
        void onSuccess(ListsData data);

        void onError(Exception e, ListsData cached);
    }

    public interface ProgressCallback {
        void onProgress(String message);
    }

    public interface CacheCallback {
        void onCache(LibraryData data);
    }

    public interface ListsCacheCallback {
        void onCache(ListsData data);
    }

    public interface DetailsCallback {
        void onDetails(MediaItem item, boolean changed);
    }

    public interface SeasonsCallback {
        void onLoaded(List<TraktClient.SeasonPoster> seasons, Exception error);
    }

    public interface TrendingCallback {
        void onLoaded(boolean changed, Exception error);
    }

    public interface DoneCallback {
        void onDone();
    }

    private Repository(Context context) {
        app = context.getApplicationContext();
        prefs = new Prefs(app);
        client = new TraktClient(prefs);
    }

    public static Repository get(Context context) {
        if (instance == null) {
            synchronized (Repository.class) {
                if (instance == null) {
                    instance = new Repository(context);
                }
            }
        }
        return instance;
    }

    public boolean librarySyncedWithin(long millis) {
        return lastLibrarySyncAt > 0 && System.currentTimeMillis() - lastLibrarySyncAt < millis;
    }

    public boolean listsSyncedWithin(long millis) {
        return lastListsSyncAt > 0 && System.currentTimeMillis() - lastListsSyncAt < millis;
    }

    private static ThreadFactory namedFactory(final String prefix) {
        final AtomicInteger count = new AtomicInteger(1);
        return new ThreadFactory() {
            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, prefix + "-" + count.getAndIncrement());
                t.setDaemon(true);
                return t;
            }
        };
    }

    public void loadCachedLibrary(final CacheCallback cb) {
        io.execute(new Runnable() {
            @Override
            public void run() {
                final LibraryData data;
                if (prefs.isDemo()) {
                    data = null;
                } else {
                    synchronized (cacheLock) {
                        data = Caches.readLibrary(app);
                    }
                }
                lastLibraryData = data;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        cb.onCache(data);
                    }
                });
            }
        });
    }

    public void loadCachedLists(final ListsCacheCallback cb) {
        io.execute(new Runnable() {
            @Override
            public void run() {
                final ListsData data;
                if (prefs.isDemo()) {
                    data = null;
                } else {
                    synchronized (cacheLock) {
                        data = Caches.readLists(app);
                    }
                }
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        cb.onCache(data);
                    }
                });
            }
        });
    }

    /** Fetches watched movies/shows and official stats (or falls back to a local estimate). */
    public void syncLibrary(final ProgressCallback progress, final LibraryCallback callback) {
        if (prefs.isDemo()) {
            final LibraryData demo = DemoData.create();
            lastLibraryData = demo;
            main.post(new Runnable() {
                @Override
                public void run() {
                    callback.onSuccess(demo);
                }
            });
            return;
        }
        final int generation = sessionGeneration.get();
        io.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    postProgress(progress, I18n.s(R.string.verify_account));
                    if (generation != sessionGeneration.get()) {
                        return;
                    }
                    TraktClient.UserInfo user = client.fetchCurrentUser();
                    prefs.saveIdentity(user.username, user.slug, user.vip, user.avatarUrl);

                    TraktClient.ProgressListener listener = new TraktClient.ProgressListener() {
                        @Override
                        public void onProgress(String message) {
                            postProgress(progress, message);
                        }
                    };
                    List<MediaItem> movies = client.fetchWatchedMovies(listener);
                    if (generation != sessionGeneration.get()) {
                        return;
                    }
                    List<MediaItem> shows = client.fetchWatchedShows(listener);
                    if (generation != sessionGeneration.get()) {
                        return;
                    }

                    final LibraryData data = new LibraryData();
                    data.movies.addAll(movies);
                    data.shows.addAll(shows);
                    data.username = user.username;
                    data.userSlug = user.slug;
                    data.vip = user.vip;
                    data.savedAt = System.currentTimeMillis();
                    lastLibraryData = data;

                    postProgress(progress, I18n.s(R.string.read_stats));
                    try {
                        long plays = client.fetchStatsPlays();
                        if (plays > 0) {
                            data.plays = plays;
                            data.playsOfficial = true;
                        }
                    } catch (Exception ignored) {
                        // Watched-list play counts provide a local fallback.
                    }
                    if (generation != sessionGeneration.get()) {
                        return;
                    }

                    synchronized (cacheLock) {
                        if (generation != sessionGeneration.get()) {
                            return;
                        }
                        Caches.writeLibrary(app, data);
                    }
                    lastLibrarySyncAt = System.currentTimeMillis();

                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            callback.onSuccess(data);
                        }
                    });
                } catch (final Exception e) {
                    if (generation != sessionGeneration.get()) {
                        return;
                    }
                    final LibraryData cached;
                    synchronized (cacheLock) {
                        cached = Caches.readLibrary(app);
                    }
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            callback.onError(e, cached);
                        }
                    });
                }
            }
        });
    }

    /** Fetches favorites, watchlist and trending titles for the Lists screen. */
    public void syncLists(final ProgressCallback progress, final ListsCallback callback) {
        if (prefs.isDemo()) {
            final ListsData demo = DemoData.createLists();
            main.post(new Runnable() {
                @Override
                public void run() {
                    callback.onSuccess(demo);
                }
            });
            return;
        }
        final int generation = sessionGeneration.get();
        io.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    TraktClient.ProgressListener listener = new TraktClient.ProgressListener() {
                        @Override
                        public void onProgress(String message) {
                            postProgress(progress, message);
                        }
                    };
            postProgress(progress, I18n.s(R.string.syncing_lists));
                    if (generation != sessionGeneration.get()) {
                        return;
                    }
                    List<MediaItem> favorites = client.fetchFavorites(listener);
                    if (generation != sessionGeneration.get()) {
                        return;
                    }
                    List<MediaItem> watchlist = client.fetchWatchlist(listener);
                    if (generation != sessionGeneration.get()) {
                        return;
                    }
                    TraktClient.TrendingBatch trending = client.fetchTrendingBatch(1, 1, listener);
                    if (generation != sessionGeneration.get()) {
                        return;
                    }

                    final ListsData data = new ListsData();
                    data.favorites.addAll(favorites);
                    data.watchlist.addAll(watchlist);
                    data.trending.addAll(trending.items);
                    data.trendingMoviePage = trending.nextMoviePage;
                    data.trendingShowPage = trending.nextShowPage;
                    data.hasMoreTrending = trending.hasMore;
                    data.savedAt = System.currentTimeMillis();

                    synchronized (cacheLock) {
                        if (generation != sessionGeneration.get()) {
                            return;
                        }
                        Caches.writeLists(app, data);
                    }
                    lastListsSyncAt = System.currentTimeMillis();

                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            callback.onSuccess(data);
                        }
                    });
                } catch (final Exception e) {
                    if (generation != sessionGeneration.get()) {
                        return;
                    }
                    final ListsData cached;
                    synchronized (cacheLock) {
                        cached = Caches.readLists(app);
                    }
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            callback.onError(e, cached);
                        }
                    });
                }
            }
        });
    }

    /** Fetches the next small pair of Trakt trending pages when the user reaches the list tail. */
    public void loadMoreTrending(final ListsData data, final TrendingCallback callback) {
        if (data == null || prefs.isDemo() || !data.hasMoreTrending) {
            main.post(new Runnable() {
                @Override public void run() { callback.onLoaded(false, null); }
            });
            return;
        }
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    TraktClient.TrendingBatch batch = client.fetchTrendingBatch(
                            data.trendingMoviePage, data.trendingShowPage, null);
                    synchronized (data) {
                        for (MediaItem item : batch.items) {
                            if (!containsMedia(data.trending, item)) data.trending.add(item);
                        }
                        data.trendingMoviePage = batch.nextMoviePage;
                        data.trendingShowPage = batch.nextShowPage;
                        data.hasMoreTrending = batch.hasMore;
                        data.savedAt = System.currentTimeMillis();
                    }
                    synchronized (cacheLock) { Caches.writeLists(app, data); }
                    main.post(new Runnable() {
                        @Override public void run() { callback.onLoaded(true, null); }
                    });
                } catch (final Exception e) {
                    main.post(new Runnable() {
                        @Override public void run() { callback.onLoaded(false, e); }
                    });
                }
            }
        });
    }

    private static boolean containsMedia(List<MediaItem> items, MediaItem candidate) {
        for (MediaItem item : items) {
            if (item.type == candidate.type && ((item.traktId > 0 && item.traktId == candidate.traktId)
                    || (!item.slug.isEmpty() && item.slug.equals(candidate.slug)))) return true;
        }
        return false;
    }

    /** Copies watched counts onto favorite/watchlist/trending instances before showing details. */
    public void enrichWithWatchInfo(MediaItem item) {
        if (item == null) return;
        LibraryData data = lastLibraryData;
        if (data == null) {
            synchronized (cacheLock) { data = Caches.readLibrary(app); }
            if (data != null) lastLibraryData = data;
        }
        if (data == null) return;
        List<MediaItem> watched = item.isShow() ? data.shows : data.movies;
        for (MediaItem source : watched) {
            boolean same = item.traktId > 0 && source.traktId == item.traktId;
            if (!same && !item.slug.isEmpty()) same = item.slug.equals(source.slug);
            if (same) {
                item.plays = source.plays;
                item.lastWatchedAt = source.lastWatchedAt;
                item.episodesWatched = source.episodesWatched;
                item.seasonsWatched = source.seasonsWatched;
                return;
            }
        }
    }

    /** Resolves a Trakt translation for the active UI language; original text remains fallback.
     *  Concurrent requests for the same title (library copy, favorite copy, picker copy, ...)
     *  are coalesced into one network call, and failures are throttled so scrolling a wall of
     *  cells cannot retry the same failing request on every bind. */
    public void ensureTranslation(final MediaItem item, final DetailsCallback callback) {
        final String language = I18n.traktLanguage();
        if (item == null || prefs.isDemo()) return;
        if (item.translationLoaded && language.equals(item.translationLanguage)) return;
        long failedAt = item.translationLastFailedAt;
        if (failedAt > 0 && System.currentTimeMillis() - failedAt < 5L * 60L * 1000L) return;

        final String key = detailKey(item);
        final boolean leader;
        synchronized (translationWaiters) {
            List<Object[]> waiters = translationWaiters.get(key);
            if (waiters != null) {
                waiters.add(new Object[]{item, callback});
                leader = false;
            } else {
                if (item.translationRequested) {
                    // Marked by a caller that bypassed the waiter map; join as a waiter anyway.
                    waiters = new ArrayList<>();
                    waiters.add(new Object[]{item, callback});
                    translationWaiters.put(key, waiters);
                    leader = false;
                } else {
                    waiters = new ArrayList<>();
                    waiters.add(new Object[]{item, callback});
                    translationWaiters.put(key, waiters);
                    leader = true;
                }
            }
        }
        if (!leader) return;
        item.translationRequested = true;
        translationExecutor.execute(new Runnable() {
            @Override public void run() {
                boolean changed = false;
                boolean failed = false;
                String translatedTitle = "";
                String translatedOverview = "";
                String cachedPoster = "";
                try {
                    JSONObject cached = Caches.readDetail(app, item);
                    if (cached != null && cached.optBoolean("translationLoaded", false)
                            && language.equals(cached.optString("language", ""))) {
                        translatedTitle = MediaItem.str(cached, "title");
                        translatedOverview = MediaItem.str(cached, "overview");
                        cachedPoster = MediaItem.str(cached, "posterPath");
                        changed = !translatedTitle.isEmpty() || !translatedOverview.isEmpty();
                    } else {
                        JSONObject translation = client.fetchMediaTranslation(item);
                        if (translation != null) {
                            translatedTitle = MediaItem.str(translation, "title");
                            translatedOverview = MediaItem.str(translation, "overview");
                            changed = translation != null;
                        }
                        if (!translatedTitle.isEmpty()) item.title = translatedTitle;
                        if (!translatedOverview.isEmpty()) item.overview = translatedOverview;
                        item.translationLanguage = language;
                        item.translationLoaded = true;
                        try {
                            Caches.writeDetail(app, item, item.toDetailCacheJson());
                        } catch (Throwable ignored) { }
                    }
                } catch (Throwable ignored) {
                    // Translation is optional; keep the original Trakt text and throttle retries.
                    failed = true;
                }

                final List<Object[]> waiters;
                synchronized (translationWaiters) {
                    List<Object[]> removed = translationWaiters.remove(key);
                    waiters = removed == null ? new ArrayList<Object[]>() : new ArrayList<>(removed);
                }
                long now = System.currentTimeMillis();
                final boolean didChange = changed;
                final boolean didFail = failed;
                final String applyTitle = translatedTitle;
                final String applyOverview = translatedOverview;
                final String applyPoster = cachedPoster;
                for (Object[] waiter : waiters) {
                    final MediaItem target = (MediaItem) waiter[0];
                    final DetailsCallback waiterCallback = (DetailsCallback) waiter[1];
                    target.translationRequested = false;
                    if (didFail) {
                        target.translationLastFailedAt = now;
                    } else {
                        if (!applyTitle.isEmpty()) target.title = applyTitle;
                        if (!applyOverview.isEmpty()) target.overview = applyOverview;
                        if (!applyPoster.isEmpty()) target.posterPath = applyPoster;
                        target.translationLanguage = language;
                        target.translationLoaded = true;
                        target.translationLastFailedAt = 0L;
                    }
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (waiterCallback != null) {
                                try {
                                    waiterCallback.onDetails(target, didChange && !didFail);
                                } catch (Throwable ignored) { }
                            }
                        }
                    });
                }
            }
        });
    }

    /** Compatibility alias for callers from older builds. */
    public void ensureChinese(final MediaItem item, final DetailsCallback callback) {
        ensureTranslation(item, callback);
    }

    private void postProgress(final ProgressCallback progress, final String message) {
        if (progress == null) {
            return;
        }
        main.post(new Runnable() {
            @Override
            public void run() {
                progress.onProgress(message);
            }
        });
    }

    private static String detailKey(MediaItem item) {
        return (item.isShow() ? "s:" : "m:") + (item.traktId > 0 ? item.traktId : item.slug);
    }

    /**
     * Ensures poster/overview/genre metadata is loaded, from the on-disk detail cache first and
     * from /movies/{id} or /shows/{id} on a miss. Callbacks are always delivered on the main thread.
     */
    public void ensureDetails(final MediaItem item, DetailsCallback cb) {
        if (item == null || cb == null) {
            return;
        }
        if (prefs.isDemo()) {
            item.detailLoaded = true;
            main.post(new Runnable() {
                @Override
                public void run() {
                    cb.onDetails(item, false);
                }
            });
            return;
        }
        if (item.detailLoaded) {
            main.post(new Runnable() {
                @Override
                public void run() {
                    cb.onDetails(item, false);
                }
            });
            return;
        }

        final String key = detailKey(item);
        synchronized (detailWaiters) {
            List<DetailsCallback> waiters = detailWaiters.get(key);
            if (waiters != null) {
                waiters.add(cb);
                return;
            }
            waiters = new ArrayList<>();
            waiters.add(cb);
            detailWaiters.put(key, waiters);
        }

        item.detailRequested = true;
        detailExecutor.execute(new Runnable() {
            @Override
            public void run() {
                boolean changed = false;
                try {
                    if (!item.detailLoaded) {
                        JSONObject cached = Caches.readDetail(app, item);
                        if (cached != null) {
                            item.applyDetailCacheJson(cached);
                            changed = true;
                        } else {
                            JSONObject detail = client.fetchMediaDetail(item);
                            TraktClient.applyDetailJson(item, detail);
                            Caches.writeDetail(app, item, item.toDetailCacheJson());
                            changed = true;
                        }
                    }
                    item.detailFailed = false;
                } catch (Throwable e) {
                    item.detailFailed = true;
                } finally {
                    item.detailRequested = false;
                }

                final boolean didChange = changed;
                final MediaItem doneItem = item;
                List<DetailsCallback> waiters;
                synchronized (detailWaiters) {
                    waiters = detailWaiters.remove(key);
                }
                if (waiters != null) {
                    for (final DetailsCallback waiter : waiters) {
                        main.post(new Runnable() {
                            @Override
                            public void run() {
                                waiter.onDetails(doneItem, didChange);
                            }
                        });
                    }
                }
            }
        });
    }

    /**
     * Fetches the season posters for a show once and caches them in memory afterwards.
     * The callback is always delivered on the main thread.
     */
    public void fetchShowSeasons(final MediaItem show, final SeasonsCallback cb) {
        if (show == null || cb == null) {
            return;
        }
        final String key = (show.traktId > 0 ? "id:" + show.traktId : "slug:" + show.slug);
        synchronized (seasonCache) {
            List<TraktClient.SeasonPoster> cached = seasonCache.get(key);
            if (cached != null) {
                final List<TraktClient.SeasonPoster> copy = new ArrayList<>(cached);
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        cb.onLoaded(copy, null);
                    }
                });
                return;
            }
        }
        io.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<TraktClient.SeasonPoster> seasons = client.fetchShowSeasons(show);
                    synchronized (seasonCache) {
                        seasonCache.put(key, new ArrayList<>(seasons));
                    }
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            cb.onLoaded(seasons, null);
                        }
                    });
                } catch (final Exception e) {
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            cb.onLoaded(null, e);
                        }
                    });
                }
            }
        });
    }

    /**
     * Clears the local session immediately, wipes caches in the background, reports completion,
     * and then revokes the token with Trakt (best effort; never blocks the UI flow).
     */
    public void logout(final DoneCallback done) {
        final boolean demo = prefs.isDemo();
        final String token = prefs.getAccessToken();
        final String clientId = prefs.getClientId();
        sessionGeneration.incrementAndGet();
        lastLibrarySyncAt = 0L;
        lastListsSyncAt = 0L;
        prefs.clearSession();
        synchronized (detailWaiters) {
            detailWaiters.clear();
        }
        synchronized (seasonCache) {
            seasonCache.clear();
        }
        synchronized (translationWaiters) {
            translationWaiters.clear();
        }
        ImageLoader.get(app).clearMemory();
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                synchronized (cacheLock) {
                    Caches.clearAll(app);
                }
                if (done != null) {
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            done.onDone();
                        }
                    });
                }
                if (!demo) {
                    client.revoke(token, clientId);
                }
            }
        }, "trakt-logout");
        t.setDaemon(true);
        t.start();
    }

    /** Drops an expired/invalid local session so the UI can send the user back to the login screen. */
    public void expireSessionLocal() {
        sessionGeneration.incrementAndGet();
        lastLibrarySyncAt = 0L;
        lastListsSyncAt = 0L;
        prefs.clearSession();
        synchronized (detailWaiters) {
            detailWaiters.clear();
        }
        synchronized (seasonCache) {
            seasonCache.clear();
        }
        synchronized (translationWaiters) {
            translationWaiters.clear();
        }
        ImageLoader.get(app).clearMemory();
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                synchronized (cacheLock) {
                    Caches.clearAll(app);
                }
            }
        }, "trakt-cache-clean");
        t.setDaemon(true);
        t.start();
    }
}
