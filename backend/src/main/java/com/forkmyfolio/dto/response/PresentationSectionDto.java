package com.forkmyfolio.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** One section's inclusion + order in one presentation format. */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "PresentationSectionDto", description = "Section inclusion and ordering for one format.")
public class PresentationSectionDto {

    private String format;
    private String sectionKey;
    private Boolean included;
    private Integer sortOrder;
}
