package com.forkmyfolio.service;

import com.forkmyfolio.model.PresentationBackup;
import com.forkmyfolio.model.User;
import com.forkmyfolio.model.enums.PresentationFormat;
import com.forkmyfolio.service.pdf.PresentationContext;
import com.forkmyfolio.model.ItemVisibilityUpdateCommand;
import com.forkmyfolio.model.PresentationConfigData;
import com.forkmyfolio.model.SectionUpdateCommand;

import java.util.List;

/** Phase 1 (multi-format profiles): owner-scoped, DTO-free configuration service. */
public interface PresentationConfigService {

    /** Effective configuration (all three formats + every item) for the owner. */
    PresentationConfigData getConfig(User owner);

    /** Changed-only upsert of section inclusion/order. */
    PresentationConfigData updateSections(User owner, List<SectionUpdateCommand> commands);

    /** Changed-only upsert of item visibility. Verifies every item belongs to the owner. */
    PresentationConfigData updateItems(User owner, List<ItemVisibilityUpdateCommand> commands);

    /** Resolves the owner's persisted config for ONE format into an immutable context. */
    PresentationContext resolve(User owner, PresentationFormat format);

    /**
     * Draft preview: overlays a submitted config on the user's saved config for
     * ONE format. Unknown/missing fields fall back to saved values; item UUIDs
     * are ownership-checked and foreign ones are ignored (IDOR-safe). Never
     * used for PUBLIC exports.
     */
    PresentationContext resolveDraft(User owner, PresentationFormat format, PresentationConfigData draft);

    /** Presentation rows for backup (always non-null, possibly empty). */
    PresentationBackup exportPresentationData(User owner);

    /** Upsert presentation rows from a backup; a missing block is a no-op. */
    void restorePresentation(User owner, PresentationBackup block);
}
