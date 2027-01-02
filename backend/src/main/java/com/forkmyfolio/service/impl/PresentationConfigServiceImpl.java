package com.forkmyfolio.service.impl;

import com.forkmyfolio.exception.BadRequestException;
import com.forkmyfolio.model.Experience;
import com.forkmyfolio.model.PresentationBackup;
import com.forkmyfolio.model.PresentationItemVisibility;
import com.forkmyfolio.model.PresentationSectionConfig;
import com.forkmyfolio.model.Project;
import com.forkmyfolio.model.Qualification;
import com.forkmyfolio.model.Setting;
import com.forkmyfolio.model.Testimonial;
import com.forkmyfolio.model.User;
import com.forkmyfolio.model.UserSetting;
import com.forkmyfolio.model.UserSkill;
import com.forkmyfolio.model.enums.ExportMode;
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
import com.forkmyfolio.service.PresentationConfigService;
import com.forkmyfolio.service.pdf.PresentationContext;
import com.forkmyfolio.model.ItemVisibilityUpdateCommand;
import com.forkmyfolio.model.PresentationConfigData;
import com.forkmyfolio.model.SectionUpdateCommand;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Phase 1 (multi-format profiles): loads, validates and saves the owner's
 * configuration. All endpoints are scoped to the authenticated owner
 * (resolved by the controller); every item UUID is verified against the
 * owner's own repositories before an IDOR-sensitive write is accepted.
 *
 * <p>
 * DTO-free (NAG-01 Rule 2): the controller maps HTTP DTOs to the commands and
 * domain views in the {@code model} package at the boundary.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PresentationConfigServiceImpl implements PresentationConfigService {

    private static final Set<String> ITEM_TYPES = Set.of(
            "EXPERIENCE", "PROJECT", "USERSKILL", "QUALIFICATION", "TESTIMONIAL");

    private final PresentationSectionConfigRepository sectionRepository;
    private final PresentationItemVisibilityRepository itemRepository;
    private final UserSettingRepository userSettingRepository;
    private final SettingRepository settingRepository;
    private final ExperienceRepository experienceRepository;
    private final ProjectRepository projectRepository;
    private final UserSkillRepository userSkillRepository;
    private final QualificationRepository qualificationRepository;
    private final TestimonialRepository testimonialRepository;

    @Override
    @Transactional(readOnly = true)
    public PresentationConfigData getConfig(User owner) {
        Map<String, PresentationConfigData.FormatConfigData> formats = new LinkedHashMap<>();
        for (PresentationFormat format : PresentationFormat.values()) {
            PresentationContext context = resolve(owner, format);
            List<PresentationConfigData.SectionData> sections = new ArrayList<>();
            List<PresentationSectionConfig> rows = sectionRepository
                    .findByUserIdAndFormatOrderBySortOrderAsc(owner.getId(), format.name());
            Map<String, PresentationSectionConfig> byKey = new HashMap<>();
            for (PresentationSectionConfig row : rows) {
                if (row != null && row.getSectionKey() != null) {
                    byKey.put(normalizeSection(row.getSectionKey()), row);
                }
            }
            for (int i = 0; i < PresentationContext.CANONICAL_SECTION_ORDER.size(); i++) {
                String key = PresentationContext.CANONICAL_SECTION_ORDER.get(i);
                PresentationSectionConfig row = byKey.get(key);
                sections.add(new PresentationConfigData.SectionData(format, key,
                        row == null || !"EXCLUDE".equalsIgnoreCase(row.getInclusion()),
                        row == null ? i + 1 : row.getSortOrder()));
            }
            sections.sort(Comparator.comparingInt(PresentationConfigData.SectionData::sortOrder));
            formats.put(format.name(), new PresentationConfigData.FormatConfigData(
                    sections, context.mode(), context.pdfTemplateOverride()));
        }
        return new PresentationConfigData(formats, itemData(owner));
    }

    @Override
    @Transactional(readOnly = true)
    public PresentationContext resolve(User owner, PresentationFormat format) {
        PresentationFormat target = format == null ? PresentationFormat.FULL : format;
        Map<String, Boolean> included = new LinkedHashMap<>();
        List<PresentationSectionConfig> rows = sectionRepository
                .findByUserIdAndFormatOrderBySortOrderAsc(owner.getId(), target.name());
        List<String> order = new ArrayList<>();
        for (PresentationSectionConfig row : rows) {
            if (row == null || row.getSectionKey() == null) {
                continue;
            }
            String key = normalizeSection(row.getSectionKey());
            if (!PresentationContext.CANONICAL_SECTION_ORDER.contains(key)) {
                continue;
            }
            if (!order.contains(key)) {
                order.add(key);
            }
            included.put(key, !"EXCLUDE".equalsIgnoreCase(row.getInclusion()));
        }
        // Malformed/partial config fails open: missing sections keep canonical
        // order at the end instead of disappearing from the document.
        for (String key : PresentationContext.CANONICAL_SECTION_ORDER) {
            if (!order.contains(key)) {
                order.add(key);
            }
        }

        // Resolve the tri-state flag for THIS format only — the context never
        // carries flags from a different format (format independence).
        Map<String, ItemVisibility> perFormat = new LinkedHashMap<>();
        for (PresentationItemVisibility row : itemRepository.findByUserId(owner.getId())) {
            if (row == null || row.getItemType() == null || row.getItemUuid() == null) {
                continue;
            }
            UUID uuid = parseUuidOrNull(row.getItemUuid());
            if (uuid == null) {
                continue;
            }
            String raw = switch (target) {
                case WEBSITE -> row.getWebsiteVisibility();
                case BRIEF -> row.getBriefVisibility();
                case FULL -> row.getFullVisibility();
            };
            perFormat.put(PresentationContext.itemKey(row.getItemType().toUpperCase(Locale.ROOT), uuid),
                    ItemVisibility.parse(raw));
        }

        Map<String, String> overrides = userOverrides(owner);
        // §27r: Brief FORMAT selects featured projects; it must NOT also
        // trim their detail. Detail level stays FULL unless the owner
        // explicitly configured presentation.brief.mode=BRIEF.
        ExportMode fallback = ExportMode.FULL;
        String settingPrefix = "presentation." + target.name().toLowerCase(Locale.ROOT);
        String modeRaw = valueOrDefault(overrides.get(settingPrefix + ".mode"),
                () -> settingRepository.findByName(settingPrefix + ".mode")
                        .map(Setting::getValue).orElse(null));
        ExportMode mode = parseMode(modeRaw, fallback);
        String template = valueOrDefault(overrides.get(settingPrefix + ".pdf.template"),
                () -> settingRepository.findByName(settingPrefix + ".pdf.template")
                        .map(Setting::getValue).orElse(null));

        return new PresentationContext(target, mode, included, order, perFormat, template);
    }

    @Override
    @Transactional(readOnly = true)
    public PresentationContext resolveDraft(User owner, PresentationFormat format, PresentationConfigData draft) {
        PresentationContext saved = resolve(owner, format);
        if (draft == null) {
            return saved;
        }
        PresentationFormat target = format == null ? PresentationFormat.FULL : format;

        PresentationConfigData.FormatConfigData formatDraft = draft.formats() == null
                ? null
                : draft.formats().get(target.name());
        if (formatDraft == null && draft.formats() != null) {
            formatDraft = draft.formats().get(target.name().toLowerCase(Locale.ROOT));
        }

        Map<String, Boolean> included = new LinkedHashMap<>(saved.sectionIncluded());
        List<String> order = new ArrayList<>(saved.sectionOrder());
        ExportMode mode = saved.mode();
        String pdfTemplateOverride = saved.pdfTemplateOverride();

        if (formatDraft != null) {
            if (formatDraft.sections() != null) {
                for (PresentationConfigData.SectionData section : formatDraft.sections()) {
                    if (section == null || section.sectionKey() == null || section.sectionKey().isBlank()) {
                        continue; // missing field: fall back to saved value
                    }
                    String key = requireSection(section.sectionKey());
                    included.put(key, section.included());
                    if (section.sortOrder() >= 0) {
                        order.remove(key);
                        int index = Math.min(section.sortOrder(), order.size());
                        order.add(index, key);
                    }
                }
            }
            if (formatDraft.mode() != null) {
                mode = formatDraft.mode();
            }
            if (formatDraft.pdfTemplate() != null) {
                pdfTemplateOverride = formatDraft.pdfTemplate();
            }
        }

        Map<String, ItemVisibility> itemVisibility = new LinkedHashMap<>(saved.itemVisibility());
        if (draft.items() != null) {
            for (PresentationConfigData.ItemVisibilityData item : draft.items()) {
                if (item == null || item.itemType() == null || item.itemUuid() == null) {
                    continue;
                }
                String itemType = requireItemType(item.itemType());
                UUID uuid = requireUuid(item.itemUuid());
                // IDOR: never apply a flag for an item the current user does
                // not own. Ignore it silently rather than disclosing existence.
                if (!isOwnedItem(owner, itemType, uuid)) {
                    log.warn("Ignoring draft visibility for foreign {} item in preview for {}",
                            itemType, owner.getEmail());
                    continue;
                }
                ItemVisibility value = switch (target) {
                    case WEBSITE -> item.website();
                    case BRIEF -> item.brief();
                    case FULL -> item.full();
                };
                if (value == null) {
                    continue; // missing field: fall back to saved value
                }
                itemVisibility.put(PresentationContext.itemKey(itemType, uuid), value);
            }
        }

        return new PresentationContext(target, mode, included, order, itemVisibility, pdfTemplateOverride);
    }

    @Override
    @Transactional
    @CacheEvict(value = "publicPortfolios", key = "#owner.slug")
    public PresentationConfigData updateSections(User owner, List<SectionUpdateCommand> commands) {
        if (commands == null) {
            return getConfig(owner);
        }
        // Last write wins for duplicate keys within one bulk request.
        Map<String, SectionUpdateCommand> deduped = new LinkedHashMap<>();
        for (SectionUpdateCommand command : commands) {
            if (command == null || command.format() == null) {
                throw new BadRequestException("Invalid section configuration.");
            }
            String sectionKey = requireSection(command.sectionKey());
            if (command.sortOrder() < 0) {
                throw new BadRequestException("Invalid section configuration.");
            }
            deduped.put(command.format().name() + ":" + sectionKey, command);
        }
        for (SectionUpdateCommand command : deduped.values()) {
            String sectionKey = normalizeSection(command.sectionKey());
            PresentationSectionConfig entity = sectionRepository.findByUserIdAndFormatAndSectionKey(
                    owner.getId(), command.format().name(), sectionKey).orElse(null);
            if (entity == null) {
                entity = new PresentationSectionConfig();
                entity.setUserId(owner.getId());
                entity.setFormat(command.format().name());
                entity.setSectionKey(sectionKey);
            }
            String inclusion = command.included() ? "INCLUDE" : "EXCLUDE";
            if (inclusion.equals(entity.getInclusion()) && entity.getSortOrder() == command.sortOrder()) {
                continue; // changed-only: no write, no evict-worthy mutation
            }
            entity.setInclusion(inclusion);
            entity.setSortOrder(command.sortOrder());
            sectionRepository.save(entity);
        }
        return getConfig(owner);
    }

    @Override
    @Transactional
    @CacheEvict(value = "publicPortfolios", key = "#owner.slug")
    public PresentationConfigData updateItems(User owner, List<ItemVisibilityUpdateCommand> commands) {
        if (commands == null) {
            return getConfig(owner);
        }
        Map<String, ItemVisibilityUpdateCommand> deduped = new LinkedHashMap<>();
        for (ItemVisibilityUpdateCommand command : commands) {
            if (command == null) {
                continue;
            }
            String itemType = requireItemType(command.itemType());
            UUID uuid = requireUuid(command.itemUuid());
            verifyOwnership(owner, itemType, uuid);
            if (command.website() == null || command.brief() == null || command.full() == null) {
                throw new BadRequestException("Invalid visibility value.");
            }
            deduped.put(PresentationContext.itemKey(itemType, uuid), command);
        }
        for (ItemVisibilityUpdateCommand command : deduped.values()) {
            String itemType = command.itemType().trim().toUpperCase(Locale.ROOT);
            UUID uuid = UUID.fromString(command.itemUuid().trim());
            PresentationItemVisibility entity = itemRepository
                    .findByUserIdAndItemTypeAndItemUuid(owner.getId(), itemType, uuid.toString())
                    .orElse(null);
            if (entity == null) {
                entity = new PresentationItemVisibility();
                entity.setUserId(owner.getId());
                entity.setItemType(itemType);
                entity.setItemUuid(uuid.toString());
            }
            String website = command.website().name();
            String brief = command.brief().name();
            String full = command.full().name();
            if (website.equals(entity.getWebsiteVisibility()) && brief.equals(entity.getBriefVisibility())
                    && full.equals(entity.getFullVisibility())) {
                continue; // changed-only
            }
            entity.setWebsiteVisibility(website);
            entity.setBriefVisibility(brief);
            entity.setFullVisibility(full);
            itemRepository.save(entity);
        }
        return getConfig(owner);
    }

    @Override
    @Transactional(readOnly = true)
    public PresentationBackup exportPresentationData(User owner) {
        List<PresentationSectionConfig> sections = new ArrayList<>();
        for (PresentationSectionConfig row : sectionRepository.findByUserId(owner.getId())) {
            PresentationSectionConfig copy = new PresentationSectionConfig();
            copy.setUserId(row.getUserId());
            copy.setFormat(row.getFormat());
            copy.setSectionKey(row.getSectionKey());
            copy.setInclusion(row.getInclusion());
            copy.setSortOrder(row.getSortOrder());
            sections.add(copy);
        }
        List<PresentationItemVisibility> items = new ArrayList<>();
        for (PresentationItemVisibility row : itemRepository.findByUserId(owner.getId())) {
            PresentationItemVisibility copy = new PresentationItemVisibility();
            copy.setUserId(row.getUserId());
            copy.setItemType(row.getItemType());
            copy.setItemUuid(row.getItemUuid());
            copy.setWebsiteVisibility(row.getWebsiteVisibility());
            copy.setBriefVisibility(row.getBriefVisibility());
            copy.setFullVisibility(row.getFullVisibility());
            items.add(copy);
        }
        return new PresentationBackup(sections, items);
    }

    @Override
    @Transactional
    @CacheEvict(value = "publicPortfolios", key = "#owner.slug")
    public void restorePresentation(User owner, PresentationBackup block) {
        // D8: legacy backups carry no presentation block — leave current data
        // untouched rather than wiping configuration they never captured.
        if (block == null) {
            log.info("Backup has no presentation block; keeping existing presentation config for {}",
                    owner.getEmail());
            return;
        }
        int sectionCount = 0;
        if (block.getSections() != null) {
            for (PresentationSectionConfig incoming : block.getSections()) {
                if (incoming == null || incoming.getSectionKey() == null || incoming.getFormat() == null) {
                    continue;
                }
                PresentationFormat format = PresentationFormat.parse(incoming.getFormat());
                String key = normalizeSection(incoming.getSectionKey());
                String inclusion = "EXCLUDE".equalsIgnoreCase(incoming.getInclusion()) ? "EXCLUDE" : "INCLUDE";
                int order = incoming.getSortOrder();
                PresentationSectionConfig current = sectionRepository.findByUserIdAndFormatAndSectionKey(
                        owner.getId(), format.name(), key).orElse(null);
                if (current == null) {
                    current = new PresentationSectionConfig();
                    current.setUserId(owner.getId());
                    current.setFormat(format.name());
                    current.setSectionKey(key);
                }
                current.setInclusion(inclusion);
                current.setSortOrder(order);
                sectionRepository.save(current);
                sectionCount++;
            }
        }
        int itemCount = 0;
        if (block.getItems() != null) {
            for (PresentationItemVisibility incoming : block.getItems()) {
                if (incoming == null || incoming.getItemType() == null || incoming.getItemUuid() == null) {
                    continue;
                }
                String itemType = incoming.getItemType().trim().toUpperCase(Locale.ROOT);
                UUID uuid = parseUuidOrNull(incoming.getItemUuid());
                // Orphan UUIDs (items deleted since the backup) are ignored.
                if (!ITEM_TYPES.contains(itemType) || uuid == null || !isOwnedItem(owner, itemType, uuid)) {
                    log.warn("Skipping orphan presentation item {} from backup for {}", itemType, owner.getEmail());
                    continue;
                }
                PresentationItemVisibility current = itemRepository
                        .findByUserIdAndItemTypeAndItemUuid(owner.getId(), itemType, uuid.toString())
                        .orElse(null);
                if (current == null) {
                    current = new PresentationItemVisibility();
                    current.setUserId(owner.getId());
                    current.setItemType(itemType);
                    current.setItemUuid(uuid.toString());
                }
                current.setWebsiteVisibility(nameOf(ItemVisibility.parse(incoming.getWebsiteVisibility())));
                current.setBriefVisibility(nameOf(ItemVisibility.parse(incoming.getBriefVisibility())));
                current.setFullVisibility(nameOf(ItemVisibility.parse(incoming.getFullVisibility())));
                itemRepository.save(current);
                itemCount++;
            }
        }
        log.info("Restored {} presentation section(s), {} item(s) for {}",
                sectionCount, itemCount, owner.getEmail());
    }

    // ------------------------------------------------------------------
    // Validation / helpers
    // ------------------------------------------------------------------

    /**
     * K1: UNION of every item the owner currently owns, overlaid with any
     * persisted tri-state row. An item with no persisted row defaults to
     * INHERIT/INHERIT/INHERIT; a persisted row whose entity no longer exists
     * (orphan) is excluded. Labels/descriptions are derived from the owning
     * entity so the matrix is identifiable without a UUID lookup.
     */
    private List<PresentationConfigData.ItemVisibilityData> itemData(User owner) {
        // Persisted rows indexed by type-qualified key.
        Map<String, PresentationItemVisibility> persisted = new HashMap<>();
        for (PresentationItemVisibility row : itemRepository.findByUserId(owner.getId())) {
            if (row == null || row.getItemType() == null || row.getItemUuid() == null) {
                continue;
            }
            UUID uuid = parseUuidOrNull(row.getItemUuid());
            if (uuid == null) {
                continue;
            }
            String type = row.getItemType().trim().toUpperCase(Locale.ROOT);
            if (!ITEM_TYPES.contains(type)) {
                continue;
            }
            persisted.put(type + "|" + uuid, row);
        }

        List<PresentationConfigData.ItemVisibilityData> result = new ArrayList<>();

        for (Experience experience : safeList(experienceRepository.findByUser(owner))) {
            if (experience == null || experience.getUuid() == null) {
                continue;
            }
            PresentationItemVisibility row = persisted.get("EXPERIENCE|" + experience.getUuid());
            result.add(new PresentationConfigData.ItemVisibilityData(
                    "EXPERIENCE", experience.getUuid().toString(),
                    trimToNull(experience.getJobTitle()),
                    experienceDescription(experience),
                    websiteOf(row), briefOf(row), fullOf(row)));
        }

        for (Project project : safeList(projectRepository.findByUser(owner))) {
            if (project == null || project.getUuid() == null) {
                continue;
            }
            PresentationItemVisibility row = persisted.get("PROJECT|" + project.getUuid());
            result.add(new PresentationConfigData.ItemVisibilityData(
                    "PROJECT", project.getUuid().toString(),
                    trimToNull(project.getTitle()),
                    snippet(project.getDescription()),
                    websiteOf(row), briefOf(row), fullOf(row)));
        }

        for (UserSkill userSkill : safeList(userSkillRepository.findByUserWithSkill(owner))) {
            if (userSkill == null || userSkill.getUuid() == null) {
                continue;
            }
            PresentationItemVisibility row = persisted.get("USERSKILL|" + userSkill.getUuid());
            result.add(new PresentationConfigData.ItemVisibilityData(
                    "USERSKILL", userSkill.getUuid().toString(),
                    userSkill.getSkill() == null ? null : trimToNull(userSkill.getSkill().getName()),
                    userSkillDescription(userSkill),
                    websiteOf(row), briefOf(row), fullOf(row)));
        }

        for (Qualification qualification : safeList(qualificationRepository.findByUser(owner))) {
            if (qualification == null || qualification.getUuid() == null) {
                continue;
            }
            PresentationItemVisibility row = persisted.get("QUALIFICATION|" + qualification.getUuid());
            result.add(new PresentationConfigData.ItemVisibilityData(
                    "QUALIFICATION", qualification.getUuid().toString(),
                    trimToNull(qualification.getQualificationName()),
                    qualificationDescription(qualification),
                    websiteOf(row), briefOf(row), fullOf(row)));
        }

        for (Testimonial testimonial : safeList(testimonialRepository.findByUser(owner))) {
            if (testimonial == null || testimonial.getUuid() == null) {
                continue;
            }
            PresentationItemVisibility row = persisted.get("TESTIMONIAL|" + testimonial.getUuid());
            result.add(new PresentationConfigData.ItemVisibilityData(
                    "TESTIMONIAL", testimonial.getUuid().toString(),
                    trimToNull(testimonial.getAuthorName()),
                    snippet(testimonial.getQuote()),
                    websiteOf(row), briefOf(row), fullOf(row)));
        }

        return result;
    }

    private static <T> List<T> safeList(List<T> items) {
        return items == null ? List.of() : items;
    }

    /** Missing persisted row = INHERIT in every format. */
    private static ItemVisibility websiteOf(PresentationItemVisibility row) {
        return row == null ? ItemVisibility.INHERIT : ItemVisibility.parse(row.getWebsiteVisibility());
    }

    private static ItemVisibility briefOf(PresentationItemVisibility row) {
        return row == null ? ItemVisibility.INHERIT : ItemVisibility.parse(row.getBriefVisibility());
    }

    private static ItemVisibility fullOf(PresentationItemVisibility row) {
        return row == null ? ItemVisibility.INHERIT : ItemVisibility.parse(row.getFullVisibility());
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** Trimmed one-line snippet capped at ~120 characters. */
    private static String snippet(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.replaceAll("\\s+", " ").trim();
        if (normalized.isEmpty()) {
            return null;
        }
        return normalized.length() > 120 ? normalized.substring(0, 120).trim() : normalized;
    }

    private static String joinParts(String... parts) {
        List<String> kept = new ArrayList<>();
        for (String part : parts) {
            String trimmed = trimToNull(part);
            if (trimmed != null) {
                kept.add(trimmed);
            }
        }
        return kept.isEmpty() ? null : String.join(" · ", kept);
    }

    private static String experienceDescription(Experience experience) {
        String years = null;
        if (experience.getStartDate() != null) {
            String startYear = String.valueOf(experience.getStartDate().getYear());
            String endYear = experience.getEndDate() == null ? "Present"
                    : String.valueOf(experience.getEndDate().getYear());
            years = startYear + "-" + endYear;
        }
        return joinParts(experience.getCompanyName(), years);
    }

    private static String userSkillDescription(UserSkill userSkill) {
        String category = userSkill.getSkill() == null ? null : userSkill.getSkill().getCategory();
        String level = userSkill.getLevel() == null ? null : userSkill.getLevel().name();
        return joinParts(category, level);
    }

    private static String qualificationDescription(Qualification qualification) {
        String year = qualification.getCompletionYear() == null ? null
                : String.valueOf(qualification.getCompletionYear());
        return joinParts(qualification.getInstitutionName(), year);
    }

    private String nameOf(ItemVisibility value) {
        return (value == null ? ItemVisibility.INHERIT : value).name();
    }

    private String requireSection(String raw) {
        if (raw == null || !PresentationContext.CANONICAL_SECTION_ORDER.contains(normalizeSection(raw))) {
            throw new BadRequestException("Invalid section key.");
        }
        return normalizeSection(raw);
    }

    private String normalizeSection(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
    }

    private String requireItemType(String raw) {
        if (raw == null || !ITEM_TYPES.contains(raw.trim().toUpperCase(Locale.ROOT))) {
            throw new BadRequestException("Invalid item type.");
        }
        return raw.trim().toUpperCase(Locale.ROOT);
    }

    private UUID requireUuid(String raw) {
        if (raw == null) {
            throw new BadRequestException("Invalid item identifier.");
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException invalid) {
            throw new BadRequestException("Invalid item identifier.");
        }
    }

    private UUID parseUuidOrNull(String raw) {
        try {
            return UUID.fromString(raw == null ? "" : raw.trim());
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    private ExportMode parseMode(String raw, ExportMode fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return ExportMode.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException malformed) {
            return fallback;
        }
    }

    private String valueOrDefault(String userValue, java.util.function.Supplier<String> globalSupplier) {
        return userValue == null || userValue.isBlank() ? globalSupplier.get() : userValue;
    }

    private Map<String, String> userOverrides(User owner) {
        Map<String, String> values = new HashMap<>();
        for (UserSetting setting : userSettingRepository.findByUser(owner)) {
            if (setting != null && setting.getName() != null && setting.getValue() != null) {
                values.put(setting.getName(), setting.getValue());
            }
        }
        return values;
    }

    /** IDOR guard: the item must exist AND belong to this authenticated owner. */
    private void verifyOwnership(User owner, String itemType, UUID uuid) {
        if (!isOwnedItem(owner, itemType, uuid)) {
            throw new BadRequestException("Item does not belong to the current user.");
        }
    }

    private boolean isOwnedItem(User owner, String itemType, UUID uuid) {
        Long ownerId = owner.getId();
        return switch (itemType) {
            case "EXPERIENCE" -> experienceRepository.findByUuid(uuid)
                    .filter(item -> item.getUser() != null && ownerId.equals(item.getUser().getId()))
                    .isPresent();
            case "PROJECT" -> projectRepository.findByUuid(uuid)
                    .filter(item -> item.getUser() != null && ownerId.equals(item.getUser().getId()))
                    .isPresent();
            case "USERSKILL" -> userSkillRepository.findByUuid(uuid)
                    .filter(item -> item.getUser() != null && ownerId.equals(item.getUser().getId()))
                    .isPresent();
            case "QUALIFICATION" -> qualificationRepository.findByUuid(uuid)
                    .filter(item -> item.getUser() != null && ownerId.equals(item.getUser().getId()))
                    .isPresent();
            case "TESTIMONIAL" -> testimonialRepository.findByUuid(uuid)
                    .filter(item -> item.getUser() != null && ownerId.equals(item.getUser().getId()))
                    .isPresent();
            default -> false;
        };
    }
}
