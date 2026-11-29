package ru.example.tickets.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import ru.example.tickets.config.CacheStatisticsAspect;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin/cache-statistics")
public class CacheStatisticsController {
    private final CacheStatisticsAspect statistics;

    public record Setting(@NotNull Boolean enabled) {}

    @GetMapping
    public Setting get() {
        return new Setting(statistics.isEnabled());
    }

    @PutMapping
    public Setting update(@Valid @RequestBody Setting setting) {
        statistics.setEnabled(setting.enabled());
        return setting;
    }
}
