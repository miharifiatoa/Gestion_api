package org.solohotseApi.i18n;

import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

/**
 * Point d'accès unique aux messages d'erreur. Le CONTRAT est le français :
 * <ul>
 *   <li>en l'absence de négociation HTTP explicite (threads techniques,
 *       jobs, tests), {@code I18nConfig} impose le français par défaut du
 *       {@code LocaleContextHolder} — la locale de la JVM du serveur n'a
 *       aucun effet ;</li>
 *   <li>{@code Accept-Language: en} (négocié par le resolver HTTP) → variante
 *       anglaise {@code messages_en.properties} ;</li>
 *   <li>clé inconnue → la clé elle-même (jamais d'exception au client).</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class Messages {

    private final MessageSource source;

    public String t(String cle, Object... args) {
        // Sans arguments : pas de MessageFormat (les apostrophes restent littérales).
        Object[] params = (args == null || args.length == 0) ? null : args;
        return source.getMessage(cle, params, cle, LocaleContextHolder.getLocale());
    }
}
