package com.policeacademy.backend.registration;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;

public interface RegistrationRepository extends JpaRepository<Registration, Long> {
    boolean existsByFullNameIgnoreCaseAndDateOfBirthAndMobileAndStatus(
            String fullName, LocalDate dateOfBirth, String mobile, String status);
}