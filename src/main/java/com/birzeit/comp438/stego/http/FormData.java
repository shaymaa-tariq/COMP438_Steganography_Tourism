package com.birzeit.comp438.stego.http;

import java.util.List;

/**
 * The parsed contents of a submitted form: plain text fields plus uploaded
 * files. This is what replaces Spring's {@code @RequestParam} binding - the
 * router pulls values out of here by name and hands them to the controller.
 */
public record FormData(List<String[]> fields, List<MultipartFile> files) {

    /** First text field with this name, or {@code null}. */
    public String field(String name) {
        for (String[] entry : fields) {
            if (entry[0].equals(name)) {
                return entry[1];
            }
        }
        return null;
    }

    /** Text field with a fallback, mirroring {@code defaultValue} on @RequestParam. */
    public String field(String name, String fallback) {
        String value = field(name);
        return value == null ? fallback : value;
    }

    /** Integer field with a fallback; a malformed number falls back too. */
    public int intField(String name, int fallback) {
        String value = field(name);
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** First uploaded file under this field name, or {@code null}. */
    public MultipartFile file(String name) {
        for (MultipartFile file : files) {
            if (file.getFieldName().equals(name)) {
                return file;
            }
        }
        return null;
    }
}
