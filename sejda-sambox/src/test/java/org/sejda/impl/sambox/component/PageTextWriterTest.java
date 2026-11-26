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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.sejda.impl.sambox.util.TestUtils.getTestDoc;
import static org.sejda.tests.TestUtils.assertPageText;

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
}
