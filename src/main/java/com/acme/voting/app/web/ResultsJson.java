package com.acme.voting.app.web;

import com.acme.voting.domain.model.CandidateTally;
import com.acme.voting.domain.model.MunicipalityResult;
import com.acme.voting.domain.model.SeatShare;

import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.acme.voting.app.web.Json.number;
import static com.acme.voting.app.web.Json.quote;

/**
 * Converte o resultado da apuração no JSON da API (campos em português, como
 * o restante do painel). Percentuais vão de 0 a 1.
 */
final class ResultsJson {

    private ResultsJson() {
    }

    /** Resumo usado para colorir o mapa: líder, vantagem, total e maior bancada. */
    static String summaries(List<MunicipalityResult> results) {
        return "{\"municipios\":" + array(results, ResultsJson::summary) + "}";
    }

    static String detail(MunicipalityResult r) {
        return "{\"municipio\":" + quote(r.municipality())
                + ",\"prefeito\":{\"votos\":" + r.mayorVotes()
                + ",\"vantagemPontos\":" + number(r.leadInPoints())
                + ",\"candidatos\":" + array(r.mayors(), ResultsJson::tally) + "}"
                + ",\"vereadores\":{\"votos\":" + r.councilorVotes()
                + ",\"candidatos\":" + array(r.councilors(), ResultsJson::tally) + "}"
                + ",\"camara\":{\"cadeiras\":" + r.seats()
                + ",\"partidos\":" + array(r.seatShares(), ResultsJson::seatShare) + "}}";
    }

    private static String summary(MunicipalityResult r) {
        String leader = r.leader().map(ResultsJson::tally).orElse("null");
        String largestBench = r.seatShares().stream().findFirst()
                .filter(s -> s.seats() > 0)
                .map(ResultsJson::seatShare).orElse("null");
        return "{\"nome\":" + quote(r.municipality())
                + ",\"votos\":" + r.mayorVotes()
                + ",\"vantagemPontos\":" + number(r.leadInPoints())
                + ",\"lider\":" + leader
                + ",\"maiorBancada\":" + largestBench + "}";
    }

    private static String tally(CandidateTally t) {
        return "{\"numero\":" + t.number()
                + ",\"nome\":" + quote(t.name())
                + ",\"partidoNumero\":" + t.partyNumber()
                + ",\"partido\":" + quote(t.partyName())
                + ",\"votos\":" + t.votes()
                + ",\"percentual\":" + number(t.share()) + "}";
    }

    private static String seatShare(SeatShare s) {
        return "{\"partidoNumero\":" + s.partyNumber()
                + ",\"partido\":" + quote(s.partyName())
                + ",\"votos\":" + s.votes()
                + ",\"cadeiras\":" + s.seats() + "}";
    }

    private static <T> String array(List<T> items, Function<T, String> writer) {
        return items.stream().map(writer).collect(Collectors.joining(",", "[", "]"));
    }
}
