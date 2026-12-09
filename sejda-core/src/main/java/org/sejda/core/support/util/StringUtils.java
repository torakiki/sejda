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
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package org.sejda.core.support.util;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.Map;

import com.ibm.icu.lang.UCharacter;
import com.ibm.icu.lang.UProperty;
import com.ibm.icu.text.ArabicShaping;
import com.ibm.icu.text.ArabicShapingException;
import com.ibm.icu.text.Bidi;
import com.ibm.icu.text.Normalizer2;

public final class StringUtils {
    private StringUtils() {
        // hide
    }

    public static String isolateRTLIfRequired(String s) {
        if (isRtl(s)) {
            return '\u2068' + s + '\u2069';
        }
        return s;
    }

    public static boolean isRtl(String string) {
        if (string == null) {
            return false;
        }

        java.text.Bidi bidi = new java.text.Bidi(string, java.text.Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT);
        return bidi.isMixed() || bidi.isRightToLeft();
    }
    
    public static boolean equalsNormalized(String s1, String s2) {
        return Normalizer.normalize(s1, Normalizer.Form.NFKC).equals(Normalizer.normalize(s2, Normalizer.Form.NFKC));
    }

    public static String shapeArabicIf(String s) {
        return shapeArabicIf(s, true);
    }

    public static String shapeArabicIf(String s, boolean extendedLetters) {
        if (isRtl(s)) {
            return shapeArabic(s, extendedLetters);
        }

        return s;
    }

    public static String shapeArabic(String s) {
        return shapeArabic(s, true);
    }

    /**
     * Substitutes arabic letters with their contextual presentation forms and reorders the text visually, so it can
     * be drawn left to right without applying the substitution tables of the font.
     * 
     * @param extendedLetters
     *            if the letters used by Persian, Dari, Urdu, Kurdish, Uyghur etc (eg: U+06CC farsi yeh, U+06A9 keheh,
     *            U+06AF gaf, U+067E peh, U+0686 tcheh) should be substituted with their Arabic Presentation Forms-A.
     *            Fonts are less likely to have these than the Arabic Presentation Forms-B of the basic letters.
     */
    public static String shapeArabic(String s, boolean extendedLetters) {
        try {
            Bidi bidi = new Bidi((new ArabicShaping(ArabicShaping.LETTERS_SHAPE)).shape(s), 127);
            bidi.setReorderingMode(0);
            String shaped = bidi.writeReordered(2);
            if (extendedLetters) {
                return shapeExtendedArabicLetters(shaped);
            }
            return shaped;
        } catch (ArabicShapingException ex) {
            return s;
        }
    }

    private static final int ISOLATED = UCharacter.DecompositionType.ISOLATED;
    private static final int FINAL = UCharacter.DecompositionType.FINAL;
    private static final int INITIAL = UCharacter.DecompositionType.INITIAL;
    private static final int MEDIAL = UCharacter.DecompositionType.MEDIAL;
    private static final int FORMS_SIZE = Math.max(Math.max(ISOLATED, FINAL), Math.max(INITIAL, MEDIAL)) + 1;

    // letter -> its Arabic Presentation Forms-A, indexed by form. Eg: U+06CC farsi yeh -> [MEDIAL] = U+FBFF
    private static final Map<Character, char[]> PRESENTATION_FORMS_A = new HashMap<>();
    static {
        Normalizer2 nfkc = Normalizer2.getNFKCInstance();
        for (int codePoint = 0xFB50; codePoint <= 0xFBFF; codePoint++) {
            int form = formOf((char) codePoint);
            String letter = nfkc.getRawDecomposition(codePoint);
            // ligatures decompose to multiple letters
            if (isContextualForm(form) && letter != null && letter.length() == 1) {
                PRESENTATION_FORMS_A.computeIfAbsent(letter.charAt(0), k -> new char[FORMS_SIZE])[form] = (char) codePoint;
            }
        }
    }

    private static boolean isContextualForm(int form) {
        return form == ISOLATED || form == FINAL || form == INITIAL || form == MEDIAL;
    }

    private static int formOf(char c) {
        return UCharacter.getIntPropertyValue(c, UProperty.DECOMPOSITION_TYPE);
    }

    private static boolean hasForm(char c, int form) {
        char[] forms = PRESENTATION_FORMS_A.get(c);
        return forms != null && forms[form] != 0;
    }

    private static boolean isPresentationForm(char c) {
        return (c >= 0xFB50 && c <= 0xFDFF) || (c >= 0xFE70 && c <= 0xFEFF);
    }

    private static int joiningTypeOf(char c) {
        return UCharacter.getIntPropertyValue(c, UProperty.JOINING_TYPE);
    }

    // is this letter drawn with a form that connects to the letter after it?
    private static boolean joinsNext(char c) {
        if (isPresentationForm(c)) {
            return formOf(c) == INITIAL || formOf(c) == MEDIAL;
        }
        return joiningTypeOf(c) == UCharacter.JoiningType.JOIN_CAUSING || hasForm(c, INITIAL);
    }

    // is this letter drawn with a form that connects to the letter before it?
    private static boolean joinsPrevious(char c) {
        if (isPresentationForm(c)) {
            return formOf(c) == FINAL || formOf(c) == MEDIAL;
        }
        return joiningTypeOf(c) == UCharacter.JoiningType.JOIN_CAUSING || hasForm(c, FINAL);
    }

    // the closest letter in the given direction, skipping the diacritics. 0 if none
    private static char neighbour(char[] chars, int from, int step) {
        int i = from + step;
        while (i >= 0 && i < chars.length && joiningTypeOf(chars[i]) == UCharacter.JoiningType.TRANSPARENT) {
            i += step;
        }
        return (i >= 0 && i < chars.length) ? chars[i] : 0;
    }

    /**
     * ICU ArabicShaping only substitutes the letters that have Arabic Presentation Forms-B. It takes the extended
     * letters (U+0671..U+06D3) into account when shaping their neighbours, but leaves them as they are, so they are
     * drawn isolated in the middle of an otherwise joined word. Here we substitute them with their Arabic
     * Presentation Forms-A (U+FB50..U+FBFF).
     * 
     * Letters without presentation forms (eg: the Pashto specific ones) are left as they are.
     * 
     * @param shaped
     *            text shaped by ICU, in visual order: inside a RTL run the previous letter is to the right
     */
    private static String shapeExtendedArabicLetters(String shaped) {
        char[] chars = shaped.toCharArray();
        char[] result = null;

        for (int i = 0; i < chars.length; i++) {
            char c = chars[i];
            char[] forms = PRESENTATION_FORMS_A.get(c);
            if (c >= 0x0671 && c <= 0x06D3 && forms != null) {
                char previous = neighbour(chars, i, 1);
                char next = neighbour(chars, i, -1);
                boolean toPrevious = forms[FINAL] != 0 && previous != 0 && joinsNext(previous);
                boolean toNext = forms[INITIAL] != 0 && next != 0 && joinsPrevious(next);

                int form = ISOLATED;
                if (toPrevious && toNext && forms[MEDIAL] != 0) {
                    form = MEDIAL;
                } else if (toPrevious) {
                    form = FINAL;
                } else if (toNext) {
                    form = INITIAL;
                }

                if (forms[form] != 0) {
                    if (result == null) {
                        result = chars.clone();
                    }
                    result[i] = forms[form];
                }
            }
        }

        return result == null ? shaped : new String(result);
    }
}
