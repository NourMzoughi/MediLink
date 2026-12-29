package com.medilink.eventvolunteer.advanced;

import com.medilink.eventvolunteer.entity.*;
import com.medilink.eventvolunteer.enums.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class SearchService {
    public enum Resource {
        EVENTS(HealthEvent.class, "startDate", Set.of("title","startDate","city","capacity","status","id")),
        MISSIONS(VolunteerMission.class, "startTime", Set.of("title","startTime","requiredVolunteers","id")),
        REGISTRATIONS(EventRegistration.class, "registeredAt", Set.of("registeredAt","status","eventId","id")),
        APPLICATIONS(VolunteerApplication.class, "appliedAt", Set.of("appliedAt","status","missionId","id"));

        final Class<?> entity;
        final String date;
        final Set<String> sorts;
        Resource(Class<?> entity, String date, Set<String> sorts) {
            this.entity = entity; this.date = date; this.sorts = sorts;
        }
    }

    private final EntityManager em;
    public SearchService(EntityManager em) { this.em = em; }

    public SearchPage search(Resource resource, SearchFilter filter, boolean admin, long userId) {
        int page = filter.page() == null ? 0 : filter.page();
        int size = filter.size() == null ? 10 : filter.size();
        require(page >= 0 && size >= 1 && size <= 50 && (long) page * size <= Integer.MAX_VALUE,
                "Pagination invalide (taille de 1 à 50)");
        return query(resource, filter, admin, userId, page, size, false);
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public SearchPage export(Resource resource, SearchFilter filter, boolean admin, long userId, int limit) {
        return query(resource, filter, admin, userId, 0, limit, true);
    }

    private SearchPage query(Resource resource, SearchFilter f, boolean admin, long userId, int page, int size, boolean export) {
        validate(f);
        String[] sorting = (f.sort() == null || f.sort().isBlank() ? resource.date + ",desc" : f.sort()).split(",", -1);
        require(sorting.length == 2 && resource.sorts.contains(sorting[0]) &&
                (sorting[1].equalsIgnoreCase("asc") || sorting[1].equalsIgnoreCase("desc")), "Tri invalide");
        CriteriaBuilder cb = em.getCriteriaBuilder();
        LocalDateTime now = LocalDateTime.now();
        CriteriaQuery<Long> count = cb.createQuery(Long.class);
        Root<?> counted = count.from(resource.entity);
        count.select(cb.count(counted)).where(predicates(resource, f, admin, userId, cb, count, counted, now));
        long total = em.createQuery(count).getSingleResult();
        if (export && total > size) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                "Trop de résultats pour un export : affinez les filtres (maximum " + size + ")");
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<?> root = query.from(resource.entity);
        List<Selection<?>> columns = columns(resource, cb, query, root, admin, userId);
        query.multiselect(columns).where(predicates(resource, f, admin, userId, cb, query, root, now));
        Path<?> sortPath = switch (sorting[0]) {
            case "eventId" -> root.get("event").get("id");
            case "missionId" -> root.get("mission").get("id");
            default -> root.get(sorting[0]);
        };
        var order = sorting[1].equalsIgnoreCase("asc") ? cb.asc(sortPath) : cb.desc(sortPath);
        query.orderBy(order, cb.asc(root.get("id")));
        List<Map<String,Object>> rows = em.createQuery(query).setFirstResult(page * size).setMaxResults(size)
                .getResultList().stream().map(this::row).toList();
        long pages = (total + size - 1) / size;
        return new SearchPage(rows, total, pages, page, size, page == 0, page + 1 >= pages);
    }

    private List<Selection<?>> columns(Resource resource, CriteriaBuilder cb, CriteriaQuery<?> query,
            Root<?> root, boolean admin, long userId) {
        List<Selection<?>> cols = new ArrayList<>();
        cols.add(root.get("id").alias("id"));
        switch (resource) {
            case EVENTS -> {
                add(cols, root, "title","description","type","city","location","startDate","endDate","capacity","status","organizerId");
                cols.add(occupied(cb, query, root, false).alias("occupied"));
                if (!admin) cols.add(ownStatus(cb, query, root, userId, false).alias("ownStatus"));
            }
            case MISSIONS -> {
                add(cols, root,"title","description","requiredVolunteers","startTime","endTime");
                cols.add(root.get("event").get("id").alias("eventId"));
                cols.add(root.get("event").get("title").alias("eventTitle"));
                cols.add(root.get("event").get("status").alias("eventStatus"));
                cols.add(occupied(cb, query, root, true).alias("occupied"));
                if (!admin) cols.add(ownStatus(cb, query, root, userId, true).alias("ownStatus"));
            }
            case REGISTRATIONS -> {
                add(cols, root,"userId","registeredAt","status");
                cols.add(root.get("event").get("id").alias("eventId"));
                cols.add(root.get("event").get("title").alias("eventTitle"));
            }
            case APPLICATIONS -> {
                add(cols, root,"userId","appliedAt","status","hoursCompleted");
                cols.add(root.get("mission").get("id").alias("missionId"));
                cols.add(root.get("mission").get("title").alias("missionTitle"));
            }
        }
        return cols;
    }

    private void add(List<Selection<?>> cols, Root<?> root, String... names) {
        for (String name : names) cols.add(root.get(name).alias(name));
    }

    private Map<String,Object> row(Tuple tuple) {
        Map<String,Object> result = new LinkedHashMap<>();
        tuple.getElements().forEach(element -> result.put(element.getAlias(), tuple.get(element)));
        if (result.containsKey("occupied")) {
            Number capacity = (Number) result.getOrDefault("capacity", result.get("requiredVolunteers"));
            long occupied = ((Number)result.get("occupied")).longValue();
            result.put("availablePlaces", Math.max(0, capacity.longValue() - occupied));
        }
        return result;
    }

    private Subquery<Long> occupied(CriteriaBuilder cb, CommonAbstractCriteria query, Root<?> root, boolean mission) {
        Subquery<Long> sub = query.subquery(Long.class);
        Root<?> child = mission ? sub.from(VolunteerApplication.class) : sub.from(EventRegistration.class);
        return sub.select(cb.count(child)).where(cb.equal(child.get(mission ? "mission" : "event").get("id"), root.get("id")),
                cb.equal(child.get("status"), mission ? ApplicationStatus.ACCEPTED : RegistrationStatus.CONFIRMED));
    }

    private Subquery<?> ownStatus(CriteriaBuilder cb, CommonAbstractCriteria query, Root<?> root, long userId, boolean mission) {
        if (mission) {
            Subquery<ApplicationStatus> sub = query.subquery(ApplicationStatus.class);
            Root<VolunteerApplication> a = sub.from(VolunteerApplication.class);
            return sub.select(a.get("status")).where(cb.equal(a.get("mission").get("id"), root.get("id")), cb.equal(a.get("userId"), userId));
        }
        Subquery<RegistrationStatus> sub = query.subquery(RegistrationStatus.class);
        Root<EventRegistration> r = sub.from(EventRegistration.class);
        return sub.select(r.get("status")).where(cb.equal(r.get("event").get("id"), root.get("id")), cb.equal(r.get("userId"), userId));
    }

    private Predicate[] predicates(Resource resource, SearchFilter f, boolean admin, long userId, CriteriaBuilder cb,
                                   CommonAbstractCriteria query, Root<?> root, LocalDateTime now) {
        List<Predicate> filters = new ArrayList<>();
        boolean event = resource == Resource.EVENTS, mission = resource == Resource.MISSIONS;
        if (!admin) {
            if (event) filters.add(cb.equal(root.get("status"), EventStatus.PUBLISHED));
            else if (mission) filters.add(cb.equal(root.get("event").get("status"), EventStatus.PUBLISHED));
            else filters.add(cb.equal(root.get("userId"), userId));
        }
        if (f.startDate() != null) filters.add(cb.greaterThanOrEqualTo(root.get(resource.date), f.startDate().atStartOfDay()));
        if (f.endDate() != null) filters.add(cb.lessThan(root.get(resource.date), f.endDate().plusDays(1).atStartOfDay()));
        if (event || mission) {
            if (f.keyword() != null && !f.keyword().isBlank()) {
                String pattern = "%" + normalized(f.keyword().strip()).replace("!", "!!").replace("%","!%").replace("_","!_") + "%";
                List<Predicate> matches = new ArrayList<>();
                for (String field : event ? List.of("title","description","city","location") : List.of("title","description"))
                    matches.add(cb.like(normalized(cb, root.get(field)), pattern, '!'));
                filters.add(cb.or(matches.toArray(Predicate[]::new)));
            }
            Path<Integer> capacity = root.get(event ? "capacity" : "requiredVolunteers");
            if (f.minCapacity() != null) filters.add(cb.ge(capacity, f.minCapacity()));
            if (f.maxCapacity() != null) filters.add(cb.le(capacity, f.maxCapacity()));
            if (f.available() != null) filters.add(f.available()
                    ? cb.gt(capacity, occupied(cb, query, root, mission))
                    : cb.le(capacity, occupied(cb, query, root, mission)));
            if ("upcoming".equals(f.period())) filters.add(cb.greaterThan(root.get(resource.date), now));
            if ("past".equals(f.period())) filters.add(cb.lessThan(root.get(event ? "endDate" : "endTime"), now));
        }
        if (event) {
            if (f.eventId() != null) filters.add(cb.equal(root.get("id"), f.eventId()));
            if (f.type() != null && !f.type().isBlank()) filters.add(cb.equal(root.get("type"), parse(EventType.class, f.type())));
            if (f.city() != null && !f.city().isBlank()) filters.add(cb.equal(normalized(cb, root.get("city")), normalized(f.city().strip())));
        }
        if (f.status() != null && !f.status().isBlank()) {
            switch (resource) {
                case EVENTS -> filters.add(cb.equal(root.get("status"), parse(EventStatus.class, f.status())));
                case MISSIONS -> filters.add(cb.equal(root.get("event").get("status"), parse(EventStatus.class, f.status())));
                case REGISTRATIONS -> filters.add(cb.equal(root.get("status"), parse(RegistrationStatus.class, f.status())));
                case APPLICATIONS -> filters.add(cb.equal(root.get("status"), parse(ApplicationStatus.class, f.status())));
            }
        }
        if (f.eventId() != null && (mission || resource == Resource.REGISTRATIONS))
            filters.add(cb.equal(root.get("event").get("id"), f.eventId()));
        if (f.missionId() != null && resource == Resource.APPLICATIONS) filters.add(cb.equal(root.get("mission").get("id"), f.missionId()));
        if (f.userId() != null && !event && !mission) filters.add(cb.equal(root.get("userId"), f.userId()));
        return filters.toArray(Predicate[]::new);
    }

    private static final String ACCENTS = "àáâäãåçèéêëìíîïñòóôöõùúûüýÿ";
    private static final String PLAIN = "aaaaaaceeeeiiiinooooouuuuyy";
    private String normalized(String text) {
        String value = text.toLowerCase(Locale.ROOT);
        for (int i = 0; i < ACCENTS.length(); i++) value = value.replace(ACCENTS.charAt(i), PLAIN.charAt(i));
        return value;
    }
    private Expression<String> normalized(CriteriaBuilder cb, Expression<String> value) {
        return cb.function("translate", String.class, cb.lower(value), cb.literal(ACCENTS), cb.literal(PLAIN));
    }

    private <E extends Enum<E>> E parse(Class<E> type, String value) {
        try { return Enum.valueOf(type, value); }
        catch (IllegalArgumentException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Valeur de filtre invalide"); }
    }

    private void validate(SearchFilter f) {
        require(f.startDate() == null || f.endDate() == null || !f.startDate().isAfter(f.endDate()), "Intervalle de dates invalide");
        require(f.endDate() == null || f.endDate().getYear() < 9999, "Date de fin invalide");
        require(f.minCapacity() == null || f.minCapacity() >= 0, "Capacité minimale invalide");
        require(f.maxCapacity() == null || f.maxCapacity() >= 0, "Capacité maximale invalide");
        require(f.minCapacity() == null || f.maxCapacity() == null || f.minCapacity() <= f.maxCapacity(), "Intervalle de capacit? invalide");
        require(f.keyword() == null || f.keyword().length() <= 200, "Recherche trop longue");
        require(f.period() == null || f.period().isBlank() || Set.of("upcoming","past").contains(f.period()), "Période invalide");
    }
    private void require(boolean valid, String message) {
        if (!valid) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
