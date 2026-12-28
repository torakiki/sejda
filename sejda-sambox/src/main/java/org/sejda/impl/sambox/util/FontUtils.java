/*
 * Copyright 2015 by Andrea Vacondio (andrea.vacondio@gmail.com).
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

import org.apache.commons.lang3.StringUtils;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.sejda.commons.util.IOUtils;
import org.sejda.impl.sambox.component.TextWithFont;
import org.sejda.impl.sambox.component.font.FallbackFontsProvider;
import org.sejda.impl.sambox.component.shaping.SelfShapingFont;
import org.sejda.impl.sambox.component.shaping.TextShapers;
import org.sejda.model.exception.TaskIOException;
import org.sejda.model.exception.UnsupportedTextException;
import org.sejda.model.pdf.StandardType1Font;
import org.sejda.model.pdf.font.FontResource;
import org.sejda.model.pdf.font.Type0FontsProvider;
import org.sejda.sambox.cos.COSBase;
import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.cos.COSStream;
import org.sejda.sambox.pdmodel.PDDocument;
import org.sejda.sambox.pdmodel.common.PDRectangle;
import org.sejda.sambox.pdmodel.font.*;
import org.sejda.sambox.pdmodel.font.shaping.ComplexScripts;
import org.sejda.sambox.pdmodel.font.shaping.ShapedText;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.geom.GeneralPath;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.text.Bidi;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static java.util.Objects.isNull;
import static java.util.Objects.nonNull;
import static java.util.Optional.ofNullable;
import static java.util.stream.StreamSupport.stream;
import static org.sejda.commons.util.RequireUtils.requireNotNullArg;
import static org.sejda.sambox.util.BidiUtils.visualToLogical;

/**
 * Utility to map from Sejda font definition to PDFBox.
 *
 * @author Andrea Vacondio
 */
public final class FontUtils {

    private static final Logger LOG = LoggerFactory.getLogger(FontUtils.class);

    private static final Pattern DIRECTION_CONTROLS = Pattern.compile(
            "[\\u061C\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069]");

    private FontUtils() {
        // hide
    }

    public static final FontResource[] TYPE0FONTS;

    static {
        TYPE0FONTS = stream(ServiceLoader.load(Type0FontsProvider.class).spliterator(), false)
                .flatMap(p -> p.getFonts().stream()).sorted(Comparator.comparingInt(FontResource::priority))
                .toArray(FontResource[]::new);
    }
    
    public static final List<FallbackFontsProvider> FALLBACK_FONTS_PROVIDERS = stream(ServiceLoader.load(FallbackFontsProvider.class).spliterator(), false)
            .sorted(Comparator.comparingInt(FallbackFontsProvider::getPriority)).collect(Collectors.toList());

    /**
     * Mapping between Sejda and PDFBox standard type 1 fonts implementation
     *
     * @param st1Font
     * @return the PDFBox font.
     */
    public static PDType1Font getStandardType1Font(StandardType1Font st1Font) {
        return switch (st1Font){
            case TIMES_ROMAN -> PDType1Font.TIMES_ROMAN();
            case TIMES_BOLD -> PDType1Font.TIMES_BOLD();
            case TIMES_ITALIC -> PDType1Font.TIMES_ITALIC();
            case TIMES_BOLD_ITALIC -> PDType1Font.TIMES_BOLD_ITALIC();
            case HELVETICA -> PDType1Font.HELVETICA();
            case HELVETICA_BOLD -> PDType1Font.HELVETICA_BOLD();
            case HELVETICA_OBLIQUE -> PDType1Font.HELVETICA_OBLIQUE();
            case HELVETICA_BOLD_OBLIQUE -> PDType1Font.HELVETICA_BOLD_OBLIQUE();
            case CURIER -> PDType1Font.COURIER();
            case CURIER_BOLD -> PDType1Font.COURIER_BOLD();
            case CURIER_OBLIQUE -> PDType1Font.COURIER_OBLIQUE();
            case CURIER_BOLD_OBLIQUE -> PDType1Font.COURIER_BOLD_OBLIQUE();
            case SYMBOL -> PDType1Font.SYMBOL();
            case ZAPFDINGBATS -> PDType1Font.ZAPF_DINGBATS();
        };
    }

    /**
     * Checks the text can be written with the given font, find a fallback font otherwise
     */
    public static PDFont fontOrFallback(String text, PDFont font, PDDocument document) {
        if (!canDisplay(text, font)) {
            PDFont fallback = findFontFor(document, text, isBold(font), font);
            String fallbackName = fallback == null ? null : fallback.getName();
            LOG.debug("Text '{}' cannot be written with font {}, using fallback {}", text, font.getName(),
                    fallbackName);
            return fallback;
        }
        return font;
    }

    // caches fonts, PER DOCUMENT
    // has no auto-magical way to clear the cache when doc processing is done
    // if you use this in a long lived process, call the cache clear method to avoid leaking memory
    // if we get some issue we could consider something like com.twelvemonkeys.util.WeakWeakMap<K, V>
    private static Map<PDDocument, Map<String, PDFont>> loadedFontCache = new HashMap<>();

    public static void clearLoadedFontCache() {
        loadedFontCache.clear();
    }

    public static void clearLoadedFontCache(PDDocument document) {
        loadedFontCache.remove(document);
    }

    public static final String REMARK_FROM_SEJDA_FONT_RESOURCE = "FromSejdaFontResource";
    public static PDFont loadFont(PDDocument document, FontResource font) {
        if (!loadedFontCache.containsKey(document)) {
            loadedFontCache.put(document, new HashMap<>());
        }

        Map<String, PDFont> docCache = loadedFontCache.get(document);
        if (docCache.containsKey(font.getResource())) {
            return docCache.get(font.getResource());
        }

        try (InputStream in = font.getFontStream()) {
            PDType0Font loaded = PDType0Font.load(document, in);
            // mark this font as loaded from a sejda font resource
            loaded.getTransientMetadata().put(REMARK_FROM_SEJDA_FONT_RESOURCE, "true");
            
            LOG.trace("Loaded font {}", loaded.getName());
            docCache.put(font.getResource(), loaded);
            return loaded;
        } catch (IOException e) {
            LOG.warn("Failed to load font " + font, e);
            return null;
        }
    }

    public static PDFont findFontFor(PDDocument document, String text) {
        return findFontFor(document, text, false, null);
    }

    /**
     * @param document
     * @param text
     * @return a font capable of displaying the given string or null
     */
    public static PDFont findFontFor(PDDocument document, String text, boolean bold, PDFont originalFont) {
        // ask the fallback font providers first
        for(FallbackFontsProvider provider: FALLBACK_FONTS_PROVIDERS) {
            PDFont fallback = provider.findFallbackFont(originalFont, document, text, bold);
            if(fallback != null) {
                LOG.debug("Found suitable font {} to display '{}', via provider {}", fallback.getName(), text, provider.getClass().getName());
                return fallback;
            }
        }

        PDFont firstPartialMatch = null;
        for (FontResource font : TYPE0FONTS) {
            PDFont loaded = loadFont(document, font);
            if (canDisplay(text, loaded)) {
                firstPartialMatch = loaded;
                LOG.debug("Found suitable font {} to display '{}'", loaded, text);

                // match on style? great, return it
                // otherwise continue and fallback to this font if no exact style match is found in the end 
                if (isBold(loaded) == bold) {
                    return loaded;    
                }
            }
        }
        return firstPartialMatch;
    }

    /**
     * @param text
     * @return true if given text contains only unicode whitespace characters
     */
    public static boolean isOnlyWhitespace(String text) {
        return text.replaceAll("\\p{Zs}", "").length() == 0;
    }

    /**
     * Removes all unicode whitespace characters from the input string
     *
     * @param text
     * @return the resulting string
     */
    public static String removeWhitespace(String text) {
        return text.replaceAll("\\p{Zs}", "").replaceAll("\\r\\n", "").replaceAll("\\n", "");
    }

    public static boolean canDisplaySpace(PDFont font) {
        try {
            String text = " ";
            
            // try encode
            var encoded = font.encode(text);

            // see if width is non zero
            if(font.getStringWidth(text) <= 0) {
                return false;
            }

            // make sure the displayed text is the same as the input, eg: no cmap gibberish issues
            return areEncodeDecodeSame(font, text, encoded);
        } catch (IllegalArgumentException | IOException | UnsupportedOperationException | NullPointerException e) {
            // Nope
        }
        return false;
    }

    /**
     * @return true if the given font can display the given text. IMPORTANT: Ignores all whitespace in text.
     */
    public static boolean canDisplay(String text, PDFont font) {
        return canDisplayString(removeWhitespace(text), font);
    }

    private static boolean canDisplayString(String text, PDFont font) {
        if (font == null)
            return false;

        // LOG.debug("Can display '{}' using {}?", text, font);

        try {
            // remove all whitespace characters and check only if those can be written using the font
            byte[] encoded = font.encode(text);
            int[] cid2gid = null;
            
            if(font instanceof PDType0Font type0Font) {
                try {
                    cid2gid = readCIDToGIDMap(type0Font.getDescendantFont());
                } catch (Exception e){
                    LOG.warn("Exception reading CIDToGIDMap: " + e.getMessage());
                }
            }

            if (font instanceof PDVectorFont vectorFont) {
                InputStream in = new ByteArrayInputStream(encoded);
                while (in.available() > 0) {
                    int code = font.readCode(in);

                    // LOG.debug("Read codePoint {}", code);

                    GeneralPath path = vectorFont.getPath(code);
                    // if(path != null) {
                    // LOG.debug("GeneralPath is {} for '{}' (code = {}, font = {})", path.getBounds2D(), new String(Character.toChars(code)), code, font.getName());
                    // }

                    if (path == null || path.getBounds2D().getWidth() == 0) {
                        return false;
                    }
                    
                    if (cid2gid != null && code < cid2gid.length && cid2gid[code] == 0) {
                        return false;
                    }
                }
            }

            // make sure the displayed text is the same as the input, eg: no cmap gibberish issues
            // fonts loaded from sejda font resources are trusted
            if(!"true".equals(font.getTransientMetadata().get(REMARK_FROM_SEJDA_FONT_RESOURCE))) {
                return areEncodeDecodeSame(font, text, encoded);
            }

            return true;
        } catch (IllegalArgumentException | IOException | UnsupportedOperationException | NullPointerException e) {
            // LOG.debug("Cannot display text with font", e);
        }
        return false;
    }

    private static int[] readCIDToGIDMap(PDCIDFont font) throws IOException
    {
        int[] cid2gid = null;
        COSDictionary dict = font.getCOSObject();
        COSBase map = dict.getDictionaryObject(COSName.CID_TO_GID_MAP);
        if (map instanceof COSStream)
        {
            COSStream stream = (COSStream) map;

            InputStream in = stream.getUnfilteredStream();
            byte[] mapAsBytes = IOUtils.toByteArray(in);
            IOUtils.closeQuietly(in);
            
            int numberOfInts = mapAsBytes.length / 2;
            cid2gid = new int[numberOfInts];
            int offset = 0;
            for (int index = 0; index < numberOfInts; index++)
            {
                int gid = (mapAsBytes[offset] & 0xff) << 8 | mapAsBytes[offset + 1] & 0xff;
                cid2gid[index] = gid;
                offset += 2;
            }
        }
        return cid2gid;
    }

    public static double calculateBBoxHeight(String text, PDFont font) {
        requireNotNullArg(font, "Font cannot be null");
        double maxHeight = 0;
        try {
            InputStream in = new ByteArrayInputStream(font.encode(text));
            while (in.available() > 0) {
                int code = font.readCode(in);
                if (font instanceof PDType3Font) {
                    maxHeight = Math.max(maxHeight,
                            ofNullable(((PDType3Font) font).getCharProc(code)).map(PDType3CharProc::getGlyphBBox)
                                    .map(PDRectangle::toGeneralPath).map(p -> p.getBounds2D().getHeight()).orElse(0d));
                } else if (font instanceof PDVectorFont) {
                    maxHeight = Math.max(maxHeight,
                            ofNullable(((PDVectorFont) font).getPath(code)).map(p -> p.getBounds2D().getHeight())
                                    .orElse(0d));
                } else if (font instanceof PDSimpleFont simpleFont) {
                    String name = ofNullable(simpleFont.getEncoding()).map(e -> e.getName(code)).orElse(null);
                    if (nonNull(name)) {
                        maxHeight = Math.max(maxHeight, simpleFont.getPath(name).getBounds2D().getHeight());
                    }
                }
            }
        } catch (IOException e) {
            LOG.warn("An error occurred while calculating the highest glyph bbox", e);
        }
        return maxHeight;
    }

    public static boolean isBold(PDFont font) {
        if(font.getName() == null) {
            return false;
        }
        
        String lowercasedName = font.getName().toLowerCase();
        return lowercasedName.contains("bold");
    }

    public static boolean isItalic(PDFont font) {
        if(font.getName() == null) {
            return false;
        }
        
        String lowercasedName = font.getName().toLowerCase();
        return lowercasedName.contains("italic") || lowercasedName.contains("oblique");
    }

    /**
     * Helper for subset fonts. Determines if a font is subset, computes original font name. Provides methods for loading the original full font from the system, if available, or
     * loading a fallback font.
     */
    public static class FontSubsetting {
        public final String fontName;
        public final boolean isSubset;
        public final PDFont subsetFont;

        public FontSubsetting(PDFont subsetFont) {
            this.subsetFont = subsetFont;

            // is it a subset font? ABCDEF+Verdana
            String fontName = StringUtils.trimToEmpty(subsetFont.getName());
            String[] fontNameFragments = fontName.split("\\+");

            if (fontNameFragments.length == 2 && fontNameFragments[0].length() == 6) {
                this.isSubset = true;
                this.fontName = fontNameFragments[1];
            } else {
                this.isSubset = false;
                this.fontName = null;
            }
        }

        public PDFont loadOriginalOrSimilar(PDDocument document) {
            PDFont original = loadOriginal(document);
            if (original == null) {
                return loadSimilar(document);
            }
            return original;
        }

        /**
         * Tries to load the original full font from the system
         */
        public PDFont loadOriginal(PDDocument document) {
            String lookupName = fontName.replace("-", " ");

            LOG.debug("Searching the system for a font matching name '{}'", lookupName);

            FontMapping<TrueTypeFont> fontMapping = FontMappers.instance().getTrueTypeFont(lookupName, null);
            if (fontMapping != null && fontMapping.getFont() != null && !fontMapping.isFallback()) {
                TrueTypeFont mappedFont = fontMapping.getFont();

                try {
                    LOG.debug("Original font available on the system: {}", fontName);
                    return PDType0Font.load(document, mappedFont.getOriginalData());
                } catch (IOException ioe) {
                    LOG.warn("Failed to load font from system", ioe);
                    try {
                        mappedFont.close();
                    } catch (IOException e) {
                        LOG.warn("Failed closing font", e);
                    }
                }
            }

            return null;
        }

        /**
         * Tries to load a similar full font from the system
         */
        public PDFont loadSimilar(PDDocument document) {
            String lookupName = fontName.replace("-", " ");

            // Eg: Arial-BoldMT
            PDFontDescriptor descriptor = new PDFontDescriptor(new COSDictionary());
            descriptor.setFontName(fontName.split("-")[0]);
            descriptor.setForceBold(FontUtils.isBold(subsetFont));
            descriptor.setItalic(FontUtils.isItalic(subsetFont));

            LOG.debug(
                    "Searching the system for a font matching name '{}' and description [name:{}, bold:{}, italic:{}]",
                    lookupName, descriptor.getFontName(), descriptor.isForceBold(), descriptor.isItalic());

            FontMapping<TrueTypeFont> fontMapping = FontMappers.instance().getTrueTypeFont(lookupName, descriptor);
            if (fontMapping != null && fontMapping.getFont() != null) {
                TrueTypeFont mappedFont = fontMapping.getFont();

                try {
                    if (fontMapping.isFallback()) {
                        LOG.debug("Fallback font available on the system: {} (for {})", mappedFont.getName(), fontName);
                    } else {
                        LOG.debug("Original font available on the system: {}", fontName);
                    }

                    return PDType0Font.load(document, mappedFont.getOriginalData());
                } catch (IOException ioe) {
                    LOG.warn("Failed to load font from system", ioe);
                    try {
                        mappedFont.close();
                    } catch (Exception e) {
                        LOG.warn("Failed closing font", e);
                    }
                }
            }

            return null;
        }
    }

    /**
     * Wraps the given text on multiple lines, if it does not fit within the given maxWidth It will try to determine if all text can be written with given font and find a fallback
     * for parts that are not supported.
     */
    public static List<String> wrapLines(String rawLabel, PDFont font, float fontSize, double maxWidth,
            PDDocument document) throws TaskIOException {
        List<String> lines = new ArrayList<>();

        String label = org.sejda.commons.util.StringUtils.normalizeWhitespace(rawLabel);

        StringBuilder currentString = new StringBuilder();
        double currentWidth = 0;

        List<TextWithFont> resolvedStringsToFonts = FontUtils.resolveFonts(label, font, document);

        for (TextWithFont stringAndFont : resolvedStringsToFonts) {
            try {

                PDFont resolvedFont = stringAndFont.getFont();
                String resolvedLabel = stringAndFont.getText();

                if (isNull(resolvedFont)) {
                    throw new UnsupportedTextException(
                            "Unable to find suitable font for string \"" + resolvedLabel + "\"",
                            resolvedLabel);
                }

                // text that is shaped is not split into words: resolveFonts() returns it a word at a time. Not the
                // text that is only shaped when its font can be (thai), which comes with its spaces
                boolean shaped = ComplexScripts.requiresShaping(resolvedLabel) && nonNull(
                        shape(resolvedLabel, resolvedFont));
                String[] words = shaped ? new String[] { resolvedLabel } : visualToLogical(resolvedLabel).split("(?<=\\b)");
                for (String word : words) {
                    double textWidth = getSimpleStringWidth(word, resolvedFont, fontSize);

                    if (shaped && textWidth > maxWidth) {
                        // a word wider than the line: break it between syllables, never inside one. No hyphen
                        // is added, these scripts do not use one
                        for (String syllable : syllables(word)) {
                            double syllableWidth = getSimpleStringWidth(syllable, resolvedFont, fontSize);
                            if (currentWidth + syllableWidth > maxWidth && currentString.length() > 0) {
                                lines.add(currentString.toString().trim());
                                currentString = new StringBuilder();
                                currentWidth = 0;
                            }

                            currentWidth += syllableWidth;
                            currentString.append(syllable);
                        }
                    } else if (!shaped && (textWidth > maxWidth || word.length() > 10)) {
                        // this is a giant word that has no breaks and exceeds max width

                        // check for each char if it can be added to current line, wrap on new line if not
                        Iterator<Integer> codePointIterator = word.codePoints().iterator();
                        while (codePointIterator.hasNext()) {
                            int codePoint = codePointIterator.next();

                            String ch = new String(Character.toChars(codePoint));
                            double chWidth = getSimpleStringWidth(ch, resolvedFont, fontSize);
                            if (currentWidth + chWidth > maxWidth) {
                                currentString.append("-");
                                lines.add(currentString.toString().trim());
                                currentString = new StringBuilder();
                                currentWidth = 0;
                            }

                            currentWidth += chWidth;
                            currentString.append(ch);
                        }
                    } else {
                        // regular scenario: check if word can be added to current line, wrap on new line if not
                        if (currentWidth + textWidth > maxWidth) {
                            lines.add(currentString.toString().trim());
                            currentString = new StringBuilder();
                            currentWidth = 0;
                        }

                        currentWidth += textWidth;
                        currentString.append(word);
                    }
                }

            } catch (IOException e) {
                throw new TaskIOException(e);
            }
        }

        if (!currentString.toString().isEmpty()) {
            lines.add(currentString.toString().trim());
        }

        return lines;
    }

    /**
     * Calculates the width of the string using the given font. Does not try to find out if the text can actually be written with the given font and find fallback
     */
    public static double getSimpleStringWidth(String text, PDFont font, double fontSize) throws IOException {
        ShapedText shaped = shape(text, font);
        if (nonNull(shaped)) {
            // as wide as it is written: conjuncts are narrower than the characters they are made of
            return shaped.getWidth() / 1000 * fontSize;
        }
        return getUnshapedStringWidth(text, font, fontSize);
    }

    /**
     * Calculates the width of the string written with showText(): one glyph per character, one after the other
     */
    public static double getUnshapedStringWidth(String text, PDFont font, double fontSize) throws IOException {
        double textWidth = font.getStringWidth(text) / 1000 * fontSize;

        // sometimes the string width is reported incorrectly, too small. when writing ' ' (space) it leads to missing spaces.
        // use the largest value between font average width and text string width
        // TODO: replace zero with heuristic based "small value"
        // Not for marks that are drawn on the letter before them (eg: thai vowels and tone marks) and characters that
        // draw nothing: no width is their width. A mark that is a fragment of its own (see resolveTextFragments)
        // was written apart from its letter, and moved the rest of the line by the width of a letter
        if (textWidth == 0 && !hasNoWidthOfItsOwn(text)) {
            textWidth = font.getAverageFontWidth() / 1000 * fontSize;
        }

        return textWidth;
    }

    /**
     * @return true if the text is made of marks drawn on another character and of characters that draw nothing (eg: a
     * zero width joiner)
     */
    private static boolean hasNoWidthOfItsOwn(String text) {
        return !text.isEmpty() && text.codePoints().allMatch(codePoint -> {
            int type = Character.getType(codePoint);
            return type == Character.NON_SPACING_MARK || type == Character.ENCLOSING_MARK || type == Character.FORMAT;
        });
    }

    /**
     * @return true if text of complex scripts (see {@link ComplexScripts}) can be shaped with the font: a font we
     * embed, whose glyphs we can address. Not the fonts of the document, which are subsets without the tables that
     * shaping needs.
     */
    public static boolean canShape(PDFont font) {
        return font instanceof PDType0Font type0Font && nonNull(type0Font.getCmapLookup()) && !type0Font.isVertical();
    }

    /**
     * Shapes a run of text of a complex script: Devanagari, Bengali, Tamil etc, where characters cannot be written
     * one glyph after the other (conjuncts, vowel signs drawn before their consonant, marks that are positioned), or
     * Arabic, whose letters change with their neighbours and are written right to left. The direction is the one of
     * its first letter, see {@link #resolveFontsInVisualOrder(String, PDFont, PDDocument)} for text that mixes
     * directions. Thai and lao are shaped too, with the fonts that can be.
     *
     * @return the glyphs to write with PDPageContentStream.showShapedText(), null if the text does not need shaping
     * or it cannot be shaped with this font. The text is then written as before, with showText(). A
     * {@link SelfShapingFont} says itself what its text is written with, whatever the script.
     */
    public static ShapedText shape(String text, PDFont font) {
        if (font instanceof SelfShapingFont selfShaping) {
            // It knows its glyphs better than a shaper does: the only one asked, for any text. A failure is not
            // turned into text written unshaped: the font said it can, the caller has to hear that it could not
            try {
                return isNull(text) ? null : selfShaping.shape(text);
            } catch (IOException e) {
                throw new UncheckedIOException("Font " + font.getName() + " failed to shape its text", e);
            }
        }
        if (isNull(text) || !(ComplexScripts.requiresShaping(text) || isShapedWhenPossible(text)) || !canShape(font)) {
            return null;
        }
        try {
            return TextShapers.get().shape(text, (PDType0Font) font, ComplexScripts.isRightToLeft(text));
        } catch (IOException | RuntimeException e) {
            LOG.warn("Text shaping failed, text is written unshaped", e);
            return null;
        }
    }

    /**
     * Thai and lao: text that can be written one glyph per character, as it is with the fonts of a document, and that
     * is shaped when its font can be. The tables of the font pick the glyph of a mark and its place by the letter it
     * is on and the marks under it. Unshaped, a mark is the same glyph in the same place on every letter: a tone mark
     * above a vowel is drawn on the vowel, or the one on a letter without a vowel too high, depending on the font.
     * <p>
     * Unlike the scripts of {@link ComplexScripts}, a word of these does not have to be in one font that can be
     * shaped: it stays in the font of the document when that has its characters, see
     * {@link #resolveFonts(String, PDFont, PDDocument)}.
     */
    private static boolean isShapedWhenPossible(String text) {
        return text.codePoints().anyMatch(codePoint -> {
            Character.UnicodeScript script = Character.UnicodeScript.of(codePoint);
            return script == Character.UnicodeScript.THAI || script == Character.UnicodeScript.LAO;
        });
    }

    /**
     * @return the glyphs to write the text with, null if it is written with showText(): it does not need shaping,
     * cannot be shaped with its font, or is already what is drawn (see {@link TextWithFont#isVisual()})
     */
    public static ShapedText shape(TextWithFont textWithFont) {
        if (textWithFont.isVisual()) {
            return null;
        }
        return shape(textWithFont.getText(), textWithFont.getFont());
    }

    /**
     * @return where a run of text that has to be shaped as a whole ends: the characters of complex scripts from
     * start up to the next whitespace or character of another kind, with their marks and joiners. It has one
     * direction: letters written right to left (arabic) and what is written left to right, arabic digits included,
     * are different runs. Same as start if there is no such run at start.
     */
    private static int endOfComplexRun(String label, int start) {
        int index = start;
        boolean rightToLeft = false;
        while (index < label.length()) {
            int codePoint = label.codePointAt(index);
            boolean mark = isMarkOrJoiner(codePoint);
            boolean partOfRun = ComplexScripts.requiresShaping(codePoint) || (index > start && mark);
            if (!partOfRun) {
                break;
            }
            if (index == start) {
                rightToLeft = ComplexScripts.isRightToLeft(codePoint);
            } else if (!mark && rightToLeft != ComplexScripts.isRightToLeft(codePoint)) {
                break;
            }
            index += Character.charCount(codePoint);
        }
        return index;
    }

    private static boolean isMarkOrJoiner(int codePoint) {
        int type = Character.getType(codePoint);
        return type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK
                || type == Character.ENCLOSING_MARK || codePoint == 0x200C || codePoint == 0x200D;
    }

    /**
     * @return the parts a word of a complex script can be broken into: a part never starts with a mark, a joiner
     * or after a sign that joins two consonants (virama)
     */
    private static List<String> syllables(String word) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int previous = -1;
        for (int codePoint : word.codePoints().toArray()) {
            boolean joined = isMarkOrJoiner(codePoint) || isJoiningSign(previous);
            if (!joined && current.length() > 0) {
                result.add(current.toString());
                current = new StringBuilder();
            }
            current.appendCodePoint(codePoint);
            previous = codePoint;
        }
        if (current.length() > 0) {
            result.add(current.toString());
        }
        return result;
    }

    private static boolean isJoiningSign(int codePoint) {
        // virama of the indic scripts (same position in each block), sinhala, myanmar and the khmer coeng,
        // zero width joiner
        return (codePoint >= 0x0900 && codePoint <= 0x0D7F && (codePoint & 0x7F) == 0x4D) || codePoint == 0x0DCA
                || codePoint == 0x1039 || codePoint == 0x17D2 || codePoint == 0x200D;
    }

    /**
     * Supports writing labels which require multiple fonts (eg: mixing thai and english words) Returns a list of text with associated font.
     */
    public static List<TextWithFont> resolveFonts(String label, PDFont font, PDDocument document) {
        return resolveFonts(label, font, document, true);
    }

    /**
     * @param shapedRuns
     *            false for text that will not be shaped: its words of complex scripts do not have to be in one font
     */
    private static List<TextWithFont> resolveFonts(String label, PDFont font, PDDocument document,
            boolean shapedRuns) {
        PDFont currentFont = font;
        StringBuilder currentString = new StringBuilder();

        // we want to keep the insertion order
        List<TextWithFont> result = new ArrayList<>();

        int index = 0;
        while (index < label.length()) {
            // text of complex scripts is shaped a word at a time, so a word gets one font, one that can be shaped:
            // a base character and its marks in different fonts, or in a font of the document, cannot be shaped
            int endOfRun = shapedRuns ? endOfComplexRun(label, index) : index;
            if (endOfRun > index) {
                String run = label.substring(index, endOfRun);
                PDFont runFont = canShape(font) && canDisplay(run, font) ? font : findFontFor(document, run,
                        nonNull(font) && isBold(font), font);
                if (canShape(runFont)) {
                    if (currentString.length() > 0) {
                        result.add(new TextWithFont(currentString.toString(), currentFont));
                    }
                    result.add(new TextWithFont(run, runFont));
                    currentString = new StringBuilder();
                    currentFont = runFont;
                    index = endOfRun;
                    continue;
                }
                // no font that can be shaped has all its characters: character by character, as other text
            }

            int codePoint = label.codePointAt(index);
            index += Character.charCount(codePoint);

            String s = new String(Character.toChars(codePoint));

            PDFont f = fontOrFallback(s, font, document);
            if (s.equals(" ")) {
                // we want space to be a separate text item
                // because some fonts are missing the space glyph
                // so we'll handle it separate from the other chars

                // some fonts don't have glyphs for space.
                // figure out if that's the case and switch to a standard font as fallback
                if (!FontUtils.canDisplaySpace(f)) {
                    f = FontUtils.getStandardType1Font(StandardType1Font.HELVETICA);
                }

                if (f != currentFont) {
                    // end current string, before space
                    if (currentString.length() > 0) {
                        result.add(new TextWithFont(currentString.toString(), currentFont));
                    }

                    // add space
                    result.add(new TextWithFont(" ", f));
                    currentString = new StringBuilder();
                    currentFont = f;
                } else {
                    currentString.append(s);
                }
            } else if (currentFont == f) {
                currentString.append(s);
            } else {
                if (currentString.length() > 0) {
                    result.add(new TextWithFont(currentString.toString(), currentFont));
                }

                currentString = new StringBuilder(s);
                currentFont = f;
            }
        }

        boolean endsWithShapedRun = shapedRuns && currentString.length() == 0 && !result.isEmpty() && nonNull(
                shape(result.get(result.size() - 1).getText(), result.get(result.size() - 1).getFont()));
        if (!endsWithShapedRun) {
            result.add(new TextWithFont(currentString.toString(), currentFont));
        }

        for (TextWithFont each : result) {
            LOG.trace("Will write '{}' with {}", each.getText(), each.getFont());
        }

        return result;
    }

    /**
     * Same as {@link #resolveFonts(String, PDFont, PDDocument)} for a line of text, in the order its parts are drawn
     * from left to right: the same order for text written left to right. In a line with text written right to left
     * (arabic, hebrew) the runs of each direction are put where they are drawn (the Unicode bidirectional
     * algorithm, the direction of the line is the one of its first letter, as browsers do with dir="auto"), eg: an
     * arabic sentence with a number and a latin name in it.
     * <p>
     * Each part is then written after the previous one: the parts that {@link #shape(TextWithFont)} shapes as the
     * glyphs it returns, right to left words included, the others with showText(). The right to left text that
     * cannot be shaped (hebrew, arabic with a font or on a runtime that cannot shape) comes as
     * {@link TextWithFont#isVisual()} parts: characters in the order they are drawn, brackets mirrored, arabic
     * letters replaced by their presentation forms.
     */
    public static List<TextWithFont> resolveFontsInVisualOrder(String label, PDFont font, PDDocument document) {
        if (isNull(label) || !Bidi.requiresBidi(label.toCharArray(), 0, label.length())) {
            return resolveFonts(withoutDirectionControls(label), font, document);
        }
        Bidi bidi = new Bidi(label, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT);
        if (bidi.isLeftToRight()) {
            return resolveFonts(withoutDirectionControls(label), font, document);
        }
        int count = bidi.getRunCount();
        byte[] levels = new byte[count];
        Integer[] runs = new Integer[count];
        for (int i = 0; i < count; i++) {
            levels[i] = (byte) bidi.getRunLevel(i);
            runs[i] = i;
        }
        Bidi.reorderVisually(levels, 0, runs, 0, count);

        List<TextWithFont> result = new ArrayList<>();
        for (int run : runs) {
            String text = withoutDirectionControls(label.substring(bidi.getRunStart(run), bidi.getRunLimit(run)));
            List<TextWithFont> parts = resolveFonts(text, font, document).stream()
                    .filter(part -> !part.getText().isEmpty()).collect(Collectors.toList());
            if ((bidi.getRunLevel(run) & 1) == 0) {
                result.addAll(parts);
                continue;
            }
            // written right to left: the last part is drawn first
            List<List<TextWithFont>> drawn = new ArrayList<>();
            for (TextWithFont part : parts) {
                if (isNull(part.getFont()) || nonNull(shape(part))) {
                    drawn.add(List.of(part));
                } else {
                    drawn.add(inVisualOrder(part.getText(), font, document));
                }
            }
            Collections.reverse(drawn);
            drawn.forEach(result::addAll);
        }
        if (result.isEmpty()) {
            result.add(new TextWithFont("", font));
        }
        for (TextWithFont each : result) {
            LOG.trace("Will write '{}' with {}, in this order", each.getText(), each.getFont());
        }
        return result;
    }

    /**
     * The characters that only tell the direction of the text around them (eg: the right to left mark an arabic line
     * that starts with a latin name starts with). They have no place in what is drawn, where the order is already
     * the visual one: some fonts have a visible glyph for them.
     */
    private static String withoutDirectionControls(String text) {
        return isNull(text) ? null : DIRECTION_CONTROLS.matcher(text).replaceAll("");
    }

    /**
     * Text written right to left that is not shaped, as it is drawn from left to right: characters in the order they
     * are drawn, arabic letters replaced by their presentation forms, which fonts have glyphs for. Also those of the
     * letters used by Persian, Urdu etc, unless that changes which fonts can display the text: fonts are less likely
     * to have these forms than the ones of the basic arabic letters.
     */
    private static List<TextWithFont> inVisualOrder(String text, PDFont font, PDDocument document) {
        String shaped = org.sejda.core.support.util.StringUtils.shapeArabic(text);
        String basic = org.sejda.core.support.util.StringUtils.shapeArabic(text, false);
        String visual = shaped;
        if (!shaped.equals(basic)) {
            if (nonNull(font) && canDisplay(basic, font)) {
                // better isolated letters than part of the word drawn with a different font
                visual = canDisplay(shaped, font) ? shaped : basic;
            } else {
                // fallback fonts will be used
                boolean shapedUnsupported = resolveFonts(shaped, font, document, false).stream()
                        .anyMatch(t -> isNull(t.getFont()));
                boolean basicUnsupported = resolveFonts(basic, font, document, false).stream()
                        .anyMatch(t -> isNull(t.getFont()));
                visual = (shapedUnsupported && !basicUnsupported) ? basic : shaped;
            }
        }
        return resolveFonts(visual, font, document, false).stream().filter(part -> !part.getText().isEmpty())
                .map(part -> new TextWithFont(part.getText(), part.getFont(), true)).collect(Collectors.toList());
    }

    /**
     * @return true if the font declares a zero width for the character
     */
    private static boolean hasZeroWidth(int codePoint, PDFont font) throws IOException {
        if (font instanceof PDSimpleFont) {
            // the character code is not the code point: text is encoded first. Eg: with WinAnsiEncoding the
            // right single quote U+2019 is code 146, and subsets can assign any code to a character.
            // Looking up the width of code 0x2019 found no width (or the missing width), and split the text
            try {
                byte[] encoded = font.encode(new String(Character.toChars(codePoint)));
                if (encoded.length == 1) {
                    return font.getWidth(encoded[0] & 0xFF) == 0;
                }
            } catch (IllegalArgumentException | UnsupportedOperationException | NullPointerException e) {
                // cannot be encoded with this font, look it up as before
            }
        }
        // Composite fonts are left as they were, on purpose: this looks up the width of the wrong glyph for them
        // (the code point used as CID), so it rarely splits. Looking up the right one would split at every
        // combining mark (zero advance, eg: Thai vowels), and each fragment is positioned on its own.
        return font.getWidth(codePoint) == 0;
    }

    /**
     * Splits an input string into multiple fragments, when glyphs with 0 width are detected
     */
    public static List<String> resolveTextFragments(String input, PDFont font) {
        List<String> result = new ArrayList<>();
        List<Integer> current = new ArrayList<>();

        // splitting text breaks arabic cursive writing
        if(org.sejda.core.support.util.StringUtils.isRtl(input)) {
            result.add(input);
            return result;
        }

        // text that is shaped is written as a whole, its marks are positioned by the shaper
        if (nonNull(shape(input, font))) {
            result.add(input);
            return result;
        }
        
        for(int codePoint: input.codePoints().toArray()){
            try {
                if(hasZeroWidth(codePoint, font)) {
                    if(current.size() > 0) {
                        StringBuilder s = new StringBuilder();
                        current.stream().map(Character::toChars).forEach(s::append);
                        result.add(s.toString());
                    }
                    
                    result.add(new String(Character.toChars(codePoint)));
                    current = new ArrayList<>();
                } else {
                    current.add(codePoint);
                }
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }

        if(current.size() > 0) {
            StringBuilder s = new StringBuilder();
            current.stream().map(Character::toChars).forEach(s::append);
            result.add(s.toString());
        }
        
        return result;
    }

    public static String removeUnsupportedCharacters(String text, PDDocument doc) {
        return replaceUnsupportedCharacters(text, doc, "");
    }

    public static String replaceUnsupportedCharacters(String text, PDDocument doc, String replacement) {
        List<TextWithFont> resolved = resolveFonts(text, PDType1Font.HELVETICA(), doc);
        Set<String> unsupported = new HashSet<>();
        resolved.forEach(tf -> {
            if (tf.getFont() == null) {
                unsupported.add(tf.getText());
            }
        });

        // replace unsupported groups of text longer ones first
        // eg: first replace "ääç" and then "ä"
        List<String> unsupportedSortedByLength = new ArrayList<>(unsupported);
        unsupportedSortedByLength.sort((o1, o2) -> Integer.valueOf(o2.length()).compareTo(o1.length()));

        String result = text;
        for (String s : unsupportedSortedByLength) {
            result = result.replaceAll(Pattern.quote(s), replacement);
        }

        return result;
    }

    public static boolean areEncodeDecodeSame(PDFont font, String text) throws IOException {
        return areEncodeDecodeSame(font, text, font.encode(text));
    }

    private static boolean areEncodeDecodeSame(PDFont font, String text, byte[] encoded) throws IOException {
        String decoded = decode(font, encoded);
        // japanese requires normalization
        // see https://stackoverflow.com/questions/45447843/testing-equality-for-visually-identical-characters-with-different-utf-8-encoding
        boolean result = org.sejda.core.support.util.StringUtils.equalsNormalized(text, decoded);
        if (!result) {
            LOG.info("Font " + font.getName() + " cannot encode/decode text: '" + text + "', decoded was: '" + decoded
                    + "' " + org.sejda.commons.util.StringUtils.asUnicodes(text) + " "
                    + org.sejda.commons.util.StringUtils.asUnicodes(decoded));
        }
        return result;
    }

    public static void assertEncodeDecodeSame(PDFont font, String text) throws IOException {
        if (!areEncodeDecodeSame(font, text)) {
            throw new IllegalStateException("Font " + font.getName() + " cannot encode/decode text: " + text);
        }
    }

    public static String decode(PDFont font, byte[] bytes) throws IOException {
        InputStream in = new ByteArrayInputStream(bytes);
        StringBuilder result = new StringBuilder();
        while (in.available() > 0) {
            int code = font.readCode(in);
            result.append(font.toUnicode(code));
        }
        
        return result.toString();
    }
}
