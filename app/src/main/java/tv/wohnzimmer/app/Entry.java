package tv.wohnzimmer.app;

import org.json.JSONException;
import org.json.JSONObject;

public final class Entry {
    public String id;
    public String sourceId;
    public String name;
    public String group;
    public String url;
    public String kind;
    public String seriesTitle;
    public int season;
    public int episode;
    public String xtreamSeriesId;

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id == null ? "" : id);
        o.put("sourceId", sourceId == null ? "" : sourceId);
        o.put("name", name == null ? "" : name);
        o.put("group", group == null ? "" : group);
        o.put("url", url == null ? "" : url);
        o.put("kind", kind == null ? "live" : kind);
        if (seriesTitle != null) o.put("seriesTitle", seriesTitle);
        if (season > 0) o.put("season", season);
        if (episode > 0) o.put("episode", episode);
        if (xtreamSeriesId != null) o.put("xtreamSeriesId", xtreamSeriesId);
        return o;
    }

    public static Entry fromJson(JSONObject o) {
        Entry e = new Entry();
        e.id = o.optString("id");
        e.sourceId = o.optString("sourceId");
        e.name = o.optString("name", "Ohne Titel");
        e.group = o.optString("group", "Allgemein");
        e.url = o.optString("url", "");
        e.kind = o.optString("kind", "live");
        e.seriesTitle = o.has("seriesTitle") ? o.optString("seriesTitle") : null;
        e.season = o.optInt("season", 0);
        e.episode = o.optInt("episode", 0);
        e.xtreamSeriesId = o.has("xtreamSeriesId") ? o.optString("xtreamSeriesId") : null;
        if (e.xtreamSeriesId != null && e.xtreamSeriesId.isEmpty()) e.xtreamSeriesId = null;
        if (e.seriesTitle != null && e.seriesTitle.isEmpty()) e.seriesTitle = null;
        return e;
    }
}
