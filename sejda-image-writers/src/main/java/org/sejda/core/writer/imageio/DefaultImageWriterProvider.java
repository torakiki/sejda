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

import org.sejda.core.writer.model.ImageWriter;
import org.sejda.core.writer.model.ImageWriterProvider;
import org.sejda.model.parameter.image.PdfToImageParameters;
import org.sejda.model.parameter.image.PdfToJpegParameters;
import org.sejda.model.parameter.image.PdfToMultipleTiffParameters;
import org.sejda.model.parameter.image.PdfToPngParameters;
import org.sejda.model.parameter.image.PdfToSingleTiffParameters;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Provider of the ImageIO based writers for JPEG, PNG and TIFF images
 *
 * @author Andrea Vacondio
 */
public class DefaultImageWriterProvider implements ImageWriterProvider {

    @Override
    public Map<Class<? extends PdfToImageParameters>, Supplier<ImageWriter<?>>> writers() {
        return Map.of(PdfToMultipleTiffParameters.class, TiffImageWriter::new, PdfToSingleTiffParameters.class,
                MultipageTiffImageWriter::new, PdfToJpegParameters.class, JpegImageWriter::new,
                PdfToPngParameters.class, PngImageWriter::new);
    }

    /**
     * @return one step above the lowest priority, so that the writers of other providers are used in place of the
     * default ones, unless a provider has the lowest priority {@link Integer#MAX_VALUE} to give way to the default ones.
     */
    @Override
    public int priority() {
        return Integer.MAX_VALUE - 1;
    }
}
