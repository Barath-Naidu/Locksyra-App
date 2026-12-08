package secure_vault.exception;

import org.springframework.http.HttpStatus;

public class StorageException extends ApiException {
    public StorageException(String message) {
        super(HttpStatus.INTERNAL_SERVER_ERROR, "STORAGE_ERROR", message);
    }

    public StorageException(HttpStatus status, String message) {
        super(status, "STORAGE_UNAVAILABLE", message);
    }
}
