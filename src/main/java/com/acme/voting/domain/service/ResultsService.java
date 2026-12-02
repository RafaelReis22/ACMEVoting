package com.acme.voting.domain.service;

import com.acme.voting.domain.model.Candidate;
import com.acme.voting.domain.model.CandidateKey;
import com.acme.voting.domain.model.CandidateTally;
import com.acme.voting.domain.model.MunicipalityResult;
import com.acme.voting.domain.model.Party;
import com.acme.voting.domain.repository.Repository;

import java.text.Collator;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Consolida a apuração por município: ranking de prefeito e de vereadores e a
 * divisão das cadeiras da Câmara. Só lê o repositório; o lançamento de votos
 * continua no {@link VotingService}.
 */
public class ResultsService {

    private static final Comparator<Candidate> MOST_VOTED_FIRST =
            Comparator.comparingInt(Candidate::getVotos).reversed()
                    .thenComparingInt(Candidate::getNumber);

    private final Repository<Candidate, CandidateKey> candidateRepository;
    private final Collator collator = Collator.getInstance(Locale.forLanguageTag("pt-BR"));

    public ResultsService(Repository<Candidate, CandidateKey> candidateRepository) {
        this.candidateRepository = candidateRepository;
    }

    /** Municípios com pelo menos um candidato, em ordem alfabética (pt-BR). */
    public List<String> municipalities() {
        return candidateRepository.findAll().stream()
                .map(Candidate::getMunicipality)
                .distinct()
                .sorted(collator)
                .toList();
    }

    /** Resultado de todos os municípios, na mesma ordem de {@link #municipalities()}. */
    public List<MunicipalityResult> allResults(int seats) {
        Map<String, List<Candidate>> byMunicipality = candidateRepository.findAll().stream()
                .collect(Collectors.groupingBy(Candidate::getMunicipality));
        return byMunicipality.entrySet().stream()
                .sorted(Map.Entry.comparingByKey(collator))
                .map(entry -> toResult(entry.getKey(), entry.getValue(), seats))
                .toList();
    }

    public Optional<MunicipalityResult> resultFor(String municipality, int seats) {
        List<Candidate> candidates = candidateRepository.findAll().stream()
                .filter(c -> c.getMunicipality().equalsIgnoreCase(municipality))
                .toList();
        if (candidates.isEmpty()) return Optional.empty();
        return Optional.of(toResult(candidates.get(0).getMunicipality(), candidates, seats));
    }

    private MunicipalityResult toResult(String municipality, List<Candidate> candidates, int seats) {
        int mayorVotes = totalVotes(candidates, Candidate::isMayor);
        int councilorVotes = totalVotes(candidates, Candidate::isCouncilor);

        Map<Integer, Integer> votesByParty = new HashMap<>();
        Map<Integer, String> partyNames = new HashMap<>();
        candidates.stream().filter(Candidate::isCouncilor).forEach(c -> {
            Party party = c.getParty();
            votesByParty.merge(party.getNumber(), c.getVotos(), Integer::sum);
            partyNames.putIfAbsent(party.getNumber(), party.getName());
        });

        return new MunicipalityResult(
                municipality,
                mayorVotes,
                ranking(candidates, Candidate::isMayor, mayorVotes),
                councilorVotes,
                ranking(candidates, Candidate::isCouncilor, councilorVotes),
                seats,
                SeatAllocator.allocate(votesByParty, partyNames, seats));
    }

    private static int totalVotes(List<Candidate> candidates, Predicate<Candidate> role) {
        return candidates.stream().filter(role).mapToInt(Candidate::getVotos).sum();
    }

    private static List<CandidateTally> ranking(List<Candidate> candidates, Predicate<Candidate> role, int total) {
        return candidates.stream()
                .filter(role)
                .sorted(MOST_VOTED_FIRST)
                .map(c -> CandidateTally.of(c, total))
                .toList();
    }
}
