/*
 * Created on 01 feb 2017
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

import static java.util.Objects.isNull;
import static java.util.Objects.nonNull;

import java.awt.image.RenderedImage;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Iterator;

import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageOutputStream;

import org.sejda.commons.util.IOUtils;
import org.sejda.core.writer.model.ImageWriter;
import org.sejda.model.exception.TaskIOException;
import org.sejda.model.parameter.image.PdfToImageParameters;

/**
 * Abstract implementation of an adapter for an ImageIO image writer
 * 
 * @param <T>
 *            task parameter
 * @author Andrea Vacondio
 */
public abstract class AbstractImageWriter<T extends PdfToImageParameters> implements ImageWriter<T> {

    private ImageOutputStream out;
    private OutputStream wrappedOut;
    protected final javax.imageio.ImageWriter writer;

    /**
     * @param format the informal name of the format, used to find the ImageIO writer to adapt
     */
    protected AbstractImageWriter(String format) {
        Iterator<javax.imageio.ImageWriter> writers = ImageIO.getImageWritersByFormatName(format);
        if (isNull(writers) || !writers.hasNext()) {
            throw new IllegalArgumentException(
                    String.format("Unable to find an ImageWriter for the format %s", format));
        }
        writer = writers.next();
    }

    /**
     * @param params
     * @return parameters for the {@link ImageWriter}. Each concrete class has to implement this to provide specific parameters for the adapted writer.
     */
    protected abstract ImageWriteParam newImageWriterParams(T params);

    /**
     * @param image
     * @param params
     * @param writerParams
     * @return metadata for the {@link ImageWriter}
     */
    public IIOMetadata newImageMetadata(RenderedImage image, T params, ImageWriteParam writerParams) {
        return null;
    }

    @Override
    public void openDestination(File file, T params) throws TaskIOException {
        try {
            wrappedOut = params.getOutput().getEncryptionAtRestPolicy().encrypt(new FileOutputStream(file));

            out = ImageIO.createImageOutputStream(wrappedOut);
            TaskIOException.require(nonNull(out), "Unable to create image output stream");
            writer.setOutput(getOutput());
        } catch (IOException e) {
            throw new TaskIOException("Unable to create output stream.", e);
        }
    }

    /**
     * @return the stream of the open destination or null if no destination is open
     */
    protected ImageOutputStream getOutput() {
        return out;
    }

    /**
     * Disposes the writer, closing the destination if it was left open
     */
    @Override
    public void close() throws IOException {
        try {
            releaseDestination();
        } finally {
            writer.dispose();
        }
    }

    @Override
    public void closeDestination() throws TaskIOException {
        try {
            releaseDestination();
        } catch (IOException e) {
            throw new TaskIOException("Unable to close destination", e);
        }
    }

    private void releaseDestination() throws IOException {
        try {
            IOUtils.close(out);
        } finally {
            IOUtils.close(wrappedOut);
            out = null;
            wrappedOut = null;
        }
    }

}
