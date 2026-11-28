package com.birzeit.comp438.stego.http;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Plain-Java stand-in for Spring's {@code Model}.
 *
 * <p>A named bag of values that the controller fills and the template engine
 * reads. The {@code addAttribute} name is kept so the controller bodies read
 * exactly as they did under Spring MVC.</p>
 */
public final class Model {

    private final Map<String, Object> attributes = new LinkedHashMap<>();

    public Model addAttribute(String name, Object value) {
        attributes.put(name, value);
        return this;
    }

    public Object get(String name) {
        return attributes.get(name);
    }

    public boolean has(String name) {
        return attributes.containsKey(name);
    }

    public Map<String, Object> asMap() {
        return attributes;
    }
}
