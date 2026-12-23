package it.approdo.tv;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Preferiti, cronologia e impostazioni. */
final class Store {
    static final class Link {
        final String title, url;
        Link(String title, String url) { this.title = title; this.url = url; }
    }

    static final String[] ENGINES = {"DuckDuckGo", "Google", "Bing"};
    private static final String[] PREFIXES = {
            "https://duckduckgo.com/?q=", "https://www.google.com/search?q=", "https://www.bing.com/search?q="};

    private final SharedPreferences p;

    Store(Context c) {
        p = c.getSharedPreferences("approdo", Context.MODE_PRIVATE);
    }

    int engine() { return Math.max(0, Math.min(p.getInt("engine", 0), ENGINES.length - 1)); }
    void nextEngine() { p.edit().putInt("engine", (engine() + 1) % ENGINES.length).apply(); }
    String searchPrefix() { return PREFIXES[engine()]; }

    boolean desktop() { return p.getBoolean("desktop", false); }
    void toggleDesktop() { p.edit().putBoolean("desktop", !desktop()).apply(); }

    List<Link> list(String key) {
        List<Link> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p.getString(key, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(new Link(o.getString("t"), o.getString("u")));
            }
        } catch (JSONException ignored) {
            // dati rovinati: si riparte da una lista vuota
        }
        return out;
    }

    private void save(String key, List<Link> links) {
        JSONArray a = new JSONArray();
        try {
            for (Link l : links) a.put(new JSONObject().put("t", l.title).put("u", l.url));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        p.edit().putString(key, a.toString()).apply();
    }

    /** Mette il link in cima, senza doppioni. */
    void add(String key, String title, String url, int max) {
        List<Link> l = list(key);
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).url.equals(url)) l.remove(i);
        l.add(0, new Link(title == null || title.isEmpty() ? url : title, url));
        while (l.size() > max) l.remove(l.size() - 1);
        save(key, l);
    }

    void remove(String key, String url) {
        List<Link> l = list(key);
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).url.equals(url)) l.remove(i);
        save(key, l);
    }

    void clear(String key) { p.edit().remove(key).apply(); }
}
