package secure_vault.storage;

import java.io.InputStream;

public interface StorageService {
    String getProviderName();
    void store(String storageKey, byte[] content, String contentType);
    InputStream load(String storageKey);
    void delete(String storageKey);
}
