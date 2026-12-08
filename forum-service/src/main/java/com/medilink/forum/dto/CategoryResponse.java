package com.medilink.forum.dto;

public record CategoryResponse(
        Long id,
        String name,
        String description,
        long postCount
) {
}
