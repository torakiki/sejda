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

import java.io.IOException;

import org.sejda.sambox.pdmodel.font.shaping.ShapedText;

/**
 * A font that knows the glyphs its text is written with, and where they go: it is asked instead of the
 * {@link org.sejda.sambox.pdmodel.font.shaping.TextShaper}, for any text and not only the text of complex scripts.
 * Eg: a font of a document, a subset without the tables a shaper needs, that writes text the way the document draws
 * it.
 * <p>
 * To be implemented by a {@link org.sejda.sambox.pdmodel.font.PDType0Font} that shaped text can be written with (see
 * PDPageContentStream.showShapedText).
 */
public interface SelfShapingFont {

    /**
     * @return the glyphs to write the text with, null to write it one glyph per character as any other text
     */
    ShapedText shape(String text) throws IOException;
}
