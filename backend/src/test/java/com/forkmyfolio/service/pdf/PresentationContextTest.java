package com.forkmyfolio.service.pdf;

import com.forkmyfolio.model.enums.ExportMode;
import com.forkmyfolio.model.enums.ItemVisibility;
import com.forkmyfolio.model.enums.PresentationFormat;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PresentationContextTest {

    @Test
    void defaultsReproduceTodaysExportBehaviour() {
        PresentationContext defaults = PresentationContext.defaults();

        assertThat(defaults.format()).isEqualTo(PresentationFormat.FULL);
        assertThat(defaults.mode()).isEqualTo(ExportMode.FULL);
        assertThat(defaults.sectionOrder()).containsExactlyElementsOf(PresentationContext.CANONICAL_SECTION_ORDER);
        assertThat(PresentationContext.CANONICAL_SECTION_ORDER)
                .allMatch(defaults::isSectionIncluded);
        assertThat(defaults.itemVisibility()).isEmpty();
        assertThat(defaults.pdfTemplateOverride()).isNull();
        assertThat(defaults.isDefault()).isTrue();
    }

    @Test
    void unknownLookupsFailOpen() {
        PresentationContext defaults = PresentationContext.defaults();
        assertThat(defaults.isSectionIncluded("not-a-section")).isTrue();
        assertThat(defaults.visibility("EXPERIENCE", UUID.randomUUID())).isEqualTo(ItemVisibility.INHERIT);
        assertThat(defaults.visibility("EXPERIENCE", null)).isEqualTo(ItemVisibility.INHERIT);
    }

    @Test
    void keyUsesTypeAndUuidSoItemsCannotCollide() {
        UUID uuid = UUID.randomUUID();
        assertThat(PresentationContext.itemKey("EXPERIENCE", uuid))
                .isEqualTo("EXPERIENCE:" + uuid)
                .isNotEqualTo(PresentationContext.itemKey("PROJECT", uuid));
    }

    @Test
    void nonDefaultWhenSectionExcludedOrModeChanged() {
        Map<String, Boolean> included = new LinkedHashMap<>();
        PresentationContext.CANONICAL_SECTION_ORDER.forEach(key -> included.put(key, true));
        included.put("testimonials", false);

        assertThat(new PresentationContext(PresentationFormat.FULL, ExportMode.FULL,
                included, PresentationContext.CANONICAL_SECTION_ORDER, Map.of(), null).isDefault()).isFalse();
        assertThat(new PresentationContext(PresentationFormat.BRIEF, ExportMode.BRIEF,
                included, PresentationContext.CANONICAL_SECTION_ORDER, Map.of(), null).isDefault()).isFalse();
    }

    @Test
    void effectiveOrderDropsUnknownKeysAndAppendsMissingCanonicalSections() {
        PresentationContext context = new PresentationContext(PresentationFormat.FULL, ExportMode.FULL,
                Map.of(), List.of("projects", "bogus", "projects"), Map.of(), null);

        assertThat(context.effectiveSectionOrder()).containsExactly(
                "projects", "summary", "experience", "skills",
                "qualifications", "testimonials", "contact");
    }
}
