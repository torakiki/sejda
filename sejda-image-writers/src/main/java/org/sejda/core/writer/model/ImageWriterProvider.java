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
package org.sejda.core.writer.model;

import org.sejda.model.parameter.image.PdfToImageParameters;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Provider of {@link ImageWriter}s for the tasks converting pdf documents to images. Implementations are discovered using the {@link java.util.ServiceLoader}.
 *
 * @author Andrea Vacondio
 */
public interface ImageWriterProvider {

    /**
     * @return the factories of the writers made available by this provider, each one mapped to the class of the task parameters it writes the images for. If
     *         more providers map the same parameters class, the writer of the provider with the highest priority is used.
     */
    Map<Class<? extends PdfToImageParameters>, Supplier<ImageWriter<?>>> writers();

    /**
     * @return a priority telling which provider is used when more of them have a writer for the same parameters class. Negatives have higher priority. The
     *         default writers are replaced by those of any provider, unless it has the lowest priority {@link Integer#MAX_VALUE}.
     */
    default int priority() {
        return 0;
    }
}
