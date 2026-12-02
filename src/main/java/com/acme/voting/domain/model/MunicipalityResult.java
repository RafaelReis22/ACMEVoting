package com.acme.voting.domain.model;

import java.util.List;
import java.util.Optional;

/**
 * Apuração de um município: prefeitos e vereadores ordenados por votos e a
 * divisão das cadeiras da Câmara.
 */
public record MunicipalityResult(
        String municipality,
        int mayorVotes,
        List<CandidateTally> mayors,
        int councilorVotes,
        List<CandidateTally> councilors,
        int seats,
        List<SeatShare> seatShares) {

    public MunicipalityResult {
        mayors = List.copyOf(mayors);
        councilors = List.copyOf(councilors);
        seatShares = List.copyOf(seatShares);
    }

    public Optional<CandidateTally> leader() {
        return mayors.stream().findFirst();
    }

    /**
     * Vantagem do primeiro sobre o segundo colocado, em pontos percentuais.
     * Com um só candidato a vantagem é o percentual dele.
     */
    public double leadInPoints() {
        if (mayors.isEmpty()) return 0;
        double second = mayors.size() > 1 ? mayors.get(1).share() : 0;
        return (mayors.get(0).share() - second) * 100;
    }
}
