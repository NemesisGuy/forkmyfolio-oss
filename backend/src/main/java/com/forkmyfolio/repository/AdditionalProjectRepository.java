package com.forkmyfolio.repository;

import com.forkmyfolio.model.AdditionalProject;
import com.forkmyfolio.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for {@link AdditionalProject} entities (K2, KNOWN_ISSUES §26b).
 */
@Repository
public interface AdditionalProjectRepository extends JpaRepository<AdditionalProject, Long> {

    Optional<AdditionalProject> findByUuid(UUID uuid);

    List<AdditionalProject> findByUserOrderByDisplayOrderAsc(User user);

    List<AdditionalProject> findByUserAndVisibleTrueOrderByDisplayOrderAsc(User user);

    @Transactional
    void deleteByUser(User user);

    long countByUser(User user);
}
