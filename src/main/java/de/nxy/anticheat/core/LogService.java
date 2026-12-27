package de.nxy.anticheat.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Schreibt Logdateien auf einem eigenen Thread, damit der Server nicht auf die Festplatte wartet. */
public final class LogService implements AutoCloseable {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final Path directory;
    private final Logger logger;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "NxyAC-Log");
        thread.setDaemon(true);
        return thread;
    });

    public LogService(Path directory, Logger logger) {
        this.directory = directory;
        this.logger = logger;
    }

    public void write(String file, String line) {
        String entry = TIME.format(LocalDateTime.now()) + " " + line.replace('\n', ' ').replace('\r', ' ');
        executor.execute(() -> {
            try {
                Files.createDirectories(directory);
                Files.write(directory.resolve(file), List.of(entry), StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException exception) {
                logger.log(Level.WARNING, "Log " + file + " konnte nicht geschrieben werden", exception);
            }
        });
    }

    @Override
    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(3, TimeUnit.SECONDS)) {
                logger.warning("Nicht alle Logzeilen wurden geschrieben.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }
}
