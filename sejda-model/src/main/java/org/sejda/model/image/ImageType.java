/*
 * Created on 18/set/2011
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
package org.sejda.model.image;

import static org.apache.commons.lang3.StringUtils.isNotBlank;
import static org.sejda.commons.util.RequireUtils.requireArg;

/**
 * An image type a pdf document can be converted to.
 *
 * @param mimeType
 * @param extension
 *            the file extension, without the leading dot
 * @param supportMultiImage
 *            true if the type supports multiple images into one image file
 * @author Andrea Vacondio
 */
public record ImageType(String mimeType, String extension, boolean supportMultiImage) {

    public static final ImageType PNG = new ImageType("image/png", "png", false);
    public static final ImageType JPEG = new ImageType("image/jpeg", "jpg", false);
    public static final ImageType GIF = new ImageType("image/gif", "gif", true);
    public static final ImageType TIFF = new ImageType("image/tiff", "tif", true);

    public ImageType {
        requireArg(isNotBlank(mimeType), "The mime type cannot be blank");
        requireArg(isNotBlank(extension), "The extension cannot be blank");
    }
}
