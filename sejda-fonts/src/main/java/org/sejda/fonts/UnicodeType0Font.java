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
package org.sejda.fonts;

import java.io.InputStream;

import org.sejda.model.pdf.font.FontResource;

public enum UnicodeType0Font implements FontResource {
    NOTO_SANS_MERGED_REGULAR("/fonts/sans/NotoSansMerged-Regular.ttf"),
    NOTO_SANS_MERGED_BOLD("/fonts/sans/NotoSansMerged-Bold.ttf"),
    NOTO_SANS_BOLD("/fonts/sans/NotoSans-Bold.ttf");

    private final String resource;

    UnicodeType0Font(String resource) {
        this.resource = resource;
    }

    @Override
    public String getResource() {
        return resource;
    }

    @Override
    public InputStream getFontStream() {
        // The font files are in another jar (sejda-fonts-data). The class loader is asked and not the class:
        // on the module path the class looks only inside its own module.
        InputStream stream = UnicodeType0Font.class.getClassLoader().getResourceAsStream(resource.substring(1));
        if (stream == null) {
            throw new IllegalStateException(
                    "Font " + resource + " not found: is the sejda-fonts-data jar on the class path or module path?");
        }
        return stream;
    }

    @Override
    public Integer priority() {
        return Integer.MIN_VALUE;
    }

}
