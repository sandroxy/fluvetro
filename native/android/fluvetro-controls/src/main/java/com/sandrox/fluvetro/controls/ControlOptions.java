package com.sandrox.fluvetro.controls;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import com.sandrox.fluvetro.GlassAppearance;
import com.sandrox.fluvetro.GlassSelection.DragReleasePolicy;
import com.sandrox.fluvetro.RecordingBudget;
import java.util.Arrays;
import java.util.Iterator;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

/** A single atomic configuration avoids transient invalid combinations during prop updates. */
final class ControlOptions {
    final String source;
    final int baseColor, fallbackColor, selected;
    final GlassAppearance appearance;
    final RecordingBudget.Priority priority;
    final boolean allowTextures;
    final float radius, textSize;
    final boolean enabled, active, allowVerticalScroll, clickable;
    final DragReleasePolicy dragReleasePolicy;
    final Item[] items;

    static final class Item {
        final String text;
        final boolean enabled;
        final Drawable icon;

        Item(Context context, Object value) throws JSONException {
            if (value instanceof String) {
                text = (String) value; enabled = true; icon = null;
            } else if (value instanceof JSONObject) {
                JSONObject object = (JSONObject) value;
                fields(object, "text", "enabled", "icon");
                text = string(object, "text"); enabled = flag(object, "enabled", true);
                icon = object.has("icon") ? drawable(context, string(object, "icon")) : null;
            } else throw new IllegalArgumentException("Expected a string or a label object");
            if (text.trim().isEmpty() || text.length() > 1024) throw new IllegalArgumentException("A label needs 1 to 1024 characters");
        }

        @android.annotation.SuppressLint("DiscouragedApi") // Resources are explicitly named by the host, outside this AAR.
        private static Drawable drawable(Context context, String name) {
            if (!name.matches("[a-z][a-z0-9_]*")) throw new IllegalArgumentException("Expected a local drawable name");
            int id = context.getResources().getIdentifier(name, "drawable", context.getPackageName());
            if (id == 0) throw new IllegalArgumentException("Missing drawable " + name);
            Drawable drawable = context.getDrawable(id);
            if (drawable == null || drawable.getIntrinsicWidth() <= 0 || drawable.getIntrinsicHeight() <= 0) {
                throw new IllegalArgumentException("Drawable must have intrinsic dimensions");
            }
            return drawable.mutate();
        }
    }

    ControlOptions(Context context, String input) throws JSONException {
        if (input == null || input.length() > 32768) throw new IllegalArgumentException("Expected a configuration up to 32768 characters");
        JSONTokener tokener = new JSONTokener(input);
        Object value = tokener.nextValue();
        if (!(value instanceof JSONObject) || tokener.nextClean() != 0) throw new IllegalArgumentException("Expected one configuration object");
        JSONObject options = (JSONObject) value;
        fields(options, "source", "baseColor", "fallbackColor", "bodyTint", "dark", "color", "selectedColor", "radius",
            "textSize", "enabled", "active", "allowTextures", "priority", "allowVerticalScroll", "dragReleasePolicy",
            "clickable", "label", "items", "selected");
        source = sourceName(string(options, "source"));
        allowTextures = flag(options, "allowTextures", false);
        switch (options.has("priority") ? string(options, "priority") : "normal") {
            case "low": priority = RecordingBudget.Priority.LOW; break;
            case "normal": priority = RecordingBudget.Priority.NORMAL; break;
            case "high": priority = RecordingBudget.Priority.HIGH; break;
            default: throw new IllegalArgumentException("Expected priority low, normal or high");
        }
        baseColor = color(options, "baseColor"); fallbackColor = color(options, "fallbackColor");
        boolean dark = requiredFlag(options, "dark");
        int normal = color(options, "color"), accent = color(options, "selectedColor");
        appearance = options.has("bodyTint") ? new GlassAppearance(dark, normal, accent, color(options, "bodyTint"))
            : new GlassAppearance(dark, normal, accent);
        radius = options.has("radius") ? number(options, "radius", 0, 4096) : -1;
        textSize = options.has("textSize") ? number(options, "textSize", 1, 256) : 14;
        enabled = flag(options, "enabled", true); active = flag(options, "active", true);
        allowVerticalScroll = flag(options, "allowVerticalScroll", false);
        switch (options.has("dragReleasePolicy") ? string(options, "dragReleasePolicy") : "preview") {
            case "preview": dragReleasePolicy = DragReleasePolicy.PREVIEW; break;
            case "inside": dragReleasePolicy = DragReleasePolicy.INSIDE; break;
            case "hitItem": dragReleasePolicy = DragReleasePolicy.HIT_ITEM; break;
            default: throw new IllegalArgumentException("Expected dragReleasePolicy preview, inside or hitItem");
        }
        if (options.has("items")) {
            if (options.has("label") || options.has("clickable")) throw new IllegalArgumentException("Use items without label or clickable");
            JSONArray labels = options.getJSONArray("items");
            if (labels.length() < 2 || labels.length() > 32) throw new IllegalArgumentException("Expected 2 to 32 items");
            Object index = options.get("selected");
            if (!(index instanceof Integer) || (Integer) index < 0 || (Integer) index >= labels.length()) {
                throw new IllegalArgumentException("Selected index is out of range");
            }
            selected = (Integer) index; clickable = false;
            items = new Item[labels.length()];
            for (int i = 0; i < items.length; i++) items[i] = new Item(context, labels.get(i));
        } else {
            if (options.has("selected") || options.has("allowVerticalScroll") || options.has("dragReleasePolicy")) {
                throw new IllegalArgumentException("Selection requires items");
            }
            selected = -1;
            items = options.has("label") ? new Item[] {new Item(context, options.get("label"))} : new Item[0];
            clickable = flag(options, "clickable", items.length > 0);
            if (clickable && items.length == 0) throw new IllegalArgumentException("A clickable surface needs a label");
        }
    }

    boolean selection() { return selected >= 0; }

    static String sourceName(String name) {
        if (!GlassSource.isValidName(name)) throw new IllegalArgumentException("Invalid backdrop name");
        return name;
    }
    private static void fields(JSONObject object, String... allowed) {
        Iterator<String> iterator = object.keys();
        while (iterator.hasNext()) {
            String name = iterator.next();
            if (!Arrays.asList(allowed).contains(name)) throw new IllegalArgumentException("Unknown option " + name);
        }
    }
    private static String string(JSONObject object, String key) throws JSONException {
        Object value = object.get(key);
        if (!(value instanceof String)) throw new IllegalArgumentException("Expected string for " + key);
        return (String) value;
    }
    private static int color(JSONObject object, String key) throws JSONException {
        String value = string(object, key);
        if (!value.matches("#(?:[0-9a-fA-F]{6}|[0-9a-fA-F]{8})")) throw new IllegalArgumentException("Expected #RRGGBB or #AARRGGBB for " + key);
        return Color.parseColor(value);
    }
    private static boolean requiredFlag(JSONObject object, String key) throws JSONException {
        Object value = object.get(key);
        if (!(value instanceof Boolean)) throw new IllegalArgumentException("Expected boolean for " + key);
        return (Boolean) value;
    }
    private static boolean flag(JSONObject object, String key, boolean defaultValue) throws JSONException {
        return object.has(key) ? requiredFlag(object, key) : defaultValue;
    }
    private static float number(JSONObject object, String key, int min, int max) throws JSONException {
        Object value = object.get(key);
        if (!(value instanceof Number)) throw new IllegalArgumentException("Expected number for " + key);
        double number = ((Number) value).doubleValue();
        if (!(number >= min && number <= max)) throw new IllegalArgumentException("Invalid range for " + key);
        return (float) number;
    }
}
