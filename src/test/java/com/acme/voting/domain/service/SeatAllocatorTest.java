package com.acme.voting.domain.service;

import com.acme.voting.domain.model.SeatShare;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SeatAllocatorTest {

    private static final Map<Integer, String> NAMES = Map.of(1, "Alfa", 2, "Beta", 3, "Gama", 4, "Delta");

    @Test
    void quotientRoundsUpOnlyAboveHalf() {
        assertThat(SeatAllocator.electoralQuotient(100, 9)).isEqualTo(11);  // 11,11 → 11
        assertThat(SeatAllocator.electoralQuotient(105, 10)).isEqualTo(10); // 10,5 → 10
        assertThat(SeatAllocator.electoralQuotient(106, 10)).isEqualTo(11); // 10,6 → 11
        assertThat(SeatAllocator.electoralQuotient(3, 9)).isEqualTo(1);     // nunca zero
    }

    @Test
    void distributesQuotientSeatsThenLeftoversByHighestAverage() {
        // 9 cadeiras, 10.000 votos → QE 1.111
        List<SeatShare> result = SeatAllocator.allocate(
                Map.of(1, 4_200, 2, 3_300, 3, 1_400, 4, 1_100), NAMES, 9);

        assertThat(result).extracting(s -> s.partyName() + "=" + s.seats())
                .containsExactly("Alfa=4", "Beta=3", "Gama=1", "Delta=1");
    }

    @Test
    void givesAllSeatsByAverageWhenNoPartyReachesTheQuotient() {
        List<SeatShare> result = SeatAllocator.allocate(Map.of(1, 3, 2, 2), NAMES, 9);

        assertThat(result.stream().mapToInt(SeatShare::seats).sum()).isEqualTo(9);
        assertThat(result.get(0).partyName()).isEqualTo("Alfa");
    }

    @Test
    void returnsNoSeatsWithoutVotes() {
        assertThat(SeatAllocator.allocate(Map.of(1, 0, 2, 0), NAMES, 9)).isEmpty();
        assertThat(SeatAllocator.allocate(Map.of(), NAMES, 9)).isEmpty();
    }

    @Test
    void keepsPartiesButNoSeatsWhenChamberHasZeroSeats() {
        assertThat(SeatAllocator.allocate(Map.of(1, 10), NAMES, 0))
                .singleElement()
                .extracting(SeatShare::seats).isEqualTo(0);
    }

    @Test
    void rejectsNegativeSeats() {
        assertThatThrownBy(() -> SeatAllocator.allocate(Map.of(1, 10), NAMES, -1))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
