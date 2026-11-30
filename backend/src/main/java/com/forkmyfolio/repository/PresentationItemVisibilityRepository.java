package com.forkmyfolio.repository;

import com.forkmyfolio.model.PresentationItemVisibility;
import com.forkmyfolio.model.PresentationItemVisibilityKey;
import com.forkmyfolio.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PresentationItemVisibilityRepository
        extends JpaRepository<PresentationItemVisibility, PresentationItemVisibilityKey> {

    List<PresentationItemVisibility> findByUserId(Long userId);

    Optional<PresentationItemVisibility> findByUserIdAndItemTypeAndItemUuid(
            Long userId, String itemType, String itemUuid);

    default List<PresentationItemVisibility> findByUser(User user) {
        return findByUserId(user.getId());
    }

    default Optional<PresentationItemVisibility> findByUserAndItemTypeAndItemUuid(
            User user, String itemType, String itemUuid) {
        return findByUserIdAndItemTypeAndItemUuid(user.getId(), itemType, itemUuid);
    }
}
