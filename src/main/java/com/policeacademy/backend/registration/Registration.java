package com.policeacademy.backend.registration;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "existing_student_registrations")
public class Registration {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    String fullName;
    LocalDate dateOfBirth;
    String mobile;
    String email;
    String address;
    String previousStudentCode;
    LocalDate originalAdmissionDate;
    String admissionCategory;
    String previousCourse;
    String previousBatch;
    String enrollmentStatus;
    String guardianName;
    String emergencyContact;
    boolean declarationAccepted;
    String status;
    Instant submittedAt;
}