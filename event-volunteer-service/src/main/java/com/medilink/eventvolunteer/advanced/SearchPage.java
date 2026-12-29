package com.medilink.eventvolunteer.advanced;

import java.util.List;
import java.util.Map;

public record SearchPage(List<Map<String, Object>> content, long totalElements, long totalPages,
                         int page, int size, boolean first, boolean last) {
}
