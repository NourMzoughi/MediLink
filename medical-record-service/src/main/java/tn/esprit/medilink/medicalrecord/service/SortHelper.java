package tn.esprit.medilink.medicalrecord.service;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;

/** Builds a safe Pageable: only whitelisted fields can be used for sorting. */
public final class SortHelper {

    private static final int MAX_SIZE = 200;

    private SortHelper() {
    }

    public static Sort sort(String sortBy, String direction, Set<String> allowed, String defaultField) {
        String field = sortBy != null && allowed.contains(sortBy) ? sortBy : defaultField;
        Sort.Direction dir = "asc".equalsIgnoreCase(direction) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Sort sort = Sort.by(dir, field);
        return "id".equals(field) ? sort : sort.and(Sort.by(Sort.Direction.DESC, "id"));
    }

    public static Pageable pageable(int page, int size, String sortBy, String direction, Set<String> allowed,
                                    String defaultField) {
        int safeSize = Math.min(Math.max(size, 1), MAX_SIZE);
        return PageRequest.of(Math.max(page, 0), safeSize, sort(sortBy, direction, allowed, defaultField));
    }
}
