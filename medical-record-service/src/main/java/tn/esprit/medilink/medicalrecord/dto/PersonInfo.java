package tn.esprit.medilink.medicalrecord.dto;

/** Lightweight view of a user (patient/doctor) fetched from user-service through OpenFeign. */
public record PersonInfo(Long id, String fullName, String email, boolean available) {
    public static PersonInfo unknown(Long id) {
        return new PersonInfo(id, "Unknown (#" + id + ")", null, false);
    }
}
