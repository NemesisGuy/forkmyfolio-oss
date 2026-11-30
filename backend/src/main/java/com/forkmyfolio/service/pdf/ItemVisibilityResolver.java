package com.forkmyfolio.service.pdf;

import com.forkmyfolio.model.enums.ItemVisibility;
import com.forkmyfolio.model.enums.PresentationFormat;

import java.util.UUID;

/**
 * Phase 1 (multi-format profiles): the SINGLE resolution rule for tri-state
 * item visibility (D1/D2/D3).
 *
 * <ul>
 *   <li>WEBSITE — the master {@code visible} flag is a hard, fail-closed gate
 *       (AND): a hidden item can never be forced public by an INCLUDE override;
 *       an EXCLUDE override refines it further. INHERIT means "use visible".</li>
 *   <li>BRIEF / FULL — INHERIT and INCLUDE both include; only EXCLUDE removes
 *       an item. This matches today's OWNER exports, which include hidden
 *       items, so seeded INHERIT rows are byte-identical.</li>
 * </ul>
 */
public final class ItemVisibilityResolver {

    private ItemVisibilityResolver() {
    }

    public static boolean include(ItemVisibility configured, boolean masterVisible, PresentationFormat format) {
        ItemVisibility resolved = configured == null ? ItemVisibility.INHERIT : configured;
        if (format == PresentationFormat.WEBSITE) {
            return masterVisible && resolved != ItemVisibility.EXCLUDE;
        }
        return resolved != ItemVisibility.EXCLUDE;
    }

    public static boolean include(PresentationContext context, String itemType, UUID itemUuid,
            boolean masterVisible) {
        if (context == null) {
            return masterVisible;
        }
        return include(context.visibility(itemType, itemUuid), masterVisible, context.format());
    }
}
