package org.solohotseApi.integration;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.LinkedHashMap;
import java.util.Map;

/** Client HTTP de l'API PRIPEO. La cle reste cote serveur. */
@Component
public class PripeoClient {

    public static class PripeoException extends RuntimeException {
        public PripeoException(String message, Throwable cause) { super(message, cause); }
    }

    public record Env<T>(boolean succes, T donnees, String message) {}
    public record CarteRes(String paymentId, String clientSecret, Long transactionId,
                           Long montantTotal, Long commissionPripeo, String devise, String statut) {}
    public record PaypalRes(String orderId, String lienApprobation, Long transactionId,
                            Long montantTotal, Long commissionPripeo) {}
    public record CaptureRes(String orderId, String captureId, String statut, String message) {}
    public record TransactionRes(String paymentId, Long montantTotal, Long commissionPripeo, Long montantMarchand,
                                 String devise, String statut, String referenceCommande) {}
    public record RemboursementRes(String refundId, Long montantRembourse, String statut, String paymentId) {}

    private final RestClient http;
    private final boolean configure;

    public PripeoClient(@Value("${pripeo.base-url}") String baseUrl,
                        @Value("${pripeo.api-key:}") String apiKey) {
        this.configure = apiKey != null && !apiKey.isBlank();
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(3_000);
        f.setReadTimeout(10_000);
        ObjectMapper mapper = JsonMapper.builder()
                .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
                .build();
        this.http = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(f)
                .defaultHeader("X-Pripeo-Key", apiKey == null ? "" : apiKey)
                .messageConverters(c -> c.add(0, new MappingJackson2HttpMessageConverter(mapper)))
                .build();
    }

    public boolean estConfigure() { return configure; }

    private <T> T call(RestClient.RequestHeadersSpec<?> spec, ParameterizedTypeReference<Env<T>> type) {
        try {
            Env<T> r = spec.retrieve().body(type);
            if (r == null || !r.succes() || r.donnees() == null) {
                throw new PripeoException("Reponse PRIPEO invalide", null);
            }
            return r.donnees();
        } catch (RestClientResponseException e) {
            throw new PripeoException("PRIPEO HTTP " + e.getStatusCode().value(), e);
        } catch (ResourceAccessException e) {
            throw new PripeoException("PRIPEO injoignable", e);
        }
    }

    private static String nz(String s) { return s == null ? "" : s; }

    public CarteRes creerCarte(long centimes, String devise, String reference, String description,
                               String nom, String email) {
        return call(http.post().uri("/paiement/creer").contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("montant", centimes, "devise", devise.toLowerCase(), "reference", reference,
                                "description", description, "client_nom", nz(nom), "client_email", nz(email))),
                new ParameterizedTypeReference<Env<CarteRes>>() {});
    }

    public PaypalRes creerPaypal(long centimes, String devise, String reference, String description,
                                 String nom, String email, String urlRetour, String urlAnnuler) {
        return call(http.post().uri("/paypal/creer-commande").contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("montant", centimes, "devise", devise.toUpperCase(), "reference", reference,
                                "description", description, "client_nom", nz(nom), "client_email", nz(email),
                                "url_retour", urlRetour, "url_annuler", urlAnnuler)),
                new ParameterizedTypeReference<Env<PaypalRes>>() {});
    }

    public CaptureRes capturerPaypal(String orderId) {
        return call(http.post().uri("/paypal/capturer").contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("order_id", orderId)),
                new ParameterizedTypeReference<Env<CaptureRes>>() {});
    }

    public TransactionRes transaction(String paymentId) {
        return call(http.get().uri("/transaction/{id}", paymentId),
                new ParameterizedTypeReference<Env<TransactionRes>>() {});
    }

    public RemboursementRes rembourser(String paymentId, Long centimes, String raison) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("payment_id", paymentId);
        if (centimes != null) body.put("montant", centimes);
        body.put("raison", raison == null ? "requested_by_customer" : raison);
        return call(http.post().uri("/remboursement").contentType(MediaType.APPLICATION_JSON).body(body),
                new ParameterizedTypeReference<Env<RemboursementRes>>() {});
    }
}