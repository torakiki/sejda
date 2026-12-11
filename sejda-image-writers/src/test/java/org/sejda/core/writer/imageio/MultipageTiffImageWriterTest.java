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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.sejda.model.exception.TaskException;
import org.sejda.model.exception.TaskIOException;
import org.sejda.model.image.ImageColorType;
import org.sejda.model.output.FileTaskOutput;
import org.sejda.model.parameter.image.PdfToSingleTiffParameters;
import org.w3c.dom.Element;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.RenderedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * @author Andrea Vacondio
 */
public class MultipageTiffImageWriterTest {
    private MultipageTiffImageWriter victim;

    @BeforeEach
    public void setUp() {
        victim = new MultipageTiffImageWriter();
    }

    @Test
    public void writeNotOpened() {
        PdfToSingleTiffParameters params = mock(PdfToSingleTiffParameters.class);
        RenderedImage image = mock(RenderedImage.class);
        assertThrows(TaskException.class, () -> victim.write(image, params));
    }

    @Test
    public void supportMultiImage() {
        assertTrue(victim.supportMultiImage());
    }

    @Test
    public void write() throws IOException, TaskIOException {
        InputStream stream = getClass().getResourceAsStream("/image/test.tiff");
        File destination = File.createTempFile("test", ".tmp");
        destination.deleteOnExit();
        PdfToSingleTiffParameters params = new PdfToSingleTiffParameters(ImageColorType.GRAY_SCALE);
        params.setOutput(new FileTaskOutput(destination));
        RenderedImage image = ImageIO.read(stream);
        victim.openDestination(destination, params);
        victim.write(image, params);
        victim.closeDestination();
        victim.close();
        RenderedImage result = ImageIO.read(destination);
        assertTrue(result.getHeight() > 0);
        assertTrue(result.getWidth() > 0);
    }

    @Test
    @DisplayName("A destination can be closed when no image was written to it")
    public void closeDestinationWithoutWrites() throws IOException, TaskIOException {
        File destination = File.createTempFile("test", ".tmp");
        destination.deleteOnExit();
        PdfToSingleTiffParameters params = new PdfToSingleTiffParameters(ImageColorType.GRAY_SCALE);
        params.setOutput(new FileTaskOutput(destination));
        victim.openDestination(destination, params);
        victim.closeDestination();
        victim.close();
        assertEquals(0, destination.length());
    }

    @Test
    @DisplayName("The same writer can write to a second destination")
    public void writeToASecondDestination() throws IOException, TaskIOException {
        InputStream stream = getClass().getResourceAsStream("/image/test.tiff");
        File first = File.createTempFile("test", ".tmp");
        first.deleteOnExit();
        File second = File.createTempFile("test", ".tmp");
        second.deleteOnExit();
        PdfToSingleTiffParameters params = new PdfToSingleTiffParameters(ImageColorType.GRAY_SCALE);
        params.setOutput(new FileTaskOutput(first));
        RenderedImage image = ImageIO.read(stream);
        victim.openDestination(first, params);
        victim.write(image, params);
        victim.closeDestination();
        victim.openDestination(second, params);
        victim.write(image, params);
        victim.closeDestination();
        victim.close();
        RenderedImage result = ImageIO.read(second);
        assertTrue(result.getHeight() > 0);
        assertTrue(result.getWidth() > 0);
    }

    @Test
    @DisplayName("The resolution of the parameters is written to every image")
    public void resolution() throws IOException, TaskIOException {
        InputStream stream = getClass().getResourceAsStream("/image/test.tiff");
        File destination = File.createTempFile("test", ".tmp");
        destination.deleteOnExit();
        PdfToSingleTiffParameters params = new PdfToSingleTiffParameters(ImageColorType.GRAY_SCALE);
        params.setOutput(new FileTaskOutput(destination));
        params.setResolutionInDpi(300);
        RenderedImage image = ImageIO.read(stream);
        victim.openDestination(destination, params);
        victim.write(image, params);
        victim.write(image, params);
        victim.closeDestination();
        victim.close();
        try (ImageInputStream in = ImageIO.createImageInputStream(destination)) {
            ImageReader reader = ImageIO.getImageReaders(in).next();
            reader.setInput(in);
            assertEquals(2, reader.getNumImages(true));
            for (int page = 0; page < 2; page++) {
                Element tree = (Element) reader.getImageMetadata(page).getAsTree("javax_imageio_1.0");
                Element pixelSize = (Element) tree.getElementsByTagName("HorizontalPixelSize").item(0);
                assertEquals(300, 25.4 / Double.parseDouble(pixelSize.getAttribute("value")), 0.1);
            }
        }
    }
}
