package org.solohotseApi.config;

import com.fasterxml.jackson.datatype.hibernate6.Hibernate6Module;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class JacksonConfig {

    // Les relations LAZY non chargées sont sérialisées en null au lieu de provoquer une erreur
    @Bean
    public Hibernate6Module hibernate6Module() {
        return new Hibernate6Module();
    }
}