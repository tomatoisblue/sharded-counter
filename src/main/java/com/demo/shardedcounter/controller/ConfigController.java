package com.demo.shardedcounter.controller;

import com.demo.shardedcounter.config.CounterConfig.CounterMode;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

@RestController
@RequestMapping("/api/config")
public class ConfigController {

    private final AtomicReference<CounterMode> counterMode;

    public ConfigController(AtomicReference<CounterMode> counterMode) {
        this.counterMode = counterMode;
    }

    @GetMapping("/mode")
    public Map<String, Object> getMode() {
        return Map.of("mode", counterMode.get().name().toLowerCase());
    }

    @PutMapping("/mode")
    public Map<String, Object> setMode(@RequestParam String mode) {
        CounterMode newMode = CounterMode.valueOf(mode.toUpperCase());
        CounterMode oldMode = counterMode.getAndSet(newMode);
        return Map.of(
                "previous", oldMode.name().toLowerCase(),
                "current", newMode.name().toLowerCase());
    }
}
