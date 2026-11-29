package ru.example.tickets.service;

import io.minio.*;
import io.minio.errors.ErrorResponseException;
import java.util.function.Consumer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import ru.example.tickets.exception.BusinessException;

@Component
public class ImportFileStorage {
    static final String PREFIX = "imports/";
    private final MinioClient client;
    private final String bucket;

    public ImportFileStorage(MinioClient client, @Value("${app.imports.bucket}") String bucket) {
        this.client = client;
        this.bucket = bucket;
    }

    public void put(String key, MultipartFile file) {
        try (var stream = file.getInputStream()) {
            client.putObject(PutObjectArgs.builder().bucket(bucket).object(key)
                .stream(stream, file.getSize(), -1).contentType("application/octet-stream").build());
        } catch (Exception e) {
            throw new StorageException("Не удалось сохранить файл импорта в хранилище.", e);
        }
    }

    public GetObjectResponse get(String key) {
        try {
            return client.getObject(GetObjectArgs.builder().bucket(bucket).object(key).build());
        } catch (ErrorResponseException e) {
            if ("NoSuchKey".equals(e.errorResponse().code()))
                throw new BusinessException(404, "Файл импорта не найден");
            throw new StorageException("Не удалось скачать файл импорта.", e);
        } catch (Exception e) {
            throw new StorageException("Не удалось скачать файл импорта.", e);
        }
    }

    public void delete(String key) {
        try {
            client.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(key).build());
        } catch (Exception e) {
            throw new StorageException("Не удалось удалить файл отменённого импорта.", e);
        }
    }

    public void forEachKey(Consumer<String> action) {
        var objects = client.listObjects(ListObjectsArgs.builder().bucket(bucket).prefix(PREFIX)
            .recursive(true).build());
        for (var object : objects) {
            String key;
            try {
                key = object.get().objectName();
            } catch (Exception e) {
                throw new StorageException("Не удалось прочитать список файлов импорта.", e);
            }
            action.accept(key);
        }
    }

    public static class StorageException extends RuntimeException {
        public StorageException(String message, Exception cause) {
            super(message, cause);
        }
    }
}
