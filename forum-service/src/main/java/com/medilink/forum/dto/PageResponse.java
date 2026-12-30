package com.medilink.forum.dto;

import org.springframework.data.domain.Page;

import java.util.List;

/** Enveloppe de pagination stable pour le JSON (évite de sérialiser directement Page). */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public static <T> PageResponse<T> of(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
