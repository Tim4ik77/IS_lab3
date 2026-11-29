package ru.example.tickets.service;

import org.slf4j.LoggerFactory;
import ru.example.tickets.exception.BusinessException;

public enum ImportFault {
    NONE, FAIL_AFTER_PUT, PAUSE_AFTER_PUT;

    public static ImportFault fromHeader(String value, boolean enabled, boolean admin) {
        if (value == null) return NONE;
        if (!enabled || !admin)
            throw new BusinessException(403, "Режим демонстрации недоступен");
        return switch (value) {
            case "fail-after-put" -> FAIL_AFTER_PUT;
            case "pause-after-put" -> PAUSE_AFTER_PUT;
            default -> throw new BusinessException(400, "Неизвестный режим демонстрации");
        };
    }

    void afterPut(long id) {
        if (this == FAIL_AFTER_PUT)
            throw new IllegalStateException("Demo: RuntimeException after S3 PUT for import " + id);
        if (this == PAUSE_AFTER_PUT) {
            LoggerFactory.getLogger(ImportFault.class).info("Demo: S3 PUT completed for import {}; pausing before DB commit", id);
            try {
                Thread.sleep(15000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Demo pause interrupted", e);
            }
        }
    }
}
