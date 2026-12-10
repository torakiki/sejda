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

import static java.util.Optional.ofNullable;

import java.util.Map;

import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;

import org.sejda.model.image.TiffCompressionType;
import org.sejda.model.parameter.image.PdfToTiffParameters;

/**
 * Factory for the ImageIO write parameters of the TIFF writers
 *
 * @author Andrea Vacondio
 */
final class TiffImageWriteParams {

    private static final Map<TiffCompressionType, String> COMPRESSION_TYPES = Map.of(TiffCompressionType.PACKBITS, "PackBits",
            TiffCompressionType.NONE, "None", TiffCompressionType.JPEG_TTN2, "JPEG", TiffCompressionType.DEFLATE, "Deflate",
            TiffCompressionType.LZW, "LZW", TiffCompressionType.ZLIB, "ZLib", TiffCompressionType.CCITT_GROUP_3_1D, "CCITT RLE",
            TiffCompressionType.CCITT_GROUP_3_2D, "CCITT T.4", TiffCompressionType.CCITT_GROUP_4, "CCITT T.6");

    private TiffImageWriteParams() {
        // hide
    }

    /**
     * @return the write parameters for the given TIFF writer, set to the compression type of the task parameters or to no compression if there is none
     */
    static ImageWriteParam newImageWriteParam(ImageWriter writer, PdfToTiffParameters params) {
        var compression = ofNullable(params.getCompressionType()).orElse(TiffCompressionType.NONE);
        var param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionType(COMPRESSION_TYPES.get(compression));
        return param;
    }
}
