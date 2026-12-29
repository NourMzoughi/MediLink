package com.medilink.eventvolunteer.recommendation;

import com.medilink.eventvolunteer.enums.EventType;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.text.Normalizer;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.*;

public record VolunteerPreferences(List<String> skills, List<String> interests, String city,
                                   boolean cityRequired, String experience, List<DayOfWeek> days,
                                   LocalTime availableFrom, LocalTime availableTo, List<EventType> preferredTypes) {
    public static final List<String> SKILLS = List.of("Communication", "Accueil", "Organisation", "Logistique",
            "Premiers secours", "Animation", "Informatique", "Travail en équipe", "Langues", "Écoute");
    public static final List<String> INTERESTS = List.of("Prévention", "Solidarité", "Don de sang", "Éducation",
            "Dépistage", "Santé communautaire");
    public static final List<String> CITIES = List.of("Tunis", "Ariana", "Ben Arous", "La Manouba", "Bizerte",
            "Nabeul", "Zaghouan", "Béja", "Jendouba", "Le Kef", "Siliana", "Kairouan", "Kasserine",
            "Sidi Bouzid", "Sousse", "Monastir", "Mahdia", "Sfax", "Gafsa", "Tozeur", "Kébili",
            "Gabès", "Médenine", "Tataouine");
    public static final List<String> EXPERIENCE = List.of("Non précisé", "Débutant", "Intermédiaire", "Confirmé");

    public static VolunteerPreferences empty() {
        return new VolunteerPreferences(List.of(), List.of(), "", false, EXPERIENCE.get(0),
                List.of(), null, null, List.of());
    }

    public VolunteerPreferences validated() {
        if (city == null || (!city.isEmpty() && !CITIES.contains(city)) || (cityRequired && city.isEmpty())
                || experience == null || !EXPERIENCE.contains(experience)
                || (availableFrom == null) != (availableTo == null)
                || (availableFrom != null && !availableFrom.isBefore(availableTo))) {
            throw invalid();
        }
        return new VolunteerPreferences(selection(skills, SKILLS), selection(interests, INTERESTS), city,
                cityRequired, experience, selection(days, Arrays.asList(DayOfWeek.values())),
                availableFrom, availableTo, selection(preferredTypes, Arrays.asList(EventType.values())));
    }

    private static <T> List<T> selection(List<T> values, List<T> catalog) {
        if (values == null || values.size() > catalog.size() || values.stream().anyMatch(Objects::isNull) || !catalog.containsAll(values)) throw invalid();
        return List.copyOf(new LinkedHashSet<>(values));
    }

    static String normalize(String value) {
        return Normalizer.normalize(Objects.toString(value, ""), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Préférences invalides. Vérifiez les choix et horaires.");
    }
}
