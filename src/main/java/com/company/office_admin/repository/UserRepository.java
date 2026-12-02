package com.company.office_admin.repository;

import com.company.office_admin.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUsername(String username);
    Optional<User> findByUsernameIgnoreCase(String username);
    boolean existsByUsername(String username);
    List<User> findAllByEmailIgnoreCase(String email);
    Optional<User> findByResetToken(String resetToken);
}

