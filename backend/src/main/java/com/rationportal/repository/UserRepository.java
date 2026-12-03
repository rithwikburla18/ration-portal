package com.rationportal.repository;

import com.rationportal.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    Optional<User> findByResetPasswordToken(String resetPasswordToken);

    @Transactional
    @Modifying
    @Query("update User u set u.passwordHash = :upgraded where u.email = :email and u.passwordHash = :previous")
    int upgradePasswordHash(@Param("email") String email, @Param("previous") String previous,
                            @Param("upgraded") String upgraded);
}
