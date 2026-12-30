package org.solohotseApi.i18n;

import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

/**
 * Point d'accès unique aux messages d'erreur localisés.
 * <ul>
 *   <li>contrat : français par défaut (fallback {@code messages.properties}) ;</li>
 *   <li>{@code Accept-Language: en} → variante anglaise si traduite ;</li>
 *   <li>clé inconnue → la clé elle-même (jamais d'exception au client).</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class Messages {

    private final MessageSource source;

    public String t(String cle, Object... args) {
        return source.getMessage(cle, args, cle, LocaleContextHolder.getLocale());
    }
}
