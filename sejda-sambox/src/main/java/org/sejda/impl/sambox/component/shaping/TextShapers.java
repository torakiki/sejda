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

import org.sejda.sambox.pdmodel.font.shaping.TextShaper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The {@link TextShaper} Sejda writes the text of complex scripts with (Devanagari, Bengali, Tamil, Arabic etc): the
 * {@link JdkTextShaper}.
 * <p>
 * The system property {@value #SHAPER_PROPERTY} set to "none" turns shaping off, text is then written unshaped as
 * before (arabic letters as their presentation forms). Another shaper can be set with {@link #set(TextShaper)}.
 */
public final class TextShapers {

    private static final Logger LOG = LoggerFactory.getLogger(TextShapers.class);

    public static final String SHAPER_PROPERTY = "sejda.text.shaper";

    private static volatile TextShaper shaper = configured();

    private TextShapers() {
        // hide
    }

    public static TextShaper get() {
        return shaper;
    }

    /**
     * @param textShaper the shaper to use from now on, null to write text unshaped
     */
    public static void set(TextShaper textShaper) {
        shaper = textShaper == null ? none() : textShaper;
    }

    /**
     * @return the shaper set by the system property, the default one if it is not set
     */
    public static TextShaper configured() {
        String name = System.getProperty(SHAPER_PROPERTY, "jdk");
        switch (name) {
        case "none":
            return none();
        case "jdk":
            return new JdkTextShaper();
        default:
            LOG.warn("Unknown text shaper '{}', using the default", name);
            return new JdkTextShaper();
        }
    }

    /**
     * @return a shaper that shapes nothing
     */
    public static TextShaper none() {
        return (text, font) -> null;
    }
}
