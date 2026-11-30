package com.forkmyfolio.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Domain container for the additive presentation block of a backup. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PresentationBackup {
    private List<PresentationSectionConfig> sections;
    private List<PresentationItemVisibility> items;
}
