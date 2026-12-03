package tn.esprit.medilink.medicalrecord.service;

import tn.esprit.medilink.medicalrecord.client.RemoteCalls;
import tn.esprit.medilink.medicalrecord.dto.MedicalNoteRequest;
import tn.esprit.medilink.medicalrecord.dto.MedicalNoteResponse;
import tn.esprit.medilink.medicalrecord.dto.PageResponse;
import tn.esprit.medilink.medicalrecord.entity.MedicalNote;
import tn.esprit.medilink.medicalrecord.entity.MedicalRecord;
import tn.esprit.medilink.medicalrecord.entity.RecordStatus;
import tn.esprit.medilink.medicalrecord.exception.ResourceNotFoundException;
import tn.esprit.medilink.medicalrecord.mapper.MedicalMapper;
import tn.esprit.medilink.medicalrecord.messaging.ConsultationCompletedEvent;
import tn.esprit.medilink.medicalrecord.messaging.MedicalEventPublisher;
import tn.esprit.medilink.medicalrecord.repository.MedicalNoteRepository;
import tn.esprit.medilink.medicalrecord.repository.MedicalRecordRepository;
import tn.esprit.medilink.medicalrecord.repository.MedicalSpecifications;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class MedicalNoteService {

    public static final Set<String> SORT_FIELDS = Set.of("id", "doctorId", "consultationId", "createdAt");

    private final MedicalNoteRepository noteRepository;
    private final MedicalRecordRepository recordRepository;
    private final MedicalRecordService recordService;
    private final RemoteCalls remoteCalls;
    private final MedicalEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public PageResponse<MedicalNoteResponse> search(Long recordId, String search, Long doctorId, int page, int size,
                                                    String sortBy, String direction) {
        return PageResponse.of(noteRepository.findAll(
                        MedicalSpecifications.notes(recordId, search, doctorId),
                        SortHelper.pageable(page, size, sortBy, direction, SORT_FIELDS, "createdAt")),
                MedicalMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public List<MedicalNoteResponse> getByDoctor(Long doctorId) {
        return noteRepository.findByDoctorIdWithRecord(doctorId).stream().map(MedicalMapper::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public MedicalNoteResponse getById(Long id) {
        return MedicalMapper.toResponse(find(id));
    }

    public MedicalNoteResponse create(Long recordId, MedicalNoteRequest request) {
        MedicalRecord record = recordService.find(recordId);
        // Synchronous checks against the other microservices (OpenFeign)
        remoteCalls.assertUserExists(request.doctorId(), "Doctor");
        remoteCalls.assertConsultationExists(request.consultationId());
        MedicalNote note = MedicalNote.builder()
                .record(record)
                .doctorId(request.doctorId())
                .consultationId(request.consultationId())
                .content(request.content().trim())
                .build();
        record.getNotes().add(note);
        note = noteRepository.save(note);
        eventPublisher.publish("medical-note.added", record.getId(), record.getPatientId(),
                Map.of("noteId", note.getId(), "doctorId", note.getDoctorId()));
        return MedicalMapper.toResponse(note);
    }

    public MedicalNoteResponse update(Long id, MedicalNoteRequest request) {
        MedicalNote note = find(id);
        if (!note.getDoctorId().equals(request.doctorId())) {
            remoteCalls.assertUserExists(request.doctorId(), "Doctor");
        }
        if (request.consultationId() != null && !request.consultationId().equals(note.getConsultationId())) {
            remoteCalls.assertConsultationExists(request.consultationId());
        }
        note.setDoctorId(request.doctorId());
        note.setConsultationId(request.consultationId());
        note.setContent(request.content().trim());
        return MedicalMapper.toResponse(note);
    }

    public void delete(Long id) {
        MedicalNote note = find(id);
        note.getRecord().getNotes().remove(note);
        noteRepository.delete(note);
    }

    /** Called by the RabbitMQ listener (asynchronous communication with appointment-service). */
    public void createFromConsultation(ConsultationCompletedEvent event) {
        if (event.patientId() == null || event.doctorId() == null) {
            log.warn("Ignoring consultation event without patientId/doctorId: {}", event);
            return;
        }
        if (event.consultationId() != null && noteRepository.existsByConsultationId(event.consultationId())) {
            log.info("Note already exists for consultation {}, skipping", event.consultationId());
            return;
        }
        MedicalRecord record = recordRepository
                .findFirstByPatientIdAndStatusOrderByCreatedAtDesc(event.patientId(), RecordStatus.ACTIVE)
                .orElseGet(() -> recordRepository.save(MedicalRecord.builder()
                        .patientId(event.patientId()).status(RecordStatus.ACTIVE).build()));
        String content = StringUtils.hasText(event.summary())
                ? event.summary()
                : "Consultation #" + event.consultationId() + " completed (no summary provided).";
        MedicalNote note = MedicalNote.builder()
                .record(record)
                .doctorId(event.doctorId())
                .consultationId(event.consultationId())
                .content("[Auto] " + content)
                .build();
        record.getNotes().add(note);
        noteRepository.save(note);
        log.info("Auto-created note for consultation {} in record {}", event.consultationId(), record.getId());
    }

    private MedicalNote find(Long id) {
        return noteRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("MedicalNote", id));
    }
}
