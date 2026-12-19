package io.github.huhci.cineshelf;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Two-level poster cache: an in-memory LruCache backed by files in the app's private
 * files/posters directory. Images are always downloaded by the app and served from this cache,
 * never hot-linked into the UI (Trakt requires images to be cached).
 */
public final class ImageLoader {

    private static volatile ImageLoader sInstance;

    private static final int MAX_DOWNLOAD_BYTES = 8 * 1024 * 1024;
    private static final int MAX_DECODE_WIDTH = 1280;

    private static final int KIND_POSTER = 0;
    private static final int KIND_IMAGE = 1;
    private static final int KIND_SMART = 2;
    private static final int KIND_BLURRED = 3;

    /** One view waiting for a bitmap; coalesced by URL in {@link #inFlight}. */
    private static final class Pending {
        final android.view.View view;
        final int kind;
        final float cropAspect;
        final String focalKey;

        Pending(android.view.View view, int kind, float cropAspect, String focalKey) {
            this.view = view;
            this.kind = kind;
            this.cropAspect = cropAspect;
            this.focalKey = focalKey;
        }
    }

    private final Object inFlightLock = new Object();
    private final Map<String, List<Pending>> inFlight = new HashMap<>();

    private final Context app;
    private final LruCache<String, Bitmap> memory;
    private final LruCache<String, float[]> focalPoints = new LruCache<>(128);
    private final ExecutorService pool = Executors.newFixedThreadPool(4, new ThreadFactory() {
        private final AtomicInteger n = new AtomicInteger(1);

        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "poster-io-" + n.getAndIncrement());
            t.setDaemon(true);
            return t;
        }
    });
    private final Handler main = new Handler(Looper.getMainLooper());

    public static ImageLoader get(Context context) {
        if (sInstance == null) {
            synchronized (ImageLoader.class) {
                if (sInstance == null) {
                    sInstance = new ImageLoader(context.getApplicationContext());
                }
            }
        }
        return sInstance;
    }

    private ImageLoader(Context context) {
        app = context;
        int maxKb = (int) Math.min(48L * 1024L, Runtime.getRuntime().maxMemory() / 1024L / 8L);
        if (maxKb < 6 * 1024) {
            maxKb = 6 * 1024;
        }
        memory = new LruCache<String, Bitmap>(maxKb) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return Math.max(1, value.getByteCount() / 1024);
            }
        };
    }

    /** Loads a poster into a PosterImageView, using memory cache, disk cache, then network. */
    public void load(final String url, final PosterImageView view) {
        if (url == null || url.isEmpty() || view == null) {
            return;
        }
        view.setTag(R.id.tag_image_url, url);
        Bitmap cached = memory.get(url);
        if (cached != null && !cached.isRecycled()) {
            view.setPosterBitmap(cached);
            return;
        }
        enqueueFetch(url, new Pending(view, KIND_POSTER, 0f, null));
    }

    /**
     * Fetches a URL once even when several views ask for it at the same time (poster wall,
     * picker thumbnails and hero backdrops often share URLs). Later callers join the pending
     * list instead of queueing duplicate downloads/decodes.
     */
    private void enqueueFetch(final String url, final Pending first) {
        synchronized (inFlightLock) {
            List<Pending> pending = inFlight.get(url);
            if (pending != null) {
                pending.add(first);
                return;
            }
            List<Pending> created = new ArrayList<>();
            created.add(first);
            inFlight.put(url, created);
        }
        pool.execute(new Runnable() {
            @Override
            public void run() {
                Bitmap bmp = null;
                try {
                    File file = diskFile(url);
                    if (file.exists() && file.length() > 0) {
                        bmp = decodeBytes(readFile(file));
                    }
                    if (bmp == null) {
                        byte[] data = download(url);
                        if (data != null) {
                            bmp = decodeBytes(data);
                            if (bmp != null) {
                                writeAtomic(file, data);
                            }
                        }
                    }
                } catch (Throwable ignored) {
                    bmp = null;
                }
                final Bitmap result = bmp;
                Pending smart = null;
                synchronized (inFlightLock) {
                    List<Pending> current = inFlight.get(url);
                    if (current != null) {
                        for (Pending p : current) {
                            if (p.kind == KIND_SMART) {
                                smart = p;
                                break;
                            }
                        }
                    }
                }
                final Pending smartPending = smart;
                final float[] focus = (result != null && smartPending != null)
                        ? SmartCrop.findFocus(result, smartPending.cropAspect) : null;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        List<Pending> pendings;
                        synchronized (inFlightLock) {
                            List<Pending> removed = inFlight.remove(url);
                            pendings = removed == null ? new ArrayList<Pending>() : removed;
                        }
                        if (result == null) {
                            return;
                        }
                        memory.put(url, result);
                        if (smartPending != null) {
                            focalPoints.put(smartPending.focalKey, focus);
                        }
                        for (Pending p : pendings) {
                            deliver(p, url, result, focus);
                        }
                    }
                });
            }
        });
    }

    private void deliver(Pending pending, String url, Bitmap bitmap, float[] focus) {
        try {
            if (bitmap == null || bitmap.isRecycled()) return;
            if (!url.equals(pending.view.getTag(R.id.tag_image_url))) return;
            switch (pending.kind) {
                case KIND_POSTER:
                    ((PosterImageView) pending.view).setPosterBitmap(bitmap);
                    break;
                case KIND_SMART:
                    ((SmartCropImageView) pending.view).setHeroBitmap(bitmap, focus);
                    break;
                case KIND_BLURRED:
                    applyBlurred((android.widget.ImageView) pending.view, bitmap);
                    break;
                default:
                    ((android.widget.ImageView) pending.view).setImageBitmap(bitmap);
                    break;
            }
        } catch (Throwable ignored) {
        }
    }

    /** Loads a cached or remote image into a regular ImageView (avatars and card backdrops). */
    public void loadImageInto(final String url, final android.widget.ImageView view) {
        if (url == null || url.isEmpty() || view == null) return;
        view.setTag(R.id.tag_image_url, url);
        final boolean smartCrop = view instanceof SmartCropImageView;
        final float cropAspect = smartCrop ? cropAspect((android.widget.ImageView) view) : 1f;
        final String focalKey = smartCrop ? focalKey(url, cropAspect) : url;
        Bitmap cached = memory.get(url);
        if (cached != null && !cached.isRecycled()) {
            float[] focus = focalPoints.get(focalKey);
            if (smartCrop) {
                ((SmartCropImageView) view).setHeroBitmap(cached, focus);
                if (focus == null) analyzeFocalPoint(url, focalKey, cached,
                        (SmartCropImageView) view, cropAspect);
            } else {
                view.setImageBitmap(cached);
            }
            return;
        }
        enqueueFetch(url, new Pending(view, smartCrop ? KIND_SMART : KIND_IMAGE, cropAspect, focalKey));
    }

    /** Loads an image copied into the app's private files directory. */
    public void loadLocalImageInto(final String path, final android.widget.ImageView view) {
        if (path == null || path.isEmpty() || view == null) return;
        final File file = new File(path);
        if (!file.exists() || file.length() == 0) return;

        final String sourceKey = "file:" + path;
        view.setTag(R.id.tag_image_url, sourceKey);
        final boolean smartCrop = view instanceof SmartCropImageView;
        final float cropAspect = smartCrop ? cropAspect(view) : 1f;
        final String focalKey = smartCrop ? focalKey(sourceKey, cropAspect) : sourceKey;
        Bitmap cached = memory.get(sourceKey);
        if (cached != null && !cached.isRecycled()) {
            float[] focus = focalPoints.get(focalKey);
            if (smartCrop) {
                ((SmartCropImageView) view).setHeroBitmap(cached, focus);
                if (focus == null) analyzeFocalPoint(sourceKey, focalKey, cached,
                        (SmartCropImageView) view, cropAspect);
            } else {
                view.setImageBitmap(cached);
            }
            return;
        }

        pool.execute(new Runnable() {
            @Override public void run() {
                try {
                    final Bitmap result = decodeFile(file);
                    if (result == null) return;
                    final float[] focus = smartCrop ? SmartCrop.findFocus(result, cropAspect) : null;
                    main.post(new Runnable() {
                        @Override public void run() {
                            try {
                                memory.put(sourceKey, result);
                                if (smartCrop) focalPoints.put(focalKey, focus);
                                if (sourceKey.equals(view.getTag(R.id.tag_image_url))) {
                                    if (smartCrop) ((SmartCropImageView) view).setHeroBitmap(result, focus);
                                    else view.setImageBitmap(result);
                                }
                            } catch (Throwable ignored) { }
                        }
                    });
                } catch (Throwable ignored) { }
            }
        });
    }

    private void analyzeFocalPoint(final String url, final String focalKey, final Bitmap bitmap,
                                   final SmartCropImageView view, final float cropAspect) {
        pool.execute(new Runnable() {
            @Override public void run() {
                if (bitmap.isRecycled()) return;
                final float[] focus = SmartCrop.findFocus(bitmap, cropAspect);
                main.post(new Runnable() {
                    @Override public void run() {
                        focalPoints.put(focalKey, focus);
                        if (url.equals(view.getTag(R.id.tag_image_url)) && !bitmap.isRecycled()) {
                            view.setHeroBitmap(bitmap, focus);
                        }
                    }
                });
            }
        });
    }

    private float cropAspect(android.widget.ImageView view) {
        int width = view.getWidth() - view.getPaddingLeft() - view.getPaddingRight();
        int height = view.getHeight() - view.getPaddingTop() - view.getPaddingBottom();
        if (width > 0 && height > 0) return width / (float) height;
        return HeroFrameLayout.ASPECT;
    }

    private static String focalKey(String url, float aspect) {
        return url + "|crop=" + Math.round(aspect * 100f);
    }

    /** Loads a softly blurred, low-resolution poster into a decorative background view. */
    public void loadBlurred(final String url, final android.widget.ImageView view) {
        if (url == null || url.isEmpty() || view == null) {
            return;
        }
        view.setTag(R.id.tag_image_url, url);
        Bitmap cached = memory.get(url);
        if (cached != null && !cached.isRecycled()) {
            applyBlurred(view, cached);
            return;
        }
        enqueueFetch(url, new Pending(view, KIND_BLURRED, 0f, null));
    }

    private static void applyBlurred(android.widget.ImageView view, Bitmap bitmap) {
        if (Build.VERSION.SDK_INT >= 31) {
            view.setImageBitmap(bitmap);
            view.setRenderEffect(RenderEffect.createBlurEffect(22f, 22f, Shader.TileMode.CLAMP));
        } else {
            int width = Math.max(1, Math.min(64, bitmap.getWidth() / 10));
            int height = Math.max(1, Math.min(48, bitmap.getHeight() / 10));
            Bitmap soft = Bitmap.createScaledBitmap(bitmap, width, height, true);
            view.setImageBitmap(soft);
        }
    }

    private File diskFile(String url) {
        return new File(Caches.postersDir(app), sha256(url) + ".img");
    }

    private static String sha256(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format(Locale.US, "%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.format(Locale.US, "%08x", text.hashCode());
        }
    }

    private static byte[] readFile(File file) throws Exception {
        if (file.length() > MAX_DOWNLOAD_BYTES) {
            return null;
        }
        FileInputStream in = new FileInputStream(file);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    private static void writeAtomic(File file, byte[] data) {
        File tmp = new File(file.getAbsolutePath() + ".tmp");
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(tmp);
            out.write(data);
            out.flush();
            out.close();
            out = null;
            if (!tmp.renameTo(file)) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
                //noinspection ResultOfMethodCallIgnored
                tmp.renameTo(file);
            }
        } catch (Exception ignored) {
            if (out != null) {
                try {
                    out.close();
                } catch (Exception ignored2) {
                }
            }
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }

    private byte[] download(String url) {
        HttpURLConnection conn = null;
        try {
            URL u = new URL(url);
            conn = (HttpURLConnection) u.openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(12000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) CineShelf/2.0 (TraktPosterLibrary)");
            conn.setRequestProperty("Accept", "image/webp,image/jpeg,image/png,image/*;q=0.8,*/*;q=0.5");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                return null;
            }
            String contentType = conn.getContentType();
            if (contentType != null && contentType.toLowerCase(Locale.US).startsWith("text/")) {
                return null;
            }
            InputStream in = conn.getInputStream();
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int total = 0;
                int n;
                while ((n = in.read(buf)) != -1) {
                    total += n;
                    if (total > MAX_DOWNLOAD_BYTES) {
                        return null;
                    }
                    out.write(buf, 0, n);
                }
                return out.toByteArray();
            } finally {
                in.close();
            }
        } catch (Throwable t) {
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static Bitmap decodeBytes(byte[] data) {
        if (data == null || data.length == 0) {
            return null;
        }
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            int sample = 1;
            if (bounds.outWidth > 0) {
                while (bounds.outWidth / sample > MAX_DECODE_WIDTH) {
                    sample *= 2;
                }
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeByteArray(data, 0, data.length, opts);
        } catch (OutOfMemoryError e) {
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private static Bitmap decodeFile(File file) {
        if (file == null || !file.exists() || file.length() == 0) return null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            int sample = 1;
            if (bounds.outWidth > 0) {
                while (bounds.outWidth / sample > MAX_DECODE_WIDTH) {
                    sample *= 2;
                }
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
        } catch (OutOfMemoryError e) {
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    public void clearMemory() {
        memory.evictAll();
        focalPoints.evictAll();
    }
}
