package com.forkmyfolio.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** The three per-format tri-state flags of one portfolio item. */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "PresentationItemVisibilityDto", description = "Tri-state visibility of one portfolio item.")
public class PresentationItemVisibilityDto {

    private String itemType;
    private String itemUuid;
    private String label;
    private String description;
    private String website;
    private String brief;
    private String full;
}
