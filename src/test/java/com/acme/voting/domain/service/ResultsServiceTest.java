package com.acme.voting.domain.service;

import com.acme.voting.domain.model.Candidate;
import com.acme.voting.domain.model.CandidateTally;
import com.acme.voting.domain.model.MunicipalityResult;
import com.acme.voting.domain.model.Party;
import com.acme.voting.infrastructure.repository.InMemoryCandidateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class ResultsServiceTest {

    private InMemoryCandidateRepository repository;
    private ResultsService results;
    private Party alfa;
    private Party beta;

    @BeforeEach
    void setUp() {
        repository = new InMemoryCandidateRepository();
        results = new ResultsService(repository);
        alfa = new Party(1, "Alfa");
        beta = new Party(2, "Beta");
    }

    private void candidate(int number, String name, String city, Party party, int votes) {
        Candidate c = new Candidate(number, name, city, party);
        c.addVotes(votes);
        repository.save(c);
    }

    @Test
    void listsMunicipalitiesAlphabeticallyWithoutDuplicates() {
        candidate(10001, "A", "Gramado", alfa, 1);
        candidate(10002, "B", "Gramado", beta, 1);
        candidate(10001, "C", "Águas Claras", alfa, 1);
        candidate(10001, "D", "Canela", alfa, 1);

        assertThat(results.municipalities()).containsExactly("Águas Claras", "Canela", "Gramado");
    }

    @Test
    void ranksMayorsWithShareAndLead() {
        candidate(10001, "Helena", "Gramado", alfa, 600);
        candidate(10002, "Rui", "Gramado", beta, 400);
        candidate(101, "Vereador", "Gramado", alfa, 50);

        MunicipalityResult result = results.resultFor("gramado", 9).orElseThrow();

        assertThat(result.municipality()).isEqualTo("Gramado");
        assertThat(result.mayorVotes()).isEqualTo(1000);
        assertThat(result.mayors()).extracting(CandidateTally::name).containsExactly("Helena", "Rui");
        assertThat(result.mayors().get(0).share()).isCloseTo(0.6, within(1e-9));
        assertThat(result.leadInPoints()).isCloseTo(20.0, within(1e-9));
        assertThat(result.leader()).map(CandidateTally::partyName).contains("Alfa");
    }

    @Test
    void splitsChamberSeatsFromCouncilorVotesOnly() {
        candidate(10001, "Prefeito", "Gramado", beta, 10_000);
        candidate(101, "V1", "Gramado", alfa, 600);
        candidate(102, "V2", "Gramado", alfa, 100);
        candidate(201, "V3", "Gramado", beta, 300);

        MunicipalityResult result = results.resultFor("Gramado", 10).orElseThrow();

        assertThat(result.councilorVotes()).isEqualTo(1000);
        assertThat(result.councilors()).extracting(CandidateTally::name).containsExactly("V1", "V3", "V2");
        assertThat(result.seatShares()).extracting(s -> s.partyName() + "=" + s.seats())
                .containsExactly("Alfa=7", "Beta=3");
    }

    @Test
    void handlesMunicipalityWithoutVotes() {
        candidate(10001, "Só cadastro", "Canela", alfa, 0);

        MunicipalityResult result = results.resultFor("Canela", 9).orElseThrow();

        assertThat(result.mayors()).singleElement().extracting(CandidateTally::share).isEqualTo(0.0);
        assertThat(result.leadInPoints()).isZero();
        assertThat(result.seatShares()).isEmpty();
    }

    @Test
    void returnsEmptyForUnknownMunicipality() {
        assertThat(results.resultFor("Atlântida", 9)).isEmpty();
    }

    @Test
    void allResultsFollowsMunicipalityOrder() {
        candidate(10001, "A", "Gramado", alfa, 10);
        candidate(10001, "B", "Canela", beta, 10);

        assertThat(results.allResults(9)).extracting(MunicipalityResult::municipality)
                .containsExactly("Canela", "Gramado");
    }
}
