package com.birzeit.comp438.stego.template;

import com.birzeit.comp438.stego.http.Model;


final class Conditions {

    private Conditions() {
    }

    static boolean isTrue(String expression, Model model, TemplateEngine engine) {
        String expr = expression.trim();

        if (expr.startsWith("!")) {
            return !isTrue(expr.substring(1).trim(), model, engine);
        }
        // A whole expression wrapped in parentheses, e.g. "(a >= b)".
        if (expr.startsWith("(") && expr.endsWith(")") && balanced(expr)) {
            return isTrue(expr.substring(1, expr.length() - 1).trim(), model, engine);
        }

        String[] operators = {">=", "<=", "==", "!=", ">", "<"};
        for (String operator : operators) {
            int at = indexOfOperator(expr, operator);
            if (at >= 0) {
                String left = expr.substring(0, at).trim();
                String right = expr.substring(at + operator.length()).trim();
                return compare(engine.evaluate(left, model),
                        engine.evaluate(right, model), operator);
            }
        }
        return truthy(engine.evaluate(expr, model));
    }

    /** Finds an operator outside quotes, longest-match first via the caller's order. */
    private static int indexOfOperator(String expr, String operator) {
        char quote = 0;
        for (int i = 0; i <= expr.length() - operator.length(); i++) {
            char c = expr.charAt(i);
            if (quote != 0) {
                if (c == quote) {
                    quote = 0;
                }
                continue;
            }
            if (c == '\'' || c == '"') {
                quote = c;
                continue;
            }
            if (expr.startsWith(operator, i)) {
                // Do not mistake the '=' of ">=" for a standalone comparison.
                if (operator.equals(">") && expr.startsWith(">=", i)) {
                    continue;
                }
                if (operator.equals("<") && expr.startsWith("<=", i)) {
                    continue;
                }
                return i;
            }
        }
        return -1;
    }

    private static boolean compare(Object left, Object right, String operator) {
        boolean numeric = left instanceof Number || right instanceof Number;

        if (operator.equals("==") || operator.equals("!=")) {
            boolean equal;
            if (numeric) {
                equal = Expressions.toDouble(left) == Expressions.toDouble(right);
            } else {
                equal = String.valueOf(left).equals(String.valueOf(right));
            }
            return operator.equals("==") == equal;
        }

        double a = Expressions.toDouble(left);
        double b = Expressions.toDouble(right);
        return switch (operator) {
            case ">=" -> a >= b;
            case "<=" -> a <= b;
            case ">" -> a > b;
            case "<" -> a < b;
            default -> false;
        };
    }

    /**
     * True when the leading '(' closes at the very end, so that stripping the
     * outer pair is safe. "(a) > (b)" is deliberately left alone.
     */
    private static boolean balanced(String expr) {
        int depth = 0;
        for (int i = 0; i < expr.length(); i++) {
            char c = expr.charAt(i);
            if (c == '(') {
                depth++;
            } else if (c == ')') {
                depth--;
                if (depth == 0) {
                    return i == expr.length() - 1;
                }
            }
        }
        return false;
    }

    private static boolean truthy(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof Boolean b) {
            return b;
        }
        if (value instanceof Number n) {
            return n.doubleValue() != 0;
        }
        String text = String.valueOf(value);
        return !text.isBlank() && !"false".equalsIgnoreCase(text);
    }
}
