package com.forkmyfolio.dto.update;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

/**
 * §27l: request body for the owner's project-carousel autoplay
 * preference. Mirrors {@link UpdateProfileIndexingRequest} — a dedicated,
 * explicit endpoint so the preference cannot be toggled as a side effect
 * of the general profile form.
 */
@NoArgsConstructor
@AllArgsConstructor
public class UpdateProfileCarouselRequest {

    @Schema(description = "Set to true to auto-rotate project hero carousels on public detail pages, false for static first image.", example = "true")
    private boolean carouselAutoRotate;

    @JsonProperty("isCarouselAutoRotate")
    public boolean isCarouselAutoRotate() {
        return carouselAutoRotate;
    }

    @JsonProperty("isCarouselAutoRotate")
    public void setCarouselAutoRotate(boolean carouselAutoRotate) {
        this.carouselAutoRotate = carouselAutoRotate;
    }
}
