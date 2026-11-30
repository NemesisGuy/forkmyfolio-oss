package com.forkmyfolio.model;

import com.forkmyfolio.model.enums.ItemVisibility;

/** DTO-free command for one changed-only item-visibility update. */
public record ItemVisibilityUpdateCommand(
        String itemType,
        String itemUuid,
        ItemVisibility website,
        ItemVisibility brief,
        ItemVisibility full) {
}
