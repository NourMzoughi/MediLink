package tn.esprit.medilink.medicalrecord.service;

import tn.esprit.medilink.medicalrecord.dto.MedicalHistoryRequest;
import tn.esprit.medilink.medicalrecord.dto.MedicalHistoryResponse;
import tn.esprit.medilink.medicalrecord.dto.PageResponse;
import tn.esprit.medilink.medicalrecord.entity.MedicalHistory;
import tn.esprit.medilink.medicalrecord.entity.MedicalRecord;
import tn.esprit.medilink.medicalrecord.exception.ResourceNotFoundException;
import tn.esprit.medilink.medicalrecord.mapper.MedicalMapper;
import tn.esprit.medilink.medicalrecord.repository.MedicalHistoryRepository;
import tn.esprit.medilink.medicalrecord.repository.MedicalSpecifications;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional
public class MedicalHistoryService {

    public static final Set<String> SORT_FIELDS = Set.of("id", "conditionName", "diagnosedAt");

    private final MedicalHistoryRepository historyRepository;
    private final MedicalRecordService recordService;

    @Transactional(readOnly = true)
    public PageResponse<MedicalHistoryResponse> search(Long recordId, String search, LocalDate from, LocalDate to,
                                                       int page, int size, String sortBy, String direction) {
        return PageResponse.of(historyRepository.findAll(
                        MedicalSpecifications.histories(recordId, search, from, to),
                        SortHelper.pageable(page, size, sortBy, direction, SORT_FIELDS, "diagnosedAt")),
                MedicalMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public MedicalHistoryResponse getById(Long id) {
        return MedicalMapper.toResponse(find(id));
    }

    public MedicalHistoryResponse create(Long recordId, MedicalHistoryRequest request) {
        MedicalRecord record = recordService.find(recordId);
        MedicalHistory history = MedicalHistory.builder()
                .record(record)
                .conditionName(request.conditionName().trim())
                .description(request.description())
                .diagnosedAt(request.diagnosedAt())
                .build();
        record.getHistories().add(history);
        return MedicalMapper.toResponse(historyRepository.save(history));
    }

    public MedicalHistoryResponse update(Long id, MedicalHistoryRequest request) {
        MedicalHistory history = find(id);
        history.setConditionName(request.conditionName().trim());
        history.setDescription(request.description());
        history.setDiagnosedAt(request.diagnosedAt());
        return MedicalMapper.toResponse(history);
    }

    public void delete(Long id) {
        MedicalHistory history = find(id);
        history.getRecord().getHistories().remove(history);
        historyRepository.delete(history);
    }

    private MedicalHistory find(Long id) {
        return historyRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("MedicalHistory", id));
    }
}
