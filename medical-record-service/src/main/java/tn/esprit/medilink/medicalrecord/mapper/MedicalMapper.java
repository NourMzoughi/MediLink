package tn.esprit.medilink.medicalrecord.mapper;

import tn.esprit.medilink.medicalrecord.dto.*;
import tn.esprit.medilink.medicalrecord.entity.*;

import java.util.Comparator;
import java.util.List;

public final class MedicalMapper {

    private MedicalMapper() {
    }

    public static MedicalRecordResponse toResponse(MedicalRecord r) {
        return new MedicalRecordResponse(r.getId(), r.getPatientId(), r.getCreatedAt(), r.getUpdatedAt(),
                r.getStatus(), r.getHistories().size(), r.getDocuments().size(), r.getNotes().size());
    }

    public static MedicalRecordDetailsResponse toDetails(MedicalRecord r, PersonInfo patient) {
        List<MedicalHistoryResponse> histories = r.getHistories().stream()
                .sorted(Comparator.comparing(MedicalHistory::getDiagnosedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .map(MedicalMapper::toResponse).toList();
        List<MedicalDocumentResponse> documents = r.getDocuments().stream()
                .sorted(Comparator.comparing(MedicalDocument::getUploadedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .map(MedicalMapper::toResponse).toList();
        List<MedicalNoteResponse> notes = r.getNotes().stream()
                .sorted(Comparator.comparing(MedicalNote::getCreatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .map(MedicalMapper::toResponse).toList();
        return new MedicalRecordDetailsResponse(r.getId(), r.getPatientId(), patient, r.getCreatedAt(),
                r.getUpdatedAt(), r.getStatus(), histories, documents, notes);
    }

    public static MedicalHistoryResponse toResponse(MedicalHistory h) {
        return new MedicalHistoryResponse(h.getId(), h.getRecord().getId(), h.getRecord().getPatientId(),
                h.getConditionName(), h.getDescription(), h.getDiagnosedAt());
    }

    public static MedicalDocumentResponse toResponse(MedicalDocument d) {
        return new MedicalDocumentResponse(d.getId(), d.getRecord().getId(), d.getRecord().getPatientId(),
                d.getDocumentType(), d.getFileName(), d.getStorageKey(), d.getContentType(), d.getFileSize(),
                d.getUploadedAt(), d.getStorageKey() != null);
    }

    public static MedicalNoteResponse toResponse(MedicalNote n) {
        return new MedicalNoteResponse(n.getId(), n.getRecord().getId(), n.getRecord().getPatientId(),
                n.getConsultationId(), n.getDoctorId(), n.getContent(), n.getCreatedAt());
    }
}
