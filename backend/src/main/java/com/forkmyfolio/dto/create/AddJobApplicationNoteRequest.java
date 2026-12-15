package com.forkmyfolio.dto.create;

import com.forkmyfolio.model.enums.NoteCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Add-note payload (audit hill climb, §27d). Replaces the historical
 * raw-string body; `category` is optional and defaults to GENERAL.
 */
@Data
@Schema(name = "AddJobApplicationNoteRequest", description = "Payload for adding a note to a job application.")
public class AddJobApplicationNoteRequest {

    @NotBlank(message = "Note content cannot be blank")
    @Size(min = 1, max = 2000, message = "Note content must be between 1 and 2000 characters")
    @Schema(description = "The note content.", example = "Panel round went well; focus next time on system design depth.")
    private String content;

    @Schema(description = "Note category. Null/absent means GENERAL.")
    private NoteCategory category;
}
