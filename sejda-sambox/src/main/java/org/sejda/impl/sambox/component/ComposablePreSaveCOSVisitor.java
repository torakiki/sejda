/*
 * This file is part of the Sejda source code
 * Created on 23/12/2026
 * Copyright 2026 Sober Lemur S.r.l. and Sejda BV.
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
package org.sejda.impl.sambox.component;

import org.apache.commons.lang3.function.FailableConsumer;
import org.sejda.sambox.cos.COSArray;
import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.cos.COSFloat;
import org.sejda.sambox.cos.COSInteger;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.cos.COSStream;
import org.sejda.sambox.cos.COSString;
import org.sejda.sambox.cos.IndirectCOSObjectReference;
import org.sejda.sambox.output.PreSaveCOSVisitor;

import java.io.IOException;

/**
 * A {@link PreSaveCOSVisitor} that can be composed by multiple consumers.
 *
 * @author Andrea Vacondio
 */
public class ComposablePreSaveCOSVisitor implements PreSaveCOSVisitor {

    private FailableConsumer<COSDictionary, IOException> dictionaryConsumer = _ -> {
    };
    private FailableConsumer<COSStream, IOException> streamConsumer = _ -> {
    };
    private FailableConsumer<COSInteger, IOException> integerConsumer = _ -> {
    };
    private FailableConsumer<COSFloat, IOException> floatConsumer = _ -> {
    };
    private FailableConsumer<COSString, IOException> stringConsumer = _ -> {
    };
    private FailableConsumer<COSName, IOException> nameConsumer = _ -> {
    };
    private FailableConsumer<COSArray, IOException> arrayConsumer = _ -> {
    };
    private FailableConsumer<IndirectCOSObjectReference, IOException> indirectRefConsumer = _ -> {
    };

    /**
     * Adds a consumer to the PreSaveCOSVisitor to be applied to a {@link COSDictionary}.
     */
    public ComposablePreSaveCOSVisitor withDictionaryRule(FailableConsumer<COSDictionary, IOException> consumer) {
        dictionaryConsumer = dictionaryConsumer.andThen(consumer);
        return this;
    }

    /**
     * Adds a consumer to the PreSaveCOSVisitor to be applied to a {@link COSStream}.
     */
    public ComposablePreSaveCOSVisitor withStreamRule(FailableConsumer<COSStream, IOException> consumer) {
        streamConsumer = streamConsumer.andThen(consumer);
        return this;
    }

    /**
     * Adds a consumer to the PreSaveCOSVisitor to be applied to a {@link COSInteger}.
     */
    public ComposablePreSaveCOSVisitor withIntegerRule(FailableConsumer<COSInteger, IOException> consumer) {
        integerConsumer = integerConsumer.andThen(consumer);
        return this;
    }

    /**
     * Adds a consumer to the PreSaveCOSVisitor to be applied to a {@link COSFloat}.
     */
    public ComposablePreSaveCOSVisitor withFloatRule(FailableConsumer<COSFloat, IOException> consumer) {
        floatConsumer = floatConsumer.andThen(consumer);
        return this;
    }

    /**
     * Adds a consumer to the PreSaveCOSVisitor to be applied to a {@link COSString}.
     */
    public ComposablePreSaveCOSVisitor withStringRule(FailableConsumer<COSString, IOException> consumer) {
        stringConsumer = stringConsumer.andThen(consumer);
        return this;
    }

    /**
     * Adds a consumer to the PreSaveCOSVisitor to be applied to a {@link COSName}.
     */
    public ComposablePreSaveCOSVisitor withNameRule(FailableConsumer<COSName, IOException> consumer) {
        nameConsumer = nameConsumer.andThen(consumer);
        return this;
    }

    /**
     * Adds a consumer to the PreSaveCOSVisitor to be applied to a {@link COSArray}.
     */
    public ComposablePreSaveCOSVisitor withArrayRule(FailableConsumer<COSArray, IOException> consumer) {
        arrayConsumer = arrayConsumer.andThen(consumer);
        return this;
    }

    /**
     * Adds a consumer to the PreSaveCOSVisitor to be applied to a {@link IndirectCOSObjectReference}.
     */
    public ComposablePreSaveCOSVisitor withIndirectReferenceRule(FailableConsumer<IndirectCOSObjectReference, IOException> consumer) {
        indirectRefConsumer = indirectRefConsumer.andThen(consumer);
        return this;
    }

    @Override
    public void visit(COSStream value) throws IOException {
        streamConsumer.accept(value);
    }

    @Override
    public void visit(COSDictionary value) throws IOException {
        dictionaryConsumer.accept(value);
    }

    @Override
    public void visit(COSInteger value) throws IOException {
        integerConsumer.accept(value);
    }

    @Override
    public void visit(COSFloat value) throws IOException {
        floatConsumer.accept(value);
    }

    @Override
    public void visit(COSString value) throws IOException {
        stringConsumer.accept(value);
    }

    @Override
    public void visit(COSName value) throws IOException {
        nameConsumer.accept(value);
    }

    @Override
    public void visit(COSArray value) throws IOException {
        arrayConsumer.accept(value);
    }

    @Override
    public void visit(IndirectCOSObjectReference value) throws IOException {
        indirectRefConsumer.accept(value);
    }
}
