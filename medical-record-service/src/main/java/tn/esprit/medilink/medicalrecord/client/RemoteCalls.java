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
 *   <li>UNAVAILABLE marker -> the remote service is down: we do not block the user (graceful degradation)</li>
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
        String name = (first + " " + last).trim();
        return new PersonInfo(id, name.isEmpty() ? "User #" + id : name,
                user.get("email") == null ? null : user.get("email").toString(), true);
    }

    /** Rejects ids that user-service explicitly reports as missing; accepts them if user-service is offline. */
    public void assertUserExists(Long id, String label) {
        Map<String, Object> user = userClient.getUserById(id);
        if (validateReferences && !unavailable(user) && !found(user)) {
            throw new BadRequestException(label + " " + id + " does not exist in user-service");
        }
    }

    public void assertConsultationExists(Long consultationId) {
        if (consultationId == null) return;
        Map<String, Object> consultation = appointmentClient.getConsultationById(consultationId);
        if (validateReferences && !unavailable(consultation) && !found(consultation)) {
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
