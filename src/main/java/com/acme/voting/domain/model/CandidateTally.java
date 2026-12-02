package com.acme.voting.domain.model;

/**
 * Votação de um candidato dentro do seu município, pronta para exibição.
 *
 * @param share fração dos votos do cargo no município (0 a 1)
 */
public record CandidateTally(int number, String name, int partyNumber, String partyName, int votes, double share) {

    public static CandidateTally of(Candidate candidate, int totalVotesForRole) {
        double share = totalVotesForRole == 0 ? 0 : (double) candidate.getVotos() / totalVotesForRole;
        return new CandidateTally(
                candidate.getNumber(),
                candidate.getName(),
                candidate.getParty().getNumber(),
                candidate.getParty().getName(),
                candidate.getVotos(),
                share);
    }
}
