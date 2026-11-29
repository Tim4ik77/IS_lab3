package ru.example.tickets.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.multipart.MultipartFile;
import ru.example.tickets.entity.ImportOperation;
import ru.example.tickets.exception.BusinessException;
import ru.example.tickets.exception.DatabaseErrors;
import ru.example.tickets.service.ImportFileStorage.StorageException;

@Slf4j
@Service
@RequiredArgsConstructor
public class ImportService {
    private final ImportHistoryService history;
    private final ImportWorker worker;
    private final ImportRecovery recovery;

    public record ImportResult(int status, ImportOperation operation) {}

    public ImportResult upload(String username, MultipartFile file, ImportFault fault) {
        long id;
        try {
            id = history.start(username, file.getOriginalFilename());
        } catch (CannotCreateTransactionException e) {
            log.warn("Cannot start import", e);
            throw new BusinessException(503, "База данных недоступна. Повторите загрузку.");
        }

        try {
            return new ImportResult(201, worker.run(id, file, fault));
        } catch (RuntimeException failure) {
            return finishFailure(id, failure);
        }
    }

    private ImportResult finishFailure(long id, RuntimeException failure) {
        int status = 500;
        String message = "Ошибка импорта. Ни один объект не добавлен.";
        if (failure instanceof BusinessException e) {
            status = e.getStatus();
            message = e.getMessage();
        } else if (failure instanceof StorageException e) {
            status = 503;
            message = e.getMessage();
            log.warn("Storage unavailable for import {}", id, e);
        } else if (DatabaseErrors.hasTransactionConflict(failure)) {
            status = 409;
            message = "Конфликт параллельных изменений. Импорт полностью отменён; повторите загрузку.";
        } else {
            log.error("Import {} failed", id, failure);
        }

        // Re-read the committed state under a row lock before deciding whether to compensate.
        ImportOperation operation;
        try {
            operation = history.failure(id, message);
        } catch (RuntimeException historyFailure) {
            log.warn("Outcome of import {} will be resolved after DB recovery", id, historyFailure);
            throw new BusinessException(503, "Итог импорта #" + id + " пока неизвестен. Проверьте историю после восстановления базы данных.");
        }

        if ("SUCCESS".equals(operation.getStatus())) return new ImportResult(201, operation);
        if (operation.getObjectKey() != null && (status >= 500 || status == 409)) {
            recovery.removeFailedFile(operation.getObjectKey());
        }
        return new ImportResult(status, operation);
    }
}
