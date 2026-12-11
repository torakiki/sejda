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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.sejda.model.exception.TaskIOException;
import org.sejda.model.image.ImageColorType;
import org.sejda.model.output.FileOrDirectoryTaskOutput;
import org.sejda.model.parameter.image.PdfToPngParameters;
import org.w3c.dom.Element;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.RenderedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * @author Andrea Vacondio
 */
public class PngImageWriterTest {

    @Test
    @DisplayName("The resolution of the parameters is written to the image")
    public void resolution() throws IOException, TaskIOException {
        InputStream stream = getClass().getResourceAsStream("/image/test.jpg");
        File destination = File.createTempFile("test", ".tmp");
        destination.deleteOnExit();
        PdfToPngParameters params = new PdfToPngParameters(ImageColorType.COLOR_RGB);
        params.setOutput(new FileOrDirectoryTaskOutput(destination));
        params.setResolutionInDpi(300);
        RenderedImage image = ImageIO.read(stream);
        try (PngImageWriter victim = new PngImageWriter()) {
            victim.openDestination(destination, params);
            victim.write(image, params);
            victim.closeDestination();
        }
        try (ImageInputStream in = ImageIO.createImageInputStream(destination)) {
            ImageReader reader = ImageIO.getImageReaders(in).next();
            reader.setInput(in);
            Element tree = (Element) reader.getImageMetadata(0).getAsTree("javax_imageio_png_1.0");
            Element resolution = (Element) tree.getElementsByTagName("pHYs").item(0);
            assertEquals("meter", resolution.getAttribute("unitSpecifier"));
            assertEquals("11811", resolution.getAttribute("pixelsPerUnitXAxis"));
            assertEquals("11811", resolution.getAttribute("pixelsPerUnitYAxis"));
        }
    }
}
