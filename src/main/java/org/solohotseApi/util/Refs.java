package org.solohotseApi.entity;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Générateur de références uniques et lisibles pour les entités métier.
 *
 * <p>Format : {@code PREFIXE-YYMMDD-XXXXXX} où {@code XXXXXX} est un suffixe
 * aléatoire de 6 caractères, tiré d'un alphabet sans caractères ambigus
 * ({@code 0/O}, {@code 1/I}, {@code 8/B} tolérés).</p>
 *
 * <p>Exemple : {@code SOLO-261114-K7X9MQ}</p>
 *
 * <p>Classe utilitaire non instanciable, non héritable.</p>
 */
public final class Refs {

    /* ═══════════════════════════ Alphabet ═══════════════════════════ */

    /**
     * Alphabet sans caractères ambigus (ni {@code 0/O}, ni {@code 1/I}).
     * Longueur : 32 caractères → 5 bits par caractère, parfait pour un générateur uniforme.
     */
    private static final char[] ALPHABET =
            "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();

    /** Longueur du suffixe aléatoire (6 par défaut, augmente la marge de collision). */
    private static final int SUFFIX_LEN = 6;

    /** Source d'aléa cryptographiquement sûre. */
    private static final SecureRandom RANDOM = new SecureRandom();

    /* ═══════════════════════════ Format date ═══════════════════════════ */

    /** Format court date (YYMMDD), utilisé dans les références. */
    private static final DateTimeFormatter DATE_SHORT = DateTimeFormatter.ofPattern("yyMMdd");

    /** Format complet date+heure (YYMMDDHHmmss), pour les traces et audits. */
    private static final DateTimeFormatter DATE_TIME_SHORT = DateTimeFormatter.ofPattern("yyMMddHHmmss");

    /* ═══════════════════════════ Préfixes ═══════════════════════════ */

    private static final String PREFIX_COMMANDE   = "SOLO-";
    private static final String PREFIX_PAIEMENT   = "PAY-";
    private static final String PREFIX_MEDIA      = "MED-";
    private static final String PREFIX_SERIE      = "SER-";
    private static final String PREFIX_FACTURE    = "FAC-";
    private static final String PREFIX_REMBOURSEMENT = "RMB-";

    /* ═══════════════════════════ Constructeur ═══════════════════════════ */

    private Refs() {
        throw new UnsupportedOperationException("Classe utilitaire : ne pas instancier");
    }

    /* ═══════════════════════════ API publique ═══════════════════════════ */

    /**
     * Référence de commande.
     * Format : {@code SOLO-YYMMDD-XXXXXX}
     * Exemple : {@code SOLO-261114-K7X9MQ}
     */
    public static String commande() {
        return generate(PREFIX_COMMANDE, LocalDate.now());
    }

    /**
     * Référence de paiement.
     * Format : {@code PAY-YYMMDD-XXXXXX}
     */
    public static String paiement() {
        return generate(PREFIX_PAIEMENT, LocalDate.now());
    }

    /**
     * Référence de remboursement.
     * Format : {@code RMB-YYMMDD-XXXXXX}
     */
    public static String remboursement() {
        return generate(PREFIX_REMBOURSEMENT, LocalDate.now());
    }

    /**
     * Référence de facture.
     * Format : {@code FAC-YYMMDD-XXXXXX}
     */
    public static String facture() {
        return generate(PREFIX_FACTURE, LocalDate.now());
    }

    /**
     * Référence de média (optionnel, si vous voulez un code lisible côté client).
     * Format : {@code MED-YYMMDD-XXXXXX}
     */
    public static String media() {
        return generate(PREFIX_MEDIA, LocalDate.now());
    }

    /**
     * Référence de série.
     * Format : {@code SER-YYMMDD-XXXXXX}
     */
    public static String serie() {
        return generate(PREFIX_SERIE, LocalDate.now());
    }

    /**
     * Référence générique avec un préfixe personnalisé.
     *
     * @param prefix préfixe (ex. {@code "ABC-"}), ne doit pas être vide
     * @return {@code PREFIXE-YYMMDD-XXXXXX}
     */
    public static String custom(String prefix) {
        if (prefix == null || prefix.isBlank()) {
            throw new IllegalArgumentException("Préfixe vide");
        }
        String p = prefix.endsWith("-") ? prefix : prefix + "-";
        return generate(p, LocalDate.now());
    }

    /**
     * Suffixe aléatoire de {@code SUFFIX_LEN} caractères (utile pour des codes courts).
     */
    public static String suffixe() {
        return randomSuffix(SUFFIX_LEN);
    }

    /**
     * Suffixe aléatoire d'une longueur donnée.
     *
     * @param n longueur (1 à 64)
     */
    public static String suffixe(int n) {
        if (n < 1 || n > 64) {
            throw new IllegalArgumentException("Longueur du suffixe entre 1 et 64 : " + n);
        }
        return randomSuffix(n);
    }

    /* ═══════════════════════════ Helpers privés ═══════════════════════════ */

    /** Génère {@code PREFIXE-YYMMDD-XXXXXX}. */
    private static String generate(String prefix, LocalDate date) {
        StringBuilder sb = new StringBuilder(prefix.length() + 6 + 1 + SUFFIX_LEN);
        sb.append(prefix)
                .append(date.format(DATE_SHORT))
                .append('-')
                .append(randomSuffix(SUFFIX_LEN));
        return sb.toString();
    }

    /** Génère un suffixe aléatoire uniforme de {@code n} caractères. */
    private static String randomSuffix(int n) {
        char[] out = new char[n];
        for (int i = 0; i < n; i++) {
            out[i] = ALPHABET[RANDOM.nextInt(ALPHABET.length)];
        }
        return new String(out);
    }

    /* ═══════════════════════════ Helpers de validation ═══════════════════════════ */

    /**
     * Vérifie qu'une référence respecte le format {@code PREFIXE-YYMMDD-XXXXXX}
     * (lettres majuscules + chiffres, sans ambigus).
     */
    public static boolean isValid(String ref) {
        if (ref == null) return false;
        String[] parts = ref.split("-", 3);
        if (parts.length != 3) return false;
        String prefix = parts[0];
        String date = parts[1];
        String suffix = parts[2];
        return prefix.matches("[A-Z]{2,10}")
                && date.matches("\\d{6}")
                && suffix.matches("[A-Z0-9]{" + SUFFIX_LEN + "}");
    }

    /**
     * Extrait la date d'une référence {@code PREFIXE-YYMMDD-XXXXXX}.
     * Retourne {@code null} si le format est invalide.
     */
    public static LocalDate extractDate(String ref) {
        if (!isValid(ref)) return null;
        try {
            String date = ref.split("-", 3)[1];
            int yy = Integer.parseInt(date.substring(0, 2));
            int mm = Integer.parseInt(date.substring(2, 4));
            int dd = Integer.parseInt(date.substring(4, 6));
            // Hypothèse : 2000 + YY (à ajuster si vous vivez au-delà de 2099)
            return LocalDate.of(2000 + yy, mm, dd);
        } catch (Exception e) {
            return null;
        }
    }

    /* ═══════════════════════════ Debug / horodatage complet ═══════════════════════════ */

    /**
     * Horodatage complet (pour les logs, pas pour les références).
     * Exemple : {@code 20261114-153045}
     */
    public static String timestamp() {
        return LocalDateTime.now().format(DATE_TIME_SHORT);
    }
}