package de.rci.shared;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/** Für {@code @ApplicationModuleListener} (asynchron nach Commit). */
@Configuration(proxyBeanMethods = false)
@EnableAsync
class AsyncConfiguration {
}
