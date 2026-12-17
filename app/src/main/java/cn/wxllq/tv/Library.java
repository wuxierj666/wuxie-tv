package cn.wxllq.tv;

import android.content.SharedPreferences;
import java.util.ArrayList;
import org.json.JSONArray;

final class Library {
    static final class Entry {
        final String title, url;
        Entry(String title, String url) {
            if (title == null || title.trim().length() == 0) title = url;
            this.title = title.substring(0, Math.min(title.length(), 100)).replace('\n', ' ');
            this.url = url;
        }
    }
    private final SharedPreferences prefs;
    private final String key;
    final ArrayList<Entry> list = new ArrayList<Entry>();
    private final int max;

    Library(SharedPreferences prefs, String key, int max) {
        this.prefs = prefs;
        this.key = key;
        this.max = max;
        try {
            JSONArray data = new JSONArray(prefs.getString(key, "[]"));
            for (int i = 0; i < data.length() && list.size() < max; i++) {
                JSONArray e = data.optJSONArray(i);
                if (e != null && Address.web(e.optString(1))) list.add(new Entry(e.optString(0), e.optString(1)));
            }
        } catch (org.json.JSONException ignored) { /* Skip malformed local data. */ }
    }
    Entry get(String url) {
        for (Entry e : list) if (e.url.equals(url)) return e;
        return null;
    }
    boolean put(String title, String url, boolean rotate) {
        if (!Address.web(url)) return false;
        list.remove(get(url));
        if (!rotate && list.size() >= max) return false;
        list.add(0, new Entry(title, url));
        if (list.size() > max) list.remove(list.size() - 1);
        save();
        return true;
    }
    void remove(Entry e) { list.remove(e); save(); }
    void clear() { list.clear(); prefs.edit().remove(key).apply(); }
    private void save() {
        JSONArray data = new JSONArray();
        for (Entry e : list) data.put(new JSONArray().put(e.title).put(e.url));
        prefs.edit().putString(key, data.toString()).apply();
    }
}
