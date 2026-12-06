package com.sportradar.gatez.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "app.ui")
public record AppUiProperties(
        String defaultTheme,
        String defaultLanguage,
        List<String> availableLanguages
) {
}
