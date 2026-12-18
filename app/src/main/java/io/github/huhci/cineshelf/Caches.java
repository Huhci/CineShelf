package io.github.huhci.cineshelf;

import android.content.Context;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Local caches: the last library snapshot and per-title detail metadata. */
public final class Caches {

    private Caches() {
    }

    public static File libraryFile(Context c) {
        return new File(c.getFilesDir(), "library_cache.json");
    }

    public static File listsFile(Context c) {
        return new File(c.getFilesDir(), "lists_cache.json");
    }

    public static File detailsDir(Context c) {
        File d = new File(c.getFilesDir(), "details");
        if (!d.exists()) {
            d.mkdirs();
        }
        return d;
    }

    public static File postersDir(Context c) {
        File d = new File(c.getFilesDir(), "posters");
        if (!d.exists()) {
            d.mkdirs();
        }
        return d;
    }

    public static void writeLibrary(Context c, LibraryData data) {
        writeText(libraryFile(c), data.toJson().toString());
    }

    public static LibraryData readLibrary(Context c) {
        File f = libraryFile(c);
        if (!f.exists() || f.length() == 0) {
            return null;
        }
        try {
            LibraryData data = LibraryData.fromJson(new JSONObject(readText(f)));
            return (data.movies.isEmpty() && data.shows.isEmpty()) ? null : data;
        } catch (Exception e) {
            return null;
        }
    }

    public static void writeLists(Context c, ListsData data) {
        writeText(listsFile(c), data.toJson().toString());
    }

    public static ListsData readLists(Context c) {
        File f = listsFile(c);
        if (!f.exists() || f.length() == 0) {
            return null;
        }
        try {
            ListsData data = ListsData.fromJson(new JSONObject(readText(f)));
            return data.isEmpty() ? null : data;
        } catch (Exception e) {
            return null;
        }
    }

    private static File detailFile(Context c, MediaItem item) {
        String key = (item.isShow() ? "show_" : "movie_")
                + (item.traktId > 0 ? String.valueOf(item.traktId) : String.valueOf(Math.abs(item.slug.hashCode())));
        return new File(detailsDir(c), key + "_" + I18n.traktLanguage() + ".json");
    }

    public static JSONObject readDetail(Context c, MediaItem item) {
        File f = detailFile(c, item);
        if (!f.exists() || f.length() == 0) {
            return null;
        }
        try {
            return new JSONObject(readText(f));
        } catch (Exception e) {
            return null;
        }
    }

    public static void writeDetail(Context c, MediaItem item, JSONObject json) {
        if (json == null) {
            return;
        }
        writeText(detailFile(c, item), json.toString());
    }

    private static void writeText(File file, String text) {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        File tmp = new File(file.getAbsolutePath() + ".tmp");
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(tmp);
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.flush();
            out.close();
            out = null;
            if (file.exists() && !file.delete()) {
                // Fall through: rename below may still succeed on some file systems.
            }
            if (!tmp.renameTo(file)) {
                // Last resort: write directly.
                FileOutputStream direct = new FileOutputStream(file);
                try {
                    direct.write(text.getBytes(StandardCharsets.UTF_8));
                    direct.flush();
                } finally {
                    direct.close();
                }
                tmp.delete();
            }
        } catch (Exception ignored) {
            if (out != null) {
                try {
                    out.close();
                } catch (Exception ignored2) {
                }
            }
            tmp.delete();
        }
    }

    private static String readText(File file) throws IOException {
        FileInputStream in = new FileInputStream(file);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            in.close();
        }
    }

    public static void clearAll(Context c) {
        deleteRecursive(libraryFile(c));
        deleteRecursive(listsFile(c));
        deleteRecursive(new File(c.getFilesDir(), "details"));
        deleteRecursive(new File(c.getFilesDir(), "posters"));
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) {
            return;
        }
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursive(child);
                }
            }
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
