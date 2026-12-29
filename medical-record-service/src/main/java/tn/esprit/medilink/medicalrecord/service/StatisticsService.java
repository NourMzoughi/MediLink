package tn.esprit.medilink.medicalrecord.service;

import tn.esprit.medilink.medicalrecord.dto.StatsResponse;
import tn.esprit.medilink.medicalrecord.dto.StatsResponse.LabelCount;
import tn.esprit.medilink.medicalrecord.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Month;
import java.time.format.TextStyle;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StatisticsService {

    private final MedicalRecordRepository recordRepository;
    private final MedicalHistoryRepository historyRepository;
    private final MedicalDocumentRepository documentRepository;
    private final MedicalNoteRepository noteRepository;

    public StatsResponse compute() {
        long records = recordRepository.count();
        long histories = historyRepository.count();

        Map<String, Long> byStatus = new LinkedHashMap<>();
        recordRepository.countGroupByStatus().forEach(r -> byStatus.put(String.valueOf(r[0]), (Long) r[1]));

        List<LabelCount> perMonth = recordRepository.countGroupByMonth().stream()
                .map(r -> new LabelCount(
                        Month.of(((Number) r[1]).intValue()).getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
                                + " " + r[0],
                        (Long) r[2]))
                .toList();

        List<LabelCount> topConditions = historyRepository.topConditions(PageRequest.of(0, 5)).stream()
                .map(r -> new LabelCount(String.valueOf(r[0]), (Long) r[1])).toList();

        Map<String, Long> byType = new LinkedHashMap<>();
        documentRepository.countGroupByType().forEach(r -> byType.put(String.valueOf(r[0]), (Long) r[1]));

        List<LabelCount> perDoctor = noteRepository.countGroupByDoctor().stream()
                .map(r -> new LabelCount("Doctor #" + r[0], (Long) r[1])).toList();

        long distinctPatients = recordRepository.countDistinctPatients();

        double avg = records == 0 ? 0 : Math.round((double) histories / records * 100.0) / 100.0;

        return new StatsResponse(records, histories, documentRepository.count(), noteRepository.count(),
                distinctPatients, avg, byStatus, perMonth, topConditions, byType, perDoctor);
    }
}
