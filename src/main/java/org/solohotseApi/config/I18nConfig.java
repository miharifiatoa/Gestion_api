package org.solohotseApi.config;

import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

import java.util.List;
import java.util.Locale;

/**
 * i18n des messages d'erreur. Le contrat {@code {message}} RESTE EN FRANÇAIS :
 * {@code messages.properties} (français) est le fallback de toutes les locales,
 * et le resolver ne suit {@code Accept-Language} que pour l'anglais explicitement
 * demandé (messages_en.properties). Les clients existants ne voient aucun
 * changement tant qu'ils n'envoient pas {@code Accept-Language: en}.
 */
@Configuration
public class I18nConfig {

    @Bean
    public MessageSource messageSource() {
        ReloadableResourceBundleMessageSource s = new ReloadableResourceBundleMessageSource();
        s.setBasename("classpath:/messages");
        s.setDefaultEncoding("UTF-8");
        // Jamais la locale système : le fallback doit rester le français du contrat
        s.setFallbackToSystemLocale(false);
        // Tout locale non traduite (ex. mg) retombe sur le français du contrat
        s.setDefaultLocale(Locale.FRENCH);
        return s;
    }

    @Bean
    public LocaleResolver localeResolver() {
        AcceptHeaderLocaleResolver r = new AcceptHeaderLocaleResolver();
        r.setSupportedLocales(List.of(Locale.FRENCH, Locale.ENGLISH));
        r.setDefaultLocale(Locale.FRENCH);
        return r;
    }
}
