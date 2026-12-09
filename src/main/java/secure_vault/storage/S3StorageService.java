package secure_vault.storage;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import secure_vault.exception.StorageException;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.awscore.exception.AwsErrorDetails;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.*;

import java.io.InputStream;
import java.net.URI;

@Service
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "s3")
@Slf4j
public class S3StorageService implements StorageService {

    private final String region;
    private final String bucket;
    private final String accessKeyId;
    private final String secretAccessKey;
    private final String endpoint;
    private final boolean pathStyleAccess;
    private S3Client s3Client;

    public S3StorageService(
            @Value("${app.storage.s3.region:ap-southeast-1}") String region,
            @Value("${app.storage.s3.bucket:}") String bucket,
            @Value("${app.storage.s3.access-key-id:}") String accessKeyId,
            @Value("${app.storage.s3.secret-access-key:}") String secretAccessKey,
            @Value("${app.storage.s3.endpoint:}") String endpoint,
            @Value("${app.storage.s3.path-style-access:false}") boolean pathStyleAccess) {
        this.region = region;
        this.bucket = bucket;
        this.accessKeyId = accessKeyId;
        this.secretAccessKey = secretAccessKey;
        this.endpoint = endpoint;
        this.pathStyleAccess = pathStyleAccess;
    }

    @PostConstruct
    public void init() {
        if (bucket == null || bucket.isBlank()) {
            throw new IllegalStateException("SUPABASE_S3_BUCKET (or AWS_S3_BUCKET) must be configured when app.storage.provider=s3");
        }
        boolean hasCustomEndpoint = hasCustomEndpoint();
        S3ClientBuilder builder = S3Client.builder().region(Region.of(region.trim()));
        if (hasCustomEndpoint) {
            try {
                builder.endpointOverride(URI.create(endpoint.trim()));
            } catch (IllegalArgumentException e) {
                throw new IllegalStateException("Invalid SUPABASE_S3_ENDPOINT URI format.");
            }
            // Supabase Storage and many S3-compatible gateways reject AWS SDK >= 2.30 default checksum headers / aws-chunked encoding.
            builder.requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED);
            builder.responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED);
        }
        if (pathStyleAccess || hasCustomEndpoint) {
            S3Configuration.Builder s3ConfigBuilder = S3Configuration.builder()
                    .pathStyleAccessEnabled(true);
            if (hasCustomEndpoint) {
                s3ConfigBuilder.chunkedEncodingEnabled(false);
            }
            builder.serviceConfiguration(s3ConfigBuilder.build());
        }
        if (accessKeyId != null && !accessKeyId.isBlank() && secretAccessKey != null && !secretAccessKey.isBlank()) {
            builder.credentialsProvider(StaticCredentialsProvider.create(
                    AwsBasicCredentials.create(accessKeyId.trim(), secretAccessKey.trim())));
        } else {
            builder.credentialsProvider(DefaultCredentialsProvider.builder().build());
        }
        this.s3Client = builder.build();
        log.info("Initialized private S3-compatible storage for bucket '{}' in region '{}' (customEndpoint={})",
                bucket, region, hasCustomEndpoint);
    }

    @Override
    public String getProviderName() {
        return "S3";
    }

    @Override
    public void store(String storageKey, byte[] content, String contentType) {
        try {
            // Rely on bucket-level private policy (no ACL header).
            // Custom S3 gateways (e.g. Supabase Storage) reject x-amz-server-side-encryption header,
            // while native AWS S3 accepts AES256 explicitly.
            PutObjectRequest.Builder reqBuilder = PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(storageKey)
                    .contentType(contentType)
                    .contentLength((long) content.length);
            if (!hasCustomEndpoint()) {
                reqBuilder.serverSideEncryption(ServerSideEncryption.AES256);
            }
            s3Client.putObject(reqBuilder.build(), RequestBody.fromBytes(content));
        } catch (SdkClientException e) {
            log.error("S3 storage unreachable during upload for key {}: {}", storageKey, e.getMessage());
            throw new StorageException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Document storage service is temporarily unavailable. Please try again shortly.");
        } catch (S3Exception e) {
            logS3Exception("upload", storageKey, e);
            HttpStatus status = e.statusCode() >= 500 ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.INTERNAL_SERVER_ERROR;
            throw new StorageException(status, "Failed to upload document to secure storage.");
        } catch (Exception e) {
            log.error("Unexpected storage upload error for key {}: {}", storageKey, e.getClass().getSimpleName());
            throw new StorageException("Failed to upload document to secure storage.");
        }
    }

    @Override
    public InputStream load(String storageKey) {
        try {
            GetObjectRequest request = GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(storageKey)
                    .build();
            return s3Client.getObject(request);
        } catch (NoSuchKeyException e) {
            throw new StorageException("Document object not found in secure storage.");
        } catch (SdkClientException e) {
            log.error("S3 storage unreachable during download for key {}: {}", storageKey, e.getMessage());
            throw new StorageException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Document storage service is temporarily unavailable. Please try again shortly.");
        } catch (S3Exception e) {
            logS3Exception("download", storageKey, e);
            if (e.statusCode() == 404) {
                throw new StorageException("Document object not found in secure storage.");
            }
            HttpStatus status = e.statusCode() >= 500 ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.INTERNAL_SERVER_ERROR;
            throw new StorageException(status, "Failed to retrieve document from secure storage.");
        } catch (Exception e) {
            log.error("Unexpected storage download error for key {}: {}", storageKey, e.getClass().getSimpleName());
            throw new StorageException("Failed to retrieve document from secure storage.");
        }
    }

    @Override
    public void delete(String storageKey) {
        try {
            DeleteObjectRequest request = DeleteObjectRequest.builder()
                    .bucket(bucket)
                    .key(storageKey)
                    .build();
            s3Client.deleteObject(request);
        } catch (S3Exception e) {
            logS3Exception("delete", storageKey, e);
        } catch (Exception e) {
            log.warn("S3 delete warning for key {}: {}", storageKey, e.getClass().getSimpleName());
        }
    }

    private void logS3Exception(String operation, String storageKey, S3Exception e) {
        AwsErrorDetails details = e.awsErrorDetails();
        String errorCode = details != null && details.errorCode() != null ? details.errorCode() : "UNKNOWN";
        String rawMessage = details != null && details.errorMessage() != null ? details.errorMessage() : e.getMessage();
        String safeMessage = sanitizeErrorMessage(rawMessage);
        String requestId = e.requestId() != null ? e.requestId() : "none";
        log.error("S3 {} error for key {} (status={}, code={}, requestId={}): {}",
                operation, storageKey, e.statusCode(), errorCode, requestId, safeMessage);
    }

    private static String sanitizeErrorMessage(String message) {
        if (message == null || message.isBlank()) {
            return "none";
        }
        String cleaned = message.replaceAll("[\\r\\n\\t]+", " ").trim();
        return cleaned.length() <= 300 ? cleaned : cleaned.substring(0, 300) + "...";
    }

    private boolean hasCustomEndpoint() {
        return endpoint != null && !endpoint.isBlank();
    }
}
