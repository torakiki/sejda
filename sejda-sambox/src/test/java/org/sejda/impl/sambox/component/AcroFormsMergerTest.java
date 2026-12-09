/*
 * Created on 17 set 2015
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
package org.sejda.impl.sambox.component;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sejda.commons.LookupTable;
import org.sejda.commons.util.IOUtils;
import org.sejda.io.SeekableSources;
import org.sejda.model.pdf.form.AcroFormPolicy;
import org.sejda.sambox.cos.COSArray;
import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.input.PDFParser;
import org.sejda.sambox.pdmodel.PDDocument;
import org.sejda.sambox.pdmodel.PDPage;
import org.sejda.sambox.pdmodel.interactive.annotation.PDAnnotation;
import org.sejda.sambox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.sejda.sambox.pdmodel.interactive.form.PDAcroForm;
import org.sejda.sambox.pdmodel.interactive.form.PDField;
import org.sejda.sambox.pdmodel.interactive.form.PDFieldFactory;
import org.sejda.sambox.pdmodel.interactive.form.PDNonTerminalField;
import org.sejda.sambox.pdmodel.interactive.form.PDRadioButton;
import org.sejda.sambox.pdmodel.interactive.form.PDTerminalField;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Andrea Vacondio
 *
 */
public class AcroFormsMergerTest {
    private PDDocument document;
    private LookupTable<PDPage> mapping = new LookupTable<>();
    private LookupTable<PDAnnotation> annotationsLookup;

    @BeforeEach
    public void setUp() throws IOException {
        document = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getClassLoader().getResourceAsStream("pdf/forms/simple_form.pdf")));
        for (PDPage current : document.getPages()) {
            mapping.addLookupEntry(current, new PDPage());
            annotationsLookup = new AnnotationsDistiller(document).retainRelevantAnnotations(mapping);
        }
    }

    @AfterEach
    public void tearDown() {
        IOUtils.closeQuietly(document);
    }

    @Test
    public void mergeNull() {
        PDDocument destination = new PDDocument();
        AcroFormsMerger victim = new AcroFormsMerger(AcroFormPolicy.MERGE, destination);
        assertNotNull(document.getDocumentCatalog().getAcroForm());
        victim.mergeForm(null, annotationsLookup);
        assertTrue(victim.getForm().getFields().isEmpty());
    }

    @Test
    public void mergeNoRelevant() {
        PDDocument destination = new PDDocument();
        AcroFormsMerger victim = new AcroFormsMerger(AcroFormPolicy.MERGE, destination);
        assertNotNull(document.getDocumentCatalog().getAcroForm());
        annotationsLookup.clear();
        victim.mergeForm(document.getDocumentCatalog().getAcroForm(), annotationsLookup);
        assertTrue(victim.getForm().getFields().isEmpty());
    }

    @Test
    public void mergeWithXFA() {
        PDDocument destination = new PDDocument();
        AcroFormsMerger victim = new AcroFormsMerger(AcroFormPolicy.MERGE, destination);
        PDAcroForm form = document.getDocumentCatalog().getAcroForm();
        assertNotNull(form);
        form.getCOSObject().setString(COSName.XFA, "Something");
        victim.mergeForm(form, annotationsLookup);
        assertFalse(victim.getForm().getFields().isEmpty());
    }

    @Test
    public void discard() {
        PDDocument destination = new PDDocument();
        AcroFormsMerger victim = new AcroFormsMerger(AcroFormPolicy.DISCARD, destination);
        assertNotNull(document.getDocumentCatalog().getAcroForm());
        victim.mergeForm(document.getDocumentCatalog().getAcroForm(), annotationsLookup);
        assertTrue(victim.getForm().getFields().isEmpty());
    }

    @Test
    public void discardDetachesWidgetFromItsParent() throws IOException {
        try (PDDocument source = new PDDocument()) {
            PDAnnotationWidget widget = relevantWidgetWithParent(source);
            AcroFormsMerger victim = new AcroFormsMerger(AcroFormPolicy.DISCARD, new PDDocument());

            victim.mergeForm(new PDAcroForm(source), annotationsLookup);

            assertNull(annotationsLookup.lookup(widget).getCOSObject().getDictionaryObject(COSName.PARENT));
        }
    }

    @Test
    public void mergeNullDetachesWidgetFromItsParent() throws IOException {
        try (PDDocument source = new PDDocument()) {
            PDAnnotationWidget widget = relevantWidgetWithParent(source);
            AcroFormsMerger victim = new AcroFormsMerger(AcroFormPolicy.MERGE, new PDDocument());

            victim.mergeForm(null, annotationsLookup);

            assertNull(annotationsLookup.lookup(widget).getCOSObject().getDictionaryObject(COSName.PARENT));
        }
    }

    private PDAnnotationWidget relevantWidgetWithParent(PDDocument source) {
        PDPage page = new PDPage();
        source.addPage(page);
        COSDictionary field = new COSDictionary();
        field.setString(COSName.T, "field");
        field.setItem(COSName.FT, COSName.getPDFName("Tx"));
        PDAnnotationWidget widget = new PDAnnotationWidget();
        widget.getCOSObject().setItem(COSName.PARENT, field);
        field.setItem(COSName.KIDS, new COSArray(widget.getCOSObject()));
        page.setAnnotations(List.of(widget));
        mapping.clear();
        mapping.addLookupEntry(page, new PDPage());
        annotationsLookup = new AnnotationsDistiller(source).retainRelevantAnnotations(mapping);
        return widget;
    }

    @Test
    public void merge() {
        PDDocument destination = new PDDocument();
        AcroFormsMerger victim = new AcroFormsMerger(AcroFormPolicy.MERGE, destination);
        assertNotNull(document.getDocumentCatalog().getAcroForm());
        victim.mergeForm(document.getDocumentCatalog().getAcroForm(), annotationsLookup);
        assertFalse(victim.getForm().getFields().isEmpty());
        assertTrue(victim.getForm().getCalculationOrder().isEmpty());
        assertNull(victim.getForm().getCOSObject().getItem(COSName.CO));
    }

    @Test
    public void mergeParentWithFieldTypeAndKidFields() throws IOException {
        assertParentWithFieldTypeAndKidFieldsIsMerged(AcroFormPolicy.MERGE);
    }

    @Test
    public void mergeRenamingParentWithFieldTypeAndKidFields() throws IOException {
        assertParentWithFieldTypeAndKidFieldsIsMerged(AcroFormPolicy.MERGE_RENAMING_EXISTING_FIELDS);
    }

    private void assertParentWithFieldTypeAndKidFieldsIsMerged(AcroFormPolicy policy) throws IOException {
        try (PDDocument source = new PDDocument()) {
            PDPage page = new PDPage();
            source.addPage(page);
            COSDictionary parent = new COSDictionary();
            parent.setString(COSName.T, "parent");
            parent.setItem(COSName.FT, COSName.getPDFName("Tx"));
            List<PDAnnotation> kids = List.of(kidFieldOf(parent, "first"), kidFieldOf(parent, "second"));
            parent.setItem(COSName.KIDS, new COSArray(kids.get(0).getCOSObject(), kids.get(1).getCOSObject()));
            page.setAnnotations(kids);
            PDAcroForm form = new PDAcroForm(source);
            form.addFields(List.of(PDFieldFactory.createField(form, parent, null)));
            mapping.clear();
            mapping.addLookupEntry(page, new PDPage());
            annotationsLookup = new AnnotationsDistiller(source).retainRelevantAnnotations(mapping);

            AcroFormsMerger victim = new AcroFormsMerger(policy, new PDDocument());
            victim.mergeForm(form, annotationsLookup);

            assertEquals(1, victim.getForm().getFields().size());
            assertEquals(2, victim.getForm().getFieldTree().stream().filter(PDField::isTerminal)
                    .mapToInt(field -> field.getWidgets().size()).sum());
        }
    }

    @Test
    public void mergeParentWithFieldTypeAndNoRelevantKidFields() throws IOException {
        assertParentWithFieldTypeAndNoRelevantKidFieldsIsDiscarded(AcroFormPolicy.MERGE);
    }

    @Test
    public void mergeRenamingParentWithFieldTypeAndNoRelevantKidFields() throws IOException {
        assertParentWithFieldTypeAndNoRelevantKidFieldsIsDiscarded(AcroFormPolicy.MERGE_RENAMING_EXISTING_FIELDS);
    }

    private void assertParentWithFieldTypeAndNoRelevantKidFieldsIsDiscarded(AcroFormPolicy policy) throws IOException {
        try (PDDocument source = new PDDocument()) {
            PDPage relevant = new PDPage();
            PDPage discarded = new PDPage();
            source.addPage(relevant);
            source.addPage(discarded);
            COSDictionary parent = new COSDictionary();
            parent.setString(COSName.T, "parent");
            parent.setItem(COSName.FT, COSName.getPDFName("Tx"));
            PDAnnotationWidget kid = kidFieldOf(parent, "kid");
            parent.setItem(COSName.KIDS, new COSArray(kid.getCOSObject()));
            discarded.setAnnotations(List.of(kid));
            PDAcroForm form = new PDAcroForm(source);
            form.addFields(List.of(PDFieldFactory.createField(form, parent, null)));
            mapping.clear();
            mapping.addLookupEntry(relevant, new PDPage());
            annotationsLookup = new AnnotationsDistiller(source).retainRelevantAnnotations(mapping);

            AcroFormsMerger victim = new AcroFormsMerger(policy, new PDDocument());
            victim.mergeForm(form, annotationsLookup);

            assertTrue(victim.getForm().getFields().isEmpty());
        }
    }

    @Test
    public void mergeParentWithFieldTypeAfterSameParentWithNoRelevantKidFields() throws IOException {
        try (PDDocument first = new PDDocument(); PDDocument second = new PDDocument()) {
            AcroFormsMerger victim = new AcroFormsMerger(AcroFormPolicy.MERGE, new PDDocument());
            mergeParentWithFieldTypeAndKidField(victim, first, false);
            mergeParentWithFieldTypeAndKidField(victim, second, true);

            List<PDField> merged = victim.getForm().getFields();
            assertEquals(1, merged.size());
            assertEquals("parent", merged.get(0).getPartialName());
            assertNotNull(victim.getForm().getField("parent.kid"));
        }
    }

    private void mergeParentWithFieldTypeAndKidField(AcroFormsMerger victim, PDDocument source, boolean kidIsRelevant) {
        PDPage relevant = new PDPage();
        PDPage discarded = new PDPage();
        source.addPage(relevant);
        source.addPage(discarded);
        COSDictionary parent = new COSDictionary();
        parent.setString(COSName.T, "parent");
        parent.setItem(COSName.FT, COSName.getPDFName("Tx"));
        PDAnnotationWidget kid = kidFieldOf(parent, "kid");
        parent.setItem(COSName.KIDS, new COSArray(kid.getCOSObject()));
        (kidIsRelevant ? relevant : discarded).setAnnotations(List.of(kid));
        PDAcroForm form = new PDAcroForm(source);
        form.addFields(List.of(PDFieldFactory.createField(form, parent, null)));
        mapping.clear();
        mapping.addLookupEntry(relevant, new PDPage());
        annotationsLookup = new AnnotationsDistiller(source).retainRelevantAnnotations(mapping);
        victim.mergeForm(form, annotationsLookup);
    }

    private PDAnnotationWidget kidFieldOf(COSDictionary parent, String name) {
        PDAnnotationWidget kid = new PDAnnotationWidget();
        kid.getCOSObject().setString(COSName.T, name);
        kid.getCOSObject().setItem(COSName.PARENT, parent);
        return kid;
    }

    @Test
    public void mergeRootFieldListedTwice() throws IOException {
        assertRootFieldListedTwiceIsMergedOnce(AcroFormPolicy.MERGE);
    }

    @Test
    public void mergeRenamingRootFieldListedTwice() throws IOException {
        assertRootFieldListedTwiceIsMergedOnce(AcroFormPolicy.MERGE_RENAMING_EXISTING_FIELDS);
    }

    private void assertRootFieldListedTwiceIsMergedOnce(AcroFormPolicy policy) throws IOException {
        try (PDDocument source = new PDDocument()) {
            PDPage page = new PDPage();
            source.addPage(page);
            COSDictionary field = new COSDictionary();
            field.setString(COSName.T, "twice");
            field.setItem(COSName.FT, COSName.getPDFName("Tx"));
            PDAnnotationWidget widget = new PDAnnotationWidget();
            widget.getCOSObject().setItem(COSName.PARENT, field);
            field.setItem(COSName.KIDS, new COSArray(widget.getCOSObject()));
            page.setAnnotations(List.of(widget));
            PDAcroForm form = new PDAcroForm(source);
            form.getCOSObject().setItem(COSName.FIELDS, new COSArray(field, field));
            mapping.clear();
            mapping.addLookupEntry(page, new PDPage());
            annotationsLookup = new AnnotationsDistiller(source).retainRelevantAnnotations(mapping);

            AcroFormsMerger victim = new AcroFormsMerger(policy, new PDDocument());
            victim.mergeForm(form, annotationsLookup);

            List<PDField> merged = victim.getForm().getFields();
            assertEquals(1, merged.size());
            assertEquals("twice", merged.get(0).getPartialName());
            List<PDAnnotationWidget> widgets = ((PDTerminalField) merged.get(0)).getWidgets();
            assertEquals(1, widgets.size());
            assertSame(merged.get(0).getCOSObject(), widgets.get(0).getCOSObject().getDictionaryObject(COSName.PARENT));
        }
    }

    @Test
    public void mergeKidFieldListedAmongRootFields() throws IOException {
        try (PDDocument source = new PDDocument()) {
            PDPage page = new PDPage();
            source.addPage(page);
            COSDictionary parent = new COSDictionary();
            parent.setString(COSName.T, "parent");
            PDAnnotationWidget kid = kidFieldOf(parent, "kid");
            kid.getCOSObject().setItem(COSName.FT, COSName.getPDFName("Tx"));
            parent.setItem(COSName.KIDS, new COSArray(kid.getCOSObject()));
            page.setAnnotations(List.of(kid));
            PDAcroForm form = new PDAcroForm(source);
            form.getCOSObject().setItem(COSName.FIELDS, new COSArray(parent, kid.getCOSObject()));
            mapping.clear();
            mapping.addLookupEntry(page, new PDPage());
            annotationsLookup = new AnnotationsDistiller(source).retainRelevantAnnotations(mapping);

            AcroFormsMerger victim = new AcroFormsMerger(AcroFormPolicy.MERGE, new PDDocument());
            victim.mergeForm(form, annotationsLookup);

            PDField mergedKid = victim.getForm().getField("parent.kid");
            assertNotNull(mergedKid);
            List<PDAnnotationWidget> widgets = ((PDTerminalField) mergedKid).getWidgets();
            assertEquals(1, widgets.size());
            assertSame(mergedKid.getCOSObject(), widgets.get(0).getCOSObject().getDictionaryObject(COSName.PARENT));
        }
    }

    @Test
    public void mergeOrphanWidgetWithParentLoop() throws IOException {
        assertOrphanWidgetWithParentLoopIsIgnored(AcroFormPolicy.MERGE);
    }

    @Test
    public void mergeRenamingOrphanWidgetWithParentLoop() throws IOException {
        assertOrphanWidgetWithParentLoopIsIgnored(AcroFormPolicy.MERGE_RENAMING_EXISTING_FIELDS);
    }

    private void assertOrphanWidgetWithParentLoopIsIgnored(AcroFormPolicy policy) throws IOException {
        try (PDDocument source = new PDDocument()) {
            PDPage page = new PDPage();
            source.addPage(page);
            COSDictionary first = new COSDictionary();
            first.setString(COSName.T, "first");
            COSDictionary second = new COSDictionary();
            second.setString(COSName.T, "second");
            first.setItem(COSName.PARENT, second);
            second.setItem(COSName.PARENT, first);
            second.setItem(COSName.KIDS, new COSArray(first));
            PDAnnotationWidget widget = new PDAnnotationWidget();
            widget.getCOSObject().setItem(COSName.FT, COSName.getPDFName("Tx"));
            widget.getCOSObject().setItem(COSName.PARENT, first);
            first.setItem(COSName.KIDS, new COSArray(widget.getCOSObject()));
            page.setAnnotations(List.of(widget));
            // none of them is listed among the fields of the form
            PDAcroForm form = new PDAcroForm(source);
            mapping.clear();
            mapping.addLookupEntry(page, new PDPage());
            annotationsLookup = new AnnotationsDistiller(source).retainRelevantAnnotations(mapping);

            AcroFormsMerger victim = new AcroFormsMerger(policy, new PDDocument());
            assertTimeoutPreemptively(Duration.ofSeconds(10), () -> victim.mergeForm(form, annotationsLookup));

            assertTrue(victim.getForm().getFields().isEmpty());
            assertNull(annotationsLookup.lookup(widget).getCOSObject().getDictionaryObject(COSName.PARENT));
        }
    }

    @Test
    public void mergeWithHierarchy() throws IOException {
        PDDocument destination = new PDDocument();
        AcroFormsMerger victim = new AcroFormsMerger(AcroFormPolicy.MERGE, destination);
        assertNotNull(document.getDocumentCatalog().getAcroForm());
        victim.mergeForm(document.getDocumentCatalog().getAcroForm(), annotationsLookup);
        mapping.clear();
        annotationsLookup.clear();

        try (PDDocument anotherDoc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getClassLoader().getResourceAsStream("pdf/forms/simple_form_with_hierarchy.pdf")))) {
            mapping.addLookupEntry(anotherDoc.getPage(0), new PDPage());
            annotationsLookup = new AnnotationsDistiller(anotherDoc).retainRelevantAnnotations(mapping);
            victim.mergeForm(anotherDoc.getDocumentCatalog().getAcroForm(), annotationsLookup);

            assertFalse(victim.getForm().getFields().isEmpty());
            PDAcroForm form = victim.getForm();
            assertNotNull(form.getField("node.leaf"));
            assertEquals(5, form.getFields().size());
        }
    }

    @Test
    public void mergeWithHierarchySameRootNodeName() throws IOException {
        PDDocument destination = new PDDocument();
        AcroFormsMerger victim = new AcroFormsMerger(AcroFormPolicy.MERGE, destination);
        mapping.clear();
        annotationsLookup.clear();

        try (PDDocument anotherDoc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getClassLoader().getResourceAsStream("pdf/forms/simple_form_with_hierarchy.pdf")))) {
            mapping.addLookupEntry(anotherDoc.getPage(0), new PDPage());
            annotationsLookup = new AnnotationsDistiller(anotherDoc).retainRelevantAnnotations(mapping);
            victim.mergeForm(anotherDoc.getDocumentCatalog().getAcroForm(), annotationsLookup);
        }
        mapping.clear();
        annotationsLookup.clear();

        try (PDDocument anotherDoc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getClassLoader()
                        .getResourceAsStream("pdf/forms/simple_form_with_hierarchy_same_root.pdf")))) {
            mapping.addLookupEntry(anotherDoc.getPage(0), new PDPage());
            annotationsLookup = new AnnotationsDistiller(anotherDoc).retainRelevantAnnotations(mapping);
            victim.mergeForm(anotherDoc.getDocumentCatalog().getAcroForm(), annotationsLookup);
        }

        PDAcroForm form = victim.getForm();
        assertFalse(form.getFields().isEmpty());
        assertNotNull(form.getField("node.leaf"));
        assertNotNull(form.getField("node.text"));
        assertNotNull(form.getField("node.anothertext"));
        assertEquals(1, form.getFields().size());
    }

    @Test
    public void mergeRenamingWithHierarchy() throws IOException {
        PDDocument destination = new PDDocument();
        AcroFormsMerger victim = new AcroFormsMerger(AcroFormPolicy.MERGE_RENAMING_EXISTING_FIELDS, destination);
        assertNotNull(document.getDocumentCatalog().getAcroForm());
        victim.mergeForm(document.getDocumentCatalog().getAcroForm(), annotationsLookup);
        mapping.clear();
        annotationsLookup.clear();

        try (PDDocument anotherDoc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getClassLoader().getResourceAsStream("pdf/forms/simple_form_with_hierarchy.pdf")))) {
            mapping.addLookupEntry(anotherDoc.getPage(0), new PDPage());
            annotationsLookup = new AnnotationsDistiller(anotherDoc).retainRelevantAnnotations(mapping);
            victim.mergeForm(anotherDoc.getDocumentCatalog().getAcroForm(), annotationsLookup);
            mapping.clear();
            annotationsLookup.clear();
            mapping.addLookupEntry(anotherDoc.getPage(0), new PDPage());
            annotationsLookup = new AnnotationsDistiller(anotherDoc).retainRelevantAnnotations(mapping);
            victim.mergeForm(anotherDoc.getDocumentCatalog().getAcroForm(), annotationsLookup);

            assertFalse(victim.getForm().getFields().isEmpty());
            PDAcroForm form = victim.getForm();
            assertNotNull(form.getField("node.leaf"));
            assertEquals(6, form.getFields().size());
        }
    }

    @Test
    public void mergeHalfFormWithAnnotations() throws IOException {
        PDDocument destination = new PDDocument();
        AcroFormsMerger victim = new AcroFormsMerger(AcroFormPolicy.MERGE, destination);
        assertNotNull(document.getDocumentCatalog().getAcroForm());
        victim.mergeForm(document.getDocumentCatalog().getAcroForm(), annotationsLookup);
        mapping.clear();
        annotationsLookup.clear();

        try (PDDocument anotherDoc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getClassLoader().getResourceAsStream("pdf/forms/two_pages_form.pdf")))) {
            mapping.addLookupEntry(anotherDoc.getPage(0), new PDPage());
            annotationsLookup = new AnnotationsDistiller(anotherDoc).retainRelevantAnnotations(mapping);
            victim.mergeForm(anotherDoc.getDocumentCatalog().getAcroForm(), annotationsLookup);

            assertFalse(victim.getForm().getFields().isEmpty());
            assertNull(destination.getDocumentCatalog().getAcroForm());
        }
    }

    @Test
    // AcroForm fields array is empty. Widget and Field dictionaries are merged and there is no fields hierarchy
    public void mergeOrphansFieldsMergedWidgetNoHierarchy() throws IOException {
        PDDocument destination = new PDDocument();
        AcroFormsMerger victim = new AcroFormsMerger(AcroFormPolicy.MERGE, destination);
        mapping.clear();
        annotationsLookup.clear();

        try (PDDocument anotherDoc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getClassLoader()
                        .getResourceAsStream("pdf/forms/form_orphan_fields_merged_dic_no_hierarchy.pdf")))) {
            PDPage destPage = new PDPage();
            mapping.addLookupEntry(anotherDoc.getPage(0), destPage);
            annotationsLookup = new AnnotationsDistiller(anotherDoc).retainRelevantAnnotations(mapping);
            victim.mergeForm(anotherDoc.getDocumentCatalog().getAcroForm(), annotationsLookup);

            assertEquals(2, victim.getForm().getFields().size());
            assertEquals(4, destPage.getAnnotations().size());
        }
    }

    @Test
    // AcroForm fields array is empty. Widget is a kid of the Field dictionaries and there is no fields hierarchy
    public void mergeOrphansFieldsWithWidgetKidsNoHierarchy() throws IOException {
        PDDocument destination = new PDDocument();
        AcroFormsMerger victim = new AcroFormsMerger(AcroFormPolicy.MERGE, destination);
        mapping.clear();
        annotationsLookup.clear();

        try (PDDocument anotherDoc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getClassLoader().getResourceAsStream("pdf/forms/form_orphan_fields_no_hierarchy.pdf")))) {
            PDPage destPage = new PDPage();
            mapping.addLookupEntry(anotherDoc.getPage(0), destPage);
            annotationsLookup = new AnnotationsDistiller(anotherDoc).retainRelevantAnnotations(mapping);
            victim.mergeForm(anotherDoc.getDocumentCatalog().getAcroForm(), annotationsLookup);

            assertEquals(2, victim.getForm().getFields().size());
            assertEquals(4, destPage.getAnnotations().size());
        }
    }

    @Test
    // AcroForm fields array is empty. Widget is a kid of the Field dictionaries and there is a fields hierarchy
    public void mergeOrphansFieldsWithWidgetKidsWithHierarchy() throws IOException {
        PDDocument destination = new PDDocument();
        AcroFormsMerger victim = new AcroFormsMerger(AcroFormPolicy.MERGE, destination);
        mapping.clear();
        annotationsLookup.clear();

        try (PDDocument anotherDoc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getClassLoader().getResourceAsStream("pdf/forms/form_orphan_fields_with_hierarchy.pdf")))) {
            PDPage destPage = new PDPage();
            mapping.addLookupEntry(anotherDoc.getPage(0), destPage);
            annotationsLookup = new AnnotationsDistiller(anotherDoc).retainRelevantAnnotations(mapping);
            victim.mergeForm(anotherDoc.getDocumentCatalog().getAcroForm(), annotationsLookup);

            assertEquals(1, victim.getForm().getFields().size());
            PDField field = victim.getForm().getFields().get(0);
            assertFalse(field.isTerminal());
            assertEquals(2, ((PDNonTerminalField) field).getChildren().size());
            assertEquals(4, destPage.getAnnotations().size());
        }
    }

    @Test
    // AcroForm fields array is empty. Widget and Field dictionaries are merged and there is a fields hierarchy
    public void mergeOrphansFieldsMergedWidgetWithHierarchy() throws IOException {
        PDDocument destination = new PDDocument();
        AcroFormsMerger victim = new AcroFormsMerger(AcroFormPolicy.MERGE, destination);
        mapping.clear();
        annotationsLookup.clear();

        try (PDDocument anotherDoc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getClassLoader()
                        .getResourceAsStream("pdf/forms/form_orphan_fields_merged_dic_with_hierarchy.pdf")))) {
            PDPage destPage = new PDPage();
            mapping.addLookupEntry(anotherDoc.getPage(0), destPage);
            annotationsLookup = new AnnotationsDistiller(anotherDoc).retainRelevantAnnotations(mapping);
            victim.mergeForm(anotherDoc.getDocumentCatalog().getAcroForm(), annotationsLookup);

            assertEquals(1, victim.getForm().getFields().size());
            PDField field = victim.getForm().getFields().get(0);
            assertFalse(field.isTerminal());
            assertEquals(2, ((PDNonTerminalField) field).getChildren().size());
            assertEquals(4, destPage.getAnnotations().size());
        }
    }

    @Test
    public void mergeSame() throws IOException {
        PDDocument destination = new PDDocument();
        AcroFormsMerger victim = new AcroFormsMerger(AcroFormPolicy.MERGE, destination);
        assertNotNull(document.getDocumentCatalog().getAcroForm());
        victim.mergeForm(document.getDocumentCatalog().getAcroForm(), annotationsLookup);
        mapping.clear();
        annotationsLookup.clear();

        PDDocument sameDoc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getClassLoader().getResourceAsStream("pdf/forms/simple_form.pdf")));
        for (PDPage current : sameDoc.getPages()) {
            mapping.addLookupEntry(current, new PDPage());
            annotationsLookup = new AnnotationsDistiller(sameDoc).retainRelevantAnnotations(mapping);
        }
        victim.mergeForm(sameDoc.getDocumentCatalog().getAcroForm(), annotationsLookup);

        assertFalse(victim.getForm().getFields().isEmpty());

        assertEquals(4, victim.getForm().getFields().size());
        for (PDField field : victim.getForm().getFieldTree()) {
            if (field.isTerminal()) {
                // System.out.println(field.getFullyQualifiedName() + " " + field.getWidgets().size() + " " + field.getClass().getSimpleName());
                if (field.getFullyQualifiedName().startsWith("Choice_Caption_")) {
                    assertEquals(4, field.getWidgets().size());
                } else {
                    assertEquals(2, field.getWidgets().size());
                }
            }
        }
        assertNull(destination.getDocumentCatalog().getAcroForm());
    }

    @Test
    public void mergeRenaming() throws IOException {
        PDDocument destination = new PDDocument();
        AcroFormsMerger victim = new AcroFormsMerger(AcroFormPolicy.MERGE_RENAMING_EXISTING_FIELDS, destination);
        assertNotNull(document.getDocumentCatalog().getAcroForm());
        victim.mergeForm(document.getDocumentCatalog().getAcroForm(), annotationsLookup);
        mapping.clear();
        annotationsLookup.clear();

        PDDocument sameDoc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getClassLoader().getResourceAsStream("pdf/forms/simple_form.pdf")));
        for (PDPage current : sameDoc.getPages()) {
            mapping.addLookupEntry(current, new PDPage());
            annotationsLookup = new AnnotationsDistiller(sameDoc).retainRelevantAnnotations(mapping);
        }
        victim.mergeForm(sameDoc.getDocumentCatalog().getAcroForm(), annotationsLookup);

        assertFalse(victim.getForm().getFields().isEmpty());
        assertEquals(8, victim.getForm().getFields().size());
        for (PDField field : victim.getForm().getFieldTree()) {
            if (field instanceof PDRadioButton) {
                assertEquals(2, field.getWidgets().size(), field.getPartialName());
            } else {
                assertEquals(1, field.getWidgets().size());
            }
        }
        assertNull(destination.getDocumentCatalog().getAcroForm());
    }

    @Test
    public void mergeWithSignatureRemovesSignatureValue() throws IOException {
        PDDocument destination = new PDDocument();
        AcroFormsMerger victim = new AcroFormsMerger(AcroFormPolicy.MERGE, destination);
        assertNotNull(document.getDocumentCatalog().getAcroForm());
        victim.mergeForm(document.getDocumentCatalog().getAcroForm(), annotationsLookup);
        mapping.clear();
        annotationsLookup.clear();

        PDDocument anotherDoc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getClassLoader().getResourceAsStream("pdf/forms/simple_form_with_signature_signed.pdf")));
        for (PDPage current : anotherDoc.getPages()) {
            mapping.addLookupEntry(current, new PDPage());
            annotationsLookup = new AnnotationsDistiller(anotherDoc).retainRelevantAnnotations(mapping);
        }
        victim.mergeForm(anotherDoc.getDocumentCatalog().getAcroForm(), annotationsLookup);

        assertFalse(victim.getForm().getFields().isEmpty());

        PDAcroForm form = victim.getForm();
        assertNotNull(form);
        PDField signature = null;
        for (PDField current : form.getFieldTree()) {
            if (Objects.equals(current.getFieldType(), COSName.SIG.getName())) {
                signature = current;
            }
        }
        assertNotNull(signature);
        assertEquals("", signature.getValueAsString());
        assertTrue(form.isSignaturesExist());
    }

    @Test
    public void calculationOrderIsKept() throws IOException {
        PDDocument destination = new PDDocument();
        AcroFormsMerger victim = new AcroFormsMerger(AcroFormPolicy.MERGE, destination);
        assertNotNull(document.getDocumentCatalog().getAcroForm());
        mapping.clear();

        try (PDDocument anotherDoc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getClassLoader().getResourceAsStream("pdf/forms/test_form_with_calc.pdf")))) {
            mapping.addLookupEntry(anotherDoc.getPage(0), new PDPage());
            annotationsLookup = new AnnotationsDistiller(anotherDoc).retainRelevantAnnotations(mapping);
            victim.mergeForm(anotherDoc.getDocumentCatalog().getAcroForm(), annotationsLookup);

            assertEquals(2, victim.getForm().getFields().size());
            assertEquals(1, victim.getForm().getCalculationOrder().size());
        }
    }

    @Test
    public void mergeRnamingSameCalculationOrderIsMerged() throws IOException {
        PDDocument destination = new PDDocument();
        AcroFormsMerger victim = new AcroFormsMerger(AcroFormPolicy.MERGE_RENAMING_EXISTING_FIELDS, destination);
        assertNotNull(document.getDocumentCatalog().getAcroForm());
        assertNotNull(document.getDocumentCatalog().getAcroForm());
        mapping.clear();

        PDDocument doc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getClassLoader().getResourceAsStream("pdf/forms/test_form_with_calc.pdf")));
        mapping.addLookupEntry(doc.getPage(0), new PDPage());
        annotationsLookup = new AnnotationsDistiller(doc).retainRelevantAnnotations(mapping);
        victim.mergeForm(doc.getDocumentCatalog().getAcroForm(), annotationsLookup);
        mapping.clear();

        PDDocument anotherDoc = PDFParser.parse(SeekableSources.inMemorySeekableSourceFrom(
                getClass().getClassLoader().getResourceAsStream("pdf/forms/test_form_with_calc.pdf")));
        mapping.addLookupEntry(anotherDoc.getPage(0), new PDPage());
        annotationsLookup = new AnnotationsDistiller(anotherDoc).retainRelevantAnnotations(mapping);
        victim.mergeForm(anotherDoc.getDocumentCatalog().getAcroForm(), annotationsLookup);

        assertEquals(4, victim.getForm().getFields().size());
        assertEquals(2, victim.getForm().getCalculationOrder().size());
    }
}
