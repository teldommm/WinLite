package com.winlator.cmod.core;

import androidx.annotation.NonNull;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;

public class EnvVars implements Iterable<String> {
    private static final String STRUCTURED_PREFIX = "@env:";
    private final LinkedHashMap<String, String> data = new LinkedHashMap<>();

    public EnvVars() {}

    public EnvVars(String values) {
        putAll(values);
    }

    public void put(String name, Object value) {
        data.put(name, String.valueOf(value));
    }

    public void putAll(String values) {
        if (values == null || values.isEmpty()) return;
        if (values.startsWith(STRUCTURED_PREFIX)) {
            try {
                JSONArray entries = new JSONArray(values.substring(STRUCTURED_PREFIX.length()));
                for (int i = 0; i < entries.length(); i++) putEntry(entries.optString(i));
                return;
            } catch (JSONException ignored) {
                // Legacy names can begin with the same characters.
            }
        }
        for (String entry : values.trim().split("\\s+")) putEntry(entry);
    }

    private void putEntry(String entry) {
        int index = entry.indexOf('=');
        if (index > 0) data.put(entry.substring(0, index), entry.substring(index + 1));
    }

    public void putAll(EnvVars envVars) {
        data.putAll(envVars.data);
    }

    public String get(String name) {
        return data.getOrDefault(name, "");
    }

    public void remove(String name) {
        data.remove(name);
    }

    public boolean has(String name) {
        return data.containsKey(name);
    }

    public void clear() {
        data.clear();
    }

    public boolean isEmpty() {
        return data.isEmpty();
    }

    @NonNull
    @Override
    public String toString() {
        String[] entries = toStringArray();
        // Keep ordinary lists in their legacy format. The structured form also fits on one
        // physical line in a shortcut's .desktop file, even when the original value has newlines.
        for (String entry : entries) {
            if (entry.startsWith(STRUCTURED_PREFIX) || entry.chars().anyMatch(ch -> ch <= ' ' || Character.isWhitespace(ch))) {
                return STRUCTURED_PREFIX + new JSONArray(Arrays.asList(entries)).toString();
            }
        }
        return String.join(" ", entries);
    }

    public String[] toStringArray() {
        String[] stringArray = new String[data.size()];
        int index = 0;
        for (String key : data.keySet()) stringArray[index++] = key+"="+data.get(key);
        return stringArray;
    }

    @NonNull
    @Override
    public Iterator<String> iterator() {
        return data.keySet().iterator();
    }
}
