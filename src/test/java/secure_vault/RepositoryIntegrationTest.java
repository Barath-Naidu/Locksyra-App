package secure_vault;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import secure_vault.entity.*;
import secure_vault.repository.*;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class RepositoryIntegrationTest {

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private FolderRepository folderRepository;
    @Autowired
    private DocumentRepository documentRepository;
    @Autowired
    private DocumentShareRepository documentShareRepository;

    @Test
    void groupedCountsAndShareQueriesExecuteCleanly() {
        User owner = userRepository.save(User.builder()
                .email("repo_" + System.nanoTime() + "@locksyra.app")
                .fullName("Repo Tester")
                .passwordHash("hashed")
                .role(Role.USER)
                .build());

        Folder rootFolder = folderRepository.save(Folder.builder()
                .name("Finance")
                .owner(owner)
                .color("#2563eb")
                .build());
        Folder subFolder = folderRepository.save(Folder.builder()
                .name("2026")
                .owner(owner)
                .parent(rootFolder)
                .build());

        Document doc = documentRepository.save(Document.builder()
                .owner(owner)
                .folder(rootFolder)
                .originalFilename("invoice.pdf")
                .displayName("invoice.pdf")
                .storageKey("users/" + owner.getId() + "/inv.pdf")
                .storageProvider("LOCAL")
                .mimeType("application/pdf")
                .extension("pdf")
                .sizeBytes(2048L)
                .sha256Checksum("a".repeat(64))
                .build());

        documentShareRepository.save(DocumentShare.builder()
                .document(doc)
                .sharedBy(owner)
                .shareType(ShareType.LINK)
                .shareToken("tok-" + System.nanoTime())
                .permission(SharePermission.VIEW)
                .expiresAt(Instant.now().plusSeconds(3600))
                .build());

        List<Object[]> docGroups = documentRepository.countDocumentsGroupedByFolder(owner.getId());
        assertThat(docGroups).hasSize(1);
        assertThat(((Number) docGroups.get(0)[0]).longValue()).isEqualTo(rootFolder.getId());
        assertThat(((Number) docGroups.get(0)[1]).longValue()).isEqualTo(1L);

        List<Object[]> subGroups = folderRepository.countSubfoldersGroupedByParent(owner.getId());
        assertThat(subGroups).hasSize(1);
        assertThat(((Number) subGroups.get(0)[1]).longValue()).isEqualTo(1L);
        assertThat(subFolder.getParent().getId()).isEqualTo(rootFolder.getId());

        long activeCount = documentShareRepository.countActiveSharesByOwner(owner.getId(), Instant.now());
        assertThat(activeCount).isEqualTo(1L);
    }
}
