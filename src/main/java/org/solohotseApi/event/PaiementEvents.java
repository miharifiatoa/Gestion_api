package org.solohotseApi.event;

/** Evenements publies pendant la transaction ; les emails partent apres validation (voir PaiementMailListener). */
public final class PaiementEvents {
    private PaiementEvents() {}
    public record CommandePayee(Long idCommande) {}
    public record Echoue(Long idCommande) {}
    public record Anomalie(Long idPaiement, String motif) {}
}