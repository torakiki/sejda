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

import static java.util.Objects.isNull;
import static java.util.Objects.nonNull;

import java.io.IOException;
import java.text.Bidi;
import java.util.ArrayList;
import java.util.List;

import org.sejda.commons.util.StringUtils;
import org.sejda.impl.sambox.util.FontUtils;
import org.sejda.sambox.pdmodel.PDDocument;
import org.sejda.sambox.pdmodel.font.PDFont;
import org.sejda.sambox.pdmodel.font.shaping.ComplexScripts;
import org.sejda.sambox.pdmodel.font.shaping.ShapedText;
import org.sejda.sambox.pdmodel.interactive.form.FieldTextLayout;
import org.sejda.sambox.pdmodel.interactive.form.PDAcroForm;

/**
 * Lays out the text of form fields the way {@link PageTextWriter} writes text on a page: text of complex scripts
 * (arabic, devanagari etc) is shaped, and text written right to left (arabic, hebrew) is drawn right to left, with
 * the numbers and latin words in it left to right. A part the font of the field has no glyphs for is written with a
 * fallback font.
 * <p>
 * Set on a form with {@link PDAcroForm#setTextLayout(FieldTextLayout)}, it is used for the field appearances
 * generated from then on. Lines with nothing of this are written as before.
 */
public class ShapedFieldTextLayout implements FieldTextLayout {

    // they only tell the direction of what follows, see FontUtils.resolveFontsInVisualOrder
    private static final String RIGHT_TO_LEFT_MARK = "\u200F";
    private static final String LEFT_TO_RIGHT_MARK = "\u200E";

    private final PDDocument document;

    public ShapedFieldTextLayout(PDDocument document) {
        this.document = document;
    }

    @Override
    public List<Part> layout(String line, PDFont font, boolean rightToLeft) throws IOException {
        if (isNull(line) || line.isEmpty()) {
            return null;
        }
        char[] chars = line.toCharArray();
        if (!rightToLeft && !ComplexScripts.requiresShaping(line) && !Bidi.requiresBidi(chars, 0, chars.length)) {
            return null;
        }

        // the direction is the one of the paragraph, which a line of it can start with a number or a latin word
        String withDirection = (rightToLeft ? RIGHT_TO_LEFT_MARK : LEFT_TO_RIGHT_MARK) + line;
        List<Part> parts = new ArrayList<>();
        for (TextWithFont each : FontUtils.resolveFontsInVisualOrder(withDirection, font, document)) {
            if (each.getText().isEmpty()) {
                continue;
            }
            PDFont resolvedFont = each.getFont();
            if (isNull(resolvedFont)) {
                throw new IOException(
                        "Unable to find suitable font for string \"" + StringUtils.asUnicodes(each.getText()) + "\"");
            }
            ShapedText shaped = FontUtils.shape(each);
            float width = nonNull(shaped) ? shaped.getWidth() : resolvedFont.getStringWidth(each.getText());
            parts.add(new Part(each.getText(), resolvedFont, shaped, width));
        }
        return parts;
    }
}
