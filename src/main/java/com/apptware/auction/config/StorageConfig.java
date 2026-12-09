package com.apptware.auction.config;

import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Configuration
public class StorageConfig implements WebMvcConfigurer {

    private final AppProperties properties;

    public StorageConfig(AppProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    void prepareDirectories() throws IOException {
        Files.createDirectories(root().resolve("players"));
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = root().toUri().toString();
        registry.addResourceHandler("/api/v1/files/**").addResourceLocations(location);
    }

    public Path root() {
        return Path.of(properties.getStorage().getLocation()).toAbsolutePath().normalize();
    }
}
