package com.acme.voting.app.web;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * JSON mínimo para a API do painel, sem dependências externas.
 * <p>
 * Escreve strings e números e lê apenas objetos planos ({@code {"a": 1, "b": "x"}}),
 * que é tudo que o endpoint de votos recebe.
 */
final class Json {

    private Json() {
    }

    static String quote(String value) {
        if (value == null) return "null";
        StringBuilder out = new StringBuilder(value.length() + 2).append('"');
        for (char c : value.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20 || c == '<' || c == '>' || c == '&') {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.append('"').toString();
    }

    /** Número com até 4 casas, sempre com ponto decimal. */
    static String number(double value) {
        if (value == Math.rint(value)) return Long.toString((long) value);
        String fixed = String.format(Locale.ROOT, "%.4f", value).replaceAll("0+$", "");
        return fixed.endsWith(".") ? fixed.substring(0, fixed.length() - 1) : fixed;
    }

    /**
     * Lê um objeto JSON plano. Valores string voltam sem aspas; números,
     * {@code true}, {@code false} e {@code null} voltam como o texto literal.
     *
     * @throws IllegalArgumentException se o texto não for um objeto plano válido
     */
    static Map<String, String> parseFlatObject(String text) {
        Parser parser = new Parser(text);
        parser.skipWhitespace();
        Map<String, String> result = parser.object();
        parser.skipWhitespace();
        if (!parser.atEnd()) throw new IllegalArgumentException("Conteúdo após o objeto JSON.");
        return result;
    }

    private static final class Parser {
        private final String text;
        private int pos;

        Parser(String text) {
            this.text = text == null ? "" : text;
        }

        Map<String, String> object() {
            Map<String, String> fields = new LinkedHashMap<>();
            expect('{');
            skipWhitespace();
            if (consume('}')) return fields;
            do {
                skipWhitespace();
                String key = string();
                skipWhitespace();
                expect(':');
                skipWhitespace();
                fields.put(key, peek() == '"' ? string() : literal());
                skipWhitespace();
            } while (consume(','));
            expect('}');
            return fields;
        }

        private String string() {
            expect('"');
            StringBuilder out = new StringBuilder();
            while (true) {
                char c = next();
                if (c == '"') return out.toString();
                if (c != '\\') {
                    out.append(c);
                    continue;
                }
                char escaped = next();
                switch (escaped) {
                    case '"', '\\', '/' -> out.append(escaped);
                    case 'n' -> out.append('\n');
                    case 't' -> out.append('\t');
                    case 'r' -> out.append('\r');
                    case 'b' -> out.append('\b');
                    case 'f' -> out.append('\f');
                    case 'u' -> out.append(unicodeEscape());
                    default -> throw error("Escape inválido");
                }
            }
        }

        private char unicodeEscape() {
            if (pos + 4 > text.length()) throw error("Escape \\u incompleto");
            try {
                char c = (char) Integer.parseInt(text.substring(pos, pos + 4), 16);
                pos += 4;
                return c;
            } catch (NumberFormatException e) {
                throw error("Escape \\u inválido");
            }
        }

        private String literal() {
            int start = pos;
            while (!atEnd() && "-+.eE0123456789truefalsn".indexOf(peek()) >= 0) pos++;
            if (start == pos) throw error("Valor esperado");
            return text.substring(start, pos);
        }

        void skipWhitespace() {
            while (!atEnd() && Character.isWhitespace(peek())) pos++;
        }

        boolean atEnd() {
            return pos >= text.length();
        }

        private char peek() {
            return atEnd() ? '\0' : text.charAt(pos);
        }

        private char next() {
            if (atEnd()) throw error("Fim inesperado");
            return text.charAt(pos++);
        }

        private boolean consume(char c) {
            if (peek() != c) return false;
            pos++;
            return true;
        }

        private void expect(char c) {
            if (!consume(c)) throw error("Esperado '" + c + "'");
        }

        private IllegalArgumentException error(String message) {
            return new IllegalArgumentException(message + " na posição " + pos + ".");
        }
    }
}
