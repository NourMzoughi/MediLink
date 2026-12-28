package tn.esprit.medilink.medicalrecord.chatbot;

import tn.esprit.medilink.medicalrecord.entity.DocumentType;
import tn.esprit.medilink.medicalrecord.entity.RecordStatus;
import tn.esprit.medilink.medicalrecord.repository.MedicalHistoryRepository;
import tn.esprit.medilink.medicalrecord.service.*;
import tn.esprit.medilink.medicalrecord.mapper.MedicalMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * READ-ONLY functions the LLM is allowed to call (Groq "tool calling").
 * Each tool goes through the service layer, so the assistant answers from the real database.
 */
@Component
@RequiredArgsConstructor
public class ChatbotTools {

    private final MedicalRecordService recordService;
    private final MedicalDocumentService documentService;
    private final MedicalNoteService noteService;
    private final StatisticsService statisticsService;
    private final MedicalHistoryRepository historyRepository;

    /** JSON-schema definitions sent to Groq. */
    public List<Map<String, Object>> definitions() {
        return List.of(
                tool("search_records",
                        "Search medical records. 'search' matches record id, patient id, status, condition names, "
                                + "document file names and note content.",
                        props("search", str("free text"),
                                "status", Map.of("type", "string", "enum", List.of("ACTIVE", "ARCHIVED", "CLOSED")),
                                "patientId", num("patient id")), List.of()),
                tool("get_record_details",
                        "Get one medical record with all its medical history, documents and doctor notes.",
                        props("recordId", num("medical record id")), List.of("recordId")),
                tool("get_patient_records",
                        "Get all medical records and all documents of a patient.",
                        props("patientId", num("patient id")), List.of("patientId")),
                tool("search_history_by_condition",
                        "Find which patients/records have a given condition in their medical history "
                                + "(e.g. diabetes, asthma, hypertension).",
                        props("condition", str("condition name or part of it")), List.of("condition")),
                tool("search_documents",
                        "Search medical documents by file name and/or type.",
                        props("search", str("file name text"),
                                "documentType", Map.of("type", "string", "enum",
                                        List.of("PRESCRIPTION", "LAB_RESULT", "IMAGING", "REPORT", "CERTIFICATE", "OTHER")),
                                "recordId", num("restrict to a record")), List.of()),
                tool("get_notes",
                        "Get doctor notes, optionally filtered by doctor id, record id or text.",
                        props("doctorId", num("doctor id"), "recordId", num("record id"), "search", str("text")),
                        List.of()),
                tool("get_statistics",
                        "Global statistics: totals, records by status, records per month, top conditions, "
                                + "documents by type, notes per doctor.",
                        Map.of(), List.of())
        );
    }

    @Transactional(readOnly = true)
    public Object execute(String name, Map<String, Object> args) {
        return switch (name) {
            case "search_records" -> recordService.search(s(args, "search"), status(args), null, null,
                    l(args, "patientId"), 0, 25, "createdAt", "desc").content();
            case "get_record_details" -> recordService.getDetails(required(args, "recordId"));
            case "get_patient_records" -> {
                Long patientId = required(args, "patientId");
                Map<String, Object> out = new LinkedHashMap<>();
                out.put("records", recordService.getByPatient(patientId));
                out.put("documents", documentService.getByPatient(patientId));
                yield out;
            }
            case "search_history_by_condition" -> {
                String term = s(args, "condition");
                if (term == null) throw new IllegalArgumentException("condition is required");
                boolean diabetes = isDiabetes(term) && !term.matches(".*[0-9].*");
                yield historyRepository.findByConditionWithRecord(diabetes ? "diab" : term)
                        .stream().filter(h -> !diabetes || isDiabetes(h.getConditionName()))
                        .map(MedicalMapper::toResponse).toList();
            }
            case "search_documents" -> documentService.search(l(args, "recordId"), s(args, "search"),
                    docType(args), 0, 25, "uploadedAt", "desc").content();
            case "get_notes" -> noteService.search(l(args, "recordId"), s(args, "search"), l(args, "doctorId"),
                    0, 25, "createdAt", "desc").content();
            case "get_statistics" -> statisticsService.compute();
            default -> Map.of("error", "Unknown tool " + name);
        };
    }

    // ------------------------------------------------------------ helpers

    static boolean isDiabetes(String term) {
        return term.matches("(?iu).*\\b(?:diab[eèé]t(?:es?|ics?|iques?)|diabtic)\\b.*");
    }

    private static Map<String, Object> tool(String name, String description, Map<String, Object> properties,
                                            List<String> required) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("type", "object");
        params.put("properties", properties);
        params.put("required", required);
        return Map.of("type", "function",
                "function", Map.of("name", name, "description", description, "parameters", params));
    }

    private static Map<String, Object> props(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    private static Map<String, Object> str(String d) {
        return Map.of("type", "string", "description", d);
    }

    private static Map<String, Object> num(String d) {
        return Map.of("type", "integer", "description", d);
    }

    private static String s(Map<String, Object> a, String k) {
        Object v = a.get(k);
        return v == null || v.toString().isBlank() ? null : v.toString();
    }

    private static Long l(Map<String, Object> a, String k) {
        Object v = a.get(k);
        if (v == null) return null;
        if (v instanceof Number n) return n.longValue();
        try {
            return Long.parseLong(v.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Long required(Map<String, Object> a, String k) {
        Long v = l(a, k);
        if (v == null) throw new IllegalArgumentException(k + " is required");
        return v;
    }

    private static RecordStatus status(Map<String, Object> a) {
        String v = s(a, "status");
        try {
            return v == null ? null : RecordStatus.valueOf(v.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static DocumentType docType(Map<String, Object> a) {
        String v = s(a, "documentType");
        try {
            return v == null ? null : DocumentType.valueOf(v.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
