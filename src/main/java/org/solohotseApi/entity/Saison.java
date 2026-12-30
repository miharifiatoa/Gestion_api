package org.solohotseApi.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Saisons du Grand Sud malgache (hémisphère sud) : pluies de novembre à avril, saison sèche de mai à octobre. */
public enum Saison {
    PLUIES("Saison des pluies (nov.–avr.)"),
    SECHE("Saison sèche (mai–oct.)");

    private final String libelle;
    Saison(String libelle) { this.libelle = libelle; }
    public String libelle() { return libelle; }

    public static Saison de(LocalDate d) {
        int m = d.getMonthValue();
        return (m >= 11 || m <= 4) ? PLUIES : SECHE;
    }
    public static Saison de(LocalDateTime d) { return de(d.toLocalDate()); }

    /** Année de rattachement : la saison des pluies nov. 2024 → avr. 2025 porte l'année 2024. */
    public static int anneeSaison(LocalDate d) {
        return (de(d) == PLUIES && d.getMonthValue() <= 4) ? d.getYear() - 1 : d.getYear();
    }
    public static int anneeSaison(LocalDateTime d) { return anneeSaison(d.toLocalDate()); }
}