package com.forkmyfolio.mapper;

import com.forkmyfolio.dto.response.PresentationConfigDto;
import com.forkmyfolio.dto.response.PresentationItemVisibilityDto;
import com.forkmyfolio.dto.response.PresentationSectionDto;
import com.forkmyfolio.dto.update.UpdateItemVisibilityRequest;
import com.forkmyfolio.dto.update.UpdateSectionConfigRequest;
import com.forkmyfolio.exception.BadRequestException;
import com.forkmyfolio.model.enums.ExportMode;
import com.forkmyfolio.model.enums.ItemVisibility;
import com.forkmyfolio.model.enums.PresentationFormat;
import com.forkmyfolio.model.ItemVisibilityUpdateCommand;
import com.forkmyfolio.model.PresentationConfigData;
import com.forkmyfolio.model.SectionUpdateCommand;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Boundary translation between the presentation HTTP DTOs and DTO-free service models. */
@Component
public class PresentationMapper {

    public PresentationConfigDto toDto(PresentationConfigData data) {
        if (data == null) {
            return null;
        }
        Map<String, PresentationConfigDto.FormatConfigDto> formats = new LinkedHashMap<>();
        if (data.formats() != null) {
            for (Map.Entry<String, PresentationConfigData.FormatConfigData> entry : data.formats().entrySet()) {
                PresentationConfigData.FormatConfigData value = entry.getValue();
                List<PresentationSectionDto> sections = new ArrayList<>();
                if (value != null && value.sections() != null) {
                    for (PresentationConfigData.SectionData section : value.sections()) {
                        sections.add(new PresentationSectionDto(
                                section.format() == null ? null : section.format().name(),
                                section.sectionKey(),
                                section.included(),
                                section.sortOrder()));
                    }
                }
                formats.put(entry.getKey(), new PresentationConfigDto.FormatConfigDto(
                        sections,
                        value == null || value.mode() == null ? null : value.mode().name(),
                        value == null ? null : value.pdfTemplate()));
            }
        }
        List<PresentationItemVisibilityDto> items = new ArrayList<>();
        if (data.items() != null) {
            for (PresentationConfigData.ItemVisibilityData item : data.items()) {
                items.add(new PresentationItemVisibilityDto(
                        item.itemType(),
                        item.itemUuid(),
                        item.label(),
                        item.description(),
                        name(item.website()),
                        name(item.brief()),
                        name(item.full())));
            }
        }
        return new PresentationConfigDto(formats, items);
    }

    public PresentationConfigData toDomain(PresentationConfigDto dto) {
        if (dto == null) {
            return null;
        }
        Map<String, PresentationConfigData.FormatConfigData> formats = new LinkedHashMap<>();
        if (dto.getFormats() != null) {
            for (Map.Entry<String, PresentationConfigDto.FormatConfigDto> entry : dto.getFormats().entrySet()) {
                PresentationFormat format = parseFormat(entry.getKey());
                PresentationConfigDto.FormatConfigDto value = entry.getValue();
                List<PresentationConfigData.SectionData> sections = new ArrayList<>();
                if (value != null && value.getSections() != null) {
                    for (PresentationSectionDto section : value.getSections()) {
                        if (section == null || section.getSectionKey() == null) {
                            continue;
                        }
                        sections.add(new PresentationConfigData.SectionData(
                                format,
                                section.getSectionKey(),
                                Boolean.TRUE.equals(section.getIncluded()),
                                section.getSortOrder() == null ? -1 : section.getSortOrder()));
                    }
                }
                formats.put(format.name(), new PresentationConfigData.FormatConfigData(
                        sections,
                        value == null || value.getMode() == null ? null : parseMode(value.getMode()),
                        value == null ? null : value.getPdfTemplate()));
            }
        }
        List<PresentationConfigData.ItemVisibilityData> items = new ArrayList<>();
        if (dto.getItems() != null) {
            for (PresentationItemVisibilityDto item : dto.getItems()) {
                if (item == null) {
                    continue;
                }
                items.add(new PresentationConfigData.ItemVisibilityData(
                        item.getItemType(),
                        item.getItemUuid(),
                        item.getLabel(),
                        item.getDescription(),
                        parseVisibility(item.getWebsite()),
                        parseVisibility(item.getBrief()),
                        parseVisibility(item.getFull())));
            }
        }
        return new PresentationConfigData(formats, items);
    }

    public List<SectionUpdateCommand> toSectionCommands(List<UpdateSectionConfigRequest> requests) {
        List<SectionUpdateCommand> commands = new ArrayList<>();
        if (requests == null) {
            return commands;
        }
        for (UpdateSectionConfigRequest request : requests) {
            commands.add(new SectionUpdateCommand(
                    parseFormat(request.getFormat()),
                    request.getSectionKey(),
                    Boolean.TRUE.equals(request.getIncluded()),
                    request.getSortOrder() == null ? -1 : request.getSortOrder()));
        }
        return commands;
    }

    public List<ItemVisibilityUpdateCommand> toItemCommands(List<UpdateItemVisibilityRequest> requests) {
        List<ItemVisibilityUpdateCommand> commands = new ArrayList<>();
        if (requests == null) {
            return commands;
        }
        for (UpdateItemVisibilityRequest request : requests) {
            commands.add(new ItemVisibilityUpdateCommand(
                    request.getItemType(),
                    request.getItemUuid(),
                    parseVisibility(request.getWebsite()),
                    parseVisibility(request.getBrief()),
                    parseVisibility(request.getFull())));
        }
        return commands;
    }

    private static String name(ItemVisibility value) {
        return value == null ? null : value.name();
    }

    private static PresentationFormat parseFormat(String raw) {
        if (raw == null) {
            throw new BadRequestException("Invalid presentation format.");
        }
        try {
            return PresentationFormat.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException invalid) {
            throw new BadRequestException("Invalid presentation format.");
        }
    }

    private static ExportMode parseMode(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return ExportMode.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException invalid) {
            throw new BadRequestException("Invalid export mode.");
        }
    }

    private static ItemVisibility parseVisibility(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return ItemVisibility.valueOf(raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_'));
        } catch (IllegalArgumentException invalid) {
            throw new BadRequestException("Invalid visibility value.");
        }
    }
}
