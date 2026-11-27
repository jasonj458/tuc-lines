package gr.tuc.plh302.mock;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ελάχιστος JSON parser / writer, για όσους δεν θέλουν να γράψουν δικό τους.
 * <p>
 * {@link #parse(String)} επιστρέφει {@code Map<String,Object>} (αντικείμενο), {@code List<Object>}
 * (πίνακας), String, Long, Double, Boolean ή null. Άκυρο ή κομμένο κείμενο προκαλεί
 * {@link IllegalArgumentException}. {@link #write(Object)} κάνει την αντίστροφη μετατροπή.
 */
public final class SimpleJson {

    private SimpleJson() {
    }

    public static Object parse(String text) {
        if (text == null) {
            throw new IllegalArgumentException("empty JSON");
        }
        int[] pos = {0};
        skip(text, pos);
        Object v = value(text, pos);
        skip(text, pos);
        if (pos[0] != text.length()) {
            throw new IllegalArgumentException("unexpected content at " + pos[0]);
        }
        return v;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String text) {
        Object v = parse(text);
        if (!(v instanceof Map)) {
            throw new IllegalArgumentException("not a JSON object");
        }
        return (Map<String, Object>) v;
    }

    public static String write(Object v) {
        StringBuilder sb = new StringBuilder();
        write(sb, v);
        return sb.toString();
    }

    public static String quote(String s) {
        StringBuilder sb = new StringBuilder();
        quote(sb, s);
        return sb.toString();
    }

    private static void write(StringBuilder sb, Object v) {
        if (v == null) {
            sb.append("null");
        } else if (v instanceof String) {
            quote(sb, (String) v);
        } else if (v instanceof Number || v instanceof Boolean) {
            sb.append(v);
        } else if (v instanceof Map) {
            sb.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> e : ((Map<?, ?>) v).entrySet()) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                quote(sb, String.valueOf(e.getKey()));
                sb.append(':');
                write(sb, e.getValue());
            }
            sb.append('}');
        } else if (v instanceof Collection) {
            sb.append('[');
            boolean first = true;
            for (Object o : (Collection<?>) v) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                write(sb, o);
            }
            sb.append(']');
        } else {
            quote(sb, v.toString());
        }
    }

    private static void quote(StringBuilder sb, String s) {
        sb.append('"');
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        sb.append('"');
    }

    private static void skip(String s, int[] p) {
        while (p[0] < s.length() && Character.isWhitespace(s.charAt(p[0]))) {
            p[0]++;
        }
    }

    private static char peek(String s, int[] p) {
        if (p[0] >= s.length()) {
            throw new IllegalArgumentException("unexpected end of JSON");
        }
        return s.charAt(p[0]);
    }

    private static Object value(String s, int[] p) {
        char c = peek(s, p);
        if (c == '{') {
            Map<String, Object> m = new LinkedHashMap<>();
            p[0]++;
            skip(s, p);
            if (peek(s, p) == '}') {
                p[0]++;
                return m;
            }
            while (true) {
                skip(s, p);
                String key = string(s, p);
                skip(s, p);
                if (peek(s, p) != ':') {
                    throw new IllegalArgumentException("expected ':' at " + p[0]);
                }
                p[0]++;
                skip(s, p);
                m.put(key, value(s, p));
                skip(s, p);
                char d = peek(s, p);
                p[0]++;
                if (d == '}') {
                    return m;
                }
                if (d != ',') {
                    throw new IllegalArgumentException("expected ',' or '}' at " + (p[0] - 1));
                }
            }
        }
        if (c == '[') {
            List<Object> l = new ArrayList<>();
            p[0]++;
            skip(s, p);
            if (peek(s, p) == ']') {
                p[0]++;
                return l;
            }
            while (true) {
                skip(s, p);
                l.add(value(s, p));
                skip(s, p);
                char d = peek(s, p);
                p[0]++;
                if (d == ']') {
                    return l;
                }
                if (d != ',') {
                    throw new IllegalArgumentException("expected ',' or ']' at " + (p[0] - 1));
                }
            }
        }
        if (c == '"') {
            return string(s, p);
        }
        for (String w : new String[] {"true", "false", "null"}) {
            if (s.startsWith(w, p[0])) {
                p[0] += w.length();
                return "null".equals(w) ? null : Boolean.valueOf(w);
            }
        }
        int start = p[0];
        while (p[0] < s.length() && "+-0123456789.eE".indexOf(s.charAt(p[0])) >= 0) {
            p[0]++;
        }
        String num = s.substring(start, p[0]);
        if (num.isEmpty()) {
            throw new IllegalArgumentException("unexpected character '" + c + "' at " + start);
        }
        try {
            return num.contains(".") || num.contains("e") || num.contains("E") ? (Object) Double.valueOf(num) : (Object) Long.valueOf(num);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("bad number " + num);
        }
    }

    private static String string(String s, int[] p) {
        if (peek(s, p) != '"') {
            throw new IllegalArgumentException("expected string at " + p[0]);
        }
        p[0]++;
        StringBuilder sb = new StringBuilder();
        while (true) {
            char c = peek(s, p);
            p[0]++;
            if (c == '"') {
                return sb.toString();
            }
            if (c != '\\') {
                sb.append(c);
                continue;
            }
            char e = peek(s, p);
            p[0]++;
            switch (e) {
                case 'n': sb.append('\n'); break;
                case 'r': sb.append('\r'); break;
                case 't': sb.append('\t'); break;
                case 'b': sb.append('\b'); break;
                case 'f': sb.append('\f'); break;
                case 'u':
                    if (p[0] + 4 > s.length()) {
                        throw new IllegalArgumentException("bad unicode escape");
                    }
                    sb.append((char) Integer.parseInt(s.substring(p[0], p[0] + 4), 16));
                    p[0] += 4;
                    break;
                default: sb.append(e);
            }
        }
    }
}
