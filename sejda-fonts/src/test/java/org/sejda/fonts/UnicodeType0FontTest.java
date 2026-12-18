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

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class UnicodeType0FontTest {

    @Test
    public void allResourcesExist() {
        for (UnicodeType0Font font : UnicodeType0Font.values()) {
            assertNotNull(font.getFontStream(), "Resource missing " + font);
        }
    }

    @Test
    public void fontsAreReadFromTheDataJar() throws IOException {
        for (UnicodeType0Font font : UnicodeType0Font.values()) {
            String path = font.getResource().substring(1);
            assertNull(UnicodeType0Font.class.getResource(font.getResource()), "Font file is in this module " + font);
            URL url = UnicodeType0Font.class.getClassLoader().getResource(path);
            assertNotNull(url, "Resource missing " + font);
            assertTrue(url.toString().contains("sejda-fonts-data"), "Not from sejda-fonts-data: " + url);
            try (InputStream in = font.getFontStream()) {
                // sfnt version of a TrueType font
                assertArrayEquals(new byte[] { 0, 1, 0, 0 }, in.readNBytes(4), "Not a TrueType font " + font);
            }
        }
    }
}