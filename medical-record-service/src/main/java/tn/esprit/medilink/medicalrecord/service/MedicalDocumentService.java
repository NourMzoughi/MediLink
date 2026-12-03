package tn.esprit.medilink.medicalrecord.service;

import tn.esprit.medilink.medicalrecord.dto.MedicalDocumentRequest;
import tn.esprit.medilink.medicalrecord.dto.MedicalDocumentResponse;
import tn.esprit.medilink.medicalrecord.dto.PageResponse;
import tn.esprit.medilink.medicalrecord.entity.DocumentType;
import tn.esprit.medilink.medicalrecord.entity.MedicalDocument;
import tn.esprit.medilink.medicalrecord.entity.MedicalRecord;
import tn.esprit.medilink.medicalrecord.exception.ResourceNotFoundException;
import tn.esprit.medilink.medicalrecord.mapper.MedicalMapper;
import tn.esprit.medilink.medicalrecord.messaging.MedicalEventPublisher;
import tn.esprit.medilink.medicalrecord.repository.MedicalDocumentRepository;
import tn.esprit.medilink.medicalrecord.repository.MedicalSpecifications;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional
public class MedicalDocumentService {

    public static final Set<String> SORT_FIELDS = Set.of("id", "fileName", "documentType", "uploadedAt", "fileSize");

    private final MedicalDocumentRepository documentRepository;
    private final MedicalRecordService recordService;
    private final FileStorageService fileStorage;
    private final MedicalEventPublisher eventPublisher;

    public record DownloadableFile(Resource resource, String fileName, String contentType) {
    }

    @Transactional(readOnly = true)
    public PageResponse<MedicalDocumentResponse> search(Long recordId, String search, DocumentType type, int page,
                                                        int size, String sortBy, String direction) {
        return PageResponse.of(documentRepository.findAll(
                        MedicalSpecifications.documents(recordId, search, type),
                        SortHelper.pageable(page, size, sortBy, direction, SORT_FIELDS, "uploadedAt")),
                MedicalMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public List<MedicalDocumentResponse> getByPatient(Long patientId) {
        return documentRepository.findByPatientId(patientId).stream().map(MedicalMapper::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public MedicalDocumentResponse getById(Long id) {
        return MedicalMapper.toResponse(find(id));
    }

    /** Metadata-only document (e.g. a paper document referenced in the record). */
    public MedicalDocumentResponse create(Long recordId, MedicalDocumentRequest request) {
        MedicalRecord record = recordService.find(recordId);
        MedicalDocument doc = MedicalDocument.builder()
                .record(record)
                .documentType(request.documentType())
                .fileName(request.fileName().trim())
                .build();
        record.getDocuments().add(doc);
        doc = documentRepository.save(doc);
        publishUploaded(doc);
        return MedicalMapper.toResponse(doc);
    }

    public MedicalDocumentResponse upload(Long recordId, MultipartFile file, DocumentType type, String fileName) {
        MedicalRecord record = recordService.find(recordId);
        String key = fileStorage.store(file);
        MedicalDocument doc = MedicalDocument.builder()
                .record(record)
                .documentType(type == null ? DocumentType.OTHER : type)
                .fileName(StringUtils.hasText(fileName) ? fileName.trim() : file.getOriginalFilename())
                .storageKey(key)
                .contentType(file.getContentType())
                .fileSize(file.getSize())
                .build();
        record.getDocuments().add(doc);
        doc = documentRepository.save(doc);
        publishUploaded(doc);
        return MedicalMapper.toResponse(doc);
    }

    public MedicalDocumentResponse update(Long id, MedicalDocumentRequest request) {
        MedicalDocument doc = find(id);
        doc.setDocumentType(request.documentType());
        doc.setFileName(request.fileName().trim());
        return MedicalMapper.toResponse(doc);
    }

    /** Replaces the attached file of an existing document. */
    public MedicalDocumentResponse replaceFile(Long id, MultipartFile file) {
        MedicalDocument doc = find(id);
        String oldKey = doc.getStorageKey();
        doc.setStorageKey(fileStorage.store(file));
        doc.setContentType(file.getContentType());
        doc.setFileSize(file.getSize());
        fileStorage.delete(oldKey);
        return MedicalMapper.toResponse(doc);
    }

    @Transactional(readOnly = true)
    public DownloadableFile download(Long id) {
        MedicalDocument doc = find(id);
        if (doc.getStorageKey() == null) {
            throw new ResourceNotFoundException("Document " + id + " has no attached file");
        }
        String type = doc.getContentType() == null ? "application/octet-stream" : doc.getContentType();
        return new DownloadableFile(fileStorage.load(doc.getStorageKey()), doc.getFileName(), type);
    }

    public void delete(Long id) {
        MedicalDocument doc = find(id);
        fileStorage.delete(doc.getStorageKey());
        doc.getRecord().getDocuments().remove(doc);
        documentRepository.delete(doc);
    }

    private void publishUploaded(MedicalDocument doc) {
        eventPublisher.publish("medical-document.uploaded", doc.getRecord().getId(), doc.getRecord().getPatientId(),
                Map.of("documentId", doc.getId(), "documentType", doc.getDocumentType().name(),
                        "fileName", doc.getFileName()));
    }

    private MedicalDocument find(Long id) {
        return documentRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("MedicalDocument", id));
    }
}
