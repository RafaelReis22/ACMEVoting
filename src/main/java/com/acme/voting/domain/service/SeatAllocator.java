package com.acme.voting.domain.service;

import com.acme.voting.domain.model.SeatShare;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Distribui as cadeiras da Câmara pelo sistema proporcional, de forma
 * simplificada:
 * <ol>
 *   <li>Quociente eleitoral (QE) = votos válidos / cadeiras, arredondado
 *       (fração acima de 0,5 sobe, igual ou abaixo desce).</li>
 *   <li>Cada partido recebe {@code votos / QE} cadeiras (parte inteira).</li>
 *   <li>As sobras vão, uma a uma, para o partido com a maior média
 *       {@code votos / (cadeiras + 1)}.</li>
 * </ol>
 * Não aplica a cláusula de 80%/20% do QE nem o mínimo por candidato da lei
 * atual — o objetivo é ilustrar o cálculo no painel.
 */
public final class SeatAllocator {

    private static final Comparator<Slot> BEST_AVERAGE_FIRST =
            Comparator.comparingDouble(Slot::average).reversed()
                    .thenComparing(Comparator.comparingInt(Slot::votes).reversed())
                    .thenComparingInt(Slot::partyNumber);

    private SeatAllocator() {
    }

    /**
     * @param votesByParty votos por partido (número → votos), em qualquer ordem
     * @param partyNames   nome de cada partido pelo número
     * @param seats        total de cadeiras em disputa
     * @return partidos com votos, ordenados por cadeiras e depois por votos
     */
    public static List<SeatShare> allocate(Map<Integer, Integer> votesByParty,
                                           Map<Integer, String> partyNames,
                                           int seats) {
        if (seats < 0) throw new IllegalArgumentException("Número de cadeiras não pode ser negativo.");

        List<Slot> slots = new ArrayList<>();
        votesByParty.forEach((number, votes) -> {
            if (votes > 0) slots.add(new Slot(number, partyNames.getOrDefault(number, "?"), votes));
        });

        int totalVotes = slots.stream().mapToInt(Slot::votes).sum();
        if (totalVotes > 0 && seats > 0) {
            int quotient = electoralQuotient(totalVotes, seats);
            int assigned = 0;
            for (Slot slot : slots) {
                slot.seats = Math.min(slot.votes / quotient, seats - assigned);
                assigned += slot.seats;
            }
            for (int left = seats - assigned; left > 0; left--) {
                slots.stream().min(BEST_AVERAGE_FIRST).ifPresent(slot -> slot.seats++);
            }
        }

        return slots.stream()
                .sorted(Comparator.comparingInt(Slot::seats).reversed()
                        .thenComparing(Comparator.comparingInt(Slot::votes).reversed())
                        .thenComparingInt(Slot::partyNumber))
                .map(slot -> new SeatShare(slot.partyNumber, slot.partyName, slot.votes, slot.seats))
                .toList();
    }

    /** QE com a regra de arredondamento do Código Eleitoral; nunca menor que 1. */
    static int electoralQuotient(int totalVotes, int seats) {
        int whole = totalVotes / seats;
        int remainder = totalVotes % seats;
        boolean roundsUp = remainder * 2 > seats;
        return Math.max(1, roundsUp ? whole + 1 : whole);
    }

    private static final class Slot {
        private final int partyNumber;
        private final String partyName;
        private final int votes;
        private int seats;

        private Slot(int partyNumber, String partyName, int votes) {
            this.partyNumber = partyNumber;
            this.partyName = partyName;
            this.votes = votes;
        }

        int partyNumber() { return partyNumber; }
        int votes() { return votes; }
        int seats() { return seats; }
        double average() { return (double) votes / (seats + 1); }
    }
}
