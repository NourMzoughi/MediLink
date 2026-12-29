package com.medilink.eventvolunteer.recommendation;

import com.medilink.eventvolunteer.client.UserClient;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Optional;

@Service
public class PreferencesService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final UserClient users;

    public PreferencesService(JdbcTemplate jdbc, ObjectMapper mapper, UserClient users) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.users = users;
    }

    public Optional<VolunteerPreferences> find(String subject) {
        return jdbc.query("select preferences_json from volunteer_recommendation_preferences where subject=?",
                (rs, i) -> mapper.readValue(rs.getString(1), VolunteerPreferences.class), subject).stream().findFirst();
    }

    public VolunteerPreferences save(String subject, VolunteerPreferences input) {
        VolunteerPreferences valid = input.validated();
        jdbc.update("""
                insert into volunteer_recommendation_preferences(subject,preferences_json) values (?,?)
                on conflict(subject) do update set preferences_json=excluded.preferences_json
                """, subject, mapper.writeValueAsString(valid));
        return valid;
    }

    public VolunteerPreferences suggested(long userId) {
        // Only canonical skills/experience are reused. Unstructured profile text is never forwarded.
        try {
            var profile = users.volunteerProfile(userId);
            if (profile == null || !Long.valueOf(userId).equals(profile.userId())) return VolunteerPreferences.empty();
            String skills = VolunteerPreferences.normalize(profile.skills());
            List<String> selected = VolunteerPreferences.SKILLS.stream()
                    .filter(skill -> skills.contains(VolunteerPreferences.normalize(skill))).toList();
            String experience = VolunteerPreferences.EXPERIENCE.stream()
                    .filter(level -> VolunteerPreferences.normalize(level).equals(VolunteerPreferences.normalize(profile.experienceLevel())))
                    .findFirst().orElse("Non précisé");
            return new VolunteerPreferences(selected, List.of(), "", false, experience,
                    List.of(), null, null, List.of());
        } catch (feign.FeignException ex) {
            // The professional profile is optional; the verified identity check has already run.
            return VolunteerPreferences.empty();
        }
    }
}
