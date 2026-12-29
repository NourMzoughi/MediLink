package tn.esprit.medilink.medicalrecord.service;

import tn.esprit.medilink.medicalrecord.exception.BadRequestException;
import tn.esprit.medilink.medicalrecord.exception.ResourceNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.UUID;

/** Stores uploaded medical documents on the local disk. The DB only keeps the storageKey. */
@Slf4j
@Service
public class FileStorageService {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "png", "jpg", "jpeg", "txt", "doc", "docx");

    private final Path root;

    public FileStorageService(@Value("${app.storage.upload-dir}") String uploadDir) throws IOException {
        this.root = Path.of(uploadDir).toAbsolutePath().normalize();
        Files.createDirectories(root);
    }

    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new BadRequestException("File is empty");
        if (file.getSize() > 10L * 1024 * 1024) throw new BadRequestException("File exceeds 10 MB");
        String ext = StringUtils.getFilenameExtension(file.getOriginalFilename());
        if (ext == null || !ALLOWED_EXTENSIONS.contains(ext.toLowerCase())) {
            throw new BadRequestException("Allowed file types: " + ALLOWED_EXTENSIONS);
        }
        ext = ext.toLowerCase(java.util.Locale.ROOT);
        validateContent(file, ext);
        String key = UUID.randomUUID() + "." + ext.toLowerCase();
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, resolve(key), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("Could not store file", e);
        }
        return key;
    }

    private void validateContent(MultipartFile file, String extension) {
        try (InputStream in = file.getInputStream()) {
            byte[] prefix = in.readNBytes(8);
            String hex = java.util.HexFormat.of().formatHex(prefix);
            boolean valid = switch (extension) {
                case "pdf" -> hex.startsWith("255044462d");
                case "png" -> hex.startsWith("89504e470d0a1a0a");
                case "jpg", "jpeg" -> hex.startsWith("ffd8ff");
                case "doc" -> hex.startsWith("d0cf11e0a1b11ae1");
                case "docx" -> hex.startsWith("504b0304");
                case "txt" -> {
                    byte[] data = file.getBytes();
                    try {
                        java.nio.charset.StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(data));
                        yield java.util.stream.IntStream.range(0, data.length).noneMatch(i -> data[i] == 0);
                    } catch (java.nio.charset.CharacterCodingException ex) {
                        yield false;
                    }
                }
                default -> false;
            };
            if (!valid) throw new BadRequestException("File content does not match its extension");
            if ("docx".equals(extension)) {
                boolean document = false;
                try (var zip = new java.util.zip.ZipInputStream(file.getInputStream())) {
                    // Bound decompression while looking for the Word document entry.
                    long total = 0;
                    int entries = 0;
                    byte[] buffer = new byte[8192];
                    for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                        if (++entries > 1000) throw new BadRequestException("Invalid DOCX");
                        if ("word/document.xml".equals(entry.getName())) document = true;
                        int count;
                        while ((count = zip.read(buffer)) != -1) {
                            total += count;
                            if (total > 50L * 1024 * 1024) throw new BadRequestException("Invalid DOCX");
                        }
                    }
                }
                if (!document) throw new BadRequestException("Invalid DOCX");
            }
        } catch (IOException ex) {
            throw new BadRequestException("Could not validate file content");
        }
    }

    public Resource load(String key) {
        try {
            Resource resource = new UrlResource(resolve(key).toUri());
            if (!resource.exists()) throw new ResourceNotFoundException("Stored file not found: " + key);
            return resource;
        } catch (MalformedURLException e) {
            throw new ResourceNotFoundException("Stored file not found: " + key);
        }
    }

    public void delete(String key) {
        if (key == null) return;
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException e) {
            log.warn("Could not delete file {}: {}", key, e.getMessage());
        }
    }

    private Path resolve(String key) {
        Path target = root.resolve(key).normalize();
        if (!target.startsWith(root)) throw new BadRequestException("Invalid storage key");
        return target;
    }
}
