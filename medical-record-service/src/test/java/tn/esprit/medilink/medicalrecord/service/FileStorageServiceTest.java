package tn.esprit.medilink.medicalrecord.service;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import tn.esprit.medilink.medicalrecord.exception.BadRequestException;
import static org.junit.jupiter.api.Assertions.*;

class FileStorageServiceTest {
    @TempDir Path root;

    @Test void checksContentAndRejectsTraversal() throws Exception {
        var storage = new FileStorageService(root.toString());
        var fake = new MockMultipartFile("file", "fake.pdf", "application/pdf", "not a pdf".getBytes(StandardCharsets.UTF_8));
        assertThrows(BadRequestException.class, () -> storage.store(fake));
        var text = new MockMultipartFile("file", "note.txt", "text/plain", "synthetic".getBytes(StandardCharsets.UTF_8));
        assertTrue(storage.load(storage.store(text)).exists());
        assertThrows(BadRequestException.class, () -> storage.load("../private.txt"));
    }
}
