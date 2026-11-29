package ru.example.tickets.config;

import io.minio.MinioClient;
import java.time.Duration;
import okhttp3.OkHttpClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class ImportStorageConfig {
    @Bean
    MinioClient importStorageClient(
        @Value("${app.imports.endpoint}") String endpoint,
        @Value("${app.imports.access-key}") String accessKey,
        @Value("${app.imports.secret-key}") String secretKey,
        @Value("${app.imports.region}") String region
    ) {
        var http = new OkHttpClient.Builder()
            .connectTimeout(Duration.ofSeconds(2))
            .callTimeout(Duration.ofSeconds(8))
            .build();
        return MinioClient.builder().endpoint(endpoint).credentials(accessKey, secretKey)
            .region(region).httpClient(http).build();
    }
}
