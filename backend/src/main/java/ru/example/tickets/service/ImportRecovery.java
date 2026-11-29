package ru.example.tickets.service;

import java.time.Duration;
import java.time.LocalDateTime;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ru.example.tickets.service.ImportFileStorage.StorageException;

@Slf4j
@Component
public class ImportRecovery {
    private final ImportHistoryService history;
    private final ImportFileStorage storage;
    private final Duration staleAfter;

    public ImportRecovery(ImportHistoryService history, ImportFileStorage storage,
                          @Value("${app.imports.stale-after}") Duration staleAfter) {
        this.history = history;
        this.storage = storage;
        this.staleAfter = staleAfter;
    }

    @Scheduled(fixedDelayString = "${app.imports.recovery-interval-ms}", initialDelayString = "${app.imports.recovery-interval-ms}")
    public void reconcile() {
        try {
            int abandoned = history.failAbandoned(LocalDateTime.now().minus(staleAfter));
            if (abandoned > 0) log.info("Recovered {} abandoned imports", abandoned);
            storage.forEachKey(key -> {
                if (history.isFailedFile(key)) removeFailedFile(key);
            });
        } catch (RuntimeException e) {
            log.warn("Import reconciliation will retry: {}", e.toString());
        }
    }

    void removeFailedFile(String key) {
        try {
            storage.delete(key);
            log.info("Removed S3 object of failed import: {}", key);
        } catch (StorageException e) {
            log.debug("S3 deletion deferred for {}", key, e);
        }
    }
}
