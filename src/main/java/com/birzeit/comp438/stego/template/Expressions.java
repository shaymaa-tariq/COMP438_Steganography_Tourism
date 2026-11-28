package com.birzeit.comp438.stego.template;

import com.birzeit.comp438.stego.http.Model;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;


final class Expressions {

    private Expressions() {
    }

    static Object evaluate(String expression, Model model) {
        String expr = expression.trim();
        if (expr.isEmpty()) {
            return "";
        }

        // fmt(value, decimals) stands in for #numbers.formatDecimal(value,1,n)
        if (expr.startsWith("fmt(") && expr.endsWith(")")) {
            String inner = expr.substring(4, expr.length() - 1);
            int comma = inner.lastIndexOf(',');
            String valueExpr = comma < 0 ? inner : inner.substring(0, comma);
            int decimals = comma < 0 ? 2
                    : Integer.parseInt(inner.substring(comma + 1).trim());
            Object raw = evaluate(valueExpr, model);
            double number = toDouble(raw);
            return String.format(Locale.ROOT, "%." + decimals + "f", number);
        }

        // Top-level '+' concatenation, respecting quotes and parentheses.
        List<String> operands = splitConcat(expr);
        if (operands.size() > 1) {
            StringBuilder out = new StringBuilder();
            for (String operand : operands) {
                Object part = evaluate(operand, model);
                out.append(part == null ? "" : part);
            }
            return out.toString();
        }

        if (isQuoted(expr)) {
            return expr.substring(1, expr.length() - 1);
        }
        if (expr.matches("-?\\d+")) {
            return Long.parseLong(expr);
        }
        if (expr.matches("-?\\d*\\.\\d+")) {
            return Double.parseDouble(expr);
        }

        return resolvePath(expr, model);
    }

  
    private static Object resolvePath(String path, Model model) {
        String[] segments = path.split("\\.");
        String head = segments[0].trim();
        if (head.endsWith("()")) {
            head = head.substring(0, head.length() - 2);
        }

        Object current = model.get(head);
        if (current == null) {
            return null;
        }

        for (int i = 1; i < segments.length; i++) {
            String segment = segments[i].trim();
            if (segment.endsWith("()")) {
                segment = segment.substring(0, segment.length() - 2);
            }
            current = invoke(current, segment);
            if (current == null) {
                return null;
            }
        }
        return current;
    }

    private static Object invoke(Object target, String name) {
        String[] candidates = {
                name,
                "get" + Character.toUpperCase(name.charAt(0)) + name.substring(1),
                "is" + Character.toUpperCase(name.charAt(0)) + name.substring(1)
        };
        for (String candidate : candidates) {
            try {
                Method method = target.getClass().getMethod(candidate);
                method.setAccessible(true);
                return method.invoke(target);
            } catch (ReflectiveOperationException | SecurityException ignored) {
                // Try the next spelling.
            }
        }
        return null;
    }

    /** Splits on '+' that sits outside quotes and parentheses. */
    private static List<String> splitConcat(String expr) {
        List<String> parts = new ArrayList<>();
        int depth = 0;
        char quote = 0;
        int start = 0;
        for (int i = 0; i < expr.length(); i++) {
            char c = expr.charAt(i);
            if (quote != 0) {
                if (c == quote) {
                    quote = 0;
                }
            } else if (c == '\'' || c == '"') {
                quote = c;
            } else if (c == '(') {
                depth++;
            } else if (c == ')') {
                depth--;
            } else if (c == '+' && depth == 0) {
                parts.add(expr.substring(start, i).trim());
                start = i + 1;
            }
        }
        parts.add(expr.substring(start).trim());
        parts.removeIf(String::isEmpty);
        return parts;
    }

    private static boolean isQuoted(String value) {
        return value.length() >= 2
                && ((value.startsWith("'") && value.endsWith("'"))
                || (value.startsWith("\"") && value.endsWith("\"")));
    }

    static double toDouble(Object value) {
        if (value instanceof Number n) {
            return n.doubleValue();
        }
        if (value == null) {
            return 0;
        }
        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
