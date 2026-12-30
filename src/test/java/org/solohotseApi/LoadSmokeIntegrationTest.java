package org.solohotseApi;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Fumée sous charge LÉGÈRE sur les routes PUBLIques : l'application réelle
 * démarre en CI sur le PostgreSQL du workflow (comme les tests de schéma) et
 * reçoit des requêtes concurrentes via HTTP.
 *
 * <p>Objectif : vérifier qu'aucune erreur 5xx ne survient sous concurrence
 * modérée et que les latences restent bornées — ce n'est PAS un benchmark
 * (l'environnement CI mutualisé ne le permet pas). Sans base d'intégration
 * (IT_PG_HOST absent), le test est proprement ignoré.</p>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.jpa.hibernate.ddl-auto=update")
class LoadSmokeIntegrationTest {

    private static final int REQUETES = 100;
    private static final int CONCURRENCE = 20;
    private static final long P95_MAX_MS = 8_000;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry r) {
        String hote = env("IT_PG_HOST", "localhost");
        String port = env("IT_PG_PORT", "5432");
        r.add("spring.datasource.url",
                () -> "jdbc:postgresql://" + hote + ":" + port + "/" + env("IT_PG_DB", "gestion_it"));
        r.add("spring.datasource.username", () -> env("IT_PG_USER", "it"));
        r.add("spring.datasource.password", () -> env("IT_PG_PASSWORD", "it_secret"));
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

    private static String baseUrl;

    @BeforeAll
    static void exigerLeServiceEtResoudreLEndpoint(
            @org.springframework.beans.factory.annotation.Autowired org.springframework.core.env.Environment envPort) {
        assumeTrue(PostgresSchemaIntegrationTest.serviceDisponible(),
                "PostgreSQL d'intégration non fourni (IT_PG_HOST absent) : ignoré");
        baseUrl = "http://localhost:" + envPort.getProperty("local.server.port");
    }

    @Test
    void routesPubliques_aucune5xx_etLatenceBornee() throws Exception {
        List<String> routes = List.of("/api/search/medias", "/api/licences");
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        ExecutorService pool = Executors.newFixedThreadPool(CONCURRENCE);

        List<Long> latences = java.util.Collections.synchronizedList(new ArrayList<>());
        List<Integer> statuts = java.util.Collections.synchronizedList(new ArrayList<>());

        List<CompletableFuture<Void>> futures = IntStream.range(0, REQUETES)
                .mapToObj(i -> CompletableFuture.runAsync(() -> {
                    String route = routes.get(i % routes.size());
                    long debut = System.nanoTime();
                    try {
                        HttpResponse<String> rep = client.send(
                                HttpRequest.newBuilder(URI.create(baseUrl + route))
                                        .timeout(Duration.ofSeconds(20))
                                        .GET().build(),
                                HttpResponse.BodyHandlers.ofString());
                        statuts.add(rep.statusCode());
                    } catch (Exception e) {
                        statuts.add(-1);   // erreur transport : comptabilisée comme échec
                    }
                    latences.add((System.nanoTime() - debut) / 1_000_000);
                }, pool))
                .toList();
        futures.forEach(CompletableFuture::join);
        pool.shutdown();

        // 1. Aucune erreur serveur ni transport (5xx / -1)
        long erreurs = statuts.stream().filter(s -> s < 200 || s >= 500).count();
        assertThat(erreurs).as("Aucun 5xx ni échec transport sur %d requêtes (%s)", REQUETES, statuts)
                .isZero();

        // 2. Latences bornées (p95)
        List<Long> triees = new ArrayList<>(latences);
        triees.sort(Comparator.naturalOrder());
        long p95 = triees.get((int) Math.ceil(0.95 * triees.size()) - 1);
        assertThat(p95).as("p95 des latences (ms)").isLessThanOrEqualTo(P95_MAX_MS);
    }
}
