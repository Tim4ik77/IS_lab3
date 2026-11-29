package ru.example.tickets.controller;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import ru.example.tickets.dto.view.PageView;
import ru.example.tickets.entity.ImportOperation;
import ru.example.tickets.exception.BusinessException;
import ru.example.tickets.service.ImportFault;
import ru.example.tickets.service.ImportFileStorage;
import ru.example.tickets.service.ImportFileStorage.StorageException;
import ru.example.tickets.service.ImportHistoryService;
import ru.example.tickets.service.ImportService;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/imports")
public class ImportController {
    private final ImportHistoryService history;
    private final ImportService service;
    private final ImportFileStorage storage;

    @Value("${app.imports.demo-faults}")
    private boolean demoFaults;

    @GetMapping
    public PageView<ImportOperation> list(Authentication auth,
        @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return history.list(auth.getName(), isAdmin(auth), page, size);
    }

    @GetMapping("/{id}/file")
    public ResponseEntity<byte[]> download(@PathVariable long id, Authentication auth) {
        var operation = history.downloadable(id, auth.getName(), isAdmin(auth));
        try (var file = storage.get(operation.getObjectKey())) {
            String disposition = ContentDisposition.attachment()
                .filename(operation.getFilename(), StandardCharsets.UTF_8).build().toString();
            return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .contentType(MediaType.APPLICATION_OCTET_STREAM).body(file.readAllBytes());
        } catch (StorageException | IOException e) {
            throw new BusinessException(503, "Хранилище файлов недоступно. Повторите скачивание.");
        }
    }

    @PostMapping(consumes = "multipart/form-data")
    public ResponseEntity<ImportOperation> upload(@RequestParam("file") MultipartFile file, Authentication auth,
        @RequestHeader(name = "X-Import-Demo", required = false) String demo) {
        var fault = ImportFault.fromHeader(demo, demoFaults, isAdmin(auth));
        var result = service.upload(auth.getName(), file, fault);
        return ResponseEntity.status(result.status()).body(result.operation());
    }

    private boolean isAdmin(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    }
}
