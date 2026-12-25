package com.ultimateimprovements.mechanics.environment.radiation;

/**
 * Safe math expression used for the natural radiation decay formula.
 *
 * <p>Variables: {@code rad} (current radiation before decay) and
 * {@code natural_decay} (configured scalar). Operators: {@code + - * / % ^},
 * comparisons, {@code &&}, {@code ||}, unary {@code !}, ternary
 * {@code condition ? a : b}, and functions {@code abs}, {@code sqrt},
 * {@code min}, {@code max}, {@code clamp}, {@code floor}, {@code ceil},
 * {@code round}, {@code pow}. Evaluation is pure and never throws; invalid
 * syntax is reported once at parse time.
 */
final class RadiationDecayFormula {

    static final String DEFAULT_SOURCE = "natural_decay * rad / 1000";

    private interface Expr {
        double eval(double rad, double naturalDecay);
    }

    private final Expr root;
    private final String error;

    private RadiationDecayFormula(Expr root, String error) {
        this.root = root;
        this.error = error;
    }

    static RadiationDecayFormula compile(String source) {
        if (source == null || source.isBlank()) {
            return new RadiationDecayFormula(null, "formula is blank");
        }
        try {
            Parser parser = new Parser(source);
            Expr root = parser.parse();
            return new RadiationDecayFormula(root, null);
        } catch (ParseException e) {
            return new RadiationDecayFormula(null, e.getMessage());
        } catch (RuntimeException e) {
            return new RadiationDecayFormula(null, "invalid formula: " + e.getMessage());
        }
    }

    boolean isValid() {
        return root != null;
    }

    String error() {
        return error;
    }

    /**
     * Evaluates the formula. Returns {@link Double#NaN} for invalid formulas or
     * non-finite results (division by zero, overflow, bad sqrt) so callers can
     * fail closed instead of corrupting stored radiation.
     */
    double evaluate(double rad, double naturalDecay) {
        if (root == null) return Double.NaN;
        try {
            double value = root.eval(rad, naturalDecay);
            return Double.isFinite(value) ? value : Double.NaN;
        } catch (RuntimeException e) {
            return Double.NaN;
        }
    }

    private static final class ParseException extends RuntimeException {
        ParseException(String message) {
            super(message);
        }
    }

    private static final class Parser {
        private final String source;
        private final int length;
        private int pos;

        Parser(String source) {
            this.source = source;
            this.length = source.length();
        }

        Expr parse() {
            Expr expr = expression();
            skipWhitespace();
            if (pos < length) {
                throw error("unexpected '" + source.substring(pos) + "'");
            }
            return expr;
        }

        private Expr expression() {
            return ternary();
        }

        private Expr ternary() {
            Expr condition = or();
            if (match("?")) {
                Expr whenTrue = expression();
                expect(":");
                Expr whenFalse = ternary();
                return (rad, naturalDecay) ->
                        condition.eval(rad, naturalDecay) != 0.0
                                ? whenTrue.eval(rad, naturalDecay)
                                : whenFalse.eval(rad, naturalDecay);
            }
            return condition;
        }

        private Expr or() {
            Expr left = and();
            while (match("||")) {
                Expr l = left;
                Expr r = and();
                left = (rad, naturalDecay) -> l.eval(rad, naturalDecay) != 0.0
                        || r.eval(rad, naturalDecay) != 0.0 ? 1.0 : 0.0;
            }
            return left;
        }

        private Expr and() {
            Expr left = equality();
            while (match("&&")) {
                Expr l = left;
                Expr r = equality();
                left = (rad, naturalDecay) -> l.eval(rad, naturalDecay) != 0.0
                        && r.eval(rad, naturalDecay) != 0.0 ? 1.0 : 0.0;
            }
            return left;
        }

        private Expr equality() {
            Expr left = comparison();
            while (true) {
                if (match("==")) {
                    Expr l = left;
                    Expr r = comparison();
                    left = (rad, naturalDecay) ->
                            l.eval(rad, naturalDecay) == r.eval(rad, naturalDecay) ? 1.0 : 0.0;
                } else if (match("!=")) {
                    Expr l = left;
                    Expr r = comparison();
                    left = (rad, naturalDecay) ->
                            l.eval(rad, naturalDecay) != r.eval(rad, naturalDecay) ? 1.0 : 0.0;
                } else {
                    return left;
                }
            }
        }

        private Expr comparison() {
            Expr left = additive();
            while (true) {
                if (match("<=")) {
                    Expr l = left;
                    Expr r = additive();
                    left = (rad, naturalDecay) ->
                            l.eval(rad, naturalDecay) <= r.eval(rad, naturalDecay) ? 1.0 : 0.0;
                } else if (match(">=")) {
                    Expr l = left;
                    Expr r = additive();
                    left = (rad, naturalDecay) ->
                            l.eval(rad, naturalDecay) >= r.eval(rad, naturalDecay) ? 1.0 : 0.0;
                } else if (match("<")) {
                    Expr l = left;
                    Expr r = additive();
                    left = (rad, naturalDecay) ->
                            l.eval(rad, naturalDecay) < r.eval(rad, naturalDecay) ? 1.0 : 0.0;
                } else if (match(">")) {
                    Expr l = left;
                    Expr r = additive();
                    left = (rad, naturalDecay) ->
                            l.eval(rad, naturalDecay) > r.eval(rad, naturalDecay) ? 1.0 : 0.0;
                } else {
                    return left;
                }
            }
        }

        private Expr additive() {
            Expr left = multiplicative();
            while (true) {
                if (match("+")) {
                    Expr l = left;
                    Expr r = multiplicative();
                    left = (rad, naturalDecay) ->
                            l.eval(rad, naturalDecay) + r.eval(rad, naturalDecay);
                } else if (match("-")) {
                    Expr l = left;
                    Expr r = multiplicative();
                    left = (rad, naturalDecay) ->
                            l.eval(rad, naturalDecay) - r.eval(rad, naturalDecay);
                } else {
                    return left;
                }
            }
        }

        private Expr multiplicative() {
            Expr left = unary();
            while (true) {
                if (match("*")) {
                    Expr l = left;
                    Expr r = unary();
                    left = (rad, naturalDecay) ->
                            l.eval(rad, naturalDecay) * r.eval(rad, naturalDecay);
                } else if (match("/")) {
                    Expr l = left;
                    Expr r = unary();
                    left = (rad, naturalDecay) ->
                            l.eval(rad, naturalDecay) / r.eval(rad, naturalDecay);
                } else if (match("%")) {
                    Expr l = left;
                    Expr r = unary();
                    left = (rad, naturalDecay) ->
                            l.eval(rad, naturalDecay) % r.eval(rad, naturalDecay);
                } else {
                    return left;
                }
            }
        }

        private Expr unary() {
            if (match("+")) return unary();
            if (match("-")) {
                Expr inner = unary();
                return (rad, naturalDecay) -> -inner.eval(rad, naturalDecay);
            }
            if (match("!")) {
                Expr inner = unary();
                return (rad, naturalDecay) -> inner.eval(rad, naturalDecay) == 0.0 ? 1.0 : 0.0;
            }
            return power();
        }

        private Expr power() {
            Expr base = primary();
            if (match("^")) {
                Expr exponent = unary();
                return (rad, naturalDecay) ->
                        Math.pow(base.eval(rad, naturalDecay), exponent.eval(rad, naturalDecay));
            }
            return base;
        }

        private Expr primary() {
            skipWhitespace();
            if (pos >= length) throw error("unexpected end of formula");
            char c = source.charAt(pos);
            if (c == '(') {
                pos++;
                Expr inner = expression();
                expect(")");
                return inner;
            }
            if (Character.isDigit(c) || c == '.') {
                return number();
            }
            if (Character.isLetter(c) || c == '_') {
                return identifier();
            }
            throw error("unexpected character '" + c + "'");
        }

        private Expr number() {
            skipWhitespace();
            int start = pos;
            boolean seenDigit = false;
            while (pos < length && Character.isDigit(source.charAt(pos))) {
                pos++;
                seenDigit = true;
            }
            if (pos < length && source.charAt(pos) == '.') {
                pos++;
                while (pos < length && Character.isDigit(source.charAt(pos))) {
                    pos++;
                    seenDigit = true;
                }
            }
            if (!seenDigit) throw error("expected number");
            if (pos < length && (source.charAt(pos) == 'e' || source.charAt(pos) == 'E')) {
                int exponentStart = pos;
                pos++;
                if (pos < length && (source.charAt(pos) == '+' || source.charAt(pos) == '-')) pos++;
                int digitsStart = pos;
                while (pos < length && Character.isDigit(source.charAt(pos))) pos++;
                if (pos == digitsStart) pos = exponentStart;
            }
            double value;
            try {
                value = Double.parseDouble(source.substring(start, pos));
            } catch (NumberFormatException e) {
                throw error("invalid number '" + source.substring(start, pos) + "'");
            }
            return (rad, naturalDecay) -> value;
        }

        private Expr identifier() {
            skipWhitespace();
            int start = pos;
            while (pos < length) {
                char c = source.charAt(pos);
                if (Character.isLetterOrDigit(c) || c == '_') {
                    pos++;
                } else {
                    break;
                }
            }
            String raw = source.substring(start, pos);
            String name = raw.toLowerCase(java.util.Locale.ROOT);
            skipWhitespace();
            if (pos < length && source.charAt(pos) == '(') {
                pos++;
                java.util.List<Expr> args = new java.util.ArrayList<>();
                skipWhitespace();
                if (pos < length && source.charAt(pos) == ')') {
                    pos++;
                } else {
                    while (true) {
                        args.add(expression());
                        if (match(",")) continue;
                        expect(")");
                        break;
                    }
                }
                return function(name, args);
            }
            return switch (name) {
                case "rad" -> (rad, naturalDecay) -> rad;
                case "natural_decay", "naturaldecay" -> (rad, naturalDecay) -> naturalDecay;
                case "pi" -> (rad, naturalDecay) -> Math.PI;
                case "e" -> (rad, naturalDecay) -> Math.E;
                default -> throw error("unknown variable '" + raw + "'");
            };
        }

        private Expr function(String name, java.util.List<Expr> args) {
            int expected = switch (name) {
                case "abs", "sqrt", "floor", "ceil", "round" -> 1;
                case "min", "max", "pow" -> 2;
                case "clamp" -> 3;
                default -> throw error("unknown function '" + name + "'");
            };
            if (args.size() != expected) {
                throw error("function '" + name + "' expects " + expected
                        + " argument(s), got " + args.size());
            }
            return switch (name) {
                case "abs" -> {
                    Expr a = args.get(0);
                    yield (rad, naturalDecay) -> Math.abs(a.eval(rad, naturalDecay));
                }
                case "sqrt" -> {
                    Expr a = args.get(0);
                    yield (rad, naturalDecay) -> Math.sqrt(a.eval(rad, naturalDecay));
                }
                case "floor" -> {
                    Expr a = args.get(0);
                    yield (rad, naturalDecay) -> Math.floor(a.eval(rad, naturalDecay));
                }
                case "ceil" -> {
                    Expr a = args.get(0);
                    yield (rad, naturalDecay) -> Math.ceil(a.eval(rad, naturalDecay));
                }
                case "round" -> {
                    Expr a = args.get(0);
                    yield (rad, naturalDecay) -> Math.round(a.eval(rad, naturalDecay));
                }
                case "min" -> {
                    Expr a = args.get(0);
                    Expr b = args.get(1);
                    yield (rad, naturalDecay) ->
                            Math.min(a.eval(rad, naturalDecay), b.eval(rad, naturalDecay));
                }
                case "max" -> {
                    Expr a = args.get(0);
                    Expr b = args.get(1);
                    yield (rad, naturalDecay) ->
                            Math.max(a.eval(rad, naturalDecay), b.eval(rad, naturalDecay));
                }
                case "pow" -> {
                    Expr a = args.get(0);
                    Expr b = args.get(1);
                    yield (rad, naturalDecay) ->
                            Math.pow(a.eval(rad, naturalDecay), b.eval(rad, naturalDecay));
                }
                case "clamp" -> {
                    Expr value = args.get(0);
                    Expr min = args.get(1);
                    Expr max = args.get(2);
                    yield (rad, naturalDecay) -> {
                        double v = value.eval(rad, naturalDecay);
                        double lo = min.eval(rad, naturalDecay);
                        double hi = max.eval(rad, naturalDecay);
                        return Math.max(lo, Math.min(hi, v));
                    };
                }
                default -> throw error("unknown function '" + name + "'");
            };
        }

        private boolean match(String token) {
            skipWhitespace();
            if (source.startsWith(token, pos)) {
                // Avoid consuming the first half of a longer operator: "<" must
                // not match "<=" and "!" must not match "!=".
                if (token.length() == 1 && pos + 1 < length) {
                    char next = source.charAt(pos + 1);
                    char c = token.charAt(0);
                    if ((c == '<' || c == '>') && (next == '=' || next == c)) return false;
                    if (c == '=' && next == '=') return false;
                    if (c == '!' && next == '=') return false;
                    if ((c == '&' || c == '|') && next == c) return false;
                }
                pos += token.length();
                return true;
            }
            return false;
        }

        private void expect(String token) {
            if (!match(token)) {
                skipWhitespace();
                String found = pos < length ? "'" + source.charAt(pos) + "'" : "end of formula";
                throw error("expected '" + token + "' but found " + found);
            }
        }

        private void skipWhitespace() {
            while (pos < length && Character.isWhitespace(source.charAt(pos))) pos++;
        }

        private ParseException error(String message) {
            return new ParseException(message + " at position " + (pos + 1));
        }
    }
}
