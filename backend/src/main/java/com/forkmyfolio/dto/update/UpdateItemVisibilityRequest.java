package com.forkmyfolio.dto.update;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Changed-only update of one item's tri-state flags. Every {@code itemUuid}
 * is verified to belong to the authenticated owner in the service layer
 * (IDOR guard).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "UpdateItemVisibilityRequest", description = "Update one item's Website/Brief/Full visibility.")
public class UpdateItemVisibilityRequest {

    private String itemType;
    private String itemUuid;
    private String website;
    private String brief;
    private String full;
}
