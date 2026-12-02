package com.acme.voting.domain.model;

/**
 * Cadeiras de vereador que um partido conquistou num município.
 */
public record SeatShare(int partyNumber, String partyName, int votes, int seats) {
}
