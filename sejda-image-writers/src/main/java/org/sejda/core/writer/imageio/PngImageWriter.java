/*
 * Created on 03 feb 2017
 * Copyright 2015 Sober Lemur S.r.l. and Sejda BV.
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
package org.sejda.core.writer.imageio;

import java.awt.image.RenderedImage;

import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriteParam;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;

import org.sejda.model.parameter.image.PdfToPngParameters;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * png image writer using ImageIO
 * 
 * @author Andrea Vacondio
 *
 */
public class PngImageWriter extends SingleImageWriter<PdfToPngParameters> {

    private static final Logger LOG = LoggerFactory.getLogger(PngImageWriter.class);

    private static final String NATIVE_METADATA_FORMAT = "javax_imageio_png_1.0";
    private static final double METERS_PER_INCH = 0.0254;

    public PngImageWriter() {
        super("png");
    }

    @Override
    protected ImageWriteParam newImageWriterParams(PdfToPngParameters params) {
        return null;
    }

    @Override
    public IIOMetadata newImageMetadata(RenderedImage image, PdfToPngParameters params, ImageWriteParam writerParams) {
        IIOMetadata metadata = null;
        try {
            metadata = writer.getDefaultImageMetadata(new ImageTypeSpecifier(image), writerParams);
            var pixelsPerMeter = Long.toString(Math.round(params.getResolutionInDpi() / METERS_PER_INCH));
            var resolution = new IIOMetadataNode("pHYs");
            resolution.setAttribute("pixelsPerUnitXAxis", pixelsPerMeter);
            resolution.setAttribute("pixelsPerUnitYAxis", pixelsPerMeter);
            resolution.setAttribute("unitSpecifier", "meter");
            var tree = new IIOMetadataNode(NATIVE_METADATA_FORMAT);
            tree.appendChild(resolution);
            metadata.mergeTree(NATIVE_METADATA_FORMAT, tree);
        } catch (Exception e) {
            LOG.warn("Failed to set DPI for image, metadata manipulation failed", e);
        }
        return metadata;
    }
}
