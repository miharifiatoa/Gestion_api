package org.solohotseApi.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.BatchSize;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

@Entity
@Table(name = "attribut_definition")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AttributDefinition {

    /* ═════════ Types ═════════ */

    public enum Portee { ACTIVITE, LOCALISATION, GROUPEMENT, BENEFICIAIRE }

    /** Nature du TITRE de l'attribut (la colonne) : un libellé ou une date (ex. suivi du 15/03/2025). */
    public enum TypeTitre { TEXTE, DATE }

    /** Nature de la VALEUR saisie. */
    public enum TypeDonnee {
        TEXTE, ENTIER, DECIMAL, BOOLEEN, DATE, DATE_HEURE, CHOIX;

        /** Accepte aussi les anciennes valeurs libres (String, Integer, Double…). */
        public static TypeDonnee parse(String s) {
            if (s == null || s.isBlank()) return TEXTE;
            String k = Normalizer.normalize(s, Normalizer.Form.NFD)
                    .replaceAll("\\p{M}", "").trim().toLowerCase().replace(' ', '_');
            return switch (k) {
                case "integer", "int", "long", "entier" -> ENTIER;
                case "double", "float", "decimal", "number", "nombre", "reel" -> DECIMAL;
                case "boolean", "bool", "booleen" -> BOOLEEN;
                case "date" -> DATE;
                case "datetime", "date_heure", "timestamp" -> DATE_HEURE;
                case "select", "choix", "enum", "liste" -> CHOIX;
                default -> TEXTE;
            };
        }
    }

    /* ═════════ Colonnes ═════════ */

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idAttribut;

    /** Libellé affiché. Généré depuis titreDate quand typeTitre = DATE. */
    private String nomAttribut;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_titre", nullable = false, length = 10)
    @Builder.Default
    private TypeTitre typeTitre = TypeTitre.TEXTE;

    /** Renseignée quand typeTitre = DATE. */
    @Column(name = "titre_date")
    private LocalDate titreDate;

    /** Type de la valeur (chaîne conservée pour compatibilité : voir resolveType()). */
    private String typeDonnee;

    /**
     * Format :
     *  - DATE / DATE_HEURE : motif java.time (ex. dd/MM/yyyy). Défaut : yyyy-MM-dd.
     *  - TEXTE : expression régulière facultative (ex. [A-Z]{3}-\d{4}).
     */
    @Column(name = "format", length = 100)
    private String format;

    /** Choix possibles pour CHOIX, séparés par « ; ». */
    @Column(name = "options", length = 2000)
    private String options;

    @Column(name = "valeur_min") private Double valeurMin;
    @Column(name = "valeur_max") private Double valeurMax;

    /**
     * Obligatoire : toute valeur doit être renseignée pour CHAQUE bénéficiaire
     * des groupements qui participent à l'activité (portée BENEFICIAIRE).
     */
    @Column(name = "requis", nullable = false)
    @Builder.Default
    private Boolean requis = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "portee", nullable = false, length = 20)
    @Builder.Default
    private Portee portee = Portee.BENEFICIAIRE;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_activite")
    @JsonIgnoreProperties({"attributDefinitions", "groupements", "programme", "hibernateLazyInitializer", "handler"})
    private Activite activite;

    @OneToMany(mappedBy = "attribut", cascade = CascadeType.ALL, fetch = FetchType.LAZY, orphanRemoval = true)
    @Builder.Default
    @BatchSize(size = 50)
    @JsonIgnoreProperties({"attribut", "hibernateLazyInitializer", "handler"})
    private List<ValeurAttribut> valeurs = new ArrayList<>();

    /* ═════════ JSON dérivé ═════════ */

    @JsonProperty(value = "idActivite", access = JsonProperty.Access.READ_ONLY)
    public Long getIdActiviteFlat() {
        return activite != null ? activite.getIdActivite() : null;
    }

    @JsonProperty(value = "optionsListe", access = JsonProperty.Access.READ_ONLY)
    public List<String> getOptionsListe() {
        if (options == null || options.isBlank()) return List.of();
        return Arrays.stream(options.split(";")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    /* ═════════ Normalisation ═════════ */

    public TypeDonnee resolveType() { return TypeDonnee.parse(typeDonnee); }

    @PrePersist @PreUpdate
    public void normaliser() {
        if (typeTitre == null) typeTitre = TypeTitre.TEXTE;
        if (portee == null) portee = Portee.BENEFICIAIRE;
        if (requis == null) requis = false;
        if (typeTitre == TypeTitre.DATE) {
            if (titreDate == null) throw new IllegalArgumentException("titreDate est obligatoire quand le titre est une date.");
            if (nomAttribut == null || nomAttribut.isBlank()) {
                nomAttribut = titreDate.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
            }
        } else {
            titreDate = null;
            if (nomAttribut == null || nomAttribut.isBlank()) throw new IllegalArgumentException("nomAttribut est obligatoire.");
        }
        if (resolveType() == TypeDonnee.CHOIX && getOptionsListe().isEmpty()) {
            throw new IllegalArgumentException("Un attribut de type CHOIX doit définir ses options.");
        }
        if (valeurMin != null && valeurMax != null && valeurMin > valeurMax) {
            throw new IllegalArgumentException("valeurMin doit être inférieure ou égale à valeurMax.");
        }
        if (resolveType() == TypeDonnee.TEXTE && format != null && !format.isBlank()) {
            try { Pattern.compile(format); }
            catch (PatternSyntaxException e) { throw new IllegalArgumentException("Format (expression régulière) invalide : " + e.getDescription()); }
        }
    }

    /* ═════════ Validation d'une valeur ═════════ */

    /** @return null si la valeur est valide, sinon le message d'erreur. */
    public String validerValeur(String brut) {
        String v = brut == null ? "" : brut.trim();
        String nom = nomAttribut == null ? "Attribut" : nomAttribut;
        if (v.isEmpty()) return Boolean.TRUE.equals(requis) ? "« " + nom + " » est obligatoire." : null;
        try {
            switch (resolveType()) {
                case ENTIER -> { return borne(nom, Long.parseLong(v)); }
                case DECIMAL -> { return borne(nom, Double.parseDouble(v.replace(',', '.'))); }
                case BOOLEEN -> {
                    if (!List.of("true", "false", "oui", "non", "1", "0").contains(v.toLowerCase()))
                        return "« " + nom + " » : valeur booléenne attendue (oui/non).";
                }
                case DATE -> LocalDate.parse(v, DateTimeFormatter.ofPattern(format == null || format.isBlank() ? "yyyy-MM-dd" : format));
                case DATE_HEURE -> LocalDateTime.parse(v, DateTimeFormatter.ofPattern(format == null || format.isBlank() ? "yyyy-MM-dd'T'HH:mm" : format));
                case CHOIX -> {
                    if (!getOptionsListe().contains(v)) return "« " + nom + " » : choisir parmi " + String.join(", ", getOptionsListe()) + ".";
                }
                case TEXTE -> {
                    if (format != null && !format.isBlank() && !v.matches(format))
                        return "« " + nom + " » : format attendu " + format + ".";
                }
            }
        } catch (NumberFormatException e) {
            return "« " + nom + " » : nombre attendu.";
        } catch (DateTimeParseException | IllegalArgumentException e) {
            return "« " + nom + " » : date attendue au format " + (format == null || format.isBlank() ? "par défaut" : format) + ".";
        }
        return null;
    }

    private String borne(String nom, double n) {
        if (valeurMin != null && n < valeurMin) return "« " + nom + " » doit être ≥ " + valeurMin + ".";
        if (valeurMax != null && n > valeurMax) return "« " + nom + " » doit être ≤ " + valeurMax + ".";
        return null;
    }
}