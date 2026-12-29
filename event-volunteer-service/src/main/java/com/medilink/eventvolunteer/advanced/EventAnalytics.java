package com.medilink.eventvolunteer.advanced;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class EventAnalytics {
    public record Point(String label, double value) {}
    public record Kpis(long events, long published, long registrations, long availableMissions,
                       long pendingApplications, double occupancy) {}
    public record Report(Kpis kpis, Map<String,List<Point>> charts) {}

    private final JdbcTemplate jdbc;
    public EventAnalytics(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Report report(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to) || to != null && to.getYear() >= 9999)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Intervalle de dates invalide");
        LocalDateTime start = from == null ? LocalDate.of(1,1,1).atStartOfDay() : from.atStartOfDay();
        LocalDateTime end = to == null ? LocalDate.of(9999,12,31).atStartOfDay() : to.plusDays(1).atStartOfDay();
        String events = " where start_date >= ? and start_date < ?";
        String registrations = " where registered_at >= ? and registered_at < ?";
        String applications = " where applied_at >= ? and applied_at < ?";
        long total = number("select count(*) from health_events" + events, start,end);
        long published = number("select count(*) from health_events" + events + " and status='PUBLISHED'",start,end);
        long active = number("select count(*) from event_registrations" + registrations + " and status in ('PENDING','CONFIRMED')",start,end);
        long missions = number("""
                select count(*) from volunteer_missions m join health_events e on e.id=m.event_id
                where m.start_time >= ? and m.start_time < ? and m.start_time > localtimestamp
                and e.status='PUBLISHED' and m.required_volunteers >
                  (select count(*) from volunteer_applications a where a.mission_id=m.id and a.status='ACCEPTED')
                """,start,end);
        long pending = number("select count(*) from volunteer_applications" + applications + " and status='PENDING'",start,end);
        Double occupancy = jdbc.queryForObject("""
                select coalesce(100.0 * sum(occupied) / nullif(sum(capacity),0),0)
                from (select e.capacity, (select count(*) from event_registrations r where r.event_id=e.id and r.status='CONFIRMED') occupied
                from health_events e where e.start_date >= ? and e.start_date < ? and e.status='PUBLISHED' and e.capacity > 0) x
                """,Double.class,start,end);
        Map<String,List<Point>> charts = new LinkedHashMap<>();
        charts.put("types",points("select type, count(*) from health_events"+events+" group by type order by type",start,end));
        charts.put("statuses",points("select status, count(*) from health_events"+events+" group by status order by status",start,end));
        charts.put("registrations",points("select to_char(registered_at,'YYYY-MM'), count(*) from event_registrations"+registrations+" group by 1 order by 1",start,end));
        charts.put("applications",points("select to_char(applied_at,'YYYY-MM'), count(*) from volunteer_applications"+applications+" group by 1 order by 1",start,end));
        charts.put("applicationStatuses",points("select status, count(*) from volunteer_applications"+applications+" group by status order by status",start,end));
        charts.put("topEvents",points("""
                select concat(e.title,' #',e.id), count(r.id) from health_events e
                left join event_registrations r on r.event_id=e.id and r.status in ('PENDING','CONFIRMED')
                where e.start_date >= ? and e.start_date < ? group by e.id,e.title order by count(r.id) desc,e.id limit 5
                """,start,end));
        charts.put("occupancy",points("""
                select concat(e.title,' #',e.id), coalesce(100.0 * count(r.id)/nullif(e.capacity,0),0)
                from health_events e left join event_registrations r on r.event_id=e.id and r.status='CONFIRMED'
                where e.start_date >= ? and e.start_date < ? and e.status='PUBLISHED'
                group by e.id,e.title,e.capacity order by e.id
                """,start,end));
        charts.put("cities",points("select city, count(*) from health_events"+events+" group by city order by count(*) desc,city",start,end));
        return new Report(new Kpis(total,published,active,missions,pending,occupancy == null ? 0 : occupancy),charts);
    }

    private long number(String sql, LocalDateTime from, LocalDateTime to) {
        return Objects.requireNonNull(jdbc.queryForObject(sql,Long.class,from,to));
    }
    private List<Point> points(String sql, LocalDateTime from, LocalDateTime to) {
        return jdbc.query(sql,(rs,i)->new Point(rs.getString(1),rs.getDouble(2)),from,to);
    }
}
