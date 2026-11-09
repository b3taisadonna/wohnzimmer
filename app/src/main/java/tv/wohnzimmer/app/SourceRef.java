package tv.wohnzimmer.app;

import org.json.JSONException;
import org.json.JSONObject;

public final class SourceRef {
    public String id;
    public String name;
    public String kind;
    public String url;
    public String server;
    public String username;
    public String password;

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("name", name == null ? "Quelle" : name);
        o.put("kind", kind);
        o.put("url", url == null ? "" : url);
        o.put("server", server == null ? "" : server);
        o.put("username", username == null ? "" : username);
        o.put("password", password == null ? "" : password);
        return o;
    }

    public static SourceRef fromJson(JSONObject o) {
        SourceRef s = new SourceRef();
        s.id = o.optString("id");
        s.name = o.optString("name", "Quelle");
        s.kind = o.optString("kind", "m3u");
        s.url = o.optString("url", "");
        s.server = o.optString("server", "");
        s.username = o.optString("username", "");
        s.password = o.optString("password", "");
        return s;
    }
}
