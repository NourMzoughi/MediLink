package tn.esprit.medilink.medicalrecord.repository;

import tn.esprit.medilink.medicalrecord.entity.*;
import jakarta.persistence.criteria.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Dynamic filters used by the "search as you type" endpoints.
 * The record search also looks inside the children (histories / documents / notes) through sub-queries.
 */
public final class MedicalSpecifications {

    private MedicalSpecifications() {
    }

    private static String like(String s) {
        return "%" + s.trim().toLowerCase() + "%";
    }

    private static Long asLong(String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static Specification<MedicalRecord> records(String search, RecordStatus status, LocalDate from,
                                                       LocalDate to, Long patientId) {
        return (root, query, cb) -> {
            List<Predicate> and = new ArrayList<>();
            if (status != null) and.add(cb.equal(root.get("status"), status));
            if (patientId != null) and.add(cb.equal(root.get("patientId"), patientId));
            if (from != null) and.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from.atStartOfDay()));
            if (to != null) and.add(cb.lessThan(root.get("createdAt"), to.plusDays(1).atStartOfDay()));

            if (StringUtils.hasText(search)) {
                String pattern = like(search);
                List<Predicate> or = new ArrayList<>();
                Long number = asLong(search);
                if (number != null) {
                    or.add(cb.equal(root.get("id"), number));
                    or.add(cb.equal(root.get("patientId"), number));
                }
                or.add(cb.like(cb.lower(root.get("status").as(String.class)), pattern));
                or.add(cb.exists(childLike(query, cb, root, MedicalHistory.class, "conditionName", pattern)));
                or.add(cb.exists(childLike(query, cb, root, MedicalDocument.class, "fileName", pattern)));
                or.add(cb.exists(childLike(query, cb, root, MedicalNote.class, "content", pattern)));
                and.add(cb.or(or.toArray(Predicate[]::new)));
            }
            return cb.and(and.toArray(Predicate[]::new));
        };
    }

    private static <C> Subquery<Long> childLike(CriteriaQuery<?> query, CriteriaBuilder cb, Root<MedicalRecord> root,
                                                Class<C> child, String field, String pattern) {
        Subquery<Long> sub = query.subquery(Long.class);
        Root<C> c = sub.from(child);
        sub.select(c.get("id")).where(
                cb.equal(c.get("record"), root),
                cb.like(cb.lower(c.get(field)), pattern));
        return sub;
    }

    public static Specification<MedicalHistory> histories(Long recordId, String search, LocalDate from, LocalDate to) {
        return (root, query, cb) -> {
            List<Predicate> and = new ArrayList<>();
            if (recordId != null) and.add(cb.equal(root.get("record").get("id"), recordId));
            if (from != null) and.add(cb.greaterThanOrEqualTo(root.get("diagnosedAt"), from));
            if (to != null) and.add(cb.lessThanOrEqualTo(root.get("diagnosedAt"), to));
            if (StringUtils.hasText(search)) {
                String p = like(search);
                and.add(cb.or(cb.like(cb.lower(root.get("conditionName")), p),
                        cb.like(cb.lower(root.get("description")), p)));
            }
            return cb.and(and.toArray(Predicate[]::new));
        };
    }

    public static Specification<MedicalDocument> documents(Long recordId, String search, DocumentType type) {
        return (root, query, cb) -> {
            List<Predicate> and = new ArrayList<>();
            if (recordId != null) and.add(cb.equal(root.get("record").get("id"), recordId));
            if (type != null) and.add(cb.equal(root.get("documentType"), type));
            if (StringUtils.hasText(search)) {
                String p = like(search);
                and.add(cb.or(cb.like(cb.lower(root.get("fileName")), p),
                        cb.like(cb.lower(root.get("documentType").as(String.class)), p)));
            }
            return cb.and(and.toArray(Predicate[]::new));
        };
    }

    public static Specification<MedicalNote> notes(Long recordId, String search, Long doctorId) {
        return (root, query, cb) -> {
            List<Predicate> and = new ArrayList<>();
            if (recordId != null) and.add(cb.equal(root.get("record").get("id"), recordId));
            if (doctorId != null) and.add(cb.equal(root.get("doctorId"), doctorId));
            if (StringUtils.hasText(search)) {
                String p = like(search);
                List<Predicate> or = new ArrayList<>();
                or.add(cb.like(cb.lower(root.get("content")), p));
                Long number = asLong(search);
                if (number != null) {
                    or.add(cb.equal(root.get("doctorId"), number));
                    or.add(cb.equal(root.get("consultationId"), number));
                }
                and.add(cb.or(or.toArray(Predicate[]::new)));
            }
            return cb.and(and.toArray(Predicate[]::new));
        };
    }
}
