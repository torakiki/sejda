/*
 * Created on 16/set/2011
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
package org.sejda.impl.sambox;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.sejda.model.image.ImageColorType;
import org.sejda.model.image.TiffCompressionType;
import org.sejda.model.output.ExistingOutputPolicy;
import org.sejda.model.parameter.image.AbstractPdfToImageParameters;
import org.sejda.model.parameter.image.AbstractPdfToSingleImageParameters;
import org.sejda.model.parameter.image.PdfToSingleTiffParameters;
import org.sejda.model.pdf.page.PageRange;
import org.sejda.model.task.Task;
import org.sejda.tests.tasks.BaseTaskTest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.RenderedImage;
import java.io.IOException;
import java.util.Iterator;

import static org.junit.jupiter.api.Assertions.*;
import static org.sejda.tests.TestUtils.customEncryptedInput;

/**
 * @author Andrea Vacondio
 */
public class PdfToSingleTiffSamboxTaskTest extends BaseTaskTest<PdfToSingleTiffParameters> {

    private static final Logger LOG = LoggerFactory.getLogger(PdfToSingleTiffSamboxTaskTest.class);

    private AbstractPdfToSingleImageParameters getSingleTiffParams() {
        PdfToSingleTiffParameters parameters = new PdfToSingleTiffParameters(ImageColorType.GRAY_SCALE);
        parameters.setCompressionType(TiffCompressionType.PACKBITS);
        setCommonParams(parameters);
        return parameters;
    }

    private void setCommonParams(AbstractPdfToImageParameters parameters) {
        parameters.setResolutionInDpi(96);
        parameters.setSource(customEncryptedInput("pdf/enc_test_test_file.pdf", "test"));
        parameters.setExistingOutputPolicy(ExistingOutputPolicy.OVERWRITE);
    }

    @Test
    public void testExecuteStreamToSingleTiff() throws IOException {
        AbstractPdfToSingleImageParameters parameters = getSingleTiffParams();
        testContext.fileOutputTo(parameters, ".tiff");
        execute(parameters);
        testContext.assertTaskCompleted();
        testContext.forRawOutput(p -> {
            try {
                RenderedImage ri = ImageIO.read(p.toFile());
                assertTrue(ri.getHeight() > 0);
                assertTrue(ri.getWidth() > 0);
            } catch (Exception e) {
                LOG.error("Test failed", e);
                fail();
            }
        });
    }

    @Test
    public void testPageRangeSingleTiff() throws IOException {
        AbstractPdfToSingleImageParameters parameters = getSingleTiffParams();
        parameters.addPageRange(new PageRange(1, 2));
        testContext.fileOutputTo(parameters, ".tiff");
        execute(parameters);
        testContext.assertTaskCompleted();
        testContext.forRawOutput(p -> {
            try {
                ImageInputStream iis = ImageIO.createImageInputStream(p.toFile());
                Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
                ImageReader reader = readers.next();
                reader.setInput(iis, true);
                int pageCount = reader.getNumImages(true);
                assertEquals(2, pageCount);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        });
    }

    @Test
    @DisplayName("The task fails when the selected pages are not in the document")
    public void noPagesConverted() throws IOException {
        AbstractPdfToSingleImageParameters parameters = getSingleTiffParams();
        parameters.addPageRange(new PageRange(100, 200));
        testContext.fileOutputTo(parameters, ".tiff");
        execute(parameters);
        testContext.assertTaskFailed("The task didn't generate any output file");
    }

    @Override
    public Task<PdfToSingleTiffParameters> getTask() {
        return new PdfToSingleImageTask<>();
    }

}
