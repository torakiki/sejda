/*
 * Created on 20/set/2011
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

import org.sejda.core.writer.model.ImageWriter;
import org.sejda.core.writer.model.ImageWriterProvider;
import org.sejda.model.exception.TaskException;
import org.sejda.model.exception.TaskExecutionException;
import org.sejda.model.parameter.image.PdfToImageParameters;

import java.util.Map;
import java.util.ServiceLoader;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static java.util.Comparator.comparingInt;
import static java.util.Objects.isNull;
import static java.util.stream.Collectors.toMap;

/**
 * Image Writer Context used to get the proper {@link ImageWriter} among those made available by the {@link ImageWriterProvider}s. If more providers have a
 * writer for the same parameters class, the one of the provider with the highest priority is used.
 * 
 * @author Andrea Vacondio
 * 
 */
public final class ImageWriterContext {

    private final Map<Class<? extends PdfToImageParameters>, Supplier<ImageWriter<?>>> writers;

    private ImageWriterContext() {
        this(ServiceLoader.load(ImageWriterProvider.class).stream().map(ServiceLoader.Provider::get));
    }

    ImageWriterContext(Stream<ImageWriterProvider> providers) {
        this.writers = providers.sorted(comparingInt(ImageWriterProvider::priority))
                .flatMap(provider -> provider.writers().entrySet().stream())
                .collect(toMap(Map.Entry::getKey, Map.Entry::getValue, (first, second) -> first));
    }

    public static ImageWriterContext getContext() {
        return ImageContextHolder.IMAGE_WRITER_CONTEXT;
    }

    /**
     * @return a new writer for the given parameters
     * @throws TaskException
     *             if no provider has a writer for the class of the parameters or the writer cannot be created
     */
    @SuppressWarnings("unchecked")
    public <T extends PdfToImageParameters> ImageWriter<T> createImageWriter(T params) throws TaskException {
        var writer = writers.get(params.getClass());
        if (isNull(writer)) {
            throw new TaskExecutionException(String.format("No suitable ImageWriter found for %s", params));
        }
        try {
            return (ImageWriter<T>) writer.get();
        } catch (RuntimeException e) {
            throw new TaskException("Unable to create ImageWriter", e);
        }
    }

    /**
     * Lazy initialization holder class
     * 
     * @author Andrea Vacondio
     * 
     */
    private static final class ImageContextHolder {

        private ImageContextHolder() {
            // hide constructor
        }

        static final ImageWriterContext IMAGE_WRITER_CONTEXT = new ImageWriterContext();
    }
}
