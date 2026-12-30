package org.solohotseApi.security;

import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Anti brute-force en mémoire (suffisant pour une instance unique ; passer à Redis si plusieurs instances).
 * Verrouillage temporaire (pas définitif) pour limiter le risque de déni de service sur un compte.
 */
@Service
public class LoginAttemptService {

    private static final Duration FENETRE = Duration.ofMinutes(15);
    private static final Duration VERROU = Duration.ofMinutes(15);

    private record Etat(int echecs, Instant debut, Instant verrouJusqua) {}

    private final ConcurrentHashMap<String, Etat> etats = new ConcurrentHashMap<>();

    public boolean estVerrouille(String cle) {
        Etat e = etats.get(cle);
        return e != null && e.verrouJusqua() != null && Instant.now().isBefore(e.verrouJusqua());
    }

    /** @return true si CET échec déclenche le verrouillage. */
    public boolean echec(String cle, int max) {
        boolean[] verrouille = {false};
        Instant now = Instant.now();
        etats.compute(cle, (k, e) -> {
            boolean perime = e == null
                    || (now.isAfter(e.debut().plus(FENETRE))
                    && (e.verrouJusqua() == null || now.isAfter(e.verrouJusqua())));
            if (perime) e = new Etat(0, now, null);
            int n = e.echecs() + 1;
            if (n >= max) {
                verrouille[0] = true;
                return new Etat(0, now, now.plus(VERROU));
            }
            return new Etat(n, e.debut(), e.verrouJusqua());
        });
        purger();
        return verrouille[0];
    }

    public void succes(String cle) {
        etats.remove(cle);
    }

    /** Efface tous les compteurs (utile pour les tests et le réinitialisation admin). */
    public void clear() {
        etats.clear();
    }

    private void purger() {
        if (etats.size() < 10_000) return;
        Instant now = Instant.now();
        etats.entrySet().removeIf(en -> now.isAfter(en.getValue().debut().plus(FENETRE))
                && (en.getValue().verrouJusqua() == null || now.isAfter(en.getValue().verrouJusqua())));
    }
}