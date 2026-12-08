package secure_vault.storage;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import secure_vault.exception.StorageException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;

@Service
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "local", matchIfMissing = true)
@Slf4j
public class LocalStorageService implements StorageService {

    private final Path rootLocation;

    public LocalStorageService(@Value("${app.storage.local-dir:./vault-storage}") String localDir) {
        this.rootLocation = Paths.get(localDir).toAbsolutePath().normalize();
    }

    @PostConstruct
    public void init() {
        try {
            Files.createDirectories(rootLocation);
            log.info("Initialized private local vault storage at {}", rootLocation);
        } catch (IOException e) {
            throw new StorageException("Could not initialize local storage directory.");
        }
    }

    @Override
    public String getProviderName() {
        return "LOCAL";
    }

    @Override
    public void store(String storageKey, byte[] content, String contentType) {
        Path target = resolveSafePath(storageKey);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException e) {
            throw new StorageException("Failed to store document securely.");
        }
    }

    @Override
    public InputStream load(String storageKey) {
        Path target = resolveSafePath(storageKey);
        if (!Files.exists(target) || !Files.isRegularFile(target)) {
            throw new StorageException("Stored document binary could not be located.");
        }
        try {
            return Files.newInputStream(target, StandardOpenOption.READ);
        } catch (IOException e) {
            throw new StorageException("Failed to read stored document.");
        }
    }

    @Override
    public void delete(String storageKey) {
        Path target = resolveSafePath(storageKey);
        try {
            Files.deleteIfExists(target);
        } catch (IOException e) {
            log.warn("Failed to delete local storage object {}: {}", storageKey, e.getMessage());
        }
    }

    private Path resolveSafePath(String storageKey) {
        if (storageKey == null || storageKey.isBlank() || storageKey.contains("..")) {
            throw new StorageException("Invalid storage key.");
        }
        Path resolved = rootLocation.resolve(storageKey).normalize();
        if (!resolved.startsWith(rootLocation)) {
            throw new StorageException("Invalid storage path traversal attempt.");
        }
        return resolved;
    }
}
