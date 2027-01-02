package com.forkmyfolio.service.impl;

import com.forkmyfolio.model.Setting;
import com.forkmyfolio.repository.SettingRepository;
import com.forkmyfolio.service.SettingService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
// Hidden Lines
public class SettingServiceImpl implements SettingService {

    //logger
    private final Logger log = LoggerFactory.getLogger(SettingServiceImpl.class);

    private final SettingRepository settingRepository;

    @Override
    @Transactional(readOnly = true) // Switched to Spring's Transactional
    public List<Setting> getAllSettings() {
        return settingRepository.findAll();
    }

    @Override
    @Transactional
    @CacheEvict(value = "userSettingDtos", allEntries = true)
    public List<Setting> updateSettings(Map<UUID, String> settingsToUpdate) {
        List<UUID> uuids = settingsToUpdate.keySet().stream().toList();
        List<Setting> settingsToModify = settingRepository.findByUuidIn(uuids);

        if (settingsToModify.size() != uuids.size()) {
            throw new EntityNotFoundException("One or more settings could not be found for the given UUIDs.");
        }

        settingsToModify.forEach(setting ->
                setting.setValue(settingsToUpdate.get(setting.getUuid()))
        );

        return settingRepository.saveAll(settingsToModify);
    }

    /**
     * Gets all settings intended for public consumption.
     * For backward compatibility, this converts settings with "true" or "false" values
     * into a Map<String, Boolean> for the public visibility toggles.
     */
    @Transactional
    public Map<String, Boolean> getPublicSettings() {
        return settingRepository.findAll().stream()
                .filter(s -> "true".equalsIgnoreCase(s.getValue()) || "false".equalsIgnoreCase(s.getValue()))
                .collect(Collectors.toMap(Setting::getName, s -> Boolean.parseBoolean(s.getValue())));
    }

    @Override
    @Transactional
    public void createDefaultSettings() {
        log.info("Checking and initializing default application settings...");
        createSettingIfNotExists("portfolio.theme", "modern", "The visual theme for the public portfolio.");
        // FIX: Normalize setting name from .enabled to .show for consistency.
        createSettingIfNotExists("portfolio.contact.show", "true", "Show or hide the contact form on the public portfolio.");
        createSettingIfNotExists("portfolio.testimonials.show", "true", "Show or hide the testimonials section.");
        createSettingIfNotExists("portfolio.projects.show", "true", "Show or hide the projects section.");
        createSettingIfNotExists("portfolio.experience.show", "true", "Show or hide the experience section.");
        createSettingIfNotExists("portfolio.qualifications.show", "true", "Show or hide the qualifications section.");
        createSettingIfNotExists("portfolio.skills.show", "true", "Show or hide the skills section.");
        // Revert default PDF template to 'modern'.
        createSettingIfNotExists("DEFAULT_PDF_TEMPLATE", "modern", "The default PDF template for the application used when visitors download from the homepage. Admin can change this.");
        // Legacy setting name kept for backward compatibility with user settings.
        createSettingIfNotExists("portfolio.pdf.template", "modern", "The default PDF template for generated resumes. Users can override this in their personal settings.");
        // Phase 8.3: per-user export preferences (mode + section toggles).
        // Seeded as global defaults so GET/PUT /api/v1/me/settings exposes
        // them with safe values; users override them via UserSetting rows.
        createSettingIfNotExists("export.mode", "FULL", "Export mode for your own downloads: FULL (complete portfolio) or BRIEF (concise resume).");
        createSettingIfNotExists("export.mode.public", "FULL", "Version visitors download from your public homepage: FULL (complete portfolio) or BRIEF (short resume with featured projects + see-more link).");
        createSettingIfNotExists("export.section.summary", "true", "Include the Summary / About section in your own exports.");
        createSettingIfNotExists("export.section.experience", "true", "Include the Experience section in your own exports.");
        createSettingIfNotExists("export.section.projects", "true", "Include the Projects section in your own exports.");
        createSettingIfNotExists("export.section.skills", "true", "Include the Skills section in your own exports.");
        createSettingIfNotExists("export.section.qualifications", "true", "Include the Qualifications / Education section in your own exports.");
        createSettingIfNotExists("export.section.testimonials", "true", "Include the Testimonials section in your own exports.");
        createSettingIfNotExists("export.section.contact", "true", "Include the contact details block in your own exports.");
        // Phase 0.19: cover letter export behaviour, OFF by default so every
        // existing export pipeline is byte-for-byte unchanged until the
        // owner opts in via this setting.
        createSettingIfNotExists("export.coverletter.mode", "OFF", "Cover letter export for your own downloads: OFF (never exported), IN_PDF (first page of your resume PDF, plus a section in your Markdown) or SEPARATE (download the cover letter as its own PDF from Data & Exports).");
        // Phase 0.26: separate PUBLIC-download switch (owner-only preferences
        // never apply to visitors). OFF keeps visitors' downloads resume-only.
        createSettingIfNotExists("export.coverletter.public", "OFF", "Cover letter in PUBLIC downloads: OFF (visitors get the resume only) or IN_PDF (visitors' resume PDF starts with the cover letter, and their Markdown gains a Cover Letter section).");
        // Phase 1 (multi-format profiles): global defaults for the two PDF
        // formats. Seeded through the existing createSettingIfNotExists
        // convention (D4); the new Flyway migration owns DDL + data backfill
        // only. Empty template means "fall back to portfolio.pdf.template".
        createSettingIfNotExists("presentation.brief.mode", "FULL", "Detail level of the BRIEF presentation format: FULL shows featured projects in full; BRIEF additionally trims descriptions/bullets.");
        createSettingIfNotExists("presentation.full.mode", "FULL", "Render mode of the FULL presentation format (FULL or BRIEF).");
        createSettingIfNotExists("presentation.brief.pdf.template", "", "Optional PDF template override for BRIEF previews/exports; empty uses the selected portfolio template.");
        createSettingIfNotExists("presentation.full.pdf.template", "", "Optional PDF template override for FULL previews/exports; empty uses the selected portfolio template.");
        log.info("Default settings initialization complete.");
    }

    private void createSettingIfNotExists(String name, String value, String description) {
        // Use the correct findByName method from the repository
        if (settingRepository.findByName(name).isEmpty()) {
            Setting setting = new Setting(name, value, description);
            settingRepository.save(setting);
            log.debug("Created default setting: {}", name);
        }
    }
}