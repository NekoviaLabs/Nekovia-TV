package ru.nekovia.tv;

import java.util.Iterator;
import java.util.Objects;
import org.json.JSONArray;
import org.json.JSONObject;

/** HA timestamps and context are not displayed. Compare values/attributes without serializing JSON. */
final class HaStateChange {
    static boolean visibleChanged(JSONObject previous, JSONObject next) {
        if (previous == next) return false;
        if (previous == null || next == null) return true;
        return !Objects.equals(previous.optString("state"), next.optString("state"))
                || !same(previous.optJSONObject("attributes"), next.optJSONObject("attributes"), 0);
    }
    private static boolean same(Object a, Object b, int depth) {
        if (a == b) return true;
        if (a == null || b == null || depth >= 16) return false; // deeply nested data: refresh safely
        if (a instanceof JSONObject && b instanceof JSONObject) {
            JSONObject x = (JSONObject) a, y = (JSONObject) b;
            if (x.length() != y.length()) return false;
            Iterator<String> keys = x.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if (!y.has(key) || !same(x.opt(key), y.opt(key), depth + 1)) return false;
            }
            return true;
        }
        if (a instanceof JSONArray && b instanceof JSONArray) {
            JSONArray x = (JSONArray) a, y = (JSONArray) b;
            if (x.length() != y.length()) return false;
            for (int i = 0; i < x.length(); i++) if (!same(x.opt(i), y.opt(i), depth + 1)) return false;
            return true;
        }
        return a.equals(b);
    }
    private HaStateChange() {}
}
