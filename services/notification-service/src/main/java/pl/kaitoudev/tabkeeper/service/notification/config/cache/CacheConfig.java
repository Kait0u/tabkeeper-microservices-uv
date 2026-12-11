package pl.kaitoudev.tabkeeper.service.notification.config.cache;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Configuration;

/** Enables annotation-driven caching; sizes and expiry come from configuration properties. */
@Configuration(proxyBeanMethods = false)
@EnableCaching
public class CacheConfig {}
