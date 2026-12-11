/*
 * Created on 02 feb 2017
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

import javax.imageio.ImageWriteParam;
import javax.imageio.metadata.IIOMetadata;

import org.sejda.model.parameter.image.PdfToSingleTiffParameters;

/**
 * TIFF image writer using ImageIO and writing multiple pages to a single file
 * 
 * @author Andrea Vacondio
 */
public class MultipageTiffImageWriter extends MultiImageWriter<PdfToSingleTiffParameters> {

    public MultipageTiffImageWriter() {
        super("tiff");
    }

    @Override
    protected ImageWriteParam newImageWriterParams(PdfToSingleTiffParameters params) {
        return TiffImageWriteParams.newImageWriteParam(writer, params);
    }

    @Override
    public IIOMetadata newImageMetadata(RenderedImage image, PdfToSingleTiffParameters params, ImageWriteParam writerParams) {
        return TiffImageMetadata.newImageMetadata(writer, image, writerParams, params.getResolutionInDpi());
    }
}
