/*
 * This file is part of the Sejda source code
 * Created on 10/12/2026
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import javax.imageio.ImageIO;
import javax.imageio.ImageWriter;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.sejda.model.image.TiffCompressionType;
import org.sejda.model.parameter.image.PdfToTiffParameters;

/**
 * @author Andrea Vacondio
 */
public class TiffImageWriteParamsTest {

    private ImageWriter writer;
    private PdfToTiffParameters params;

    @BeforeEach
    public void setUp() {
        writer = ImageIO.getImageWritersByFormatName("tiff").next();
        params = mock(PdfToTiffParameters.class);
    }

    @AfterEach
    public void tearDown() {
        writer.dispose();
    }

    @Test
    @DisplayName("Every compression type maps to a compression the TIFF writer accepts")
    public void everyCompressionTypeIsAccepted() {
        for (TiffCompressionType compression : TiffCompressionType.values()) {
            when(params.getCompressionType()).thenReturn(compression);
            assertNotNull(TiffImageWriteParams.newImageWriteParam(writer, params).getCompressionType(), compression.name());
        }
    }

    @Test
    public void noCompressionTypeMeansNoCompression() {
        when(params.getCompressionType()).thenReturn(null);
        assertEquals("None", TiffImageWriteParams.newImageWriteParam(writer, params).getCompressionType());
    }
}
