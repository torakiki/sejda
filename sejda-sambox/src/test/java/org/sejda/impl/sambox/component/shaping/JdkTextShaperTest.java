/*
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
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package org.sejda.impl.sambox.component.shaping;

import org.apache.fontbox.ttf.CmapLookup;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sejda.impl.sambox.util.FontUtils;
import org.sejda.sambox.pdmodel.PDDocument;
import org.sejda.sambox.pdmodel.font.PDType0Font;
import org.sejda.sambox.pdmodel.font.shaping.ShapedGlyph;
import org.sejda.sambox.pdmodel.font.shaping.ShapedText;
import org.sejda.sambox.pdmodel.font.shaping.TextShaper;

import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class JdkTextShaperTest {

    // hindi: ह ि न ् द ी
    private static final String HINDI = "हिन्दी";
    // ksha, e, tra: 2 conjuncts and a vowel sign
    private static final String KSHETRA = "क्षेत्र";
    // aarthik: a reph and a vowel sign that both move
    private static final String AARTHIK = "आर्थिक";

    private PDDocument document;
    private PDType0Font font;
    private CmapLookup cmap;
    private final JdkTextShaper victim = new JdkTextShaper();

    @BeforeEach
    public void setUp() {
        document = new PDDocument();
        // the bundled font that covers most scripts
        font = (PDType0Font) FontUtils.findFontFor(document, HINDI);
        cmap = font.getCmapLookup();
    }

    @AfterEach
    public void tearDown() throws IOException {
        FontUtils.clearLoadedFontCache(document);
        document.close();
        TextShapers.set(TextShapers.configured());
    }

    private static List<Integer> glyphIds(ShapedText shaped) {
        return shaped.getGlyphs().stream().map(ShapedGlyph::getGlyphId).collect(Collectors.toList());
    }

    private boolean isGlyphOfACharacter(int glyphId) {
        List<Integer> codes = cmap.getCharCodes(glyphId);
        return codes != null && !codes.isEmpty();
    }

    @Test
    public void vowelSignIMovesBeforeItsConsonantAndConjunctsAreFormed() throws IOException {
        ShapedText shaped = victim.shape(HINDI, font);

        List<Integer> glyphs = glyphIds(shaped);
        // i, ha, half na, da, ii
        assertEquals(5, glyphs.size());
        assertEquals(cmap.getGlyphId(0x0939), glyphs.get(1));
        assertFalse(isGlyphOfACharacter(glyphs.get(2)));
        assertEquals(cmap.getGlyphId(0x0926), glyphs.get(3));
        // narrower than the 6 characters one after the other
        assertTrue(shaped.getWidth() < font.getStringWidth(HINDI));
        assertEquals(HINDI, shaped.getText());
    }

    @Test
    public void rephAndVowelSignBothMove() throws IOException {
        ShapedText shaped = victim.shape(AARTHIK, font);

        List<ShapedGlyph> glyphs = shaped.getGlyphs();
        // aa, i, tha, reph, ka
        assertEquals(5, glyphs.size());
        assertEquals(cmap.getGlyphId(0x0906), glyphs.get(0).getGlyphId());
        assertEquals(cmap.getGlyphId(0x0925), glyphs.get(2).getGlyphId());
        assertFalse(isGlyphOfACharacter(glyphs.get(3).getGlyphId()));
        assertEquals(cmap.getGlyphId(0x0915), glyphs.get(4).getGlyphId());
        // the reph is a mark over tha: it does not advance
        assertEquals(glyphs.get(4).getX(), glyphs.get(3).getX(), 1);
    }

    @Test
    public void clustersTellWhichCharactersAGlyphStandsFor() throws IOException {
        ShapedText shaped = victim.shape(KSHETRA, font);

        List<ShapedGlyph> glyphs = shaped.getGlyphs();
        assertEquals(3, glyphs.size());
        // ka + virama + ssa
        assertEquals(0, glyphs.get(0).getClusterStart());
        assertEquals(3, glyphs.get(0).getClusterEnd());
        // e
        assertEquals(3, glyphs.get(1).getClusterStart());
        assertEquals(4, glyphs.get(1).getClusterEnd());
        assertEquals(cmap.getGlyphId(0x0947), glyphs.get(1).getGlyphId());
        // ta + virama + ra
        assertEquals(4, glyphs.get(2).getClusterStart());
        assertEquals(7, glyphs.get(2).getClusterEnd());
    }

    @Test
    public void glyphsThatAreReorderedShareACluster() throws IOException {
        // i is drawn before ha
        ShapedText shaped = victim.shape(HINDI, font);
        assertEquals(0, shaped.getGlyphs().get(0).getClusterStart());
        assertEquals(0, shaped.getGlyphs().get(1).getClusterStart());
        assertEquals(2, shaped.getGlyphs().get(0).getClusterEnd());
        assertEquals(2, shaped.getGlyphs().get(2).getClusterStart());
    }

    @Test
    public void otherScripts() throws IOException {
        // tamil ko: the vowel sign has a part before and a part after ka
        ShapedText tamil = victim.shape("கொ", font);
        assertEquals(3, tamil.getGlyphs().size());
        assertEquals(cmap.getGlyphId(0x0B95), tamil.getGlyphs().get(1).getGlyphId());

        // bengali ki: i is drawn before ka
        ShapedText bengali = victim.shape("কি", font);
        assertEquals(2, bengali.getGlyphs().size());
        assertEquals(cmap.getGlyphId(0x0995), bengali.getGlyphs().get(1).getGlyphId());

        // telugu ksha: one conjunct for 3 characters
        ShapedText telugu = victim.shape("క్ష", font);
        assertTrue(telugu.getGlyphs().size() < 3);
    }

    @Test
    public void plainTextIsItsGlyphsOneAfterTheOther() throws IOException {
        ShapedText shaped = victim.shape("abc", font);

        assertEquals(3, shaped.getGlyphs().size());
        assertEquals(cmap.getGlyphId('a'), shaped.getGlyphs().get(0).getGlyphId());
        assertEquals(font.getStringWidth("abc"), shaped.getWidth(), 2);
        float x = 0;
        for (ShapedGlyph glyph : shaped.getGlyphs()) {
            assertEquals(x, glyph.getX(), 1);
            assertEquals(0, glyph.getY(), 0.001);
            x += font.getWidth(glyph.getGlyphId());
        }
    }

    @Test
    public void nullWhenTheFontDoesNotHaveACharacter() throws IOException {
        // private use
        assertNull(victim.shape("क\uE000", font));
    }

    @Test
    public void nullForFontsReadFromADocument() throws IOException {
        assertNull(victim.shape(HINDI, new PDType0Font(font.getCOSObject())));
    }

    @Test
    public void theJdkShaperIsTheDefault() throws IOException {
        assertTrue(TextShapers.get() instanceof JdkTextShaper);
        assertEquals(glyphIds(victim.shape(AARTHIK, font)), glyphIds(TextShapers.get().shape(AARTHIK, font)));
    }

    @Test
    public void shaperCanBeSet() {
        assertNotNull(FontUtils.shape(HINDI, font));

        TextShapers.set(null);
        assertNull(FontUtils.shape(HINDI, font));

        TextShaper custom = (text, f) -> victim.shape(text, f);
        TextShapers.set(custom);
        assertSame(custom, TextShapers.get());
        assertNotNull(FontUtils.shape(HINDI, font));
    }

    @Test
    public void aShaperThatFailsLeavesTheTextUnshaped() {
        TextShapers.set((text, f) -> {
            throw new IllegalStateException("fails");
        });
        assertNull(FontUtils.shape(HINDI, font));
    }

    @Test
    public void shaperFromSystemProperty() throws IOException {
        String previous = System.getProperty(TextShapers.SHAPER_PROPERTY);
        try {
            System.setProperty(TextShapers.SHAPER_PROPERTY, "none");
            assertNull(TextShapers.configured().shape(HINDI, font));

            System.setProperty(TextShapers.SHAPER_PROPERTY, "jdk");
            assertTrue(TextShapers.configured() instanceof JdkTextShaper);

            System.setProperty(TextShapers.SHAPER_PROPERTY, "unknown");
            assertTrue(TextShapers.configured() instanceof JdkTextShaper);
        } finally {
            if (previous == null) {
                System.clearProperty(TextShapers.SHAPER_PROPERTY);
            } else {
                System.setProperty(TextShapers.SHAPER_PROPERTY, previous);
            }
        }
    }

    // beh three times: the same letter in its initial, medial and final form
    private static final String BEH_BEH_BEH = "\u0628\u0628\u0628";
    // salam: seen, lam, alef, meem
    private static final String SALAM = "\u0633\u0644\u0627\u0645";

    @Test
    public void arabicLettersJoinAndComeInTheOrderTheyAreDrawn() throws IOException {
        ShapedText shaped = victim.shape(BEH_BEH_BEH, font, true);

        assertTrue(shaped.isRightToLeft());
        List<ShapedGlyph> glyphs = shaped.getGlyphs();
        assertEquals(3, glyphs.size());
        // three forms of the letter, none is the letter by itself
        assertEquals(3, glyphIds(shaped).stream().distinct().count());
        assertFalse(glyphIds(shaped).contains(cmap.getGlyphId(0x0628)));
        // drawn from left to right: the last letter of the text first
        for (int i = 0; i < 3; i++) {
            assertEquals(2 - i, glyphs.get(i).getClusterStart());
            assertEquals(3 - i, glyphs.get(i).getClusterEnd());
        }
        assertTrue(glyphs.get(0).getX() < glyphs.get(1).getX());
        assertTrue(glyphs.get(1).getX() < glyphs.get(2).getX());
        assertEquals(BEH_BEH_BEH, shaped.getText());
    }

    @Test
    public void arabicLigatureIsOneClusterForItsLetters() throws IOException {
        ShapedText shaped = victim.shape(SALAM, font, true);

        // meem, lam and alef together, seen
        List<ShapedGlyph> glyphs = shaped.getGlyphs();
        assertEquals(3, glyphs.size());
        assertEquals(3, glyphs.get(0).getClusterStart());
        assertEquals(1, glyphs.get(1).getClusterStart());
        assertEquals(3, glyphs.get(1).getClusterEnd());
        assertEquals(0, glyphs.get(2).getClusterStart());
        // narrower than its 4 letters one after the other
        assertTrue(shaped.getWidth() < font.getStringWidth(SALAM));
    }

    @Test
    public void arabicMarksArePositionedOverTheirLetters() throws IOException {
        // beh, fatha (above), beh, kasra (below)
        ShapedText shaped = victim.shape("\u0628\u064E\u0628\u0650", font, true);

        List<ShapedGlyph> glyphs = shaped.getGlyphs();
        assertEquals(4, glyphs.size());
        // every character has its glyph, a mark does not make the text wider
        assertEquals(4, glyphs.stream().map(ShapedGlyph::getClusterStart).distinct().count());
        assertEquals(victim.shape("\u0628\u0628", font, true).getWidth(), shaped.getWidth(), 1);
    }

    @Test
    public void directionIsLeftToRightUnlessAsked() throws IOException {
        assertFalse(victim.shape(HINDI, font).isRightToLeft());
        assertFalse(victim.shape(HINDI, font, false).isRightToLeft());
        assertEquals(glyphIds(victim.shape(HINDI, font)), glyphIds(victim.shape(HINDI, font, false)));
    }

    @Test
    public void shapersThatOnlyShapeLeftToRightLeaveArabicUnshaped() {
        assertTrue(FontUtils.shape(SALAM, font).isRightToLeft());

        TextShapers.set((text, f) -> victim.shape(text, f));
        assertNull(FontUtils.shape(SALAM, font));
        assertNotNull(FontUtils.shape(HINDI, font));
    }
}
