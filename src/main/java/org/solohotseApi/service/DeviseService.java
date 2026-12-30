package org.solohotseApi.service;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.solohotseApi.entity.Devise;
import org.solohotseApi.repository.DeviseRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DeviseService {

    private static final Logger log = LoggerFactory.getLogger(DeviseService.class);
    private static final String FRANKFURTER_API = "https://api.frankfurter.dev/v2/rates?base=USD";

    private final DeviseRepository deviseRepo;

    // ═══════════════════════════════════════════════════════════════════
    // Lecture d'un taux
    // ═══════════════════════════════════════════════════════════════════

    /**
     * Retourne les informations de change d'une devise.
     * - tauxVersUsd : combien d'USD vaut 1 unité de cette devise
     * - tauxDepuisUsd : combien d'unités de cette devise vaut 1 USD
     */
    @Transactional(readOnly = true)
    public Map<String, Object> taux(String code) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Code devise requis");
        }
        String c = code.trim().toUpperCase();

        Devise d = deviseRepo.findById(c)
                .orElseThrow(() -> new IllegalArgumentException("Devise inconnue : " + code));

        BigDecimal tauxVersUsd = d.getTauxVersUsd() != null ? d.getTauxVersUsd() : BigDecimal.ONE;

        // tauxDepuisUsd = 1 / tauxVersUsd
        BigDecimal tauxDepuisUsd = null;
        if (tauxVersUsd.signum() > 0) {
            tauxDepuisUsd = BigDecimal.ONE.divide(tauxVersUsd, 6, RoundingMode.HALF_UP);
        }

        Map<String, Object> out = new HashMap<>();
        out.put("code", d.getCode());
        out.put("libelle", d.getLibelle());
        out.put("symbole", d.getSymbole());
        out.put("plafond", d.getPlafond());
        out.put("actif", d.getActif());
        out.put("tauxVersUsd", tauxVersUsd);
        out.put("tauxDepuisUsd", tauxDepuisUsd);
        out.put("tauxMisAJourLe", d.getTauxMisAJourLe());
        return out;
    }

    /**
     * Convertit un montant d'une devise vers une autre (pivot USD).
     */
    @Transactional(readOnly = true)
    public Map<String, Object> convertir(BigDecimal montant, String from, String to) {
        if (montant == null) throw new IllegalArgumentException("Montant requis");
        if (from == null || to == null) throw new IllegalArgumentException("Devises requises");

        String f = from.trim().toUpperCase();
        String t = to.trim().toUpperCase();

        if (f.equals(t)) {
            return Map.of("montant", montant, "devise", t);
        }

        Devise src = deviseRepo.findById(f)
                .orElseThrow(() -> new IllegalArgumentException("Devise source inconnue : " + from));
        Devise dst = deviseRepo.findById(t)
                .orElseThrow(() -> new IllegalArgumentException("Devise cible inconnue : " + to));

        // montant → USD → devise cible
        BigDecimal montantUsd = montant.multiply(src.getTauxVersUsd() != null ? src.getTauxVersUsd() : BigDecimal.ONE);
        BigDecimal tauxCible = dst.getTauxVersUsd() != null ? dst.getTauxVersUsd() : BigDecimal.ONE;
        BigDecimal resultat = tauxCible.signum() > 0
                ? montantUsd.divide(tauxCible, 2, RoundingMode.HALF_UP)
                : montantUsd;

        Map<String, Object> out = new HashMap<>();
        out.put("montant", resultat);
        out.put("devise", t);
        out.put("tauxUtilise", src.getTauxVersUsd() + " → " + tauxCible);
        return out;
    }

    // ═══════════════════════════════════════════════════════════════════
    // Synchronisation Frankfurter
    // ═══════════════════════════════════════════════════════════════════

    @Scheduled(cron = "0 0 */6 * * *")
    @Transactional
    public int refreshRates() {
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> resp = new RestTemplate().getForObject(FRANKFURTER_API, Map.class);
            if (resp == null) return 0;

            @SuppressWarnings("unchecked")
            Map<String, Double> rates = (Map<String, Double>) resp.get("rates");
            if (rates == null) return 0;

            int n = 0;
            for (var entry : rates.entrySet()) {
                String code = entry.getKey();
                BigDecimal taux = BigDecimal.valueOf(entry.getValue());
                if (taux.signum() == 0) continue;

                deviseRepo.findById(code).ifPresent(d -> {
                    d.setTauxVersUsd(BigDecimal.ONE.divide(taux, 6, RoundingMode.HALF_UP));
                    d.setTauxMisAJourLe(LocalDateTime.now());
                    deviseRepo.save(d);
                });
                n++;
            }
            log.info("Taux de change mis à jour : {} devises", n);
            return n;
        } catch (Exception e) {
            log.warn("Rafraîchissement des taux échoué : {}", e.getMessage());
            return 0;
        }
    }
}