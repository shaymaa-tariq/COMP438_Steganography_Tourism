package com.birzeit.comp438.stego.template;

import com.birzeit.comp438.stego.http.Model;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TemplateEngine {

    private static final Pattern INCLUDE =
            Pattern.compile("<!--#include\\s+([a-zA-Z0-9_]+)\\s*\\(([^)]*)\\)\\s*-->");

    private static final Pattern VARIABLE =
            Pattern.compile("\\$(!?)\\{([^}]*)}");

    private static final String IF_OPEN = "<!--#if ";
    private static final String IF_CLOSE = "<!--#endif-->";

    /** Mirrors spring.thymeleaf.cache; false means templates reload each render. */
    private final boolean cache;
    private final Map<String, String> cached = new HashMap<>();

    public TemplateEngine(boolean cache) {
        this.cache = cache;
    }

   
    public String render(String view, Model model) {
        return renderSource(load("templates/" + view + ".html"), model);
    }

    private String renderSource(String source, Model model) {
        String out = resolveIncludes(source, model);
        out = resolveConditionals(out, model);
        return resolveVariables(out, model);
    }

    /** Expands fragment includes, passing the single argument through as a local. */
    private String resolveIncludes(String source, Model model) {
        StringBuilder result = new StringBuilder();
        Matcher m = INCLUDE.matcher(source);
        int last = 0;
        while (m.find()) {
            result.append(source, last, m.start());

            String fragment = Fragments.get(m.group(1));
            String rawArgs = m.group(2).trim();
            Object value = rawArgs.isEmpty() ? "" : evaluate(rawArgs, model);
            String argument = value == null ? "" : String.valueOf(value);
            fragment = fragment.replace("${__arg__}", escape(argument));

            result.append(renderSource(fragment, model));
            last = m.end();
        }
        result.append(source.substring(last));
        return result.toString();
    }

   
    private String resolveConditionals(String source, Model model) {
        StringBuilder out = new StringBuilder(source.length());
        int cursor = 0;
        while (true) {
            int open = source.indexOf(IF_OPEN, cursor);
            if (open < 0) {
                out.append(source, cursor, source.length());
                return out.toString();
            }
            int exprEnd = source.indexOf("-->", open);
            if (exprEnd < 0) {
                out.append(source, cursor, source.length());
                return out.toString();
            }
            out.append(source, cursor, open);

            String condition = source.substring(open + IF_OPEN.length(), exprEnd).trim();
            int bodyStart = exprEnd + 3;
            int bodyEnd = matchingEndif(source, bodyStart);
            if (bodyEnd < 0) {
                // Unbalanced markup: emit the rest verbatim rather than losing it.
                out.append(source, open, source.length());
                return out.toString();
            }

            if (Conditions.isTrue(condition, model, this)) {
                out.append(resolveConditionals(source.substring(bodyStart, bodyEnd), model));
            }
            cursor = bodyEnd + IF_CLOSE.length();
        }
    }

    /** @return index of the end marker that closes this block, or -1 */
    private static int matchingEndif(String source, int from) {
        int depth = 1;
        int i = from;
        while (i < source.length()) {
            int open = source.indexOf(IF_OPEN, i);
            int close = source.indexOf(IF_CLOSE, i);
            if (close < 0) {
                return -1;
            }
            if (open >= 0 && open < close) {
                depth++;
                i = open + IF_OPEN.length();
            } else {
                depth--;
                if (depth == 0) {
                    return close;
                }
                i = close + IF_CLOSE.length();
            }
        }
        return -1;
    }

    private String resolveVariables(String source, Model model) {
        Matcher m = VARIABLE.matcher(source);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            boolean raw = "!".equals(m.group(1));
            Object value = evaluate(m.group(2).trim(), model);
            String text = value == null ? "" : String.valueOf(value);
            m.appendReplacement(out, Matcher.quoteReplacement(raw ? text : escape(text)));
        }
        m.appendTail(out);
        return out.toString();
    }

 
    public Object evaluate(String expression, Model model) {
        return Expressions.evaluate(expression, model);
    }

    /** The same escaping Thymeleaf's th:text applied. */
    public static String escape(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(value.length() + 16);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    private String load(String resource) {
        if (cache) {
            String hit = cached.get(resource);
            if (hit != null) {
                return hit;
            }
        }
        String text = readResource(resource);
        if (cache) {
            cached.put(resource, text);
        }
        return text;
    }

    static String readResource(String resource) {
        try (InputStream in = TemplateEngine.class.getClassLoader()
                .getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Template not found on the classpath: " + resource);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read template " + resource, e);
        }
    }
}
