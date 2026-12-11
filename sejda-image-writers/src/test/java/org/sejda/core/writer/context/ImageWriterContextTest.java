/*
 * Created on 25/set/2011
 * Copyright 2011 Sober Lemur S.r.l. and Sejda BV.
 *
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
package org.sejda.core.writer.context;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.sejda.core.writer.imageio.DefaultImageWriterProvider;
import org.sejda.core.writer.imageio.JpegImageWriter;
import org.sejda.core.writer.imageio.MultipageTiffImageWriter;
import org.sejda.core.writer.imageio.PngImageWriter;
import org.sejda.core.writer.imageio.TiffImageWriter;
import org.sejda.core.writer.model.ImageWriter;
import org.sejda.core.writer.model.ImageWriterProvider;
import org.sejda.model.exception.TaskException;
import org.sejda.model.image.ImageColorType;
import org.sejda.model.parameter.image.AbstractPdfToSingleImageParameters;
import org.sejda.model.parameter.image.PdfToJpegParameters;
import org.sejda.model.parameter.image.PdfToMultipleTiffParameters;
import org.sejda.model.parameter.image.PdfToPngParameters;
import org.sejda.model.parameter.image.PdfToSingleTiffParameters;

import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

/**
 * @author Andrea Vacondio
 */
public class ImageWriterContextTest {

    @Test
    public void validParams() throws TaskException {
        assertNotNull(
                ImageWriterContext.getContext().createImageWriter(new PdfToJpegParameters(ImageColorType.COLOR_RGB)));
    }

    @Test
    @DisplayName("The writers of the default provider are found for their parameters")
    public void defaultProviderWriters() throws TaskException {
        var context = ImageWriterContext.getContext();
        assertInstanceOf(JpegImageWriter.class, context.createImageWriter(new PdfToJpegParameters(ImageColorType.COLOR_RGB)));
        assertInstanceOf(PngImageWriter.class, context.createImageWriter(new PdfToPngParameters(ImageColorType.COLOR_RGB)));
        assertInstanceOf(TiffImageWriter.class, context.createImageWriter(new PdfToMultipleTiffParameters(ImageColorType.COLOR_RGB)));
        assertInstanceOf(MultipageTiffImageWriter.class, context.createImageWriter(new PdfToSingleTiffParameters(ImageColorType.COLOR_RGB)));
    }

    @Test
    @DisplayName("The writer of the provider with the highest priority is used when more providers have one for the same parameters")
    public void providersPriority() throws TaskException {
        ImageWriter<?> writer = mock(ImageWriter.class);
        ImageWriterProvider provider = () -> Map.of(PdfToJpegParameters.class, () -> writer);
        var victim = new ImageWriterContext(Stream.of(new DefaultImageWriterProvider(), provider));
        assertSame(writer, victim.createImageWriter(new PdfToJpegParameters(ImageColorType.COLOR_RGB)));
        assertInstanceOf(PngImageWriter.class, victim.createImageWriter(new PdfToPngParameters(ImageColorType.COLOR_RGB)));
    }

    @Test
    public void invalidParamsClass() {
        assertThrows(TaskException.class, () -> ImageWriterContext.getContext()
                .createImageWriter(mock(AbstractPdfToSingleImageParameters.class)));

    }
}
