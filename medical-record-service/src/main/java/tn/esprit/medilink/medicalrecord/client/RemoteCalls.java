package tn.esprit.medilink.medicalrecord.client;

import tn.esprit.medilink.medicalrecord.dto.PersonInfo;
import tn.esprit.medilink.medicalrecord.exception.BadRequestException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Objects;

/**
 * Wraps the Feign clients and turns their answers into domain decisions.
 * <ul>
 *   <li>no "id" field (empty map or error body) -> the remote service answered 404: resource does not exist</li>
 *   <li>UNAVAILABLE marker -> the remote service is down: details can degrade but writes fail closed</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class RemoteCalls {

    public static final String UNAVAILABLE = "_unavailable";

    private final UserClient userClient;
    private final AppointmentClient appointmentClient;

    /** When true, ids that the remote service reports as missing (404) are rejected. */
    @Value("${app.remote.validate-references:true}")
    private boolean validateReferences;

    public PersonInfo person(Long id) {
        if (id == null) return null;
        Map<String, Object> user = userClient.getUserById(id);
        if (!found(user)) return PersonInfo.unknown(id);
        String first = Objects.toString(user.get("firstName"), "");
        String last = Objects.toString(user.get("lastName"), "");
        String name = Objects.toString(user.get("fullName"), (first + " " + last).trim());
        return new PersonInfo(id, name.isEmpty() ? "User #" + id : name,
                user.get("email") == null ? null : user.get("email").toString(), true);
    }

    /** Check the identity and expected role before a manual write. */
    public void assertUserExists(Long id, String label) {
        Map<String, Object> user = userClient.getUserById(id);
        if (validateReferences && unavailable(user)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "User directory unavailable");
        }
        if (validateReferences && (!found(user) || !label.equalsIgnoreCase(Objects.toString(user.get("role"), "")) || !"ACTIVE".equals(user.get("status")))) {
            throw new BadRequestException(label + " " + id + " does not exist in user-service");
        }
    }

    public void assertConsultationExists(Long consultationId) {
        if (consultationId == null) return;
        Map<String, Object> consultation = appointmentClient.getConsultationById(consultationId);
        if (validateReferences && unavailable(consultation)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "Consultation service unavailable");
        }
        if (validateReferences && !found(consultation)) {
            throw new BadRequestException("Consultation " + consultationId + " does not exist in appointment-service");
        }
    }

    private static boolean unavailable(Map<String, Object> body) {
        return body != null && body.containsKey(UNAVAILABLE);
    }

    private static boolean found(Map<String, Object> body) {
        return body != null && !unavailable(body) && body.get("id") != null;
    }
}
