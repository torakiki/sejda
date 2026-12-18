/*
 * Copyright 2017 by Eduard Weissmann (edi.weissmann@gmail.com).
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

import org.sejda.sambox.pdmodel.font.PDFont;

public class TextWithFont {
    private final PDFont font;
    private final String text;
    private final boolean visual;

    public TextWithFont(String text, PDFont font) {
        this(text, font, false);
    }

    /**
     * @param visual
     *            true for text that is already what is drawn, from left to right: text written right to left whose
     *            characters were put in the order they are drawn, arabic letters replaced by the forms they take in
     *            the word. It is written as it is, not shaped again.
     */
    public TextWithFont(String text, PDFont font, boolean visual) {
        this.font = font;
        this.text = text;
        this.visual = visual;
    }

    /**
     * @return true if the text is already what is drawn, from left to right, see the constructor
     */
    public boolean isVisual() {
        return visual;
    }

    public PDFont getFont() {
        return font;
    }

    public String getText() {
        return text;
    }

    @Override
    public String toString() {
        return "[" + (this.font == null ? "null" : this.font.getName()) + "] '" + getText() + "'";
    }
}
