package ru.example.tickets.config;

import jakarta.persistence.EntityManagerFactory;
import java.util.concurrent.atomic.AtomicBoolean;
import org.aspectj.lang.annotation.After;
import org.aspectj.lang.annotation.Aspect;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Aspect
@Component
public class CacheStatisticsAspect {
    private static final Logger log = LoggerFactory.getLogger(CacheStatisticsAspect.class);
    private final Statistics statistics;
    private final AtomicBoolean enabled;

    public CacheStatisticsAspect(EntityManagerFactory factory,
                                 @Value("${app.cache.log-statistics}") boolean enabled) {
        this.statistics = factory.unwrap(SessionFactory.class).getStatistics();
        this.enabled = new AtomicBoolean(enabled);
    }

    @After("within(ru.example.tickets.controller..*) && !within(ru.example.tickets.controller.CacheStatisticsController)")
    public void logStatistics() {
        if (enabled.get()) {
            log.info("JPA L2 cache totals: hits={}, misses={}",
                statistics.getSecondLevelCacheHitCount(), statistics.getSecondLevelCacheMissCount());
        }
    }

    public boolean isEnabled() {
        return enabled.get();
    }

    public void setEnabled(boolean value) {
        enabled.set(value);
    }
}
