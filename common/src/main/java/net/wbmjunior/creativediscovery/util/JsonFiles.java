package net.wbmjunior.creativediscovery.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.wbmjunior.creativediscovery.CreativeDiscovery;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.function.Supplier;

/** Reads and writes the mod's JSON files. Writes go through a temp file, so a crash can't leave half a file. */
public final class JsonFiles {
    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private JsonFiles() {}

    public static <T> T read(Path file, Class<T> type, Supplier<T> fallback) {
        if (file == null || !Files.exists(file)) return fallback.get();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            T value = GSON.fromJson(reader, type);
            return value == null ? fallback.get() : value;
        } catch (IOException | JsonParseException e) {
            Path kept = keepBroken(file);
            CreativeDiscovery.LOG.error("Could not read {}, starting fresh. The old file was kept as {}", file,
                    kept == null ? "nothing (it could not be copied)" : kept.getFileName(), e);
            return fallback.get();
        }
    }

    /** Reads a file as it is, or returns null (and logs why) when it can't be read. Never touches the file. */
    public static <T> T readOrNull(Path file, Class<T> type) {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return GSON.fromJson(reader, type);
        } catch (IOException | JsonParseException e) {
            CreativeDiscovery.LOG.error("Could not read {}", file, e);
            return null;
        }
    }

    /**
     * Copies a file that can't be read to name.broken-date-time before the next write replaces it,
     * so a hand-editing typo or a damaged disk never silently wipes the discoveries in it.
     */
    private static Path keepBroken(Path file) {
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"));
        Path kept = file.resolveSibling(file.getFileName() + ".broken-" + stamp);
        try {
            Files.copy(file, kept, StandardCopyOption.REPLACE_EXISTING);
            return kept;
        } catch (IOException e) {
            return null;
        }
    }

    public static void write(Path file, Object value) {
        if (file == null) return;
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                GSON.toJson(value, writer);
            }
        } catch (IOException e) {
            CreativeDiscovery.LOG.error("Could not write {}", file, e);
            return;
        }
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e2) {
                CreativeDiscovery.LOG.error("Could not write {}", file, e2);
            }
        }
    }
}
