package com.forkmyfolio.mapper;

import com.forkmyfolio.dto.response.PresentationConfigDto;
import com.forkmyfolio.dto.response.PresentationItemVisibilityDto;
import com.forkmyfolio.dto.update.UpdateSectionConfigRequest;
import com.forkmyfolio.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PresentationMapperTest {

    private final PresentationMapper mapper = new PresentationMapper();

    @Test
    void invalidFormatSectionAndVisibilityAreRejectedAtTheBoundary() {
        assertThatThrownBy(() -> mapper.toSectionCommands(
                List.of(new UpdateSectionConfigRequest("NOPE", "summary", true, 1))))
                .isInstanceOf(BadRequestException.class);
        // Section keys are validated in the service (requireSection).
    }

    @Test
    void draftDtoWithInvalidFormatOrVisibilityIsRejected() {
        Map<String, PresentationConfigDto.FormatConfigDto> invalidFormats = new java.util.HashMap<>();
        invalidFormats.put("NOPE", null);
        assertThatThrownBy(() -> mapper.toDomain(new PresentationConfigDto(invalidFormats, List.of())))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> mapper.toDomain(new PresentationConfigDto(
                Map.of(), List.of(new PresentationItemVisibilityDto(
                        "EXPERIENCE", "00000000-0000-0000-0000-000000000000", "MAYBE", "INCLUDE", "INCLUDE")))))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void validDraftDtoIsMappedToDomain() {
        PresentationConfigDto dto = new PresentationConfigDto(
                Map.of("FULL", new PresentationConfigDto.FormatConfigDto(List.of(), "BRIEF", "")),
                List.of(new PresentationItemVisibilityDto(
                        "EXPERIENCE", "00000000-0000-0000-0000-000000000000", "INHERIT", "EXCLUDE", "INCLUDE")));
        var domain = mapper.toDomain(dto);
        assertThat(domain.formats().get("FULL").mode().name()).isEqualTo("BRIEF");
        assertThat(domain.items().get(0).brief().name()).isEqualTo("EXCLUDE");
    }
}
