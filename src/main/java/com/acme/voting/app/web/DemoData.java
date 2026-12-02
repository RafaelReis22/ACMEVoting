package com.acme.voting.app.web;

import com.acme.voting.domain.model.Candidate;
import com.acme.voting.domain.model.Party;
import com.acme.voting.domain.service.VotingService;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/**
 * Carrega a apuração fictícia usada pelo painel ({@code /demo/apuracao-exemplo.csv},
 * gerada por {@code scripts/gerar_dados_exemplo.py}).
 * <p>
 * Formato: {@code municipio;numero;nome;partido_numero;partido_nome;votos}, com cabeçalho.
 */
public final class DemoData {

    public static final String RESOURCE = "/demo/apuracao-exemplo.csv";

    private DemoData() {
    }

    /** @return quantidade de candidatos cadastrados */
    public static int load(VotingService service) {
        try (InputStream in = DemoData.class.getResourceAsStream(RESOURCE)) {
            if (in == null) throw new IllegalStateException("Recurso " + RESOURCE + " não encontrado.");
            return load(service, new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static int load(VotingService service, BufferedReader reader) throws IOException {
        reader.readLine(); // cabeçalho
        int count = 0;
        String line;
        int lineNumber = 1;
        while ((line = reader.readLine()) != null) {
            lineNumber++;
            if (line.isBlank()) continue;
            String[] cols = line.split(";", -1);
            if (cols.length != 6) {
                throw new IllegalArgumentException("Linha " + lineNumber + " deveria ter 6 colunas: " + line);
            }
            String municipality = cols[0];
            int number = Integer.parseInt(cols[1]);
            int partyNumber = Integer.parseInt(cols[3]);
            Party party = service.getPartyByNumber(partyNumber).orElseGet(() -> {
                Party created = new Party(partyNumber, cols[4]);
                service.registerParty(created);
                return created;
            });
            service.registerCandidate(new Candidate(number, cols[2], municipality, party));
            service.addVotes(number, municipality, Integer.parseInt(cols[5]));
            count++;
        }
        return count;
    }
}
