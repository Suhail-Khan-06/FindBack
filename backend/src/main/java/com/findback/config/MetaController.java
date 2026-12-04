package com.findback.config;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Meta")
public class MetaController {

    /** Public, non-sensitive switches the web app needs to adapt its UI. */
    public record ClientConfig(boolean demoReadOnly, boolean demoAccounts) {}

    private final FindBackProperties properties;

    public MetaController(FindBackProperties properties) {
        this.properties = properties;
    }

    @GetMapping("/api/meta/config")
    @Operation(summary = "Client configuration: whether this deployment is a read-only demo with demo accounts")
    public ClientConfig config() {
        return new ClientConfig(properties.demo().readOnly(), properties.demo().seed());
    }
}
