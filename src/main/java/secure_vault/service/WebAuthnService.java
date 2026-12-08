package secure_vault.service;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import secure_vault.dto.WebAuthnDtos;
import secure_vault.entity.ActivityAction;
import secure_vault.entity.User;
import secure_vault.entity.WebAuthnCredential;
import secure_vault.exception.BadRequestException;
import secure_vault.exception.ResourceNotFoundException;
import secure_vault.exception.UnauthorizedException;
import secure_vault.repository.UserRepository;
import secure_vault.repository.WebAuthnCredentialRepository;
import secure_vault.util.HashUtil;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.dataformat.cbor.CBORMapper;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Slf4j
public class WebAuthnService {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};
    private static final TypeReference<Map<Integer, Object>> INT_MAP_TYPE = new TypeReference<>() {};

    private final WebAuthnCredentialRepository credentialRepository;
    private final UserRepository userRepository;
    private final ActivityLogService activityLogService;
    private final ObjectMapper jsonMapper;
    private final CBORMapper cborMapper;
    private final String rpId;
    private final String rpName;
    private final Set<String> allowedOrigins;

    private record PendingChallenge(Long userId, Instant expiresAt) {}

    private final Map<String, PendingChallenge> challengeStore = new ConcurrentHashMap<>();

    public WebAuthnService(
            WebAuthnCredentialRepository credentialRepository,
            UserRepository userRepository,
            ActivityLogService activityLogService,
            ObjectMapper jsonMapper,
            @Value("${app.webauthn.rp-id:localhost}") String rpId,
            @Value("${app.webauthn.rp-name:Locksyra}") String rpName,
            @Value("${app.webauthn.rp-origins:http://localhost:5173,http://localhost:8080}") String rpOrigins) {
        this.credentialRepository = credentialRepository;
        this.userRepository = userRepository;
        this.activityLogService = activityLogService;
        this.jsonMapper = jsonMapper;
        this.cborMapper = CBORMapper.builder().build();
        this.rpId = rpId;
        this.rpName = rpName;
        this.allowedOrigins = Arrays.stream(rpOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(java.util.stream.Collectors.toSet());
    }

    @Transactional(readOnly = true)
    public WebAuthnDtos.RegisterOptionsResponse startRegistration(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        cleanupExpiredChallenges();
        String challenge = HashUtil.generateSecureToken(32);
        challengeStore.put(challenge, new PendingChallenge(userId, Instant.now().plusSeconds(300)));

        List<String> excludeIds = credentialRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(WebAuthnCredential::getCredentialId)
                .toList();

        String encodedUserId = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(String.valueOf(user.getId()).getBytes(StandardCharsets.UTF_8));

        return new WebAuthnDtos.RegisterOptionsResponse(
                challenge,
                rpId,
                rpName,
                encodedUserId,
                user.getEmail(),
                user.getFullName(),
                excludeIds
        );
    }

    @Transactional
    public WebAuthnCredential finishRegistration(Long userId, WebAuthnDtos.RegisterFinishRequest req, HttpServletRequest httpReq) {
        PendingChallenge pending = consumeChallenge(req.challenge());
        if (!Objects.equals(pending.userId(), userId)) {
            throw new BadRequestException("Challenge does not match current user.");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        verifyClientData(req.clientDataJSON(), "webauthn.create", req.challenge());

        byte[] attestationBytes = decodeBase64Url(req.attestationObject(), "attestationObject");
        Map<String, Object> attObj = cborMapper.readValue(attestationBytes, MAP_TYPE);
        Object authDataRaw = attObj.get("authData");
        if (!(authDataRaw instanceof byte[] authData)) {
            throw new BadRequestException("Missing authenticator data in attestation object.");
        }

        if (authData.length < 55) {
            throw new BadRequestException("Invalid authenticator data length.");
        }

        verifyRpIdHash(authData);
        byte flags = authData[32];
        if ((flags & 0x01) == 0 || (flags & 0x40) == 0) {
            throw new BadRequestException("Authenticator did not attest a valid credential.");
        }

        long signCount = Integer.toUnsignedLong(ByteBuffer.wrap(authData, 33, 4).getInt());
        int credIdLen = ((authData[53] & 0xFF) << 8) | (authData[54] & 0xFF);
        int credStart = 55;
        int coseStart = credStart + credIdLen;
        if (authData.length <= coseStart) {
            throw new BadRequestException("Missing COSE public key in authenticator data.");
        }

        byte[] credIdBytes = Arrays.copyOfRange(authData, credStart, coseStart);
        String credIdEncoded = Base64.getUrlEncoder().withoutPadding().encodeToString(credIdBytes);

        if (credentialRepository.findByCredentialId(credIdEncoded).isPresent()) {
            throw new BadRequestException("This passkey is already registered.");
        }

        byte[] coseKeyBytes = Arrays.copyOfRange(authData, coseStart, authData.length);
        Map<Integer, Object> coseMap = cborMapper.readValue(coseKeyBytes, INT_MAP_TYPE);
        int algorithm = extractAlgorithm(coseMap);
        // Ensure public key can be parsed cleanly before saving
        toJavaPublicKey(coseMap, algorithm);

        String label = (req.label() != null && !req.label().isBlank()) ? req.label().trim() : "Passkey";
        String transports = req.transports() != null ? String.join(",", req.transports()) : "";

        WebAuthnCredential credential = WebAuthnCredential.builder()
                .user(user)
                .credentialId(credIdEncoded)
                .publicKeyCose(Base64.getUrlEncoder().withoutPadding().encodeToString(coseKeyBytes))
                .algorithm(algorithm)
                .signatureCount(signCount)
                .label(label.length() > 100 ? label.substring(0, 100) : label)
                .transports(transports)
                .build();

        WebAuthnCredential saved = credentialRepository.save(credential);
        activityLogService.log(user, ActivityAction.PASSKEY_REGISTERED, null, null, null,
                "Registered passkey '" + saved.getLabel() + "'", httpReq);
        return saved;
    }

    @Transactional(readOnly = true)
    public WebAuthnDtos.LoginOptionsResponse startLogin(String email) {
        cleanupExpiredChallenges();
        String challenge = HashUtil.generateSecureToken(32);
        challengeStore.put(challenge, new PendingChallenge(null, Instant.now().plusSeconds(300)));

        List<String> allowIds = List.of();
        if (email != null && !email.isBlank()) {
            allowIds = userRepository.findByEmailIgnoreCase(email.trim())
                    .map(u -> credentialRepository.findByUserIdOrderByCreatedAtDesc(u.getId())
                            .stream()
                            .map(WebAuthnCredential::getCredentialId)
                            .toList())
                    .orElse(List.of());
        }

        return new WebAuthnDtos.LoginOptionsResponse(challenge, rpId, allowIds);
    }

    @Transactional
    public User finishLogin(WebAuthnDtos.LoginFinishRequest req) {
        consumeChallenge(req.challenge());

        WebAuthnCredential credential = credentialRepository.findByCredentialId(req.credentialId())
                .orElseThrow(() -> new UnauthorizedException("Unknown passkey credential."));

        byte[] clientDataBytes = verifyClientData(req.clientDataJSON(), "webauthn.get", req.challenge());
        byte[] authData = decodeBase64Url(req.authenticatorData(), "authenticatorData");
        byte[] signatureBytes = decodeBase64Url(req.signature(), "signature");

        if (authData.length < 37) {
            throw new UnauthorizedException("Invalid authenticator data.");
        }

        verifyRpIdHash(authData);
        byte flags = authData[32];
        if ((flags & 0x01) == 0) {
            throw new UnauthorizedException("User presence verification failed.");
        }

        long newSignCount = Integer.toUnsignedLong(ByteBuffer.wrap(authData, 33, 4).getInt());
        if (credential.getSignatureCount() > 0 && newSignCount > 0 && newSignCount <= credential.getSignatureCount()) {
            throw new UnauthorizedException("Passkey signature counter anomaly detected.");
        }

        byte[] clientDataHash = sha256(clientDataBytes);
        byte[] signedData = new byte[authData.length + clientDataHash.length];
        System.arraycopy(authData, 0, signedData, 0, authData.length);
        System.arraycopy(clientDataHash, 0, signedData, authData.length, clientDataHash.length);

        byte[] coseBytes = decodeBase64Url(credential.getPublicKeyCose(), "storedPublicKey");
        Map<Integer, Object> coseMap = cborMapper.readValue(coseBytes, INT_MAP_TYPE);
        PublicKey publicKey = toJavaPublicKey(coseMap, credential.getAlgorithm());

        if (!verifySignature(publicKey, credential.getAlgorithm(), signedData, signatureBytes)) {
            throw new UnauthorizedException("Passkey signature verification failed.");
        }

        credential.setSignatureCount(newSignCount);
        credential.setLastUsedAt(Instant.now());
        credentialRepository.save(credential);

        return credential.getUser();
    }

    private PendingChallenge consumeChallenge(String challenge) {
        PendingChallenge pending = challengeStore.remove(challenge);
        if (pending == null || Instant.now().isAfter(pending.expiresAt())) {
            throw new BadRequestException("Passkey challenge expired or invalid. Please try again.");
        }
        return pending;
    }

    private void cleanupExpiredChallenges() {
        Instant now = Instant.now();
        challengeStore.entrySet().removeIf(entry -> now.isAfter(entry.getValue().expiresAt()));
    }

    private byte[] verifyClientData(String clientDataB64, String expectedType, String expectedChallenge) {
        byte[] clientDataBytes = decodeBase64Url(clientDataB64, "clientDataJSON");
        Map<String, Object> clientData = jsonMapper.readValue(clientDataBytes, MAP_TYPE);
        if (!expectedType.equals(clientData.get("type"))) {
            throw new BadRequestException("Unexpected WebAuthn ceremony type.");
        }
        if (!expectedChallenge.equals(clientData.get("challenge"))) {
            throw new BadRequestException("WebAuthn challenge mismatch.");
        }
        String origin = String.valueOf(clientData.get("origin"));
        if (!allowedOrigins.contains(origin)) {
            throw new BadRequestException("WebAuthn origin '" + origin + "' is not permitted.");
        }
        return clientDataBytes;
    }

    private void verifyRpIdHash(byte[] authData) {
        byte[] expectedHash = sha256(rpId.getBytes(StandardCharsets.UTF_8));
        byte[] actualHash = Arrays.copyOfRange(authData, 0, 32);
        if (!MessageDigest.isEqual(expectedHash, actualHash)) {
            throw new BadRequestException("WebAuthn RP ID hash mismatch.");
        }
    }

    private int extractAlgorithm(Map<Integer, Object> coseMap) {
        Object algObj = coseMap.get(3);
        if (!(algObj instanceof Number num)) {
            throw new BadRequestException("Unsupported COSE key algorithm.");
        }
        int alg = num.intValue();
        if (alg != -7 && alg != -257) {
            throw new BadRequestException("Only ES256 (-7) and RS256 (-257) passkeys are supported.");
        }
        return alg;
    }

    private PublicKey toJavaPublicKey(Map<Integer, Object> coseMap, int algorithm) {
        try {
            if (algorithm == -7) {
                byte[] x = (byte[]) coseMap.get(-2);
                byte[] y = (byte[]) coseMap.get(-3);
                if (x == null || y == null) {
                    throw new BadRequestException("Invalid EC2 COSE public key.");
                }
                AlgorithmParameters params = AlgorithmParameters.getInstance("EC");
                params.init(new ECGenParameterSpec("secp256r1"));
                ECParameterSpec ecSpec = params.getParameterSpec(ECParameterSpec.class);
                ECPoint point = new ECPoint(new BigInteger(1, x), new BigInteger(1, y));
                return KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(point, ecSpec));
            } else {
                byte[] n = (byte[]) coseMap.get(-1);
                byte[] e = (byte[]) coseMap.get(-2);
                if (n == null || e == null) {
                    throw new BadRequestException("Invalid RSA COSE public key.");
                }
                return KeyFactory.getInstance("RSA")
                        .generatePublic(new RSAPublicKeySpec(new BigInteger(1, n), new BigInteger(1, e)));
            }
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception e) {
            throw new BadRequestException("Failed to decode passkey public key.");
        }
    }

    private boolean verifySignature(PublicKey key, int algorithm, byte[] data, byte[] signature) {
        try {
            String jcaAlg = algorithm == -7 ? "SHA256withECDSA" : "SHA256withRSA";
            Signature verifier = Signature.getInstance(jcaAlg);
            verifier.initVerify(key);
            verifier.update(data);
            return verifier.verify(signature);
        } catch (Exception e) {
            log.debug("WebAuthn signature verification error: {}", e.getMessage());
            return false;
        }
    }

    private static byte[] decodeBase64Url(String value, String field) {
        try {
            return Base64.getUrlDecoder().decode(value);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid Base64URL encoding for " + field);
        }
    }

    private static byte[] sha256(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
