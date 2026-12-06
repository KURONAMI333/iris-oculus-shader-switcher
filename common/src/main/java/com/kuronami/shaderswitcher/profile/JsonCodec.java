package com.kuronami.shaderswitcher.profile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal JSON writer and parser for the fixed profile store schema.
 * Supports objects, arrays, strings, booleans, and null.
 */
final class JsonCodec {
    private JsonCodec() {
    }

    static String writeStore(ProfileStore store) {
        StringBuilder out = new StringBuilder();
        out.append("{\n  \"profiles\": [");
        List<Profile> profiles = store.rawProfiles();
        for (int i = 0; i < profiles.size(); i++) {
            Profile p = profiles.get(i);
            if (i > 0) {
                out.append(',');
            }
            out.append("\n    {\"name\": ").append(quote(p.name()))
                    .append(", \"packName\": ").append(quote(p.packName()))
                    .append(", \"enabled\": ").append(p.enabled())
                    .append(", \"hasOverrides\": ").append(p.hasOverrides())
                    .append('}');
        }
        if (!profiles.isEmpty()) {
            out.append("\n  ");
        }
        out.append("],\n  \"dimensionRules\": {");
        boolean first = true;
        for (Map.Entry<String, String> rule : store.rawRules().entrySet()) {
            if (!first) {
                out.append(", ");
            }
            first = false;
            out.append(quote(rule.getKey())).append(": ").append(quote(rule.getValue()));
        }
        out.append("},\n  \"lastAppliedProfileName\": ");
        String lastApplied = store.lastAppliedProfileName();
        out.append(lastApplied == null ? "null" : quote(lastApplied));
        out.append("\n}\n");
        return out.toString();
    }

    private static String quote(String value) {
        StringBuilder out = new StringBuilder(value.length() + 2);
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.append('"').toString();
    }

    static Object parse(String text) {
        Parser parser = new Parser(text);
        parser.skipWhitespace();
        Object value = parser.parseValue();
        parser.skipWhitespace();
        if (parser.pos != text.length()) {
            throw new IllegalArgumentException("Trailing characters at " + parser.pos);
        }
        return value;
    }

    private static final class Parser {
        private final String text;
        private int pos;

        Parser(String text) {
            this.text = text;
        }

        void skipWhitespace() {
            while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
                pos++;
            }
        }

        Object parseValue() {
            if (pos >= text.length()) {
                return null;
            }
            char c = text.charAt(pos);
            return switch (c) {
                case '{' -> parseObject();
                case '[' -> parseArray();
                case '"' -> parseString();
                case 't' -> {
                    expect("true");
                    yield Boolean.TRUE;
                }
                case 'f' -> {
                    expect("false");
                    yield Boolean.FALSE;
                }
                case 'n' -> {
                    expect("null");
                    yield null;
                }
                default -> parseNumber();
            };
        }

        private Map<String, Object> parseObject() {
            Map<String, Object> map = new LinkedHashMap<>();
            pos++;
            skipWhitespace();
            if (peek('}')) {
                pos++;
                return map;
            }
            while (true) {
                skipWhitespace();
                String key = parseString();
                skipWhitespace();
                expectChar(':');
                skipWhitespace();
                map.put(key, parseValue());
                skipWhitespace();
                if (peek(',')) {
                    pos++;
                    continue;
                }
                expectChar('}');
                return map;
            }
        }

        private List<Object> parseArray() {
            List<Object> list = new ArrayList<>();
            pos++;
            skipWhitespace();
            if (peek(']')) {
                pos++;
                return list;
            }
            while (true) {
                skipWhitespace();
                list.add(parseValue());
                skipWhitespace();
                if (peek(',')) {
                    pos++;
                    continue;
                }
                expectChar(']');
                return list;
            }
        }

        private String parseString() {
            expectChar('"');
            StringBuilder out = new StringBuilder();
            while (pos < text.length()) {
                char c = text.charAt(pos++);
                if (c == '"') {
                    return out.toString();
                }
                if (c == '\\' && pos < text.length()) {
                    char esc = text.charAt(pos++);
                    switch (esc) {
                        case '"' -> out.append('"');
                        case '\\' -> out.append('\\');
                        case '/' -> out.append('/');
                        case 'n' -> out.append('\n');
                        case 'r' -> out.append('\r');
                        case 't' -> out.append('\t');
                        case 'b' -> out.append('\b');
                        case 'f' -> out.append('\f');
                        case 'u' -> {
                            if (pos + 4 > text.length()) {
                                throw new IllegalArgumentException("Truncated unicode escape at " + pos);
                            }
                            out.append((char) Integer.parseInt(text.substring(pos, pos + 4), 16));
                            pos += 4;
                        }
                        default -> out.append(esc);
                    }
                } else {
                    out.append(c);
                }
            }
            throw new IllegalArgumentException("Unterminated string at " + pos);
        }

        private Object parseNumber() {
            int start = pos;
            while (pos < text.length() && "-0123456789.eE+".indexOf(text.charAt(pos)) >= 0) {
                pos++;
            }
            if (start == pos) {
                throw new IllegalArgumentException("Unexpected character at " + pos);
            }
            try {
                return Double.valueOf(text.substring(start, pos));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Invalid number at " + start, e);
            }
        }

        private boolean peek(char c) {
            return pos < text.length() && text.charAt(pos) == c;
        }

        private void expectChar(char c) {
            if (!peek(c)) {
                throw new IllegalArgumentException("Expected '" + c + "' at " + pos);
            }
            pos++;
        }

        private void expect(String literal) {
            if (!text.startsWith(literal, pos)) {
                throw new IllegalArgumentException("Expected " + literal + " at " + pos);
            }
            pos += literal.length();
        }
    }
}
