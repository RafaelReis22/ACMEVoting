package com.acme.voting.app.web;

import com.acme.voting.domain.model.Candidate;
import com.acme.voting.domain.model.Party;
import com.acme.voting.domain.service.ResultsService;
import com.acme.voting.domain.service.VotingService;
import com.acme.voting.infrastructure.repository.InMemoryCandidateRepository;
import com.acme.voting.infrastructure.repository.InMemoryPartyRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class WebServerTest {

    private final HttpClient client = HttpClient.newHttpClient();
    private VotingService voting;
    private WebServer server;

    @BeforeEach
    void setUp() throws IOException {
        InMemoryCandidateRepository candidates = new InMemoryCandidateRepository();
        voting = new VotingService(new InMemoryPartyRepository(), candidates);
        Party alfa = new Party(1, "Alfa");
        Party beta = new Party(2, "Beta");
        voting.registerParty(alfa);
        voting.registerParty(beta);
        voting.registerCandidate(new Candidate(10001, "Helena Prado", "Gramado", alfa));
        voting.registerCandidate(new Candidate(10002, "Rui Teixeira", "Gramado", beta));
        voting.registerCandidate(new Candidate(101, "Lúcia Costa", "Gramado", alfa));
        voting.registerCandidate(new Candidate(10001, "Ana Dias", "Canela", beta));
        voting.addVotes(10001, "Gramado", 600);
        voting.addVotes(10002, "Gramado", 400);
        voting.addVotes(101, "Gramado", 90);
        server = WebServer.start(0, voting, new ResultsService(candidates));
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    private HttpResponse<String> get(String path) throws Exception {
        return client.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + server.port() + path);
    }

    @Test
    void listsMunicipalitySummariesForTheMap() throws Exception {
        HttpResponse<String> response = get("/api/municipios");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                type -> assertThat(type).startsWith("application/json"));
        assertThat(response.body())
                .startsWith("{\"municipios\":[{\"nome\":\"Canela\"")
                .contains("\"nome\":\"Gramado\",\"votos\":1000,\"vantagemPontos\":20,\"lider\":{\"numero\":10001,"
                        + "\"nome\":\"Helena Prado\",\"partidoNumero\":1,\"partido\":\"Alfa\",\"votos\":600,"
                        + "\"percentual\":0.6}");
    }

    @Test
    void returnsMunicipalityDetailWithChamberSeats() throws Exception {
        HttpResponse<String> response = get("/api/municipios/Gramado?cadeiras=5");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body())
                .contains("\"municipio\":\"Gramado\"")
                .contains("\"camara\":{\"cadeiras\":5,\"partidos\":[{\"partidoNumero\":1,\"partido\":\"Alfa\","
                        + "\"votos\":90,\"cadeiras\":5}]}");
    }

    @Test
    void decodesMunicipalityNamesWithSpacesAndAccents() throws Exception {
        Party gama = new Party(3, "Gama");
        voting.registerParty(gama);
        voting.registerCandidate(new Candidate(10001, "Zélia", "São José do Norte", gama));

        String encoded = URLEncoder.encode("São José do Norte", StandardCharsets.UTF_8).replace("+", "%20");
        HttpResponse<String> response = get("/api/municipios/" + encoded);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"municipio\":\"São José do Norte\"");
    }

    @Test
    void addsVotesAndReturnsTheUpdatedResult() throws Exception {
        HttpResponse<String> response = post("/api/votos",
                "{\"numero\": 10002, \"municipio\": \"Gramado\", \"votos\": 300}");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"nome\":\"Rui Teixeira\",\"partidoNumero\":2,\"partido\":\"Beta\","
                + "\"votos\":700");
        assertThat(voting.getCandidateByNumberAndMunicipality(10002, "Gramado"))
                .hasValueSatisfying(c -> assertThat(c.getVotos()).isEqualTo(700));
    }

    @Test
    void rejectsInvalidVotePayloads() throws Exception {
        assertThat(post("/api/votos", "não é json").statusCode()).isEqualTo(400);
        assertThat(post("/api/votos", "{\"numero\":10001,\"municipio\":\"Gramado\",\"votos\":0}").statusCode())
                .isEqualTo(400);
        assertThat(post("/api/votos", "{\"numero\":10001,\"municipio\":\" \",\"votos\":5}").statusCode())
                .isEqualTo(400);
        assertThat(post("/api/votos", "{\"numero\":\"x\",\"municipio\":\"Gramado\",\"votos\":5}").body())
                .contains("\"erro\":\"Campo 'numero' deve ser um inteiro");
        assertThat(post("/api/votos", "{\"numero\":99999,\"municipio\":\"Gramado\",\"votos\":5}").statusCode())
                .isEqualTo(404);
        assertThat(post("/api/votos", "{\"municipio\":\"" + "x".repeat(5000) + "\"}").statusCode())
                .isEqualTo(413);
    }

    @Test
    void validatesSeatsAndMethodsAndUnknownRoutes() throws Exception {
        assertThat(get("/api/municipios?cadeiras=0").statusCode()).isEqualTo(400);
        assertThat(get("/api/municipios?cadeiras=56").statusCode()).isEqualTo(400);
        assertThat(get("/api/municipios/Atlantida").statusCode()).isEqualTo(404);
        assertThat(get("/api/votos").statusCode()).isEqualTo(405);
        assertThat(post("/api/municipios", "{}").statusCode()).isEqualTo(405);
        assertThat(get("/api/outra").statusCode()).isEqualTo(404);
    }

    @Test
    void servesOnlyTheKnownStaticFiles() throws Exception {
        HttpResponse<String> index = get("/");
        assertThat(index.statusCode()).isEqualTo(200);
        assertThat(index.headers().firstValue("Content-Type")).contains("text/html; charset=utf-8");
        assertThat(index.body()).contains("ACME Voting");

        assertThat(get("/app.js").statusCode()).isEqualTo(200);
        assertThat(get("/styles.css").statusCode()).isEqualTo(200);
        assertThat(get("/rs-municipios.json").statusCode()).isEqualTo(200);
        assertThat(get("/../pom.xml").statusCode()).isEqualTo(404);
        assertThat(get("/logback.xml").statusCode()).isEqualTo(404);
    }
}
