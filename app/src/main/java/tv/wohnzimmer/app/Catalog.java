package tv.wohnzimmer.app;

import android.content.Context;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Catalog {
    public static final int MAX_ITEMS = 8000;
    private static final Pattern EPISODE = Pattern.compile(
            "^(.*?)(?:[\\s._-]+S(\\d{1,2})[\\s._-]*E(\\d{1,3})|[\\s._-]+(\\d{1,2})x(\\d{1,3}))\\b[\\s._-]*(.*)$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern MOVIE_GROUP = Pattern.compile("\\b(vod|movies?|filme?|kino)\\b", Pattern.CASE_INSENSITIVE);

    private Catalog() {}

    public static final class Result {
        public final List<Entry> items;
        public final boolean truncated;

        Result(List<Entry> items, boolean truncated) {
            this.items = items;
            this.truncated = truncated;
        }
    }

    public static final class SeriesShow {
        public final String key;
        public final String title;
        public final String group;
        public final String sourceId;
        public String xtreamSeriesId;
        public final List<Entry> episodes = new ArrayList<>();

        SeriesShow(String key, String title, String group, String sourceId) {
            this.key = key;
            this.title = title;
            this.group = group == null ? "Serien" : group;
            this.sourceId = sourceId;
        }
    }

    public static Result load(Context ctx, SourceRef source, boolean refresh) throws Exception {
        if (!refresh) {
            List<Entry> cached = readCache(ctx, source.id);
            if (cached != null) return new Result(cached, false);
        }
        Result result;
        if ("xtream".equals(source.kind)) result = xtream(source);
        else if ("file".equals(source.kind)) result = fileM3u(ctx, source);
        else result = m3u(source);
        writeCache(ctx, source.id, result.items);
        return result;
    }

    public static List<Entry> demo() {
        List<Entry> items = new ArrayList<>();
        items.add(live("Deutsche Welle", "Nachrichten",
                "https://dwamdstream102.akamaized.net/hls/live/2015525/dwstream102/master.m3u8"));
        items.add(live("NASA TV", "Wissen",
                "https://ntv1.akamaized.net/hls/live/2014075/NASA-NTV1-HLS/master.m3u8"));
        items.add(live("Testbild", "Test",
                "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8"));
        String flower = "https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4";
        String bunny = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8";
        String steel = "https://demo.unified-streaming.com/k8s/features/stable/video/tears-of-steel/tears-of-steel.ism/.m3u8";
        items.add(movie("Blume", flower));
        items.add(movie("Big Buck Bunny", bunny));
        items.add(movie("Tears of Steel", steel));
        items.add(episode("Blume", flower, 1));
        items.add(episode("Big Buck Bunny", bunny, 2));
        items.add(episode("Tears of Steel", steel, 3));
        return items;
    }

    public static List<SeriesShow> seriesOf(List<Entry> items) {
        Map<String, SeriesShow> map = new LinkedHashMap<>();
        for (Entry entry : items) {
            if ("series".equals(entry.kind)) {
                String key = entry.sourceId + "::xtream::" + entry.xtreamSeriesId;
                SeriesShow show = map.computeIfAbsent(key,
                        k -> new SeriesShow(k, entry.name, entry.group, entry.sourceId));
                show.xtreamSeriesId = entry.xtreamSeriesId;
                continue;
            }
            if (!"episode".equals(entry.kind)) continue;
            String title = entry.seriesTitle == null || entry.seriesTitle.trim().isEmpty() ? entry.name : entry.seriesTitle;
            String key = entry.sourceId + "::" + title.toLowerCase(Locale.ROOT);
            SeriesShow show = map.computeIfAbsent(key, k -> new SeriesShow(k, title, entry.group, entry.sourceId));
            show.episodes.add(entry);
        }
        List<SeriesShow> list = new ArrayList<>(map.values());
        for (SeriesShow show : list) {
            show.episodes.sort(Comparator.comparingInt((Entry e) -> e.season).thenComparingInt(e -> e.episode));
        }
        return list;
    }

    public static List<Entry> episodes(Context ctx, SourceRef source, String seriesId, String title) throws Exception {
        String cacheKey = source.id + "_series_" + seriesId;
        List<Entry> cached = readCache(ctx, cacheKey);
        if (cached != null) return cached;
        String api = apiRoot(source) + "&action=get_series_info&series_id=" + enc(seriesId);
        JSONObject info = new JSONObject(Net.get(api, 8_000_000));
        JSONObject episodes = info.optJSONObject("episodes");
        List<Entry> list = new ArrayList<>();
        if (episodes != null) {
            JSONArray names = episodes.names();
            if (names != null) {
                for (int i = 0; i < names.length(); i++) {
                    String seasonKey = names.optString(i);
                    JSONArray season = episodes.optJSONArray(seasonKey);
                    if (season == null) continue;
                    for (int j = 0; j < season.length(); j++) {
                        JSONObject ep = season.optJSONObject(j);
                        if (ep == null) continue;
                        String id = ep.optString("id");
                        if (id.isEmpty()) continue;
                        String ext = ep.optString("container_extension", "mp4");
                        if (ext.isEmpty()) ext = "mp4";
                        Entry entry = new Entry();
                        entry.sourceId = source.id;
                        entry.kind = "episode";
                        entry.seriesTitle = title;
                        entry.season = ep.optInt("season", parseInt(seasonKey, 1));
                        entry.episode = ep.optInt("episode_num", j + 1);
                        String epTitle = ep.optString("title", "Folge " + entry.episode);
                        entry.name = epTitle.isEmpty() ? ("Folge " + entry.episode) : epTitle;
                        entry.group = title;
                        entry.url = join(source.server, "series", enc(source.username), enc(source.password), id + "." + ext);
                        entry.id = hash(source.id, entry.url, entry.name);
                        list.add(entry);
                        if (list.size() >= MAX_ITEMS) break;
                    }
                }
            }
        }
        list.sort(Comparator.comparingInt((Entry e) -> e.season).thenComparingInt(e -> e.episode));
        writeCache(ctx, cacheKey, list);
        return list;
    }

    private static Result m3u(SourceRef source) throws Exception {
        String text = Net.get(source.url, 8_000_000);
        return parseM3u(text, source.id);
    }

    private static Result fileM3u(Context ctx, SourceRef source) throws Exception {
        Uri uri = Uri.parse(source.url);
        try (java.io.InputStream in = ctx.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IllegalStateException("Die Playlist-Datei ist nicht lesbar.");
            byte[] data = Io.bytes(in, 8_000_000);
            return parseM3u(new String(data, StandardCharsets.UTF_8), source.id);
        } catch (java.io.FileNotFoundException e) {
            throw new IllegalStateException("Die Playlist-Datei wurde nicht gefunden. USB-Stick prüfen.");
        } catch (SecurityException e) {
            throw new IllegalStateException("Kein Zugriff auf die Playlist-Datei. Bitte die Quelle neu hinzufügen.");
        }
    }

    public static Result parseM3u(String text, String sourceId) {
        String[] lines = text.replace("\uFEFF", "").split("\\r?\\n");
        List<Entry> items = new ArrayList<>();
        String pendingName = null;
        String pendingGroup = null;
        boolean truncated = false;
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("#EXTINF")) {
                int comma = line.lastIndexOf(',');
                pendingName = comma >= 0 ? line.substring(comma + 1).trim() : "Ohne Titel";
                if (pendingName.isEmpty()) pendingName = "Ohne Titel";
                pendingGroup = attr(line, "group-title");
                continue;
            }
            if (line.startsWith("#")) continue;
            if (!line.startsWith("http://") && !line.startsWith("https://")) {
                pendingName = null;
                pendingGroup = null;
                continue;
            }
            if (items.size() >= MAX_ITEMS) {
                truncated = true;
                break;
            }
            String name = pendingName == null ? "Ohne Titel" : pendingName;
            String group = pendingGroup == null || pendingGroup.trim().isEmpty() ? "Allgemein" : pendingGroup;
            Entry entry = new Entry();
            entry.sourceId = sourceId;
            entry.name = name;
            entry.group = group;
            entry.url = line;
            applyKind(entry, name, group, line);
            entry.id = hash(sourceId, line, name);
            items.add(entry);
            pendingName = null;
            pendingGroup = null;
        }
        return new Result(items, truncated);
    }

    private static Result xtream(SourceRef source) throws Exception {
        String root = apiRoot(source);
        JSONObject info = new JSONObject(Net.get(root, 1_000_000));
        JSONObject user = info.optJSONObject("user_info");
        if (user == null || user.optInt("auth", 0) != 1) {
            throw new IllegalStateException("Anmeldung abgelehnt. Benutzer oder Passwort prüfen.");
        }
        Map<String, String> liveCats = categories(root, "get_live_categories");
        Map<String, String> vodCats = categories(root, "get_vod_categories");
        Map<String, String> seriesCats = categories(root, "get_series_categories");
        List<Entry> items = new ArrayList<>();
        boolean truncated = false;
        truncated |= addStreams(items, source, Net.get(root + "&action=get_live_streams", 12_000_000), liveCats, "live");
        truncated |= addStreams(items, source, Net.get(root + "&action=get_vod_streams", 12_000_000), vodCats, "movie");
        truncated |= addSeries(items, source, Net.get(root + "&action=get_series", 8_000_000), seriesCats);
        if (items.size() > MAX_ITEMS) {
            items = new ArrayList<>(items.subList(0, MAX_ITEMS));
            truncated = true;
        }
        return new Result(items, truncated);
    }

    private static boolean addStreams(List<Entry> items, SourceRef source, String body, Map<String, String> cats, String kind) {
        JSONArray arr = arrayOrEmpty(body);
        boolean truncated = false;
        for (int i = 0; i < arr.length(); i++) {
            if (items.size() >= MAX_ITEMS) return true;
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String streamId = String.valueOf(o.opt("stream_id"));
            if (streamId.isEmpty() || "null".equals(streamId)) continue;
            Entry entry = new Entry();
            entry.sourceId = source.id;
            entry.kind = kind;
            entry.name = o.optString("name", "Ohne Titel");
            String cat = cats.get(String.valueOf(o.opt("category_id")));
            entry.group = cat == null || cat.trim().isEmpty() ? ("live".equals(kind) ? "Live" : "Filme") : cat;
            String ext = o.optString("container_extension", "mp4");
            if ("live".equals(kind)) {
                entry.url = join(source.server, "live", enc(source.username), enc(source.password), streamId + ".m3u8");
            } else {
                if (ext.isEmpty()) ext = "mp4";
                entry.url = join(source.server, "movie", enc(source.username), enc(source.password), streamId + "." + ext);
            }
            entry.id = hash(source.id, entry.url, entry.name);
            items.add(entry);
        }
        if (items.size() >= MAX_ITEMS) truncated = true;
        return truncated;
    }

    private static boolean addSeries(List<Entry> items, SourceRef source, String body, Map<String, String> cats) {
        JSONArray arr = arrayOrEmpty(body);
        for (int i = 0; i < arr.length(); i++) {
            if (items.size() >= MAX_ITEMS) return true;
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String seriesId = String.valueOf(o.opt("series_id"));
            if (seriesId.isEmpty() || "null".equals(seriesId)) continue;
            Entry entry = new Entry();
            entry.sourceId = source.id;
            entry.kind = "series";
            entry.xtreamSeriesId = seriesId;
            entry.name = o.optString("name", "Serie");
            String cat = cats.get(String.valueOf(o.opt("category_id")));
            entry.group = cat == null || cat.trim().isEmpty() ? "Serien" : cat;
            entry.url = "";
            entry.id = hash(source.id, "series", seriesId);
            items.add(entry);
        }
        return items.size() >= MAX_ITEMS;
    }

    private static Map<String, String> categories(String root, String action) {
        Map<String, String> map = new LinkedHashMap<>();
        try {
            JSONArray arr = arrayOrEmpty(Net.get(root + "&action=" + action, 2_000_000));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                map.put(String.valueOf(o.opt("category_id")), o.optString("category_name", "Allgemein"));
            }
        } catch (Exception ignored) {
        }
        return map;
    }

    private static JSONArray arrayOrEmpty(String body) {
        String trimmed = body == null ? "" : body.trim();
        if (trimmed.startsWith("[")) {
            try {
                return new JSONArray(trimmed);
            } catch (Exception ignored) {
                return new JSONArray();
            }
        }
        return new JSONArray();
    }

    private static String apiRoot(SourceRef source) {
        return source.server + "/player_api.php?username=" + enc(source.username) + "&password=" + enc(source.password);
    }

    public static String normalizeServer(String raw) {
        String s = raw == null ? "" : raw.trim();
        if (!s.toLowerCase(Locale.ROOT).startsWith("http://") && !s.toLowerCase(Locale.ROOT).startsWith("https://")) {
            s = "http://" + s;
        }
        s = s.replaceAll("(?i)/player_api\\.php.*$", "");
        s = s.replaceAll("(?i)/get\\.php.*$", "");
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }

    private static void applyKind(Entry entry, String name, String group, String url) {
        Matcher match = EPISODE.matcher(name);
        String path = url.split("\\?")[0].toLowerCase(Locale.ROOT);
        String ext = "";
        int dot = path.lastIndexOf('.');
        if (dot >= 0) ext = path.substring(dot + 1);
        if (match.matches()) {
            String title = match.group(1) == null ? name : match.group(1);
            title = title.replace('_', ' ').replace('.', ' ').replaceAll("\\s+", " ").trim();
            entry.kind = "episode";
            entry.seriesTitle = title.isEmpty() ? group : title;
            entry.season = parseInt(match.group(2) != null ? match.group(2) : match.group(4), 1);
            entry.episode = parseInt(match.group(3) != null ? match.group(3) : match.group(5), 0);
            return;
        }
        if (path.contains("/series/")) {
            entry.kind = "episode";
            entry.seriesTitle = group;
            entry.season = 1;
            return;
        }
        boolean file = ext.equals("mp4") || ext.equals("mkv") || ext.equals("avi")
                || ext.equals("webm") || ext.equals("mov") || ext.equals("m4v");
        if (file || path.contains("/movie/") || MOVIE_GROUP.matcher(group).find()) {
            entry.kind = "movie";
            return;
        }
        entry.kind = "live";
    }

    private static Entry live(String name, String group, String url) {
        Entry e = new Entry();
        e.sourceId = "demo";
        e.kind = "live";
        e.name = name;
        e.group = group;
        e.url = url;
        e.id = hash("demo", url, name);
        return e;
    }

    private static Entry movie(String name, String url) {
        Entry e = new Entry();
        e.sourceId = "demo";
        e.kind = "movie";
        e.name = name;
        e.group = "Beispiele";
        e.url = url;
        e.id = hash("demo", "movie", url, name);
        return e;
    }

    private static Entry episode(String name, String url, int episode) {
        Entry e = new Entry();
        e.sourceId = "demo";
        e.kind = "episode";
        e.name = name;
        e.group = "Beispiele";
        e.url = url;
        e.seriesTitle = "Beispielreihe";
        e.season = 1;
        e.episode = episode;
        e.id = hash("demo", "episode", String.valueOf(episode), url);
        return e;
    }

    static String hash(String... parts) {
        int h = 0x811c9dc5;
        String s = String.join("\u001f", parts);
        for (int i = 0; i < s.length(); i++) {
            h ^= s.charAt(i);
            h *= 0x01000193;
        }
        return Integer.toUnsignedString(h, 36);
    }

    private static String attr(String line, String key) {
        Pattern p = Pattern.compile(key + "\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')", Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(line);
        if (!m.find()) return null;
        String v = m.group(1) != null ? m.group(1) : m.group(2);
        if (v == null) return null;
        v = v.trim();
        return v.isEmpty() ? null : v;
    }

    private static int parseInt(String raw, int fallback) {
        try {
            return Integer.parseInt(raw);
        } catch (Exception e) {
            return fallback;
        }
    }

    private static String enc(String raw) {
        try {
            return URLEncoder.encode(raw == null ? "" : raw, "UTF-8").replace("+", "%20");
        } catch (java.io.UnsupportedEncodingException e) {
            return raw == null ? "" : raw;
        }
    }

    private static String join(String... parts) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) b.append('/');
            b.append(parts[i]);
        }
        return b.toString();
    }

    private static File cacheFile(Context ctx, String key) {
        return new File(ctx.getFilesDir(), "cache_" + key.replaceAll("[^A-Za-z0-9._-]", "_") + ".json");
    }

    private static List<Entry> readCache(Context ctx, String key) {
        File file = cacheFile(ctx, key);
        if (!file.exists()) return null;
        try (FileInputStream in = new FileInputStream(file)) {
            JSONArray arr = new JSONArray(new String(Io.bytes(in), StandardCharsets.UTF_8));
            List<Entry> list = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) list.add(Entry.fromJson(o));
            }
            return list;
        } catch (Exception e) {
            return null;
        }
    }

    private static void writeCache(Context ctx, String key, List<Entry> items) {
        JSONArray arr = new JSONArray();
        try {
            for (Entry entry : items) arr.put(entry.toJson());
            try (FileOutputStream out = new FileOutputStream(cacheFile(ctx, key))) {
                out.write(arr.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
        }
    }
}
