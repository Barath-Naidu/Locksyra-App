package secure_vault.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "document_shares", indexes = {
        @Index(name = "idx_shares_document", columnList = "document_id"),
        @Index(name = "idx_shares_shared_with", columnList = "shared_with_user_id"),
        @Index(name = "idx_shares_token", columnList = "share_token", unique = true)
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DocumentShare {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false)
    private Document document;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shared_by_user_id", nullable = false)
    private User sharedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shared_with_user_id")
    private User sharedWith;

    @Column(name = "share_token", unique = true, length = 128)
    private String shareToken;

    @Enumerated(EnumType.STRING)
    @Column(name = "share_type", nullable = false, length = 16)
    private ShareType shareType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private SharePermission permission;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(nullable = false)
    @Builder.Default
    private boolean revoked = false;

    @Column(name = "access_count", nullable = false)
    @Builder.Default
    private long accessCount = 0L;

    @Column(name = "last_accessed_at")
    private Instant lastAccessedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = Instant.now();
    }

    public boolean isExpired() {
        return expiresAt != null && Instant.now().isAfter(expiresAt);
    }

    public boolean isActive() {
        return !revoked && !isExpired();
    }
}
