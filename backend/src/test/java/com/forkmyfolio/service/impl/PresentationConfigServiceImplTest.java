package com.forkmyfolio.service.impl;

import com.forkmyfolio.exception.BadRequestException;
import com.forkmyfolio.model.Experience;
import com.forkmyfolio.model.PresentationItemVisibility;
import com.forkmyfolio.model.PresentationSectionConfig;
import com.forkmyfolio.model.User;
import com.forkmyfolio.model.enums.ItemVisibility;
import com.forkmyfolio.model.enums.PresentationFormat;
import com.forkmyfolio.repository.ExperienceRepository;
import com.forkmyfolio.repository.PresentationItemVisibilityRepository;
import com.forkmyfolio.repository.PresentationSectionConfigRepository;
import com.forkmyfolio.repository.ProjectRepository;
import com.forkmyfolio.repository.QualificationRepository;
import com.forkmyfolio.repository.SettingRepository;
import com.forkmyfolio.repository.TestimonialRepository;
import com.forkmyfolio.repository.UserSettingRepository;
import com.forkmyfolio.repository.UserSkillRepository;
import com.forkmyfolio.service.pdf.PresentationContext;
import com.forkmyfolio.model.ItemVisibilityUpdateCommand;
import com.forkmyfolio.model.PresentationConfigData;
import com.forkmyfolio.model.SectionUpdateCommand;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PresentationConfigServiceImplTest {

    @Mock private PresentationSectionConfigRepository sectionRepository;
    @Mock private PresentationItemVisibilityRepository itemRepository;
    @Mock private UserSettingRepository userSettingRepository;
    @Mock private SettingRepository settingRepository;
    @Mock private ExperienceRepository experienceRepository;
    @Mock private ProjectRepository projectRepository;
    @Mock private UserSkillRepository userSkillRepository;
    @Mock private QualificationRepository qualificationRepository;
    @Mock private TestimonialRepository testimonialRepository;
    @InjectMocks private PresentationConfigServiceImpl service;

    private User owner;

    @BeforeEach
    void setUp() {
        owner = new User();
        owner.setId(1L);
        owner.setEmail("owner@example.com");
        owner.setSlug("owner");
    }

    @Test
    void invalidSectionTypeUuidAndVisibilityAreRejected() {
        assertThatThrownBy(() -> service.updateSections(owner,
                List.of(new SectionUpdateCommand(PresentationFormat.FULL, "not-a-section", true, 1))))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.updateItems(owner,
                List.of(new ItemVisibilityUpdateCommand("NOPE", UUID.randomUUID().toString(),
                        ItemVisibility.INCLUDE, ItemVisibility.INCLUDE, ItemVisibility.INCLUDE))))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.updateItems(owner,
                List.of(new ItemVisibilityUpdateCommand("EXPERIENCE", "not-a-uuid",
                        ItemVisibility.INCLUDE, ItemVisibility.INCLUDE, ItemVisibility.INCLUDE))))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.updateItems(owner,
                List.of(new ItemVisibilityUpdateCommand("EXPERIENCE", UUID.randomUUID().toString(),
                        null, ItemVisibility.INCLUDE, ItemVisibility.INCLUDE))))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void crossUserItemIsRejectedByIdorGuard() {
        UUID foreignUuid = UUID.randomUUID();
        User attacker = new User();
        attacker.setId(2L);
        Experience foreign = new Experience();
        foreign.setUuid(foreignUuid);
        foreign.setUser(attacker);
        when(experienceRepository.findByUuid(foreignUuid)).thenReturn(Optional.of(foreign));

        assertThatThrownBy(() -> service.updateItems(owner, List.of(
                new ItemVisibilityUpdateCommand("EXPERIENCE", foreignUuid.toString(),
                        ItemVisibility.EXCLUDE, ItemVisibility.EXCLUDE, ItemVisibility.EXCLUDE))))
                .isInstanceOf(BadRequestException.class);
        verify(itemRepository, never()).save(any());
    }

    @Test
    void unchangedSectionIsNotWritten() {
        PresentationSectionConfig existing = new PresentationSectionConfig();
        existing.setUserId(owner.getId());
        existing.setFormat("FULL");
        existing.setSectionKey("summary");
        existing.setInclusion("INCLUDE");
        existing.setSortOrder(1);
        when(sectionRepository.findByUserIdAndFormatAndSectionKey(1L, "FULL", "summary"))
                .thenReturn(Optional.of(existing));

        service.updateSections(owner,
                List.of(new SectionUpdateCommand(PresentationFormat.FULL, "summary", true, 1)));

        verify(sectionRepository, never()).save(any());
    }

    @Test
    void changedSectionIsUpserted() {
        PresentationSectionConfig existing = new PresentationSectionConfig();
        existing.setUserId(owner.getId());
        existing.setFormat("FULL");
        existing.setSectionKey("summary");
        existing.setInclusion("INCLUDE");
        existing.setSortOrder(1);
        when(sectionRepository.findByUserIdAndFormatAndSectionKey(1L, "FULL", "summary"))
                .thenReturn(Optional.of(existing));

        service.updateSections(owner,
                List.of(new SectionUpdateCommand(PresentationFormat.FULL, "summary", false, 3)));

        assertThat(existing.getInclusion()).isEqualTo("EXCLUDE");
        assertThat(existing.getSortOrder()).isEqualTo(3);
        verify(sectionRepository).save(existing);
    }

    @Test
    void resolveUsesOnlyTheRequestedFormat() {
        PresentationSectionConfig fullRow = new PresentationSectionConfig();
        fullRow.setUserId(1L);
        fullRow.setFormat("FULL");
        fullRow.setSectionKey("projects");
        fullRow.setInclusion("INCLUDE");
        fullRow.setSortOrder(0);
        when(sectionRepository.findByUserIdAndFormatOrderBySortOrderAsc(1L, "FULL"))
                .thenReturn(List.of(fullRow));

        UUID uuid = UUID.randomUUID();
        PresentationItemVisibility row = new PresentationItemVisibility();
        row.setUserId(1L);
        row.setItemType("EXPERIENCE");
        row.setItemUuid(uuid.toString());
        row.setWebsiteVisibility("EXCLUDE");
        row.setBriefVisibility("INCLUDE");
        row.setFullVisibility("EXCLUDE");
        when(itemRepository.findByUserId(1L)).thenReturn(List.of(row));

        PresentationContext full = service.resolve(owner, PresentationFormat.FULL);
        PresentationContext brief = service.resolve(owner, PresentationFormat.BRIEF);

        assertThat(full.sectionOrder().get(0)).isEqualTo("projects");
        assertThat(full.visibility("EXPERIENCE", uuid)).isEqualTo(ItemVisibility.EXCLUDE);
        assertThat(brief.sectionOrder()).containsExactlyElementsOf(PresentationContext.CANONICAL_SECTION_ORDER);
        assertThat(brief.visibility("EXPERIENCE", uuid)).isEqualTo(ItemVisibility.INCLUDE);
    }

    @Test
    void resolveDraftOverlaysDraftAndIgnoresForeignItems() {
        UUID ownedUuid = UUID.randomUUID();
        UUID foreignUuid = UUID.randomUUID();
        Experience owned = new Experience();
        owned.setUuid(ownedUuid);
        owned.setUser(owner);
        when(experienceRepository.findByUuid(ownedUuid)).thenReturn(Optional.of(owned));
        when(experienceRepository.findByUuid(foreignUuid)).thenReturn(Optional.empty());

        PresentationConfigData.FormatConfigData draftFormat = new PresentationConfigData.FormatConfigData(
                List.of(new PresentationConfigData.SectionData(
                        PresentationFormat.FULL, "testimonials", false, -1)),
                null, null);
        Map<String, PresentationConfigData.FormatConfigData> formats = new java.util.HashMap<>();
        formats.put("FULL", draftFormat);
        PresentationConfigData draft = new PresentationConfigData(formats, List.of(
                new PresentationConfigData.ItemVisibilityData("EXPERIENCE", ownedUuid.toString(), "Dev", "Acme",
                        ItemVisibility.INCLUDE, ItemVisibility.EXCLUDE, ItemVisibility.INCLUDE),
                new PresentationConfigData.ItemVisibilityData("EXPERIENCE", foreignUuid.toString(), "Foreign", null,
                        ItemVisibility.EXCLUDE, ItemVisibility.EXCLUDE, ItemVisibility.EXCLUDE)));

        PresentationContext resolved = service.resolveDraft(owner, PresentationFormat.FULL, draft);

        assertThat(resolved.isSectionIncluded("testimonials")).isFalse();
        assertThat(resolved.visibility("EXPERIENCE", ownedUuid)).isEqualTo(ItemVisibility.INCLUDE);
        assertThat(resolved.visibility("EXPERIENCE", foreignUuid)).isEqualTo(ItemVisibility.INHERIT);
    }
}
