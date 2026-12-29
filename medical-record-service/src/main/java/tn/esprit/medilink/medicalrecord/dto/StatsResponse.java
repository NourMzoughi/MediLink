package tn.esprit.medilink.medicalrecord.dto;

import java.util.List;
import java.util.Map;

public record StatsResponse(
        long totalRecords,
        long totalHistories,
        long totalDocuments,
        long totalNotes,
        long distinctPatients,
        double averageHistoriesPerRecord,
        Map<String, Long> recordsByStatus,
        List<LabelCount> recordsPerMonth,
        List<LabelCount> topConditions,
        Map<String, Long> documentsByType,
        List<LabelCount> notesPerDoctor) {

    public record LabelCount(String label, long count) {
    }
}
