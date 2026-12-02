package com.acme.voting.app.web;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

class JsonTest {

    @Test
    void quotesAndEscapesStrings() {
        assertThat(Json.quote("Gramado")).isEqualTo("\"Gramado\"");
        assertThat(Json.quote("a\"b\\c\nd")).isEqualTo("\"a\\\"b\\\\c\\nd\"");
        assertThat(Json.quote("<script>")).isEqualTo("\"\\u003cscript\\u003e\"");
        assertThat(Json.quote(null)).isEqualTo("null");
    }

    @Test
    void writesNumbersCompactly() {
        assertThat(Json.number(20)).isEqualTo("20");
        assertThat(Json.number(0.465)).isEqualTo("0.465");
        assertThat(Json.number(8.123456)).isEqualTo("8.1235");
        assertThat(Json.number(1.00001)).isEqualTo("1");
    }

    @Test
    void parsesFlatObjects() {
        assertThat(Json.parseFlatObject(" {\"numero\": 10001, \"municipio\": \"São José\\u0020do Sul\", \"ok\": true} "))
                .containsExactly(entry("numero", "10001"), entry("municipio", "São José do Sul"), entry("ok", "true"));
        assertThat(Json.parseFlatObject("{}")).isEmpty();
    }

    @Test
    void rejectsMalformedInput() {
        assertThatThrownBy(() -> Json.parseFlatObject("")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Json.parseFlatObject("{\"a\":1")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Json.parseFlatObject("{\"a\":1} lixo")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Json.parseFlatObject("{\"a\":\"\\uZZZZ\"}")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Json.parseFlatObject("{\"a\":}")).isInstanceOf(IllegalArgumentException.class);
    }
}
