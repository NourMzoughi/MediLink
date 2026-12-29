package com.medilink.userservice.repository;

import com.medilink.userservice.entity.DoctorProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DoctorProfileRepository extends JpaRepository<DoctorProfile, Long> {

    Optional<DoctorProfile> findByUserProfileId(Long userId);

    boolean existsByLicenseNumber(String licenseNumber);

    List<DoctorProfile> findBySpecialtyIgnoreCase(String specialty);

}
