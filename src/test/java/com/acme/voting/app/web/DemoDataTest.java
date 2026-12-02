package com.acme.voting.app.web;

import com.acme.voting.domain.service.ResultsService;
import com.acme.voting.domain.service.VotingService;
import com.acme.voting.infrastructure.repository.InMemoryCandidateRepository;
import com.acme.voting.infrastructure.repository.InMemoryPartyRepository;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.StringReader;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class DemoDataTest {

    private final InMemoryCandidateRepository candidates = new InMemoryCandidateRepository();
    private final VotingService voting = new VotingService(new InMemoryPartyRepository(), candidates);

    @Test
    void loadsTheBundledSampleForAllRsMunicipalities() {
        int loaded = DemoData.load(voting);
        ResultsService results = new ResultsService(candidates);

        assertThat(loaded).isGreaterThan(5000);
        assertThat(results.municipalities()).hasSize(496).contains("Porto Alegre", "Gramado");
        assertThat(results.resultFor("Gramado", 9)).hasValueSatisfying(r -> {
            assertThat(r.leader()).hasValueSatisfying(l -> assertThat(l.name()).isEqualTo("Helena Prado"));
            assertThat(r.leadInPoints()).isCloseTo(8.1, within(0.05));
        });
    }

    @Test
    void reusesPartiesAcrossRows() throws Exception {
        String csv = """
                municipio;numero;nome;partido_numero;partido_nome;votos
                Canela;10001;Ana;1;Alfa;10

                Gramado;10001;Rui;1;Alfa;20
                """;

        assertThat(DemoData.load(voting, new BufferedReader(new StringReader(csv)))).isEqualTo(2);
        assertThat(voting.getPartyByNumber(1)).hasValueSatisfying(p -> assertThat(p.getCandidates()).hasSize(2));
    }

    @Test
    void rejectsRowsWithWrongColumnCount() {
        String csv = "cabecalho\nCanela;10001;Ana;1;Alfa\n";

        assertThatThrownBy(() -> DemoData.load(voting, new BufferedReader(new StringReader(csv))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Linha 2");
    }
}
