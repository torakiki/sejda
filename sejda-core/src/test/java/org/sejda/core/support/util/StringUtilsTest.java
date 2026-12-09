package org.sejda.core.support.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StringUtilsTest {

    @Test
    public void compareNormalizedJapanese() {
        assertTrue(StringUtils.equalsNormalized("⽇本語", "日本語"));
    }

    @Test
    public void compareNormalizedLatin() {
        assertTrue(StringUtils.equalsNormalized("blabla", "blabla"));
        assertFalse(StringUtils.equalsNormalized("blabla", "blablà"));
    }

    private static String codes(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            sb.append(String.format("%04X ", (int) c));
        }
        return sb.toString().trim();
    }

    @Test
    public void shapeArabicExtendedLetters() {
        // visual order, right to left
        // farsi yeh: medial, isolated after a non joining letter
        assertEquals("FEEA FEB4 FBFF FEDF", codes(StringUtils.shapeArabicIf("\u0644\u06CC\u0633\u0647")));
        assertEquals("FBFC FEAD FEEE FEE7", codes(StringUtils.shapeArabicIf("\u0646\u0648\u0631\u06CC")));
        // keheh initial, gaf initial before a right joining letter
        assertEquals("FEAF FEAA FEE8 FB90", codes(StringUtils.shapeArabicIf("\u06A9\u0646\u062F\u0632")));
        assertEquals("FEA9 FEAE FB94", codes(StringUtils.shapeArabicIf("\u06AF\u0631\u062F")));
        // extended letters next to each other: keheh, farsi yeh, gaf, peh, tcheh, farsi yeh
        assertEquals("FBFD FB7D FB59 FB95 FBFF FB90",
                codes(StringUtils.shapeArabicIf("\u06A9\u06CC\u06AF\u067E\u0686\u06CC")));
        // right joining only: jeh
        assertEquals("FEE9 FB8B FEE3", codes(StringUtils.shapeArabicIf("\u0645\u0698\u0647")));
        // diacritics are transparent
        assertEquals("FEB2 FE77 FBFF FEDF", codes(StringUtils.shapeArabicIf("\u0644\u06CC\u064E\u0633")));
        // mixed with numbers and latin
        assertEquals("FBFD FB94 0020 0061 0062 0063 0020 0031 0032 0033 0020 FE8F FE8E FE98 FB90",
                codes(StringUtils.shapeArabicIf("\u06A9\u062A\u0627\u0628 123 abc \u06AF\u06CC")));
        // pashto letters have no presentation forms
        assertEquals("067C 067C", codes(StringUtils.shapeArabicIf("\u067C\u067C")));
    }

    @Test
    public void shapeArabicBasicLettersOnly() {
        assertEquals("FEEA FEB4 06CC FEDF", codes(StringUtils.shapeArabicIf("\u0644\u06CC\u0633\u0647", false)));
        // basic arabic is the same either way
        assertEquals(StringUtils.shapeArabicIf("\u0646\u0627\u062D\u064A\u0647", false),
                StringUtils.shapeArabicIf("\u0646\u0627\u062D\u064A\u0647"));
        assertEquals("Hello 123", StringUtils.shapeArabicIf("Hello 123"));
    }
}
