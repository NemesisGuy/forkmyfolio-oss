package com.forkmyfolio.dto.update;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Changed-only update of one section in one format. */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "UpdateSectionConfigRequest", description = "Update one section's inclusion/order in one format.")
public class UpdateSectionConfigRequest {

    private String format;
    private String sectionKey;
    private Boolean included;
    private Integer sortOrder;
}
