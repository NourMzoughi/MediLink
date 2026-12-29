package com.medilink.eventvolunteer.advanced;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

public record SearchFilter(String keyword, String status, String type, String city,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
        Integer minCapacity, Integer maxCapacity, Boolean available, String period,
        Long eventId, Long missionId, Long userId, Integer page, Integer size, String sort) {
}
