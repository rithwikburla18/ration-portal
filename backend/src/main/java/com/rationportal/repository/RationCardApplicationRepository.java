package com.rationportal.repository;

import com.rationportal.model.RationCardApplication;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RationCardApplicationRepository
        extends JpaRepository<RationCardApplication, Long> {

    Optional<RationCardApplication> findByApplicationNumber(
            String applicationNumber
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from RationCardApplication a where a.applicationNumber = :number")
    Optional<RationCardApplication> findForReview(@Param("number") String applicationNumber);

    List<RationCardApplication> findAllByEmailOrderByCreatedAtDesc(
            String email
    );

    List<RationCardApplication> findByStatusIgnoreCase(String status);
}