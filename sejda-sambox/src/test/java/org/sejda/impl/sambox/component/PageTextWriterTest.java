/*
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

import org.junit.jupiter.api.Test;
import org.sejda.impl.sambox.util.FontUtils;
import org.sejda.model.exception.TaskException;
import org.sejda.model.exception.TaskIOException;
import org.sejda.model.exception.UnsupportedTextException;
import org.sejda.model.pdf.StandardType1Font;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.pdmodel.PDDocument;
import org.sejda.sambox.pdmodel.PDPage;
import org.sejda.sambox.pdmodel.common.PDRectangle;
import org.sejda.sambox.pdmodel.font.PDFont;
import org.sejda.sambox.pdmodel.graphics.state.RenderingMode;

import java.awt.Color;
import java.awt.Point;
import java.awt.geom.Point2D;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.sejda.impl.sambox.util.TestUtils.getTestDoc;
import static org.sejda.tests.TestUtils.assertPageText;
import static org.sejda.tests.TestUtils.assertPageTextExact;

public class PageTextWriterTest {

    private PDFont helvetica = FontUtils.getStandardType1Font(StandardType1Font.HELVETICA);

    private void write(String text) throws TaskException {
        PDDocument doc = new PDDocument();
        PDPage page = new PDPage();
        doc.addPage(page);
        PageTextWriter writer = new PageTextWriter(doc);
        writer.write(page, new Point(10, 10), text, helvetica, 10d, PageTextWriter.toPDColor(Color.RED), RenderingMode.FILL, true);
    }

    @Test
    public void resolveTextAndFontsWhenTextRepeats() throws TaskException {
        write("123α456α789");
    }

    @Test
    public void resolvedSpaceSeparately() throws TaskException {
        write("ab cd");
    }

    @Test
    public void throwsWhenCharacterUnsupported() {
        assertThrows(UnsupportedTextException.class, () -> write("\uFE0F"));
    }
    
    @Test
    public void brokenFontWithZeroWidthLetters() throws TaskIOException, IOException {
        PDDocument doc = getTestDoc("pdf/font-with-zero-widths.pdf");

        PDFont font = doc.getPage(0).getResources().getFont(COSName.getPDFName("F1"));
        PDPage page = new PDPage();
        PageTextWriter textWriter = new PageTextWriter(doc);
        textWriter.write(page, new Point2D.Double(10d, 10d), 
                "ABCDEFGHIJKLMNOPQRSTUVWXYZ abcdefghijklmnopqrstuvwxyz 1234567890", font, 12d, Color.RED);

        assertPageText(page, "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz1234567890");
    }

    @Test
    public void fragmentsAreNotPositionedOnWholePoints() throws TaskException, IOException {
        PDDocument doc = new PDDocument();
        PDPage page = new PDPage();
        doc.addPage(page);
        // α is not in Helvetica: the text is written as 123, α, 456, each fragment at its own position
        new PageTextWriter(doc).write(page, new Point(10, 10), "123α456", helvetica, 10d,
                PageTextWriter.toPDColor(Color.RED), RenderingMode.FILL, false);

        List<Double> xs = textMatrixXs(page);
        assertEquals(3, xs.size());
        assertEquals(10, xs.get(0), 0.001);
        // 123 in Helvetica at 10pt is 16.68 wide, α was written at 26
        assertEquals(26.68, xs.get(1), 0.001);
        // and 456 one more rounding further to the left
        assertEquals(26.68 + widthOfAlpha(doc), xs.get(2), 0.011);
    }

    @Test
    public void stringWidthIsNotTheSumOfRoundedParts() throws TaskException {
        PDDocument doc = new PDDocument();
        // was 16 + α rounded down + 16
        int width = new PageTextWriter(doc).getStringWidth("123α123", helvetica, 10f);
        assertEquals((int) (16.68 + widthOfAlpha(doc) + 16.68), width);
    }

    // at 10pt, in the fallback font
    private double widthOfAlpha(PDDocument doc) throws TaskException {
        return new PageTextWriter(doc).getStringWidth("α", helvetica, 1000f) / 100d;
    }

    private static List<Double> textMatrixXs(PDPage page) throws IOException {
        String content = new String(page.getContents().readAllBytes(), StandardCharsets.ISO_8859_1);
        Matcher matcher = Pattern.compile("1 0 0 1 (\\S+) (\\S+) Tm").matcher(content);
        List<Double> xs = new ArrayList<>();
        while (matcher.find()) {
            xs.add(Double.parseDouble(matcher.group(1)));
        }
        return xs;
    }

    // hindi: ह ि न ् द ी
    private static final String HINDI = "हिन्दी";

    private static String contentOf(PDPage page) throws IOException {
        return new String(page.getContents().readAllBytes(), StandardCharsets.ISO_8859_1);
    }

    @Test
    public void complexScriptsAreShaped() throws TaskException, IOException {
        PDDocument doc = new PDDocument();
        PDPage page = new PDPage();
        doc.addPage(page);
        new PageTextWriter(doc).write(page, new Point(10, 10), "abc " + HINDI + " def", helvetica, 10d,
                PageTextWriter.toPDColor(Color.RED), RenderingMode.FILL, false);

        String content = contentOf(page);
        // glyphs shown by id, the word marked with the text it stands for
        assertTrue(content.contains("/Span <</ActualText <FEFF0939093F0928094D09260940>>> BDC"), content);
        assertTrue(content.contains("] TJ"), content);
        assertTrue(content.contains("(abc ) Tj"), content);
        assertTrue(content.contains("(def) Tj"), content);

        // abc, hindi, space, def: each where the previous one ended, the hindi word as wide as it is shaped
        List<Double> xs = textMatrixXs(page);
        assertEquals(4, xs.size());
        PDFont fallback = FontUtils.findFontFor(doc, HINDI);
        double abc = helvetica.getStringWidth("abc ") / 100;
        double hindi = FontUtils.shape(HINDI, fallback).getWidth() / 100;
        assertEquals(10 + abc, xs.get(1), 0.001);
        assertEquals(10 + abc + hindi, xs.get(2), 0.001);
        assertTrue(hindi < fallback.getStringWidth(HINDI) / 100);
    }

    @Test
    public void complexScriptsUnshapedWhenThereIsNoShaper() throws TaskException, IOException {
        org.sejda.impl.sambox.component.shaping.TextShapers.set(null);
        try {
            PDDocument doc = new PDDocument();
            PDPage page = new PDPage();
            doc.addPage(page);
            new PageTextWriter(doc).write(page, new Point(10, 10), HINDI, helvetica, 10d,
                    PageTextWriter.toPDColor(Color.RED), RenderingMode.FILL, false);

            String content = contentOf(page);
            assertFalse(content.contains("ActualText"), content);
            assertTrue(content.contains(" Tj"), content);
        } finally {
            org.sejda.impl.sambox.component.shaping.TextShapers.set(
                    org.sejda.impl.sambox.component.shaping.TextShapers.configured());
        }
    }

    @Test
    public void stringWidthOfComplexScriptsIsTheShapedWidth() throws TaskException {
        PDDocument doc = new PDDocument();
        int shaped = new PageTextWriter(doc).getStringWidth(HINDI, helvetica, 100f);
        org.sejda.impl.sambox.component.shaping.TextShapers.set(null);
        try {
            int unshaped = new PageTextWriter(doc).getStringWidth(HINDI, helvetica, 100f);
            assertTrue(shaped < unshaped, shaped + " < " + unshaped);
        } finally {
            org.sejda.impl.sambox.component.shaping.TextShapers.set(
                    org.sejda.impl.sambox.component.shaping.TextShapers.configured());
        }
    }

    @Test
    public void shapedTextCanBeReadBackAfterSaving() throws TaskException, IOException {
        // ksha: one glyph for 3 characters, that no character maps to
        String ksha = "\u0915\u094D\u0937";
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            new PageTextWriter(doc).write(page, new Point(10, 10), ksha, helvetica, 10d, Color.BLACK);
            doc.writeTo(out);
        }
        try (PDDocument doc = org.sejda.sambox.input.PDFParser.parse(
                org.sejda.io.SeekableSources.inMemorySeekableSourceFrom(out.toByteArray()))) {
            assertPageTextExact(doc.getPage(0), ksha + "\n");
        }
    }

    // marhaban bikum fi Sejda aam 2026: arabic with a latin name and a number in it
    private static final String ARABIC_LINE = "\u0645\u0631\u062D\u0628\u0627 \u0628\u0643\u0645 \u0641\u064A Sejda \u0639\u0627\u0645 2026";
    // marhaban, with its marks
    private static final String VOCALIZED = "\u0645\u064E\u0631\u0652\u062D\u064E\u0628\u064B\u0627";

    private static String savedAndReadBack(String text) throws TaskException, IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            new PageTextWriter(doc).write(page, new Point(10, 10), text, FontUtils.getStandardType1Font(
                    StandardType1Font.HELVETICA), 10d, Color.BLACK);
            doc.writeTo(out);
        }
        try (PDDocument doc = org.sejda.sambox.input.PDFParser.parse(
                org.sejda.io.SeekableSources.inMemorySeekableSourceFrom(out.toByteArray()))) {
            // letters instead of the forms they take in a word
            return java.text.Normalizer.normalize(new org.sejda.sambox.text.PDFTextStripper().getText(doc).trim(),
                    java.text.Normalizer.Form.NFKC);
        }
    }

    @Test
    public void arabicIsShapedAndDrawnRightToLeft() throws TaskException, IOException {
        PDDocument doc = new PDDocument();
        PDPage page = new PDPage();
        doc.addPage(page);
        new PageTextWriter(doc).write(page, new Point(10, 10), ARABIC_LINE, helvetica, 10d,
                PageTextWriter.toPDColor(Color.RED), RenderingMode.FILL, false);

        String content = contentOf(page);
        // the number, the last thing typed, is drawn first: on the left
        assertTrue(content.indexOf("(2026) Tj") < content.indexOf("(Sejda) Tj"), content);
        assertTrue(content.indexOf("(2026) Tj") < content.indexOf("] TJ"), content);
        // the 4 arabic words as glyphs, each glyph has the text of its letter: no text to mark
        assertEquals(4, content.split("\\] TJ", -1).length - 1, content);
        assertFalse(content.contains("ActualText"), content);

        // each part where the previous one ended, the last one ends where the width of the text ends
        List<Double> xs = textMatrixXs(page);
        assertEquals(11, xs.size());
        PageTextWriter writer = new PageTextWriter(doc);
        assertEquals(10 + writer.getTextWidth(ARABIC_LINE, helvetica, 10) - writer.getTextWidth("\u0645\u0631\u062D\u0628\u0627",
                helvetica, 10), xs.get(10), 0.001);
        assertEquals(10, xs.get(0), 0.001);
        assertEquals(10 + helvetica.getStringWidth("2026") / 100, xs.get(1), 0.001);
        for (int i = 1; i < xs.size(); i++) {
            assertTrue(xs.get(i) > xs.get(i - 1), xs.toString());
        }
    }

    @Test
    public void arabicCanBeReadBackAfterSaving() throws TaskException, IOException {
        assertEquals(ARABIC_LINE, savedAndReadBack(ARABIC_LINE));
        assertEquals(VOCALIZED, savedAndReadBack(VOCALIZED));
        // persian letters, that have no presentation forms in most fonts
        String persian = "\u06AF\u0632\u0627\u0631\u0634 \u067E\u0698\u0648\u0647\u0634";
        assertEquals(persian, savedAndReadBack(persian));
        // hebrew is not shaped
        String hebrew = "\u05E9\u05DC\u05D5\u05DD (\u05E2\u05D5\u05DC\u05DD) 12";
        assertEquals(hebrew, savedAndReadBack(hebrew));
    }

    @Test
    public void arabicMarksAreAttachedToTheirLetters() throws TaskException, IOException {
        PDDocument doc = new PDDocument();
        PDPage page = new PDPage();
        doc.addPage(page);
        new PageTextWriter(doc).write(page, new Point(10, 10), VOCALIZED, helvetica, 10d,
                PageTextWriter.toPDColor(Color.RED), RenderingMode.FILL, false);

        String content = contentOf(page);
        // one word, its marks raised or lowered where the font puts them. They were written on a line that
        // stretches the word (tatweel) before
        assertEquals(1, textMatrixXs(page).size());
        assertTrue(content.contains(" Ts\n"), content);
        // as wide as the word without its marks
        String bare = "\u0645\u0631\u062D\u0628\u0627";
        PageTextWriter writer = new PageTextWriter(doc);
        assertEquals(writer.getStringWidth(bare, helvetica, 1000f), writer.getStringWidth(VOCALIZED, helvetica, 1000f),
                20);
    }

    @Test
    public void arabicWithoutAShaperIsWrittenWithPresentationForms() throws TaskException, IOException {
        org.sejda.impl.sambox.component.shaping.TextShapers.set(null);
        try {
            PDDocument doc = new PDDocument();
            PDPage page = new PDPage();
            doc.addPage(page);
            new PageTextWriter(doc).write(page, new Point(10, 10), "\u0628\u0643\u0645 12", helvetica, 10d,
                    PageTextWriter.toPDColor(Color.RED), RenderingMode.FILL, false);

            String content = contentOf(page);
            assertFalse(content.contains("] TJ"), content);
            assertTrue(content.indexOf("(12) Tj") >= 0, content);
            assertEquals(3, textMatrixXs(page).size());
            // joined, in the order they are drawn: reads back as the text
            assertEquals("\u0628\u0643\u0645 12", savedAndReadBack("\u0628\u0643\u0645 12"));
        } finally {
            org.sejda.impl.sambox.component.shaping.TextShapers.set(
                    org.sejda.impl.sambox.component.shaping.TextShapers.configured());
        }
    }

    @Test
    public void headerWithArabicIsCenteredOnItsShapedWidth() throws TaskException, IOException {
        PDDocument doc = new PDDocument();
        PDPage page = new PDPage();
        doc.addPage(page);
        PageTextWriter writer = new PageTextWriter(doc);
        writer.write(page, org.sejda.model.HorizontalAlign.CENTER, org.sejda.model.VerticalAlign.TOP, ARABIC_LINE,
                helvetica, 10d, Color.BLACK);

        double width = writer.getTextWidth(ARABIC_LINE, helvetica, 10);
        // less than its letters one after the other in the fallback font
        assertTrue(width > 100 && width < 200, "width: " + width);
        double pageWidth = page.getCropBox().getWidth();
        assertEquals((pageWidth - width) / 2, textMatrixXs(page).get(0), 0.01);
    }

    // "abc" in Helvetica 10 (16.12 wide), 30pt from the left edge and 40pt from the bottom edge of the page as it is
    // displayed: rotated by /Rotate, and only the part inside the /CropBox. Expected: where the text matrix puts it, in
    // the coordinates of the unrotated page
    private void assertWrittenAt(PDRectangle mediaBox, PDRectangle cropBox, int rotation, double x, double y)
            throws TaskException, IOException {
        PDDocument doc = new PDDocument();
        PDPage page = pageOf(doc, mediaBox, cropBox, rotation);
        new PageTextWriter(doc).write(page, new Point(30, 40), "abc", helvetica, 10d,
                PageTextWriter.toPDColor(Color.RED), RenderingMode.FILL, false);
        assertTextMatrixAt(page, x, y);
    }

    private static PDPage pageOf(PDDocument doc, PDRectangle mediaBox, PDRectangle cropBox, int rotation) {
        PDPage page = new PDPage(mediaBox);
        if (cropBox != null) {
            page.setCropBox(cropBox);
        }
        page.setRotation(rotation);
        doc.addPage(page);
        return page;
    }

    private static void assertTextMatrixAt(PDPage page, double x, double y) throws IOException {
        Matcher matcher = Pattern.compile("(\\S+) (\\S+) (\\S+) (\\S+) (\\S+) (\\S+) Tm").matcher(contentOf(page));
        assertTrue(matcher.find());
        String where = "rotation " + page.getRotation() + ", media box " + page.getMediaBox() + ", crop box "
                + page.getCropBox();
        assertEquals(x, Double.parseDouble(matcher.group(5)), 0.001, "x, " + where);
        assertEquals(y, Double.parseDouble(matcher.group(6)), 0.001, "y, " + where);
    }

    @Test
    public void strokedTextIsWrittenWithItsStrokeWidthAndColor() throws TaskException, IOException {
        PDDocument doc = new PDDocument();
        PDPage page = new PDPage();
        doc.addPage(page);
        new PageTextWriter(doc).write(page, new Point(10, 10), "abc", helvetica, 10d,
                PageTextWriter.toPDColor(Color.RED), RenderingMode.FILL_STROKE, false,
                PageTextWriter.toPDColor(Color.BLUE), 0.25f);

        String content = contentOf(page);
        // the line width and the stroke color, in a graphics state of their own, before the text begins
        assertTrue(Pattern.compile("q\\s+0\\.25 w\\s+(/DeviceRGB CS\\s+0 0 1 SC|0 0 1 RG)\\s+BT\\s+2 Tr").matcher(content).find(),
                content);
        assertTrue(Pattern.compile("ET\\s+Q\\s*$").matcher(content).find(), content);
    }

    @Test
    public void textWithoutAStrokeColorSetsNoStroke() throws TaskException, IOException {
        PDDocument doc = new PDDocument();
        PDPage page = new PDPage();
        doc.addPage(page);
        new PageTextWriter(doc).write(page, new Point(10, 10), "abc", helvetica, 10d,
                PageTextWriter.toPDColor(Color.RED), RenderingMode.FILL, false);

        String content = contentOf(page);
        assertFalse(Pattern.compile("\\b(w|RG|SC|CS|q)\\s").matcher(content).find(), content);
    }

    @Test
    public void positionIsOnThePageAsDisplayed() throws TaskException, IOException {
        PDRectangle mediaBox = new PDRectangle(0, 0, 595, 842);
        // [30 20 500 700]
        PDRectangle cropBox = new PDRectangle(30, 20, 470, 680);

        assertWrittenAt(mediaBox, null, 0, 30, 40);
        // the bottom edge as displayed is the right edge of the page (595 - 40), the left edge its bottom edge
        assertWrittenAt(mediaBox, null, 90, 555, 30);
        assertWrittenAt(mediaBox, null, 180, 595 - 30, 842 - 40);
        assertWrittenAt(mediaBox, null, 270, 40, 842 - 30);

        assertWrittenAt(mediaBox, cropBox, 0, 30 + 30, 20 + 40);
        assertWrittenAt(mediaBox, cropBox, 90, 500 - 40, 20 + 30);
        assertWrittenAt(mediaBox, cropBox, 180, 500 - 30, 700 - 40);
        assertWrittenAt(mediaBox, cropBox, 270, 30 + 40, 700 - 30);
    }

    @Test
    public void positionOnRotatedPagesWhoseMediaBoxDoesNotStartAtZero() throws TaskException, IOException {
        // [-20 -50 575 792]
        PDRectangle mediaBox = new PDRectangle(-20, -50, 595, 842);
        // [10 -30 500 700]
        PDRectangle cropBox = new PDRectangle(10, -30, 490, 730);

        assertWrittenAt(mediaBox, null, 0, -20 + 30, -50 + 40);
        assertWrittenAt(mediaBox, null, 90, 575 - 40, -50 + 30);
        assertWrittenAt(mediaBox, null, 180, 575 - 30, 792 - 40);
        assertWrittenAt(mediaBox, null, 270, -20 + 40, 792 - 30);

        assertWrittenAt(mediaBox, cropBox, 0, 10 + 30, -30 + 40);
        assertWrittenAt(mediaBox, cropBox, 90, 500 - 40, -30 + 30);
        assertWrittenAt(mediaBox, cropBox, 180, 500 - 30, 700 - 40);
        assertWrittenAt(mediaBox, cropBox, 270, 10 + 40, 700 - 30);
    }

    @Test
    public void alignedTextOnRotatedPagesWhoseMediaBoxDoesNotStartAtZero() throws TaskException, IOException {
        PDRectangle mediaBox = new PDRectangle(-20, -50, 595, 842);
        PDRectangle cropBox = new PDRectangle(10, -30, 490, 730);
        PDDocument doc = new PDDocument();

        // a footer on the left: 20pt from the left and from the bottom edge of the page as displayed
        PDPage page = pageOf(doc, mediaBox, null, 90);
        new PageTextWriter(doc).write(page, org.sejda.model.HorizontalAlign.LEFT, org.sejda.model.VerticalAlign.BOTTOM,
                "abc", helvetica, 10d, Color.BLACK);
        assertTextMatrixAt(page, 575 - 20, -50 + 20);

        // a header on the right: the page is 730 x 490 as displayed, the text ends 20pt from its right edge and its
        // baseline is 20pt and half the font size under its top edge
        page = pageOf(doc, mediaBox, cropBox, 270);
        new PageTextWriter(doc).write(page, org.sejda.model.HorizontalAlign.RIGHT, org.sejda.model.VerticalAlign.TOP,
                "abc", helvetica, 10d, Color.BLACK);
        assertTextMatrixAt(page, 10 + (490 - 20 - 5), 700 - (730 - 20 - 16.12));
    }
}
