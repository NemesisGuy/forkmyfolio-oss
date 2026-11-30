package com.forkmyfolio.service.pdf.templates;

import com.forkmyfolio.service.impl.PdfGenerationService;
import com.forkmyfolio.service.pdf.PortfolioData;
import org.openpdf.text.Document;
import org.openpdf.text.DocumentException;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.PdfPageEventHelper;

import java.awt.Color;
import java.io.IOException;
import java.util.List;

/**
 * Phase 8 (8.2): "Technical" — a structured, engineer-first template:
 * SKILLS render FIRST (skills-first emphasis), section labels carry a
 * terminal-style accent bar ("█ SECTION"), URLs are printed visibly as full
 * text (grep-able on paper), monospaced accents. No background fills
 * (print-safe by construction).
 *
 * <p>
 * All layout blocks come from the shared {@link TemplateSupport} library;
 * this class only defines the theme and the block order.
 *
 * <p>
 * Phase 0.12 (OpenPDF migration): fonts are {@link BaseFont} programs;
 * margins and the page-number event are declared on the interface and
 * applied by the service before the document opens.
 */
public class TechnicalTemplate implements PortfolioPdfTemplate {

    private static final Color TEXT_COLOR = new Color(24, 28, 34);      // near-black
    private static final Color SUBTLE_COLOR = new Color(100, 108, 118); // steel grey
    private static final Color ACCENT_COLOR = new Color(13, 115, 82);   // terminal green

    private final BaseFont helveticaBold;
    private final BaseFont helvetica;
    private final BaseFont helveticaOblique;
    private final BaseFont courier;

    public TechnicalTemplate() throws IOException, DocumentException {
        this.helveticaBold = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.WINANSI, BaseFont.NOT_EMBEDDED);
        this.helvetica = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, BaseFont.NOT_EMBEDDED);
        this.helveticaOblique = BaseFont.createFont(BaseFont.HELVETICA_OBLIQUE, BaseFont.WINANSI, BaseFont.NOT_EMBEDDED);
        this.courier = BaseFont.createFont(BaseFont.COURIER, BaseFont.WINANSI, BaseFont.NOT_EMBEDDED);
    }

    @Override
    public float[] getMargins() {
        // Previous engine: setMargins(top=45, right=45, bottom=40, left=45)
        return new float[]{45, 45, 45, 40}; // {left, right, top, bottom}
    }

    @Override
    public PdfPageEventHelper getPageEvent() {
        return TemplateSupport.pageNumberEvent(helvetica, SUBTLE_COLOR);
    }

    @Override
    public TemplateSupport.CoverLetterStyle coverLetterStyle(PdfGenerationService.PdfContext ctx) {
        // Technical identity: Helvetica + Courier, upper-case monospace letterhead,
        // terminal-green rule.
        return new TemplateSupport.CoverLetterStyle(
                new TemplateSupport.Theme(
                        helveticaBold, helveticaOblique, courier, helveticaBold,
                        helveticaOblique, helvetica, courier,
                        TEXT_COLOR, SUBTLE_COLOR, ACCENT_COLOR,
                        true,
                        1.35f),
                TemplateSupport.Letterhead.MONO);
    }

    @Override
    public void generate(Document document, PdfGenerationService.PdfContext ctx, PortfolioData data)
            throws IOException, DocumentException {
        TemplateSupport.Theme theme = new TemplateSupport.Theme(
                helveticaBold, helveticaOblique, courier, helveticaBold, helveticaOblique, helvetica, courier,
                TEXT_COLOR, SUBTLE_COLOR, ACCENT_COLOR,
                true,   // upper-case section labels — terminal style
                1.35f);

        TemplateSupport.renderHeader(document, theme, data);
        TemplateSupport.renderSummary(document, theme, data);
        // Skills-first emphasis: the skill inventory leads the document.
        TemplateSupport.renderSkillsSection(document, theme, data);
        TemplateSupport.renderExperienceSection(document, theme, data);
        TemplateSupport.renderProjectsSection(document, theme, data);
        TemplateSupport.renderQualificationsSection(document, theme, data);
        TemplateSupport.renderTestimonialsSection(document, theme, data);
        TemplateSupport.renderFooter(document, theme);
    }

    /**
     * Phase 1: when the owner configures a non-default order, the configured
     * order wins here. The default path still uses the 3-argument method above
     * (skills-first), so existing Technical exports are byte-identical.
     */
    @Override
    public void generate(Document document, PdfGenerationService.PdfContext ctx, PortfolioData data,
            List<String> sectionOrder) throws IOException, DocumentException {
        TemplateSupport.Theme theme = new TemplateSupport.Theme(
                helveticaBold, helveticaOblique, courier, helveticaBold, helveticaOblique, helvetica, courier,
                TEXT_COLOR, SUBTLE_COLOR, ACCENT_COLOR, true, 1.35f);
        TemplateSupport.renderHeader(document, theme, data);
        TemplateSupport.renderSections(document, theme, data, sectionOrder);
        TemplateSupport.renderFooter(document, theme);
    }
}
