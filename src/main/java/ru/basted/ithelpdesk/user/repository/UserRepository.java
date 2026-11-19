package ru.basted.ithelpdesk.user.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import ru.basted.ithelpdesk.user.entity.User;
import ru.basted.ithelpdesk.user.entity.UserRole;

public interface UserRepository extends JpaRepository<User, Long> {
    @EntityGraph(attributePaths = "department")
    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    long countByRoleAndEnabledTrue(UserRole role);

    @Query(value = "SELECT id FROM users WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<Long> lockById(@Param("id") Long id);

    @Override
    @EntityGraph(attributePaths = "department")
    Page<User> findAll(Pageable pageable);

    @EntityGraph(attributePaths = "department")
    List<User> findAllByOrderByIdAsc();

    @EntityGraph(attributePaths = "department")
    List<User> findAllByRoleOrderByFullNameAsc(UserRole role);

    @EntityGraph(attributePaths = "department")
    List<User> findAllByRoleAndEnabledTrueOrderByFullNameAsc(UserRole role);

    @Override
    @EntityGraph(attributePaths = "department")
    Optional<User> findById(Long id);
}
