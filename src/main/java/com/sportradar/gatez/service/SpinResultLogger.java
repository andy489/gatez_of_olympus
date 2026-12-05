package com.sportradar.gatez.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportradar.gatez.service.gamelogic.dto.SlotGameDto;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static java.nio.charset.StandardCharsets.UTF_8;

@Service
@Getter
public class SpinResultLogger {

    private static final String LAST_SPIN_DIR = "last_spin/";
    private static final String ORIGINAL_SPIN_FILE = "original_spin.json";
    private static final Path ORIGINAL_SPIN_PATH = Paths.get(LAST_SPIN_DIR, ORIGINAL_SPIN_FILE);

    private static final Logger LOGGER = LoggerFactory.getLogger(SpinResultLogger.class);
    private final ObjectMapper mapper;

    public SpinResultLogger(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @PostConstruct
    public void init() {
        try {
            Path dirPath = Paths.get(LAST_SPIN_DIR);
            if (!Files.exists(dirPath)) {
                Files.createDirectories(dirPath);
                LOGGER.info("Created directory for spin results: {}", LAST_SPIN_DIR);
            }
        } catch (IOException e) {
            LOGGER.error("Failed to initialize SpinResultLogger", e);
            throw new IllegalStateException("Failed to initialize SpinResultLogger", e);
        }
    }

    /**
     * Writes the most recent non-linearized spin to {@code last_spin/original_spin.json} for local
     * inspection. This is a developer convenience, not part of the spin contract: a write failure is
     * logged and swallowed so a completed, valid spin is never turned into an HTTP 500.
     */
    public void logOriginalSpin(SlotGameDto originalSpin) {
        try {
            String json = mapper.writerWithDefaultPrettyPrinter().writeValueAsString(originalSpin);
            Files.writeString(ORIGINAL_SPIN_PATH, json, UTF_8);
            LOGGER.info("Logged original non-linearized spin to file: {}", ORIGINAL_SPIN_PATH);
        } catch (IOException e) {
            LOGGER.error("Failed to log original spin (ignored; dev-only artifact)", e);
        }
    }

    public SlotGameDto loadOriginalSpin() {
        try {
            if (Files.exists(ORIGINAL_SPIN_PATH) && Files.size(ORIGINAL_SPIN_PATH) > 0) {
                LOGGER.debug("Loading original spin from file: {}", ORIGINAL_SPIN_PATH);
                String jsonContent = Files.readString(ORIGINAL_SPIN_PATH, UTF_8);
                return mapper.readValue(jsonContent, SlotGameDto.class);
            }
            LOGGER.debug("No original spin file found or file is empty");
            return null;
        } catch (IOException e) {
            LOGGER.error("Failed to load original spin from file", e);
            return null;
        }
    }
}
