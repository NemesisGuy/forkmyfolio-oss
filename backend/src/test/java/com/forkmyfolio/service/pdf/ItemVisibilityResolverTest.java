package com.forkmyfolio.service.pdf;

import com.forkmyfolio.model.enums.ItemVisibility;
import com.forkmyfolio.model.enums.PresentationFormat;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ItemVisibilityResolverTest {

    @Test
    void websiteNeverForcesAHiddenItemPublic() {
        for (ItemVisibility configured : ItemVisibility.values()) {
            assertThat(ItemVisibilityResolver.include(configured, false, PresentationFormat.WEBSITE)).isFalse();
        }
    }

    @Test
    void websiteInheritUsesMasterVisibleFlagAndExcludeRefinesIt() {
        assertThat(ItemVisibilityResolver.include(ItemVisibility.INHERIT, true, PresentationFormat.WEBSITE)).isTrue();
        assertThat(ItemVisibilityResolver.include(ItemVisibility.INCLUDE, true, PresentationFormat.WEBSITE)).isTrue();
        assertThat(ItemVisibilityResolver.include(ItemVisibility.EXCLUDE, true, PresentationFormat.WEBSITE)).isFalse();
    }

    @Test
    void briefAndFullIncludeHiddenItemsUnlessExplicitlyExcluded() {
        for (PresentationFormat format : new PresentationFormat[]{PresentationFormat.BRIEF, PresentationFormat.FULL}) {
            assertThat(ItemVisibilityResolver.include(ItemVisibility.INHERIT, false, format)).isTrue();
            assertThat(ItemVisibilityResolver.include(ItemVisibility.INCLUDE, false, format)).isTrue();
            assertThat(ItemVisibilityResolver.include(ItemVisibility.EXCLUDE, true, format)).isFalse();
        }
    }

    @Test
    void contextLookupIsPerItemAndPerFormat() {
        UUID uuid = UUID.randomUUID();
        PresentationContext context = new PresentationContext(PresentationFormat.BRIEF,
                com.forkmyfolio.model.enums.ExportMode.BRIEF, Map.of(),
                PresentationContext.CANONICAL_SECTION_ORDER,
                Map.of(PresentationContext.itemKey("EXPERIENCE", uuid), ItemVisibility.EXCLUDE), null);

        assertThat(ItemVisibilityResolver.include(context, "EXPERIENCE", uuid, true)).isFalse();
        // A different item or type never inherits another item's override.
        assertThat(ItemVisibilityResolver.include(context, "EXPERIENCE", UUID.randomUUID(), false)).isTrue();
        assertThat(ItemVisibilityResolver.include(context, "PROJECT", uuid, true)).isTrue();
    }
}
