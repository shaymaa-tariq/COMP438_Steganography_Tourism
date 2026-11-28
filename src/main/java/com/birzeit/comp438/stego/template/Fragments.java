package com.birzeit.comp438.stego.template;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


final class Fragments {

    private static final Pattern FRAGMENT = Pattern.compile(
            "<!--#fragment\s+([a-zA-Z0-9_]+)\s*-->(.*?)<!--#endfragment-->",
            Pattern.DOTALL);

    private static Map<String, String> fragments;

    private Fragments() {
    }

    static synchronized String get(String name) {
        // Reloaded whenever the layout has not been sliced yet; the engine
        // itself decides whether to cache rendered output.
        if (fragments == null) {
            fragments = slice(TemplateEngine.readResource("templates/fragments/layout.html"));
        }
        String fragment = fragments.get(name);
        if (fragment == null) {
            throw new IllegalStateException("No such layout fragment: " + name);
        }
        return fragment;
    }

    private static Map<String, String> slice(String source) {
        Map<String, String> out = new HashMap<>();
        Matcher m = FRAGMENT.matcher(source);
        while (m.find()) {
            out.put(m.group(1), m.group(2));
        }
        return out;
    }
}
