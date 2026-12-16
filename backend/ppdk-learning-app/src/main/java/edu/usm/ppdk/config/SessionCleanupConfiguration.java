package edu.usm.ppdk.config;

import edu.usm.ppdk.cases.identity.IIdentityCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import java.time.Duration;

/**
 * Configurable bounded scheduled cleanup for expired/revoked browser_session rows older than retention (BE-09).
 * Deletes at most batchSize (<= 1000) rows per run, never touching active sessions or business tables.
 */
@Configuration(proxyBeanMethods = false)
@Profile("db")
@EnableScheduling
@ConditionalOnProperty(name = "ppdk.session-cleanup.enabled", havingValue = "true", matchIfMissing = true)
public class SessionCleanupConfiguration {
    private static final Logger LOG = LoggerFactory.getLogger(SessionCleanupConfiguration.class);

    private final IIdentityCase identities;
    private final Duration retention;
    private final int batchSize;

    public SessionCleanupConfiguration(
            IIdentityCase identities,
            @Value("${ppdk.session-cleanup.retention-hours:24}") long retentionHours,
            @Value("${ppdk.session-cleanup.batch-size:1000}") int batchSize) {
        this.identities = identities;
        this.retention = Duration.ofHours(retentionHours);
        this.batchSize = Math.min(1000, Math.max(1, batchSize));
    }

    @Scheduled(fixedDelayString = "${ppdk.session-cleanup.fixed-delay-ms:900000}")
    public void cleanupStaleSessions() {
        int deleted = identities.purgeStaleSessions(retention, batchSize);
        if (deleted > 0) {
            LOG.info("Purged {} stale browser_session rows older than {}h", deleted, retention.toHours());
        }
    }
}
