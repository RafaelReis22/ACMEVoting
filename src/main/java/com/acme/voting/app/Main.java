package com.acme.voting.app;

import com.acme.voting.app.web.DemoData;
import com.acme.voting.app.web.WebServer;
import com.acme.voting.domain.service.ResultsService;
import com.acme.voting.domain.service.VotingService;
import com.acme.voting.infrastructure.repository.InMemoryCandidateRepository;
import com.acme.voting.infrastructure.repository.InMemoryPartyRepository;

import java.io.IOException;

/**
 * Ponto de entrada para o sistema ACME Voting.
 * <ul>
 *   <li>{@code Main [entrada] [saida]}: processa o arquivo de comandos (padrão input.txt/output.txt).</li>
 *   <li>{@code Main --web}: sobe o painel de apuração com dados de exemplo
 *       (porta pela variável {@code PORT}, padrão 8080).</li>
 * </ul>
 */
public class Main {
    public static void main(String[] args) throws IOException {
        if (args.length >= 1 && args[0].equals("--web")) {
            startWeb();
            return;
        }

        String input = "input.txt";
        String output = "output.txt";

        if (args.length >= 2) {
            input = args[0];
            output = args[1];
        }

        new VotingConsoleApp(input, output).run();
    }

    private static void startWeb() throws IOException {
        InMemoryCandidateRepository candidates = new InMemoryCandidateRepository();
        VotingService voting = new VotingService(new InMemoryPartyRepository(), candidates);
        DemoData.load(voting);
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        WebServer.start(port, voting, new ResultsService(candidates));
    }
}
