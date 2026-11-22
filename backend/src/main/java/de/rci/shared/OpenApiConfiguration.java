package de.rci.shared;

import java.util.ArrayList;
import java.util.TreeSet;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Alle Felder der Antwortmodelle gelten als vorhanden (Records liefern jedes Feld, ggf. mit {@code null}).
 * Dadurch erzeugt der Angular-Client keine optionalen Felder. Eingabemodelle (Name endet auf {@code Input})
 * behalten die Pflichtfelder aus der Bean Validation, alle anderen Felder bleiben dort optional.
 */
@Configuration(proxyBeanMethods = false)
class OpenApiConfiguration {

    @Bean
    OpenApiCustomizer allPropertiesPresent() {
        return openApi -> {
            if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
                return;
            }
            openApi.getComponents().getSchemas().forEach((name, schema) -> {
                if (!name.endsWith("Input") && schema.getProperties() != null && !schema.getProperties().isEmpty()) {
                    schema.setRequired(new ArrayList<>(new TreeSet<>(schema.getProperties().keySet())));
                }
            });
        };
    }
}
