package org.solohotseApi.i18n;

import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Point d'accès unique aux messages d'erreur. Le CONTRAT est le français :
 * <ul>
 *   <li>toute locale non explicitement anglaise (défaut JVM, malgache, …) →
 *       français ({@code messages.properties}) — indépendant de la locale de la
 *       machine qui exécute le serveur ;</li>
 *   <li>seul l'anglais explicite ({@code Accept-Language: en}) reçoit la
 *       variante anglaise {@code messages_en.properties} ;</li>
 *   <li>clé inconnue → la clé elle-même (jamais d'exception au client).</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class Messages {

    private final MessageSource source;

    public String t(String cle, Object... args) {
        Locale demandee = LocaleContextHolder.getLocale();
        // Anglais UNIQUEMENT sur demande explicite "en" (le resolver HTTP renvoie
        // un en simple) — PAS pour la locale par défaut de la JVM (ex. en_US),
        // sinon un serveur anglophone servirait l'anglais au lieu du contrat.
        boolean anglaisExplicite = "en".equalsIgnoreCase(demandee.getLanguage())
                && demandee.getCountry().isEmpty();
        Locale locale = anglaisExplicite ? demandee : Locale.FRENCH;
        // Sans arguments : pas de MessageFormat (les apostrophes restent littérales).
        Object[] params = (args == null || args.length == 0) ? null : args;
        return source.getMessage(cle, params, cle, locale);
    }
}
