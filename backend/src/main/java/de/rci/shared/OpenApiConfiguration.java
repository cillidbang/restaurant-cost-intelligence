package de.rci.shared;

import java.util.ArrayList;
import java.util.TreeSet;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Alle Felder der API-Modelle gelten als vorhanden (Records liefern jedes Feld, ggf. mit {@code null}).
 * Dadurch erzeugt der Angular-Client keine optionalen Felder; Werte, die fachlich fehlen dürfen, sind {@code null}.
 */
@Configuration(proxyBeanMethods = false)
class OpenApiConfiguration {

    @Bean
    OpenApiCustomizer allPropertiesPresent() {
        return openApi -> {
            if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
                return;
            }
            openApi.getComponents().getSchemas().values().forEach(schema -> {
                if (schema.getProperties() != null && !schema.getProperties().isEmpty()) {
                    schema.setRequired(new ArrayList<>(new TreeSet<>(schema.getProperties().keySet())));
                }
            });
        };
    }
}
