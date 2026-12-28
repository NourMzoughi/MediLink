package tn.esprit.medilink.medicalrecord.service;

import tn.esprit.medilink.medicalrecord.client.RemoteCalls;
import tn.esprit.medilink.medicalrecord.dto.*;
import tn.esprit.medilink.medicalrecord.entity.MedicalRecord;
import tn.esprit.medilink.medicalrecord.entity.RecordStatus;
import tn.esprit.medilink.medicalrecord.exception.ResourceNotFoundException;
import tn.esprit.medilink.medicalrecord.mapper.MedicalMapper;
import tn.esprit.medilink.medicalrecord.messaging.MedicalEventPublisher;
import tn.esprit.medilink.medicalrecord.repository.MedicalRecordRepository;
import tn.esprit.medilink.medicalrecord.repository.MedicalSpecifications;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional
public class MedicalRecordService {

    public static final Set<String> SORT_FIELDS = Set.of("id", "patientId", "createdAt", "updatedAt", "status");

    private final MedicalRecordRepository recordRepository;
    private final RemoteCalls remoteCalls;
    private final MedicalEventPublisher eventPublisher;
    private final FileStorageService fileStorage;

    @Transactional(readOnly = true)
    public PageResponse<MedicalRecordResponse> search(String search, RecordStatus status, LocalDate from, LocalDate to,
                                                      Long patientId, int page, int size, String sortBy,
                                                      String direction) {
        return PageResponse.of(recordRepository.findAll(
                        MedicalSpecifications.records(search, status, from, to, patientId),
                        SortHelper.pageable(page, size, sortBy, direction, SORT_FIELDS, "createdAt")),
                MedicalMapper::toResponse);
    }

    /** Same filters as search but without paging (used by PDF / Excel export). */
    @Transactional(readOnly = true)
    public List<MedicalRecordResponse> searchAll(String search, RecordStatus status, LocalDate from, LocalDate to,
                                                 String sortBy, String direction) {
        Sort sort = SortHelper.sort(sortBy, direction, SORT_FIELDS, "createdAt");
        return recordRepository.findAll(MedicalSpecifications.records(search, status, from, to, null), sort)
                .stream().map(MedicalMapper::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public MedicalRecordResponse getById(Long id) {
        return MedicalMapper.toResponse(find(id));
    }

    @Transactional(readOnly = true)
    public MedicalRecordDetailsResponse getDetails(Long id) {
        MedicalRecord record = find(id);
        return MedicalMapper.toDetails(record, remoteCalls.person(record.getPatientId()));
    }

    @Transactional(readOnly = true)
    public List<MedicalRecordResponse> getByPatient(Long patientId) {
        return recordRepository.findByPatientIdOrderByCreatedAtDesc(patientId).stream()
                .map(MedicalMapper::toResponse).toList();
    }

    public MedicalRecordResponse create(MedicalRecordRequest request) {
        remoteCalls.assertUserExists(request.patientId(), "Patient");
        return insertRecord(request);
    }

    public void onPatientCreated(Long patientId) {
        if (recordRepository.findByPatientIdOrderByCreatedAtDesc(patientId).isEmpty()) {
            insertRecord(new MedicalRecordRequest(patientId, RecordStatus.ACTIVE));
        }
    }

    private MedicalRecordResponse insertRecord(MedicalRecordRequest request) {
        MedicalRecord record = MedicalRecord.builder()
                .patientId(request.patientId())
                .status(request.status() == null ? RecordStatus.ACTIVE : request.status())
                .build();
        record = recordRepository.save(record);
        eventPublisher.publish("medical-record.created", record.getId(), record.getPatientId(),
                Map.of("status", record.getStatus().name()));
        return MedicalMapper.toResponse(record);
    }

    public MedicalRecordResponse update(Long id, MedicalRecordRequest request) {
        MedicalRecord record = find(id);
        if (!record.getPatientId().equals(request.patientId())) {
            remoteCalls.assertUserExists(request.patientId(), "Patient");
            record.setPatientId(request.patientId());
        }
        if (request.status() != null) record.setStatus(request.status());
        return MedicalMapper.toResponse(recordRepository.saveAndFlush(record));
    }

    public MedicalRecordResponse updateStatus(Long id, RecordStatus status) {
        MedicalRecord record = find(id);
        record.setStatus(status);
        record = recordRepository.saveAndFlush(record);
        eventPublisher.publish("medical-record.status-changed", record.getId(), record.getPatientId(),
                Map.of("status", status.name()));
        return MedicalMapper.toResponse(record);
    }

    public void delete(Long id) {
        MedicalRecord record = find(id);
        record.getDocuments().forEach(d -> fileStorage.delete(d.getStorageKey()));
        recordRepository.delete(record);
    }

    MedicalRecord find(Long id) {
        return recordRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("MedicalRecord", id));
    }
}
