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

import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.Point2D;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

import org.apache.fontbox.ttf.TrueTypeFont;
import org.sejda.sambox.pdmodel.font.PDCIDFont;
import org.sejda.sambox.pdmodel.font.PDCIDFontType2;
import org.sejda.sambox.pdmodel.font.PDType0Font;
import org.sejda.sambox.pdmodel.font.shaping.ShapedGlyph;
import org.sejda.sambox.pdmodel.font.shaping.ShapedText;
import org.sejda.sambox.pdmodel.font.shaping.TextShaper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shapes text with the text layout of the JDK, which is HarfBuzz: the same engine browsers use, so the glyphs and
 * their positions are those the user saw when typing the text. It covers all the scripts HarfBuzz does, substitutions
 * (GSUB) and positioning (GPOS), written left to right (Devanagari etc) or right to left (Arabic etc).
 * <p>
 * The font is handed to the JDK as the bytes of the font program, so the glyph ids it returns are those of the font
 * we embed. It needs the java.desktop module and its native font libraries. When they are missing, or a font cannot
 * be loaded, it returns null and the text is written unshaped.
 */
public class JdkTextShaper implements TextShaper {

    private static final Logger LOG = LoggerFactory.getLogger(JdkTextShaper.class);

    // glyph space: positions come back in thousandths of the font size
    private static final float SIZE = 1000f;
    // glyph codes the JDK uses for characters that are not drawn (joiners, variation selectors)
    private static final int INVISIBLE_GLYPH = 0xFFFF;
    private static final int DELETED_GLYPH = 0xFFFE;

    private final FontRenderContext context = new FontRenderContext(null, true, true);
    private final Map<TrueTypeFont, Optional<Font>> fonts = Collections.synchronizedMap(new WeakHashMap<>());
    private volatile boolean unavailable = false;

    @Override
    public ShapedText shape(String text, PDType0Font font) throws IOException {
        return shape(text, font, false);
    }

    @Override
    public ShapedText shape(String text, PDType0Font font, boolean rightToLeft) throws IOException {
        if (unavailable || text.isEmpty() || font.getCmapLookup() == null || font.isVertical()) {
            return null;
        }
        TrueTypeFont ttf = trueTypeFontOf(font);
        if (ttf == null) {
            return null;
        }
        try {
            Font awtFont = awtFontOf(ttf);
            if (awtFont == null) {
                return null;
            }
            return shape(text, awtFont, ttf.getNumberOfGlyphs(), rightToLeft);
        } catch (LinkageError | InternalError | java.awt.HeadlessException e) {
            // no font libraries in this runtime (eg: a trimmed JDK), or they fail: do not try again
            unavailable = true;
            LOG.warn("Text shaping with the JDK is not available", e);
            return null;
        } catch (RuntimeException e) {
            LOG.warn("Text shaping with the JDK failed for " + font.getName(), e);
            return null;
        }
    }

    private ShapedText shape(String text, Font font, int numberOfGlyphs, boolean rightToLeft) {
        char[] chars = text.toCharArray();
        GlyphVector vector = font.layoutGlyphVector(context, chars, 0, chars.length,
                rightToLeft ? Font.LAYOUT_RIGHT_TO_LEFT : Font.LAYOUT_LEFT_TO_RIGHT);

        int count = vector.getNumGlyphs();
        List<int[]> clusters = new ArrayList<>();
        List<Integer> glyphIds = new ArrayList<>();
        List<Point2D> positions = new ArrayList<>();
        List<int[]> clusterOfGlyph = new ArrayList<>();
        // glyphs come in the order they are drawn, from left to right. For text written right to left that is
        // from the end of the text: they are gone through backwards, to find the clusters in the order of the text
        for (int n = 0; n < count; n++) {
            int i = rightToLeft ? count - 1 - n : n;
            int glyphId = vector.getGlyphCode(i);
            if (glyphId == INVISIBLE_GLYPH || glyphId == DELETED_GLYPH) {
                continue;
            }
            if (glyphId <= 0 || glyphId >= numberOfGlyphs) {
                // 0: the font does not have the character. Above the glyphs of the font: the JDK took the glyph
                // from another font
                return null;
            }
            int charIndex = vector.getGlyphCharIndex(i);
            if (charIndex < 0 || charIndex >= chars.length) {
                return null;
            }
            // clusters are in the order of the text. A glyph that belongs to an earlier part of the text than the
            // previous ones merges them into one cluster
            int[] cluster = new int[] { charIndex, 0 };
            while (!clusters.isEmpty() && clusters.get(clusters.size() - 1)[0] >= charIndex) {
                int[] merged = clusters.remove(clusters.size() - 1);
                for (int j = 0; j < clusterOfGlyph.size(); j++) {
                    if (clusterOfGlyph.get(j) == merged) {
                        clusterOfGlyph.set(j, cluster);
                    }
                }
            }
            clusters.add(cluster);
            glyphIds.add(glyphId);
            positions.add(vector.getGlyphPosition(i));
            clusterOfGlyph.add(cluster);
        }
        if (glyphIds.isEmpty()) {
            return null;
        }
        // a cluster ends where the next one starts, the first one starts with the text
        clusters.get(0)[0] = 0;
        for (int i = 0; i < clusters.size(); i++) {
            clusters.get(i)[1] = i + 1 < clusters.size() ? clusters.get(i + 1)[0] : chars.length;
        }

        List<ShapedGlyph> glyphs = new ArrayList<>(glyphIds.size());
        for (int i = 0; i < glyphIds.size(); i++) {
            Point2D position = positions.get(i);
            int[] cluster = clusterOfGlyph.get(i);
            // y grows downwards for the JDK
            glyphs.add(new ShapedGlyph(glyphIds.get(i), (float) position.getX(), (float) -position.getY(), cluster[0],
                    cluster[1]));
        }
        if (rightToLeft) {
            // back in the order they are drawn
            Collections.reverse(glyphs);
        }
        float width = (float) vector.getGlyphPosition(count).getX();
        return new ShapedText(text, glyphs, width, rightToLeft);
    }

    private static TrueTypeFont trueTypeFontOf(PDType0Font font) {
        PDCIDFont descendant = font.getDescendantFont();
        if (descendant instanceof PDCIDFontType2 type2) {
            return type2.getTrueTypeFont();
        }
        return null;
    }

    private Font awtFontOf(TrueTypeFont ttf) {
        return fonts.computeIfAbsent(ttf, f -> {
            try (InputStream data = f.getOriginalData()) {
                return Optional.of(Font.createFont(Font.TRUETYPE_FONT, data).deriveFont(SIZE));
            } catch (FontFormatException | IOException e) {
                LOG.warn("Font cannot be loaded for text shaping with the JDK", e);
                return Optional.empty();
            }
        }).orElse(null);
    }
}
