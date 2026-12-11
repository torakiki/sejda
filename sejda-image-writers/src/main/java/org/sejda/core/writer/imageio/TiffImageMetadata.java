/*
 * This file is part of the Sejda source code
 * Created on 11/12/2026
 * Copyright 2010 Sober Lemur S.r.l. and Sejda BV.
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
package org.sejda.core.writer.imageio;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Element;

import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import java.awt.image.RenderedImage;

/**
 * Factory for the ImageIO image metadata of the TIFF writers
 *
 * @author Andrea Vacondio
 */
final class TiffImageMetadata {

    private static final Logger LOG = LoggerFactory.getLogger(TiffImageMetadata.class);

    private static final String RESOLUTION_UNIT_INCH = "2";

    private TiffImageMetadata() {
        // hide
    }

    /**
     * @return the default metadata of the writer for the given image, where the resolution is set to the given DPI
     */
    static IIOMetadata newImageMetadata(ImageWriter writer, RenderedImage image, ImageWriteParam writerParams, int dpi) {
        IIOMetadata metadata = null;
        try {
            metadata = writer.getDefaultImageMetadata(new ImageTypeSpecifier(image), writerParams);
            var format = metadata.getNativeMetadataFormatName();
            var tree = (Element) metadata.getAsTree(format);
            var directory = tree.getElementsByTagName("TIFFIFD").item(0);
            directory.appendChild(newField("282", "XResolution", "TIFFRational", dpi + "/1"));
            directory.appendChild(newField("283", "YResolution", "TIFFRational", dpi + "/1"));
            directory.appendChild(newField("296", "ResolutionUnit", "TIFFShort", RESOLUTION_UNIT_INCH));
            metadata.mergeTree(format, tree);
        } catch (Exception e) {
            LOG.warn("Failed to set DPI for image, metadata manipulation failed", e);
        }
        return metadata;
    }

    private static IIOMetadataNode newField(String number, String name, String type, String value) {
        var valueNode = new IIOMetadataNode(type);
        valueNode.setAttribute("value", value);
        var values = new IIOMetadataNode(type + "s");
        values.appendChild(valueNode);
        var field = new IIOMetadataNode("TIFFField");
        field.setAttribute("number", number);
        field.setAttribute("name", name);
        field.appendChild(values);
        return field;
    }
}
