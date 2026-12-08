package secure_vault;

import org.junit.jupiter.api.Test;
import secure_vault.exception.BadRequestException;
import secure_vault.util.FileValidationUtil;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileValidationUtilTest {

    private static final long MAX_SIZE = 25L * 1024 * 1024;

    @Test
    void acceptsValidPdfPngAndText() {
        byte[] pdfBytes = "%PDF-1.7\n%...".getBytes(StandardCharsets.US_ASCII);
        var pdf = FileValidationUtil.validate("../secrets/report.pdf", "application/pdf", pdfBytes, MAX_SIZE);
        assertThat(pdf.sanitizedFilename()).isEqualTo("report.pdf");
        assertThat(pdf.extension()).isEqualTo("pdf");
        assertThat(pdf.canonicalMimeType()).isEqualTo("application/pdf");

        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
        var png = FileValidationUtil.validate("avatar.png", "image/png", pngBytes, MAX_SIZE);
        assertThat(png.extension()).isEqualTo("png");

        byte[] txtBytes = "Hello Secure Vault!".getBytes(StandardCharsets.UTF_8);
        var txt = FileValidationUtil.validate("notes.txt", "text/plain", txtBytes, MAX_SIZE);
        assertThat(txt.extension()).isEqualTo("txt");
    }

    @Test
    void acceptsValidDocxArchive() throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            zos.putNextEntry(new ZipEntry("[Content_Types].xml"));
            zos.write("<Types/>".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("word/document.xml"));
            zos.write("<w:document/>".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        var docx = FileValidationUtil.validate("contract.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                baos.toByteArray(), MAX_SIZE);
        assertThat(docx.extension()).isEqualTo("docx");
    }

    @Test
    void rejectsSpoofedMagicBytesAndDangerousExtensions() {
        byte[] exeHeader = new byte[]{0x4D, 0x5A, 0x00, 0x00, 0x01}; // MZ executable
        assertThatThrownBy(() -> FileValidationUtil.validate("malware.pdf", "application/pdf", exeHeader, MAX_SIZE))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("signature");

        assertThatThrownBy(() -> FileValidationUtil.validate("script.html", "text/html", "<html>".getBytes(), MAX_SIZE))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unsupported file type");

        assertThatThrownBy(() -> FileValidationUtil.validate("binary.txt", "text/plain", exeHeader, MAX_SIZE))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("signature");
    }

    @Test
    void rejectsEmptyOrOversizeFiles() {
        assertThatThrownBy(() -> FileValidationUtil.validate("empty.txt", "text/plain", new byte[0], MAX_SIZE))
                .isInstanceOf(BadRequestException.class);

        byte[] big = "%PDF-1.7\n12345".getBytes(StandardCharsets.US_ASCII);
        assertThatThrownBy(() -> FileValidationUtil.validate("big.pdf", "application/pdf", big, 5L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("maximum allowed size");
    }
}
