/*
 * Created on 13/nov/2012
 * Copyright 2011 by Andrea Vacondio (andrea.vacondio@gmail.com).
 * 
 * This file is part of the Sejda source code
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package org.sejda.impl.sambox.util;

import org.apache.fontbox.ttf.TrueTypeFont;
import org.junit.jupiter.api.Test;
import org.sejda.impl.sambox.component.PDDocumentHandler;
import org.sejda.impl.sambox.component.PageTextWriter;
import org.sejda.impl.sambox.component.PdfTextExtractorByArea;
import org.sejda.impl.sambox.component.TextWithFont;
import org.sejda.impl.sambox.component.shaping.SelfShapingFont;
import org.sejda.io.SeekableSources;
import org.sejda.model.HorizontalAlign;
import org.sejda.model.VerticalAlign;
import org.sejda.model.encryption.NoEncryptionAtRest;
import org.sejda.model.exception.TaskException;
import org.sejda.model.exception.TaskIOException;
import org.sejda.model.exception.UnsupportedTextException;
import org.sejda.model.pdf.StandardType1Font;
import org.sejda.model.util.IOUtils;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.input.PDFParser;
import org.sejda.sambox.pdmodel.PDDocument;
import org.sejda.sambox.pdmodel.PDPage;
import org.sejda.sambox.pdmodel.PDResources;
import org.sejda.sambox.pdmodel.font.FontMappers;
import org.sejda.sambox.pdmodel.font.FontMapping;
import org.sejda.sambox.pdmodel.font.PDCIDFontType2;
import org.sejda.sambox.pdmodel.font.PDFont;
import org.sejda.sambox.pdmodel.font.PDType0Font;
import org.sejda.sambox.pdmodel.font.PDType1Font;
import org.sejda.sambox.pdmodel.font.shaping.ComplexScripts;
import org.sejda.sambox.pdmodel.font.shaping.ShapedGlyph;
import org.sejda.sambox.pdmodel.font.shaping.ShapedText;
import org.sejda.sambox.pdmodel.graphics.form.PDFormXObject;

import java.awt.Color;
import java.awt.Point;
import java.awt.Rectangle;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.sejda.impl.sambox.util.FontUtils.canDisplay;
import static org.sejda.impl.sambox.util.FontUtils.fontOrFallback;
import static org.sejda.impl.sambox.util.FontUtils.getStandardType1Font;
import static org.sejda.impl.sambox.util.TestUtils.getTestDoc;

/**
 * @author Andrea Vacondio
 */
public class FontUtilsTest {

    private static PDFont HELVETICA = PDType1Font.HELVETICA();

    @Test
    public void testGetStandardType1Font() {
        assertEquals(PDType1Font.COURIER(), getStandardType1Font(StandardType1Font.CURIER));
        assertEquals(PDType1Font.COURIER_BOLD(), getStandardType1Font(StandardType1Font.CURIER_BOLD));
        assertEquals(PDType1Font.COURIER_BOLD_OBLIQUE(), getStandardType1Font(StandardType1Font.CURIER_BOLD_OBLIQUE));
        assertEquals(PDType1Font.COURIER_OBLIQUE(), getStandardType1Font(StandardType1Font.CURIER_OBLIQUE));
        assertEquals(PDType1Font.HELVETICA(), getStandardType1Font(StandardType1Font.HELVETICA));
        assertEquals(PDType1Font.HELVETICA_BOLD(), getStandardType1Font(StandardType1Font.HELVETICA_BOLD));
        assertEquals(PDType1Font.HELVETICA_BOLD_OBLIQUE(),
                getStandardType1Font(StandardType1Font.HELVETICA_BOLD_OBLIQUE));
        assertEquals(PDType1Font.HELVETICA_OBLIQUE(), getStandardType1Font(StandardType1Font.HELVETICA_OBLIQUE));
        assertEquals(PDType1Font.TIMES_BOLD(), getStandardType1Font(StandardType1Font.TIMES_BOLD));
        assertEquals(PDType1Font.TIMES_BOLD_ITALIC(), getStandardType1Font(StandardType1Font.TIMES_BOLD_ITALIC));
        assertEquals(PDType1Font.TIMES_ITALIC(), getStandardType1Font(StandardType1Font.TIMES_ITALIC));
        assertEquals(PDType1Font.TIMES_ROMAN(), getStandardType1Font(StandardType1Font.TIMES_ROMAN));
        assertEquals(PDType1Font.SYMBOL(), getStandardType1Font(StandardType1Font.SYMBOL));
        assertEquals(PDType1Font.ZAPF_DINGBATS(), getStandardType1Font(StandardType1Font.ZAPFDINGBATS));
    }

    private PDFont findFontFor(String s) {
        try {
            return FontUtils.findFontFor(new PDDocument(), s, false, null);
        } finally {
            FontUtils.clearLoadedFontCache();
        }
    }

    private PDFont findBoldFontFor(String s) {
        try {
            return FontUtils.findFontFor(new PDDocument(), s, true, null);
        } finally {
            FontUtils.clearLoadedFontCache();
        }
    }

    @Test
    public void testCanDisplay() {
        assertTrue(canDisplay("Chuck", getStandardType1Font(StandardType1Font.HELVETICA)));
        assertFalse(canDisplay("कसौटी", getStandardType1Font(StandardType1Font.HELVETICA)));
        assertFalse(canDisplay("Chuck", null));
    }

    @Test
    public void testFindFontFor() {
        assertFindFontFor("ทดสอบ"); // thai
        assertFindFontFor("αυτό είναι ένα τεστ"); // greek
        assertFindFontFor("വീട്"); // malayalam
        assertFindFontFor("मानक"); // hindi
        assertFindFontFor("జ"); // telugu
        assertFindFontFor("উ"); // bengali
        assertFindFontFor("עברית"); // hebrew
        assertFindFontFor("latin ąćęłńóśźż"); // latin
        assertFindFontFor("\uFFFD \u2997"); // symbols
        assertFindFontFor("Newlines\nare\r\nignored"); // newlines
        assertFindFontFor("\u2984 \u2583 \u2738 ☗⦄✸▃ "); // symbols
        assertFindFontFor("ភាសាខ្មែរ"); // khmer
        assertFindFontFor("ጩ"); // ethiopic
        assertFindFontFor("پنجابی, ਪੰਜਾਬੀ"); // punjabi
        assertFindFontFor("தமிழ்"); // tamil
        assertFindFontFor("ગુજરાતી"); // gujarati
        assertFindFontFor("န\u103Aမာဘာသာ"); // myanmar
        assertFindFontFor("සිංහල"); // sinhalese
        assertFindFontFor("ᠮᠣᠩᠭᠣᠯ"); // mongolian
        assertFindFontFor("ಕನ್ನಡ"); // kannada
        assertFindFontFor("ଓଡ଼ିଆ ଭାଷା"); // oryia
        assertFindFontFor("ކުންފުނި"); // thaana
        assertFindFontFor("حبيبات"); // arabic
        assertFindFontFor("صباح الخير!"); // arabic with latin
        assertFindFontFor("Latin mixed with հայերէն"); // armenian
        assertFindFontFor("Zaino 【WW + 15】 ż"); // CJKPunct
        assertFindFontFor("Done ✓ → ★"); // symbols2
    }
    
    private void assertFindFontFor(String s) {
        assertEquals(findFontFor(s).getName(), "NotoSans");
        assertNotNull(findBoldFontFor(s));
    }
    
    private void assertFindBoldFontIsNotoSansBold(String s) {
        assertThat("For text: " + s, findBoldFontFor(s).getName(), is("NotoSans-Bold"));
    }

    @Test
    public void testFindFontForBold() {
        // has bold version, bold is returned
        assertFindBoldFontIsNotoSansBold("ทดสอบ"); // thai
        assertFindBoldFontIsNotoSansBold("αυτό είναι ένα τεστ"); // greek
        assertFindBoldFontIsNotoSansBold("വീട്"); // malayalam
        assertFindBoldFontIsNotoSansBold("मानक"); // hindi
        assertFindBoldFontIsNotoSansBold("జ"); // telugu
        assertFindBoldFontIsNotoSansBold("উ"); // bengali
        assertFindBoldFontIsNotoSansBold("עברית"); // hebrew
        assertFindBoldFontIsNotoSansBold("latin ąćęłńóśźż"); // latin
        //assertFindBoldFontIsNotoSansBold("\uFFFD \u2997"); // symbols
        assertFindBoldFontIsNotoSansBold("Newlines\nare\r\nignored"); // newlines
        //assertFindBoldFontIsNotoSansBold("\u2984 \u2583 \u2738 ☗⦄✸▃ "); // symbols
        assertFindBoldFontIsNotoSansBold("ភាសាខ្មែរ"); // khmer
        assertFindBoldFontIsNotoSansBold("ጩ"); // ethiopic
        assertFindBoldFontIsNotoSansBold("پنجابی, ਪੰਜਾਬੀ"); // punjabi
        assertFindBoldFontIsNotoSansBold("தமிழ்"); // tamil
        assertFindBoldFontIsNotoSansBold("ગુજરાતી"); // gujarati
        assertFindBoldFontIsNotoSansBold("န\u103Aမာဘာသာ"); // myanmar
        assertFindBoldFontIsNotoSansBold("සිංහල"); // sinhalese
        assertFindBoldFontIsNotoSansBold("ᠮᠣᠩᠭᠣᠯ"); // mongolian
        assertFindBoldFontIsNotoSansBold("ಕನ್ನಡ"); // kannada
        assertFindBoldFontIsNotoSansBold("ଓଡ଼ିଆ ଭାଷା"); // oryia
        assertFindBoldFontIsNotoSansBold("ކުންފުނި"); // thaana
        assertFindBoldFontIsNotoSansBold("حبيبات"); // arabic
        assertFindBoldFontIsNotoSansBold("Latin mixed with հայերէն"); // armenian
    }

    @Test
    public void fontForMultipleLanguagesInOneString() {
        assertNotNull(findFontFor(
                "န\u103Aမာဘာသာ සිංහල ગુજરાતી தமிழ் پنجابی, ਪੰਜਾਬੀ ਹਰਜੋਤ ਸਿੰਘ ភាសាខ្មែរጩ latin ąćęłńóśźż ทดสอบ വീട मानक हिन्दी ് జ উ ភាសាខ្មែរ  עברית")); // all in one
    }

    @Test
    public void roundTripWriteAndRead() throws TaskException, IOException {
        List<String> strings = Arrays.asList("ଓଡ଼ିଆଭାଷା", "ગુજરાતી ਪੰਜਾਬੀ தமிழ்", "සිංහල", "န\u103Aမာဘာသာ",
                "هذا هو كل الحق إلى اليسار", "123 יתימאה ןחבמ", "032 ציר הורמון הגדילה",
                "This is الحق  Mixed יתימאה ןחבמ",
                "ਹਰਜੋਤ ਸਿੰਘ ភាសាខ្មែរ latin ąćęłńóśźż ทดสอบ വീട मानक हिन्दी ് జ উ ☗⦄✸▃ ", "ציר הורמון הגדילה");

        for (String str : strings) {
            PDDocument doc = new PDDocument();
            PDPage page = new PDPage();
            
            PDFont font = getStandardType1Font(StandardType1Font.HELVETICA); 
            
            // position
            new PageTextWriter(doc).write(page, new Point(10, 10), str, font, 10.0d, Color.BLACK);
            
            // footer
            new PageTextWriter(doc).write(page, HorizontalAlign.LEFT, VerticalAlign.TOP, str, font, 10.0d, Color.BLACK);
            
            doc.addPage(page);
            
            try (PDDocumentHandler handler = new PDDocumentHandler(doc)) {
                File tmp = IOUtils.createTemporaryBuffer();
                handler.savePDDocument(tmp, NoEncryptionAtRest.INSTANCE);

                PDDocument doc2 = PDFParser.parse(SeekableSources.seekableSourceFrom(tmp));
                
                // position
                String text = new PdfTextExtractorByArea().extractTextFromArea(doc2.getPage(0),
                        new Rectangle(0, 0, 1000, 200));
                assertReadBack(str, text);
                
                // footer
                String text2 = new PdfTextExtractorByArea().extractTextFromArea(doc2.getPage(0),
                        new Rectangle(200, 0, 1000, 1000));
                assertReadBack(str, text);
            }
        }
    }

    // Text of complex scripts is shaped: it reads back in the order its glyphs are drawn (eg: a vowel sign drawn
    // before its consonant comes first), so for these only that the same characters come back is checked
    private void assertReadBack(String written, String read) {
        if (ComplexScripts.requiresShaping(written)) {
            // a mark that has no letter to go on is drawn on a dotted circle, as browsers do
            assertEquals(sorted(noWhitespace(written)), sorted(noWhitespace(read).replace("\u25CC", "")));
        } else {
            assertEquals(noWhitespace(written), noWhitespace(read));
        }
    }

    private String sorted(String in) {
        // decomposed: a letter and its nukta can come back as the one character that is both
        return java.text.Normalizer.normalize(in, java.text.Normalizer.Form.NFD).codePoints().sorted()
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString();
    }

    private String noWhitespace(String in) {
        return in.replaceAll("\\s", "");
    }

    @Test
    public void testFontOrFallbackPositive() {
        assertEquals(HELVETICA, fontOrFallback("Chuck", HELVETICA, new PDDocument()));
    }

    @Test
    public void testFontOrFallbackNegative() {
        assertNotNull(fontOrFallback("कसौटी", HELVETICA, new PDDocument()));
    }

    @Test
    public void testFontOrFallbackNotFoundFallback() {
        assertNull(fontOrFallback("\u1B2A\u1B35\u1B31\u1B29\u1B2E\u1B36, \u1B29\u1B32\u1B29\u1B2E\u1B36", HELVETICA,
                new PDDocument()));
    }

    @Test
    public void testCaching() {
        PDDocument doc = new PDDocument();
        PDFont expected = FontUtils.findFontFor(doc, "ทดสอบ");
        assertNotNull(expected);

        PDFont actual = FontUtils.findFontFor(doc, "ทด");
        assertSame(expected, actual, "Font is cached, same instance is returned");
    }

    @Test
    public void testCanDisplayThai() {
        assertThat(findFontFor("นี่คือการทดสอบ"), is(notNullValue()));
    }

    @Test
    public void canDisplayGeorgian() {
        assertNotNull(findFontFor("ქართული ენა"));
    }

    @Test
    public void testCanDisplayType0FontsThatDontThrow() throws TaskIOException, IOException {
        PDDocument doc = getTestDoc("pdf/2-up-sample.pdf");

        PDResources res = doc.getPage(0).getResources();
        PDFormXObject form = (PDFormXObject) res.getXObject(COSName.getPDFName("Form2"));
        PDResources formRes = form.getResources();
        PDFont font = formRes.getFont(COSName.getPDFName("F0"));

        assertThat(font.getName(), is("Arial-BoldMT"));
        assertThat(FontUtils.canDisplay("Redacted out :)", font), is(false));
    }

    @Test
    public void testLoadingFullFontFromSystemForSubsetFonts() throws TaskIOException, IOException {
        boolean isVerdanaAvailable = isFontAvailableOnSystem("Verdana");
        if (!isVerdanaAvailable) {
            return;
        }

        PDDocument doc = getTestDoc("pdf/subset-font.pdf");

        PDResources res = doc.getPage(0).getResources();
        PDFormXObject form = (PDFormXObject) res.getXObject(COSName.getPDFName("Xf1"));
        PDResources formRes = form.getResources();
        PDFont font = formRes.getFont(COSName.getPDFName("F1"));
        assertThat(font.getName(), is("PXAAAA+Verdana"));

        PDFont original = new FontUtils.FontSubsetting(font).loadOriginal(doc);
        // relies on Verdana font being present on the system
        assertThat(original.getName(), is("Verdana"));
    }

    private boolean isFontAvailableOnSystem(String name) {
        FontMapping<TrueTypeFont> result = FontMappers.instance().getTrueTypeFont(name, null);
        return result != null && !result.isFallback();
    }

    @Test
    public void resolveFontsWhenTextRepeats() {
        PDDocument doc = new PDDocument();
        List<TextWithFont> textAndFonts = FontUtils.resolveFonts("123α456α789", HELVETICA, doc);

        assertThat(textAndFonts.get(0).getFont().getName(), is("Helvetica"));
        assertThat(textAndFonts.get(0).getText(), is("123"));

        assertThat(textAndFonts.get(1).getFont().getName(), is(not("Helvetica")));
        assertThat(textAndFonts.get(1).getText(), is("α"));

        assertThat(textAndFonts.get(2).getFont().getName(), is("Helvetica"));
        assertThat(textAndFonts.get(2).getText(), is("456"));

        assertThat(textAndFonts.get(3).getFont().getName(), is(not("Helvetica")));
        assertThat(textAndFonts.get(3).getText(), is("α"));
    }

    @Test
    public void resolveFontsWhenSpaceIsNotSeparately() {
        PDDocument doc = new PDDocument();
        List<TextWithFont> textAndFonts = FontUtils.resolveFonts("ab cd", HELVETICA, doc);

        assertThat(textAndFonts.get(0).getFont().getName(), is("Helvetica"));
        assertThat(textAndFonts.get(0).getText(), is("ab cd"));
    }

    @Test
    public void resolveFontsWhenUnsupportedCharacters() {
        PDDocument doc = new PDDocument();
        List<TextWithFont> textAndFonts = FontUtils.resolveFonts("ab\uFE0Fcd", HELVETICA, doc);

        assertThat(textAndFonts.get(1).getFont(), is(nullValue()));
        assertThat(textAndFonts.get(1).getText(), is("\uFE0F"));

        assertThat(FontUtils.removeUnsupportedCharacters("ab \uFE0Fcd", doc), is("ab cd"));
    }

    @Test
    public void removeUnsupportedCharsDoesNotChangeStringForRTLLanguages() {
        PDDocument doc = new PDDocument();
        String text = "עברית";
        assertEquals(text, FontUtils.removeUnsupportedCharacters(text, doc));
    }

    @Test
    public void wrapping_Lines() throws TaskIOException {
        PDDocument doc = new PDDocument();
        List<String> lines = FontUtils.wrapLines(
                "This is a long line that cannot fit on a single line and could be wrapped", HELVETICA, 10, 191, doc);
        assertThat(lines,
                is(Arrays.asList("This is a long line that cannot fit on a", "single line and could be wrapped")));
    }

    @Test
    public void removingUnsupportedCharacters() {
        PDDocument doc = new PDDocument();
        String str = FontUtils.removeUnsupportedCharacters("ͷབཀྲ་ཤིས་བདེ་ལེགས།͵ͲͲͲ Text here SǦͳͻǦʹͳͲͻ4 and here", doc);
        assertThat(str, is("ͷ͵ͲͲͲ Text here SǦͳͻǦʹͳͲͻ4 and here"));
    }

    @Test
    public void wrapping_Lines_Without_Word_Break() throws TaskIOException {
        PDDocument doc = new PDDocument();
        List<String> lines = FontUtils.wrapLines(
                "This_is_a_long_line_that_cannot_fit_on_a_single_line_and_could_be_wrapped", HELVETICA, 10, 191, doc);
        assertThat(lines,
                is(Arrays.asList("This_is_a_long_line_that_cannot_fit_on_a-", "_single_line_and_could_be_wrapped")));
    }

    @Test
    public void wrapping_Lines_Without_Word_Break_Or_Other_Delimiters() throws TaskIOException {
        PDDocument doc = new PDDocument();
        List<String> lines = FontUtils.wrapLines("Thisisalonglinethatcannotfitonasinglelineandcouldbewrapped",
                HELVETICA, 10, 191, doc);
        assertThat(lines, is(Arrays.asList("Thisisalonglinethatcannotfitonasinglelinean-", "dcouldbewrapped")));
    }

    @Test
    public void wrapping_Lines_Words_Mixed_With_Super_Long_Words() throws TaskIOException {
        PDDocument doc = new PDDocument();
        List<String> lines = FontUtils.wrapLines("This is a long linethatcannotfitonasinglelineandcouldbe wrapped",
                HELVETICA, 10, 191, doc);
        assertThat(lines, is(Arrays.asList("This is a long linethatcannotfitonasingleline-", "andcouldbe wrapped")));
    }

    @Test
    public void wrappingLinesUnableToFindFont() {
        PDDocument doc = new PDDocument();
        assertThrows(UnsupportedTextException.class, () -> FontUtils.wrapLines(
                "This_is_a_long_line_that_cannot_fit_on_a_single_line_and_could_be_wrapped_བཀྲ་ཤིས་བདེ་ལེགས།", HELVETICA, 10, 191,
                doc));
    }

    @Test
    public void brokenFontWithZeroWidthLetters() throws TaskIOException, IOException {
        PDDocument doc = getTestDoc("pdf/font-with-zero-widths.pdf");
        PDFont font = doc.getPage(0).getResources().getFont(COSName.getPDFName("F1"));
        List<String> result = FontUtils.resolveTextFragments("FRIDA", font);
        assertThat(result, is(Arrays.asList("F", "RIDA")));

        FontUtils.assertEncodeDecodeSame(font, "FRIDA");
    }

    // shapes the text it is given, fails on "broken" and has nothing to say about any other text
    private static class SelfShapingHelvetica extends PDType1Font implements SelfShapingFont {
        private final ShapedText shaped;

        SelfShapingHelvetica(ShapedText shaped) throws IOException {
            super(PDType1Font.HELVETICA().getCOSObject());
            this.shaped = shaped;
        }

        @Override
        public ShapedText shape(String text) throws IOException {
            if ("broken".equals(text)) {
                throw new IOException("cannot be shaped");
            }
            return shaped.getText().equals(text) ? shaped : null;
        }
    }

    @Test
    public void thaiIsShapedWithAFontThatCanBeShaped() throws IOException {
        // the letter tho thahan with the tone mark mai ek, and with the vowel sara ii under that mark
        String letter = "\u0E17", vowel = "\u0E35", tone = "\u0E48";
        PDFont font = FontUtils.findFontFor(new PDDocument(), letter + vowel + tone);
        assertTrue(FontUtils.canShape(font));
        // not one of the scripts that have to be shaped: its text can stay in a font of the document
        assertFalse(ComplexScripts.requiresShaping(letter + vowel + tone));

        ShapedText onLetter = FontUtils.shape(letter + tone, font);
        ShapedText onVowel = FontUtils.shape(letter + vowel + tone, font);
        assertEquals(2, onLetter.getGlyphs().size());
        assertEquals(3, onVowel.getGlyphs().size());
        ShapedGlyph low = onLetter.getGlyphs().get(1), high = onVowel.getGlyphs().get(2);
        // the mark is not drawn on the vowel: the font has another glyph for it there, or puts it higher
        assertTrue(high.getGlyphId() != low.getGlyphId() || high.getY() > low.getY() + 50);
        // marks move nothing: the text is as wide as the letter
        assertEquals(font.getStringWidth(letter), onVowel.getWidth(), 1);
        // text that is not thai is written as before
        assertNull(FontUtils.shape("abc", font));
        // a font of a document cannot be shaped: thai is written with it one glyph per character
        assertNull(FontUtils.shape(letter + vowel + tone, HELVETICA));
    }

    @Test
    public void thaiIsWrappedAtItsSpacesAsBefore() throws TaskIOException, IOException {
        // "at", "time", "pier": words with marks, in a font that is shaped
        String text = "\u0E17\u0E35\u0E48 \u0E17\u0E35 \u0E17\u0E48\u0E32";
        PDDocument doc = new PDDocument();
        PDFont font = FontUtils.findFontFor(doc, text);
        double twoWords = FontUtils.getSimpleStringWidth("\u0E17\u0E35\u0E48 \u0E17\u0E35", font, 10);
        // a line of text that is shaped is one word to wrapLines: this one still breaks at a space
        assertEquals(Arrays.asList("\u0E17\u0E35\u0E48 \u0E17\u0E35", "\u0E17\u0E48\u0E32"),
                FontUtils.wrapLines(text, font, 10, twoWords + 1, doc));
    }

    @Test
    public void fontsThatShapeTheirOwnTextAreAskedForAnyText() throws IOException {
        ShapedText shaped = new ShapedText("ab", List.of(new ShapedGlyph(1, 0, 0, 0, 1), new ShapedGlyph(2, 500, 0, 1, 2)),
                1000);
        PDFont font = new SelfShapingHelvetica(shaped);

        // latin text, which no shaper is asked about
        assertSame(shaped, FontUtils.shape("ab", font));
        // text the font has nothing to say about is written as any other text
        assertNull(FontUtils.shape("cd", font));
        assertNull(FontUtils.shape(null, font));
        // text it fails on is not: the failure reaches the caller
        assertThrows(UncheckedIOException.class, () -> FontUtils.shape("broken", font));
        // devanagari: the font is the only one asked, not the shaper
        assertTrue(ComplexScripts.requiresShaping(HINDI));
        assertNull(FontUtils.shape(HINDI, font));
    }

    @Test
    public void marksDrawnOnALetterHaveNoWidthOfTheirOwn() throws IOException {
        // thai: the letter tho thahan, the vowel sara ii above it and the tone mark mai ek above the vowel
        String letter = "\u0E17", vowel = "\u0E35", tone = "\u0E48";
        PDFont font = FontUtils.findFontFor(new PDDocument(), letter + vowel + tone);
        assertNotNull(font);
        // the font draws the marks on the letter before them: they move nothing
        assertEquals(0, font.getStringWidth(vowel), 0);
        assertEquals(0, font.getStringWidth(tone), 0);
        assertTrue(font.getStringWidth(letter) > 0);

        // which is their width, also when a mark is measured by itself. It got the width of an average letter, as a
        // letter whose width is missing: written as a fragment of its own, it stood apart from its letter and moved
        // the rest of the line
        assertEquals(0, FontUtils.getUnshapedStringWidth(vowel, font, 10), 0);
        assertEquals(0, FontUtils.getUnshapedStringWidth(tone, font, 10), 0);
        assertEquals(0, FontUtils.getUnshapedStringWidth(vowel + tone, font, 10), 0);
        assertEquals(font.getStringWidth(letter) / 100, FontUtils.getUnshapedStringWidth(letter + vowel + tone, font, 10),
                0.001);
    }

    @Test
    public void textFragmentsUseTheWidthOfTheEncodedCharacterCode() throws TaskIOException, IOException {
        // a simple font with WinAnsiEncoding, /Widths for codes 32-255 and no /MissingWidth
        PDDocument doc = getTestDoc("pdf/font-winansi-no-missing-width.pdf");
        PDFont font = doc.getPage(0).getResources().getFont(COSName.getPDFName("F1"));

        // the right single quote U+2019 is code 146 in this font. Its code point is not a code of the font
        assertThat(font.encode("\u2019"), is(new byte[] { (byte) 146 }));
        assertThat(font.getWidth(146), is(222f));
        assertThat(font.getWidth(0x2019), is(0f));

        // the text is not split at the quote
        assertThat(FontUtils.resolveTextFragments("I\u2019ve kept", font), is(List.of("I\u2019ve kept")));
    }

    @Test
    public void vectorFontWithSpace() throws TaskIOException, IOException {
        PDDocument doc = getTestDoc("pdf/font-with-vector-font.pdf");
        PDFont font = doc.getPage(0).getResources().getFont(COSName.getPDFName("F1"));

        FontUtils.assertEncodeDecodeSame(font, "31 days");
        assertThat(FontUtils.canDisplaySpace(font), is(true));
        
        List<TextWithFont> result = FontUtils.resolveFonts("31 days", font, doc);
        assertThat(result.get(0).getText(), is("31 days"));
        assertThat(result.get(0).getFont(), is(font));
    }

    @Test
    public void fontBrokenCannotDisplayText() throws TaskIOException, IOException {
        PDDocument doc = getTestDoc("pdf/cidtype2_font.pdf");
        PDType0Font font = (PDType0Font)doc.getPage(0).getResources().getFont(COSName.getPDFName("F2"));
        
        assertThat(font.getName(), is("CAAAAA+Verdana"));
        assertTrue(font.getDescendantFont() instanceof PDCIDFontType2);

        assertThat(FontUtils.canDisplay("999", font), is(false));
        assertThat(FontUtils.canDisplaySpace(font), is(false));
        assertThat(FontUtils.areEncodeDecodeSame(font, "9999"), is(false));
    }

    @Test
    public void subsetFont() throws TaskIOException, IOException {
        PDDocument doc = getTestDoc("pdf/sample_docusign_doc.pdf");

        PDResources res = doc.getPage(0).getResources();
        PDFormXObject form = (PDFormXObject) res.getXObject(COSName.getPDFName("X1"));
        PDResources formRes = form.getResources();
        PDFont font = formRes.getFont(COSName.getPDFName("Tall_F"));
        assertThat(font.getName(), is("TCATHG+ArialMT"));

        assertThat(FontUtils.canDisplay("XYZ", font), is(false));
        assertThat(FontUtils.canDisplay("123", font), is(true));
    }

    // hindi: ह ि न ् द ी
    private static final String HINDI = "हिन्दी";

    @Test
    public void complexScriptsAreResolvedAWordAtATimeWithAFontThatCanBeShaped() {
        PDDocument doc = new PDDocument();
        // hindi mein abc
        List<TextWithFont> textAndFonts = FontUtils.resolveFonts(HINDI + " में abc", HELVETICA, doc);

        assertEquals(5, textAndFonts.size());
        assertThat(textAndFonts.get(0).getText(), is(HINDI));
        assertTrue(FontUtils.canShape(textAndFonts.get(0).getFont()));
        assertThat(textAndFonts.get(1).getText(), is(" "));
        assertThat(textAndFonts.get(1).getFont().getName(), is("Helvetica"));
        assertThat(textAndFonts.get(2).getText(), is("में"));
        assertSame(textAndFonts.get(0).getFont(), textAndFonts.get(2).getFont());
        assertThat(textAndFonts.get(3).getText(), is(" "));
        assertThat(textAndFonts.get(4).getText(), is("abc"));
        assertThat(textAndFonts.get(4).getFont().getName(), is("Helvetica"));
    }

    @Test
    public void complexScriptsAtTheEndAndAlone() {
        PDDocument doc = new PDDocument();
        List<TextWithFont> textAndFonts = FontUtils.resolveFonts("abc " + HINDI, HELVETICA, doc);
        assertEquals(2, textAndFonts.size());
        assertThat(textAndFonts.get(0).getText(), is("abc "));
        assertThat(textAndFonts.get(1).getText(), is(HINDI));

        textAndFonts = FontUtils.resolveFonts(HINDI, HELVETICA, doc);
        assertEquals(1, textAndFonts.size());
        assertThat(textAndFonts.get(0).getText(), is(HINDI));

        // danda is punctuation shared by scripts, it is not part of the word
        textAndFonts = FontUtils.resolveFonts(HINDI + "।", HELVETICA, doc);
        assertThat(textAndFonts.get(0).getText(), is(HINDI));
    }

    @Test
    public void complexScriptsAreNotWrittenWithFontsOfTheDocument() throws TaskException, IOException {
        // a document with hindi text, so with a subset font that has these glyphs
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            new PageTextWriter(doc).write(page, new Point(10, 10), HINDI, HELVETICA, 10d, Color.BLACK);
            doc.writeTo(out);
        }
        try (PDDocument doc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(out.toByteArray()))) {
            PDResources resources = doc.getPage(0).getResources();
            PDFont documentFont = null;
            for (COSName name : resources.getFontNames()) {
                if (resources.getFont(name) instanceof PDType0Font) {
                    documentFont = resources.getFont(name);
                }
            }
            assertNotNull(documentFont);
            assertFalse(FontUtils.canShape(documentFont));

            List<TextWithFont> textAndFonts = FontUtils.resolveFonts(HINDI, documentFont, doc);
            assertEquals(1, textAndFonts.size());
            assertTrue(FontUtils.canShape(textAndFonts.get(0).getFont()));
        }
    }

    @Test
    public void shapedTextIsNotSplitInFragmentsAndIsNarrower() throws IOException {
        PDDocument doc = new PDDocument();
        PDFont font = FontUtils.findFontFor(doc, HINDI);

        assertNotNull(FontUtils.shape(HINDI, font));
        assertNull(FontUtils.shape("abc", font));
        assertNull(FontUtils.shape(HINDI, HELVETICA));
        assertNull(FontUtils.shape(null, font));

        // the vowel signs have no width, they were written as fragments of their own
        assertThat(FontUtils.resolveTextFragments(HINDI, font), is(List.of(HINDI)));

        double shaped = FontUtils.getSimpleStringWidth(HINDI, font, 10);
        double unshaped = font.getStringWidth(HINDI) / 1000 * 10;
        assertTrue(shaped < unshaped, shaped + " < " + unshaped);
    }

    @Test
    public void wrappingLinesOfComplexScripts() throws TaskIOException {
        PDDocument doc = new PDDocument();
        // 5 words, some longer than 10 characters
        String text = "विश्वविद्यालय के "
                + "विद्यार्थियों का "
                + "प्रमाणपत्र";
        List<String> lines = FontUtils.wrapLines(text, HELVETICA, 10, 120, doc);

        assertTrue(lines.size() > 1);
        // broken at spaces only, nothing added
        assertEquals(text, String.join(" ", lines));
    }

    @Test
    public void wrappingAWordOfAComplexScriptThatIsWiderThanTheLine() throws TaskIOException {
        PDDocument doc = new PDDocument();
        // vishvavidyalaya
        String word = "विश्वविद्यालय";
        List<String> lines = FontUtils.wrapLines(word, HELVETICA, 10, 25, doc);

        assertTrue(lines.size() > 1);
        assertEquals(word, String.join("", lines));
        for (String line : lines) {
            // a line never starts with a vowel sign or a virama, and never ends with a virama
            int first = Character.getType(line.codePointAt(0));
            assertTrue(first != Character.NON_SPACING_MARK && first != Character.COMBINING_SPACING_MARK, line);
            assertFalse(line.endsWith("्"), line);
        }
    }

    // marhaban bikum: two arabic words
    private static final String MARHABAN = "\u0645\u0631\u062D\u0628\u0627";
    private static final String BIKUM = "\u0628\u0643\u0645";
    private static final String SALAM = "\u0633\u0644\u0627\u0645";

    private static List<String> textsOf(List<TextWithFont> parts) {
        return parts.stream().map(TextWithFont::getText).collect(java.util.stream.Collectors.toList());
    }

    @Test
    public void arabicIsShapedRightToLeft() throws IOException {
        PDDocument doc = new PDDocument();
        PDFont font = FontUtils.findFontFor(doc, SALAM);

        assertTrue(FontUtils.shape(SALAM, font).isRightToLeft());
        assertFalse(FontUtils.shape(HINDI, FontUtils.findFontFor(doc, HINDI)).isRightToLeft());
        // arabic digits are written left to right
        assertFalse(FontUtils.shape("\u0661\u0662\u0663", font).isRightToLeft());
        assertNull(FontUtils.shape(SALAM, HELVETICA));
        // joined, with a ligature: narrower than its letters one after the other
        assertTrue(FontUtils.getSimpleStringWidth(SALAM, font, 10) < font.getStringWidth(SALAM) / 100);
    }

    @Test
    public void arabicWordsAreRunsOfOneFontAndOneDirection() {
        PDDocument doc = new PDDocument();
        // with marks, and a line that stretches the word (tatweel)
        String vocalized = "\u0645\u064E\u0631\u0652\u062D\u064E\u0640\u0628\u064B\u0627";
        List<TextWithFont> parts = FontUtils.resolveFonts(vocalized + " " + BIKUM, HELVETICA, doc);
        assertThat(textsOf(parts), is(List.of(vocalized, " ", BIKUM)));
        assertTrue(FontUtils.canShape(parts.get(0).getFont()));

        // letters and arabic digits next to each other: written in different directions
        parts = FontUtils.resolveFonts(SALAM + "\u0661\u0662", HELVETICA, doc);
        assertThat(textsOf(parts), is(List.of(SALAM, "\u0661\u0662")));
    }

    @Test
    public void partsOfALineInTheOrderTheyAreDrawn() {
        PDDocument doc = new PDDocument();

        // nothing written right to left: same as resolveFonts
        assertThat(textsOf(FontUtils.resolveFontsInVisualOrder("abc " + HINDI, HELVETICA, doc)),
                is(textsOf(FontUtils.resolveFonts("abc " + HINDI, HELVETICA, doc))));

        // an arabic line: the first word is drawn last, on the right
        assertThat(textsOf(FontUtils.resolveFontsInVisualOrder(MARHABAN + " " + BIKUM, HELVETICA, doc)),
                is(List.of(BIKUM, " ", MARHABAN)));

        // a number and a latin name in an arabic line are read left to right, where they are in the line
        assertThat(textsOf(
                        FontUtils.resolveFontsInVisualOrder(MARHABAN + " Sejda BV " + BIKUM + " 2026", HELVETICA, doc)),
                is(List.of("2026", " ", BIKUM, " ", "Sejda BV", " ", MARHABAN)));

        // an arabic word in a latin line stays where it is
        assertThat(textsOf(FontUtils.resolveFontsInVisualOrder("abc " + SALAM + " def", HELVETICA, doc)),
                is(List.of("abc ", SALAM, " def")));

        // brackets around text written right to left are mirrored
        List<TextWithFont> parts = FontUtils.resolveFontsInVisualOrder("(" + SALAM + ")", HELVETICA, doc);
        assertThat(textsOf(parts), is(List.of("(", SALAM, ")")));
        assertTrue(parts.get(0).isVisual());
        assertFalse(parts.get(1).isVisual());
    }

    @Test
    public void directionMarksTellTheOrderAndAreNotDrawn() {
        PDDocument doc = new PDDocument();

        // the direction of a line is the one of its first letter, unless a mark says otherwise
        assertThat(textsOf(FontUtils.resolveFontsInVisualOrder("Sejda " + SALAM, HELVETICA, doc)),
                is(List.of("Sejda ", SALAM)));
        assertThat(textsOf(FontUtils.resolveFontsInVisualOrder("\u200FSejda " + SALAM, HELVETICA, doc)),
                is(List.of(SALAM, " ", "Sejda")));
        assertThat(textsOf(FontUtils.resolveFontsInVisualOrder("\u200E" + SALAM + " Sejda", HELVETICA, doc)),
                is(List.of(SALAM, " Sejda")));

        // also where they change nothing
        assertThat(textsOf(FontUtils.resolveFontsInVisualOrder("\u200ESejda", HELVETICA, doc)), is(List.of("Sejda")));
    }

    @Test
    public void hebrewIsNotShapedItComesInTheOrderItIsDrawn() {
        PDDocument doc = new PDDocument();
        // shalom olam
        List<TextWithFont> parts = FontUtils.resolveFontsInVisualOrder(
                "\u05E9\u05DC\u05D5\u05DD \u05E2\u05D5\u05DC\u05DD", HELVETICA, doc);

        assertThat(String.join("", textsOf(parts)), is("\u05DD\u05DC\u05D5\u05E2 \u05DD\u05D5\u05DC\u05E9"));
        for (TextWithFont part : parts) {
            assertTrue(part.isVisual());
            assertNull(FontUtils.shape(part));
        }
    }

    @Test
    public void arabicThatCannotBeShapedComesAsPresentationFormsInTheOrderTheyAreDrawn() {
        org.sejda.impl.sambox.component.shaping.TextShapers.set(null);
        try {
            PDDocument doc = new PDDocument();
            List<TextWithFont> parts = FontUtils.resolveFontsInVisualOrder(BIKUM + " 12", HELVETICA, doc);

            // 12, space, then meem final, kaf medial, beh initial
            assertThat(textsOf(parts), is(List.of("12", " ", "\uFEE2\uFEDC\uFE91")));
            assertFalse(parts.get(0).isVisual());
            assertTrue(parts.get(2).isVisual());
            assertNotNull(parts.get(2).getFont());
            assertNull(FontUtils.shape(parts.get(2)));
        } finally {
            org.sejda.impl.sambox.component.shaping.TextShapers.set(
                    org.sejda.impl.sambox.component.shaping.TextShapers.configured());
        }
    }
}
