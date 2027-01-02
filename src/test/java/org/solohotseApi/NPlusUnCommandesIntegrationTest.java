package org.solohotseApi;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.solohotseApi.entity.Commande;
import org.solohotseApi.entity.CommandeLigne;
import org.solohotseApi.service.CommandeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * LOT 7 — garde anti-N+1 sur PostgreSQL RÉEL (service du workflow CI).
 *
 * <p>Cible : {@code CommandeService.mesCommandes()}, dont le join fetch des
 * lignes (LOT 2) doit ramener l'historique d'un acteur en UNE requête SQL,
 * quel que soit le nombre de commandes. On compte les requêtes émises par
 * Hibernate (logger {@code org.hibernate.SQL}) lors de l'appel réel au
 * service, avec un petit volume (2 commandes) puis un grand volume
 * (25 commandes, 3 lignes chacune), et on exige le MÊME nombre — 1.</p>
 *
 * <p>Si le join fetch disparaît, chaque commande déclenche une requête de
 * chargement paresseux de ses lignes (1 + N) : le comptage du grand volume
 * dépasse celui du petit volume et ce test échoue. Les lignes sont touchées
 * DANS la transaction de mesure, comme lors d'une lecture réelle.</p>
 *
 * <p>Sans {@code IT_PG_HOST} (local), le test est proprement ignoré.</p>
 */
@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=update",
        "logging.level.org.hibernate.SQL=DEBUG"
})
class NPlusUnCommandesIntegrationTest {

    private static final int PETIT_VOLUME = 2;
    private static final int GRAND_VOLUME = 25;
    private static final int LIGNES_PAR_COMMANDE = 3;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",
                () -> "jdbc:postgresql://" + env("IT_PG_HOST", "localhost") + ":" + env("IT_PG_PORT", "5432")
                        + "/" + env("IT_PG_DB", "gestion_it"));
        r.add("spring.datasource.username", () -> env("IT_PG_USER", "it"));
        r.add("spring.datasource.password", () -> env("IT_PG_PASSWORD", "it_secret"));
        // Secrets valides (SecretStartupValidator exige ≥ 32/16 caractères et
        // refuse les valeurs de démonstration) — même pattern que les autres
        // tests d'intégration PostgreSQL.
        r.add("app.jwt.secret", () -> "cle-jwt-integration-0123456789abcdef0123456789");
        r.add("app.otp.secret", () -> "otp-secret-integration-0123456789abcdef");
        r.add("minio.access-key", () -> "minio-integration");
        r.add("minio.secret-key", () -> "minio-secret-integration-0123456789");
        r.add("antivirus.enabled", () -> "false");
    }

    private static String env(String cle, String defaut) {
        String v = System.getenv(cle);
        return (v == null || v.isBlank()) ? defaut : v;
    }

    @BeforeAll
    static void exigerLeService() {
        assumeTrue(PostgresSchemaIntegrationTest.serviceDisponible(),
                "PostgreSQL d'intégration non fourni (IT_PG_HOST absent) : ignoré");
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired CommandeService commandeService;
    @Autowired PlatformTransactionManager transactionManager;

    @Test
    void mesCommandes_nombreDeRequetesConstantQuelQueSoitLeVolume() {
        String suffixe = UUID.randomUUID().toString().substring(0, 8);
        String acteurPetit = "lot7-" + suffixe + "-petit";
        String acteurGrand = "lot7-" + suffixe + "-grand";
        try {
            creerCommandes(acteurPetit, PETIT_VOLUME);
            creerCommandes(acteurGrand, GRAND_VOLUME);

            // Premier usage (plans de requêtes Hibernate…) : non compté.
            mesurer(acteurPetit, PETIT_VOLUME);

            long petit = mesurer(acteurPetit, PETIT_VOLUME);
            long grand = mesurer(acteurGrand, GRAND_VOLUME);

            // Le join fetch LOT 2 : exactement 1 requête dans les deux cas.
            // Un comptage qui croît avec le volume = retour du N+1.
            assertThat(petit)
                    .as("Requêtes SQL pour %d commandes (petit volume)", PETIT_VOLUME)
                    .isEqualTo(1);
            assertThat(grand)
                    .as("Requêtes SQL pour %d commandes (grand volume) : doit rester constant",
                            GRAND_VOLUME)
                    .isEqualTo(petit);
        } finally {
            nettoyer(acteurPetit);
            nettoyer(acteurGrand);
        }
    }

    /**
     * Appelle {@code mesCommandes()} pour l'acteur (authentification posée
     * comme en requête réelle), touche les lignes dans la transaction, et
     * retourne le nombre de requêtes SQL « commande » émises pendant l'appel.
     */
    private long mesurer(String acteur, int commandesAttendues) {
        CompteurDeSql compteur = new CompteurDeSql();
        compteur.start();
        Logger sqlLog = (Logger) LoggerFactory.getLogger("org.hibernate.SQL");
        Level niveauPrecedent = sqlLog.getLevel();
        sqlLog.setLevel(Level.DEBUG);
        sqlLog.addAppender(compteur);
        try {
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(acteur, null, List.of()));
            long[] lignesLues = {0};
            List<Commande> commandes = new TransactionTemplate(transactionManager).execute(status -> {
                List<Commande> liste = commandeService.mesCommandes();
                // Toucher chaque ligne DANS la transaction : un chargement
                // paresseux éventuel émettrait sa requête ici et serait compté.
                for (Commande c : liste) {
                    for (CommandeLigne l : c.getLignes()) {
                        // force l'initialisation complète de la ligne
                        assertThat(l.getPrixApplique()).isNotNull();
                        lignesLues[0]++;
                    }
                }
                return liste;
            });
            assertThat(commandes).hasSize(commandesAttendues);
            assertThat(lignesLues[0])
                    .as("Toutes les lignes de l'historique doivent être lues")
                    .isEqualTo((long) commandesAttendues * LIGNES_PAR_COMMANDE);
            return compteur.requetesCommande();
        } finally {
            sqlLog.detachAppender(compteur);
            compteur.stop();
            sqlLog.setLevel(niveauPrecedent);
            SecurityContextHolder.clearContext();
        }
    }

    /** Insertion JDBC directe : aucun effet de bord JPA/audit pendant la mesure. */
    private void creerCommandes(String acteur, int nombre) {
        for (int i = 0; i < nombre; i++) {
            String reference = "L7-" + UUID.randomUUID().toString().replace("-", "").substring(0, 24);
            Long idCommande = jdbc.queryForObject(
                    "INSERT INTO commande (reference, acteur, statut, total, devise, cree_le, id_acteur) "
                            + "VALUES (?, ?, 'EN_ATTENTE_PAIEMENT', 30.00, 'EUR', NOW(), 999001) "
                            + "RETURNING id_commande",
                    Long.class, reference, acteur);
            for (long idMedia = 1; idMedia <= LIGNES_PAR_COMMANDE; idMedia++) {
                jdbc.update("INSERT INTO commande_ligne "
                                + "(id_commande, id_media, titre_snapshot, licence, prix_applique, devise) "
                                + "VALUES (?, ?, 'lot7', 'WEB', 10.00, 'EUR')",
                        idCommande, idMedia);
            }
        }
    }

    private void nettoyer(String acteur) {
        jdbc.update("DELETE FROM commande_ligne WHERE id_commande IN "
                + "(SELECT id_commande FROM commande WHERE acteur = ?)", acteur);
        jdbc.update("DELETE FROM commande WHERE acteur = ?", acteur);
    }

    /** Appender logback minimal : collecte les SQL émis sur le logger Hibernate. */
    private static final class CompteurDeSql extends AppenderBase<ILoggingEvent> {
        private final List<String> requetes = Collections.synchronizedList(new ArrayList<>());

        @Override
        protected void append(ILoggingEvent evenement) {
            String message = evenement.getFormattedMessage();
            if (message != null) {
                requetes.add(message);
            }
        }

        /** Requêtes touchant commande / commande_ligne (les autres tables — worker… — sont ignorées). */
        long requetesCommande() {
            synchronized (requetes) {
                return requetes.stream()
                        .filter(r -> r.toLowerCase().contains("commande"))
                        .count();
            }
        }
    }
}
