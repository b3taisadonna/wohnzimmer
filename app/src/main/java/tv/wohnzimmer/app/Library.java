package tv.wohnzimmer.app;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class Library {
    private static final Object LOCK = new Object();
    private static final String FILE = "library.json";

    private Library() {}

    public static List<SourceRef> sources(Context ctx) {
        JSONArray arr = root(ctx).optJSONArray("sources");
        List<SourceRef> list = new ArrayList<>();
        if (arr == null) return list;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null) list.add(SourceRef.fromJson(o));
        }
        return list;
    }

    public static SourceRef find(Context ctx, String id) {
        for (SourceRef source : sources(ctx)) {
            if (source.id.equals(id)) return source;
        }
        return null;
    }

    public static void addSource(Context ctx, SourceRef source) {
        synchronized (LOCK) {
            try {
                JSONObject root = read(ctx);
                JSONArray arr = root.optJSONArray("sources");
                if (arr == null) {
                    arr = new JSONArray();
                    root.put("sources", arr);
                }
                arr.put(source.toJson());
                write(ctx, root);
            } catch (JSONException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    public static void removeSource(Context ctx, String id) {
        SourceRef removed = find(ctx, id);
        synchronized (LOCK) {
            try {
                JSONObject root = read(ctx);
                JSONArray arr = root.optJSONArray("sources");
                JSONArray next = new JSONArray();
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o != null && !id.equals(o.optString("id"))) next.put(o);
                    }
                }
                root.put("sources", next);
                write(ctx, root);
            } catch (JSONException e) {
                throw new IllegalStateException(e);
            }
        }
        if (removed != null && "file".equals(removed.kind) && removed.url != null
                && removed.url.startsWith("content://")) {
            try {
                ctx.getContentResolver().releasePersistableUriPermission(
                        Uri.parse(removed.url), Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {
            }
        }
        File dir = ctx.getFilesDir();
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File file : files) {
            if (file.getName().startsWith("cache_" + id) || file.getName().startsWith("playlist_" + id)) {
                file.delete();
            }
        }
    }

    public static boolean isFavorite(Context ctx, String id) {
        JSONArray arr = root(ctx).optJSONArray("favorites");
        if (arr == null || id == null) return false;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null && id.equals(o.optString("id"))) return true;
        }
        return false;
    }

    public static Set<String> favoriteIds(Context ctx) {
        JSONArray arr = root(ctx).optJSONArray("favorites");
        Set<String> ids = new HashSet<>();
        if (arr == null) return ids;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null) {
                String id = o.optString("id");
                if (!id.isEmpty()) ids.add(id);
            }
        }
        return ids;
    }

    public static List<Entry> favorites(Context ctx) {
        JSONArray arr = root(ctx).optJSONArray("favorites");
        List<Entry> list = new ArrayList<>();
        if (arr == null) return list;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null) list.add(Entry.fromJson(o));
        }
        return list;
    }

    public static boolean toggleFavorite(Context ctx, Entry entry) {
        synchronized (LOCK) {
            try {
                JSONObject root = read(ctx);
                JSONArray arr = root.optJSONArray("favorites");
                if (arr == null) {
                    arr = new JSONArray();
                    root.put("favorites", arr);
                }
                JSONArray next = new JSONArray();
                boolean removed = false;
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o != null && entry.id.equals(o.optString("id"))) {
                        removed = true;
                    } else if (o != null) {
                        next.put(o);
                    }
                }
                if (!removed) next.put(entry.toJson());
                root.put("favorites", next);
                write(ctx, root);
                return !removed;
            } catch (JSONException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    public static void remember(Context ctx, Entry entry) {
        synchronized (LOCK) {
            try {
                JSONObject root = read(ctx);
                root.put("last", entry.toJson());
                write(ctx, root);
            } catch (JSONException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    public static Entry last(Context ctx) {
        JSONObject o = root(ctx).optJSONObject("last");
        if (o == null) return null;
        Entry entry = Entry.fromJson(o);
        if (entry.url == null || entry.url.isEmpty()) return null;
        return entry;
    }

    public static long progress(Context ctx, String id) {
        JSONObject o = root(ctx).optJSONObject("progress");
        if (o == null || id == null) return 0;
        return o.optLong(id, 0);
    }

    public static void saveProgress(Context ctx, String id, long positionMs) {
        synchronized (LOCK) {
            try {
                JSONObject root = read(ctx);
                JSONObject o = root.optJSONObject("progress");
                if (o == null) {
                    o = new JSONObject();
                    root.put("progress", o);
                }
                if (positionMs <= 0) o.remove(id);
                else o.put(id, positionMs);
                write(ctx, root);
            } catch (JSONException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    private static JSONObject root(Context ctx) {
        synchronized (LOCK) {
            return read(ctx);
        }
    }

    private static JSONObject read(Context ctx) {
        File file = new File(ctx.getFilesDir(), FILE);
        if (!file.exists()) return fresh();
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] buf = Io.bytes(in);
            return new JSONObject(new String(buf, StandardCharsets.UTF_8));
        } catch (Exception e) {
            return fresh();
        }
    }

    private static JSONObject fresh() {
        JSONObject o = new JSONObject();
        try {
            o.put("sources", new JSONArray());
            o.put("favorites", new JSONArray());
            o.put("progress", new JSONObject());
        } catch (JSONException ignored) {
        }
        return o;
    }

    private static void write(Context ctx, JSONObject root) {
        File file = new File(ctx.getFilesDir(), FILE);
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(root.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
        }
    }
}
