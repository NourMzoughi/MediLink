package com.medilink.eventvolunteer.recommendation;

import com.medilink.eventvolunteer.enums.EventType;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.*;

@Repository
public class EligibleMissions {
    public record Mission(long id, String title, String description, EventType type, String city, String location,
                          LocalDateTime startTime, LocalDateTime endTime, int availablePlaces) {}
    private final NamedParameterJdbcTemplate jdbc;

    public EligibleMissions(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<Mission> find(long userId, VolunteerPreferences preferences, Collection<Long> onlyIds) {
        StringBuilder sql = new StringBuilder("""
                select m.id,m.title,m.description,e.type,e.city,e.location,m.start_time,m.end_time,
                    m.required_volunteers - occupied.n as available_places
                from volunteer_missions m join health_events e on e.id=m.event_id
                cross join lateral (select count(*) n from volunteer_applications a
                    where a.mission_id=m.id and a.status='ACCEPTED') occupied
                where e.status='PUBLISHED' and m.start_time > localtimestamp and m.end_time > localtimestamp
                  and m.required_volunteers > occupied.n
                  and not exists (select 1 from volunteer_applications a where a.mission_id=m.id
                    and a.user_id=:userId and a.status <> 'CANCELLED')
                """);
        var params = new MapSqlParameterSource("userId", userId);
        if (preferences.cityRequired()) {
            sql.append(" and translate(lower(e.city),'àáâäçèéêëîïôöùûü','aaaaceeeeiioouuu')=:city");
            params.addValue("city", VolunteerPreferences.normalize(preferences.city()));
        }
        if (!preferences.days().isEmpty()) {
            sql.append("""
                     and not exists (select 1 from generate_series(0, least(m.end_time::date-m.start_time::date,7)) d(n)
                     where extract(isodow from (m.start_time::date+d.n)) not in (:days))
                    """);
            params.addValue("days", preferences.days().stream().map(java.time.DayOfWeek::getValue).toList());
        }
        if (preferences.availableFrom()!=null) {
            sql.append(" and m.start_time::date=m.end_time::date and m.start_time::time>=:fromTime and m.end_time::time<=:toTime");
            params.addValue("fromTime", preferences.availableFrom()).addValue("toTime", preferences.availableTo());
        }
        if (onlyIds != null) {
            if (onlyIds.isEmpty()) return List.of();
            sql.append(" and m.id in (:ids)");
            params.addValue("ids", onlyIds);
        }
        // Prioritise the optional concrete preferences before bounding the provider payload.
        sql.append(" order by ");
        if (!preferences.city().isEmpty()) {
            sql.append("case when translate(lower(e.city),'àáâäçèéêëîïôöùûü','aaaaceeeeiioouuu')=:preferredCity then 0 else 1 end,");
            params.addValue("preferredCity", VolunteerPreferences.normalize(preferences.city()));
        }
        if (!preferences.preferredTypes().isEmpty()) {
            sql.append("case when e.type in (:types) then 0 else 1 end,");
            params.addValue("types", preferences.preferredTypes().stream().map(Enum::name).toList());
        }
        sql.append(" m.start_time,m.id limit 30");
        return jdbc.query(sql.toString(), params, (rs, i) -> new Mission(rs.getLong("id"),rs.getString("title"),
                rs.getString("description"),EventType.valueOf(rs.getString("type")),rs.getString("city"),
                rs.getString("location"),rs.getObject("start_time",LocalDateTime.class),
                rs.getObject("end_time",LocalDateTime.class),rs.getInt("available_places")));
    }
}
