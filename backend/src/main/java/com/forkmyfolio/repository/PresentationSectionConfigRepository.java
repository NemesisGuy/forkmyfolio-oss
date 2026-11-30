package com.forkmyfolio.repository;

import com.forkmyfolio.model.PresentationSectionConfig;
import com.forkmyfolio.model.PresentationSectionConfigKey;
import com.forkmyfolio.model.User;
import com.forkmyfolio.model.enums.PresentationFormat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PresentationSectionConfigRepository
        extends JpaRepository<PresentationSectionConfig, PresentationSectionConfigKey> {

    List<PresentationSectionConfig> findByUserIdAndFormatOrderBySortOrderAsc(Long userId, String format);

    List<PresentationSectionConfig> findByUserId(Long userId);

    Optional<PresentationSectionConfig> findByUserIdAndFormatAndSectionKey(
            Long userId, String format, String sectionKey);

    default List<PresentationSectionConfig> findByUserAndFormatOrderBySortOrderAsc(
            User user, PresentationFormat format) {
        return findByUserIdAndFormatOrderBySortOrderAsc(user.getId(), format.name());
    }

    default List<PresentationSectionConfig> findByUser(User user) {
        return findByUserId(user.getId());
    }
}
