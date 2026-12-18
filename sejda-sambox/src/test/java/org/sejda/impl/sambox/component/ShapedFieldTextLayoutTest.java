/*
 * Copyright 2026 by Eduard Weissmann (edi.weissmann@gmail.com).
 * This file is part of Sejda.
 *
 * Sejda is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Sejda is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with Sejda.  If not, see <http://www.gnu.org/licenses/>.
 */
package org.sejda.impl.sambox.component;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sejda.impl.sambox.component.shaping.TextShapers;
import org.sejda.impl.sambox.util.FontUtils;
import org.sejda.model.pdf.StandardType1Font;
import org.sejda.sambox.pdmodel.PDDocument;
import org.sejda.sambox.pdmodel.PDPage;
import org.sejda.sambox.pdmodel.PDResources;
import org.sejda.sambox.pdmodel.common.PDRectangle;
import org.sejda.sambox.pdmodel.font.PDFont;
import org.sejda.sambox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.sejda.sambox.pdmodel.interactive.form.FieldTextLayout.Part;
import org.sejda.sambox.pdmodel.interactive.form.PDAcroForm;
import org.sejda.sambox.pdmodel.interactive.form.PDTextField;
import org.sejda.sambox.pdmodel.interactive.form.PDVariableText;

public class ShapedFieldTextLayoutTest {

    // marhaban bikum fi Sejda aam 2026: arabic with a latin name and a number in it
    private static final String ARABIC_LINE = "\u0645\u0631\u062D\u0628\u0627 \u0628\u0643\u0645 \u0641\u064A Sejda \u0639\u0627\u0645 2026";
    private static final String MARHABAN = "\u0645\u0631\u062D\u0628\u0627";
    // al-arabiyya, with its marks
    private static final String VOCALIZED = "\u0627\u0644\u0639\u064E\u0631\u064E\u0628\u0650\u064A\u064E\u0651\u0629";
    // hindi
    private static final String DEVANAGARI = "\u0939\u093F\u0928\u094D\u0926\u0940";

    private final PDFont helvetica = FontUtils.getStandardType1Font(StandardType1Font.HELVETICA);
    private PDDocument document;
    private ShapedFieldTextLayout layout;

    @BeforeEach
    public void setUp() {
        document = new PDDocument();
        layout = new ShapedFieldTextLayout(document);
    }

    @AfterEach
    public void tearDown() throws IOException {
        document.close();
    }

    private static String textOf(List<Part> parts) {
        return parts.stream().map(Part::getText).collect(Collectors.joining("|"));
    }

    @Test
    public void textThatNeedsNothingIsLeftAlone() throws IOException {
        assertNull(layout.layout("Plain latin text, 2026", helvetica, false));
        assertNull(layout.layout("", helvetica, false));
        assertNull(layout.layout(null, helvetica, true));
    }

    @Test
    public void arabicIsShapedAndItsPartsAreInTheOrderTheyAreDrawn() throws IOException {
        PDFont font = FontUtils.fontOrFallback(ARABIC_LINE, helvetica, document);
        List<Part> parts = layout.layout(ARABIC_LINE, font, true);
        assertNotNull(parts);
        // the number, the last thing typed, is drawn first: on the left. The first word is the last part
        assertEquals("2026", parts.get(0).getText());
        assertEquals(MARHABAN, parts.get(parts.size() - 1).getText());
        assertTrue(textOf(parts).indexOf("Sejda") < textOf(parts).indexOf("\u0628\u0643\u0645"), textOf(parts));

        float width = 0;
        for (Part part : parts) {
            assertNotNull(part.getFont());
            boolean arabic = part.getText().codePoints().anyMatch(c -> c >= 0x0600 && c <= 0x06FF);
            // words written right to left are glyphs, what is in between is written as it is
            assertEquals(arabic, part.getShaped() != null, part.getText());
            if (arabic) {
                assertTrue(part.getShaped().isRightToLeft());
                assertEquals(part.getShaped().getWidth(), part.getWidth(), 0.001);
            } else {
                assertEquals(part.getFont().getStringWidth(part.getText()), part.getWidth(), 0.001);
            }
            assertTrue(part.getWidth() > 0, part.getText());
            width += part.getWidth();
        }
        // as wide as the same text on a page
        assertEquals(FontUtils.resolveFontsInVisualOrder(ARABIC_LINE, font, document).stream().mapToDouble(part -> {
            try {
                return FontUtils.getSimpleStringWidth(part.getText(), part.getFont(), 1000);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }).sum(), width, 0.01);
    }

    @Test
    public void vowelMarksArePartOfTheirWord() throws IOException {
        PDFont font = FontUtils.fontOrFallback(VOCALIZED, helvetica, document);
        List<Part> parts = layout.layout(VOCALIZED, font, true);
        assertEquals(1, parts.size());
        assertNotNull(parts.get(0).getShaped());
        // the marks take no room of their own
        List<Part> unmarked = layout.layout(VOCALIZED.replaceAll("[\u064B-\u0652]", ""), font, true);
        assertEquals(unmarked.get(0).getWidth(), parts.get(0).getWidth(), 1);
    }

    @Test
    public void aFontWithoutArabicGetsAFallbackFontForIt() throws IOException {
        List<Part> parts = layout.layout(ARABIC_LINE, helvetica, true);
        assertEquals("2026", parts.get(0).getText());
        assertEquals(helvetica, parts.get(0).getFont());
        Part last = parts.get(parts.size() - 1);
        assertEquals(MARHABAN, last.getText());
        assertFalse(helvetica.equals(last.getFont()));
        assertNotNull(last.getShaped());
    }

    @Test
    public void theDirectionIsTheOneOfTheParagraph() throws IOException {
        // a line of an arabic paragraph that has no arabic in it: still read from the right
        assertEquals("Sejda| |2026", textOf(layout.layout("2026 Sejda", helvetica, true)));
        assertNull(layout.layout("2026 Sejda", helvetica, false));

        PDFont font = FontUtils.fontOrFallback(ARABIC_LINE, helvetica, document);
        // a latin paragraph with an arabic word in it starts on the left
        List<Part> latin = layout.layout("Sejda: " + MARHABAN + " 2026", font, false);
        assertTrue(textOf(latin).startsWith("Sejda"), textOf(latin));
        // and the same line as part of an arabic paragraph on the right
        List<Part> arabic = layout.layout("Sejda: " + MARHABAN + " 2026", font, true);
        assertTrue(textOf(arabic).startsWith("2026"), textOf(arabic));
    }

    @Test
    public void devanagariIsShaped() throws IOException {
        PDFont font = FontUtils.fontOrFallback(DEVANAGARI, helvetica, document);
        List<Part> parts = layout.layout(DEVANAGARI + " 2026", font, false);
        assertNotNull(parts);
        assertEquals(DEVANAGARI, parts.get(0).getText());
        assertNotNull(parts.get(0).getShaped());
        assertFalse(parts.get(0).getShaped().isRightToLeft());
    }

    @Test
    public void withoutAShaperArabicIsWrittenWithPresentationForms() throws IOException {
        TextShapers.set(null);
        try {
            PDFont font = FontUtils.fontOrFallback(MARHABAN, helvetica, document);
            List<Part> parts = layout.layout(MARHABAN + " 12", font, true);
            assertEquals("12", parts.get(0).getText());
            for (Part part : parts) {
                assertNull(part.getShaped());
            }
            // the letters in the order they are drawn, each in the form it takes in the word
            String word = parts.get(parts.size() - 1).getText();
            assertEquals(MARHABAN.length(), word.length());
            assertTrue(word.codePoints().allMatch(c -> c >= 0xFE70 && c <= 0xFEFF), word);
        } finally {
            TextShapers.set(TextShapers.configured());
        }
    }

    @Test
    public void aFieldIsWrittenRightToLeft() throws IOException {
        PDPage page = new PDPage();
        document.addPage(page);
        PDAcroForm form = new PDAcroForm(document);
        document.getDocumentCatalog().setAcroForm(form);
        form.setDefaultResources(new PDResources());
        form.setTextLayout(layout);

        PDTextField field = new PDTextField(form);
        field.setPartialName("field");
        PDAnnotationWidget widget = field.getWidgets().get(0);
        widget.setRectangle(new PDRectangle(50, 700, 300, 24));
        widget.setPage(page);
        page.getAnnotations().add(widget);
        form.addFields(List.of(field));
        field.setQ(PDVariableText.QUADDING_RIGHT);

        PDFont font = FontUtils.fontOrFallback(ARABIC_LINE, helvetica, document);
        field.setDefaultAppearance("/" + form.getDefaultResources().add(font).getName() + " 12 Tf 0 g");
        field.setAppearanceOverrideFont(font);
        field.setValue(ARABIC_LINE);

        String appearance = new String(
                widget.getNormalAppearanceStream().getCOSObject().getUnfilteredStream().readAllBytes(),
                StandardCharsets.ISO_8859_1);
        // the 4 arabic words as glyphs, the number before all of them
        assertEquals(4, appearance.split("\\] TJ", -1).length - 1, appearance);
        assertTrue(appearance.indexOf(") Tj") < appearance.indexOf("] TJ"), appearance);
        // on the right: it ends 2 points from the edge of the field
        float width = 0;
        for (Part part : layout.layout(ARABIC_LINE, font, true)) {
            width += part.getWidth();
        }
        java.util.regex.Matcher start = java.util.regex.Pattern.compile("([\\d.]+) [\\d.]+ Td").matcher(appearance);
        assertTrue(start.find(), appearance);
        assertEquals(300 - 2 - width * 12 / 1000, Float.parseFloat(start.group(1)), 0.01);
    }
}
