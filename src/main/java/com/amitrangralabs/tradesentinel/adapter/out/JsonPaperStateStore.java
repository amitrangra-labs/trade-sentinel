package com.amitrangralabs.tradesentinel.adapter.out;

import com.amitrangralabs.tradesentinel.domain.object.PaperState;
import com.amitrangralabs.tradesentinel.port.PaperStateStore;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

/**
 * File-backed {@link PaperStateStore}: the whole snapshot lives in one JSON document on disk. Writes
 * are atomic (temp file then move), so a crash mid-write cannot corrupt an existing track record.
 * Serialization is delegated to {@link PaperStateJson}, shared with the database-backed store.
 *
 * <p>Good for local runs and for a host with a persistent disk; a Render cron job (ephemeral disk)
 * should use {@link PostgresPaperStateStore} instead.
 */
public final class JsonPaperStateStore implements PaperStateStore {

    private final Path path;
    private final PaperStateJson json = new PaperStateJson();

    public JsonPaperStateStore(Path path) {
        this.path = path;
    }

    @Override
    public Optional<PaperState> load() {
        if (!Files.exists(path)) {
            return Optional.empty();
        }
        try {
            byte[] bytes = Files.readAllBytes(path);
            if (bytes.length == 0) {
                return Optional.empty();
            }
            return Optional.of(json.deserialize(new String(bytes, StandardCharsets.UTF_8)));
        } catch (IOException e) {
            throw new UncheckedIOException("failed reading paper state " + path, e);
        }
    }

    @Override
    public void save(PaperState state) {
        try {
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
            Files.writeString(tmp, json.serialize(state));
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException("failed writing paper state " + path, e);
        }
    }
}
