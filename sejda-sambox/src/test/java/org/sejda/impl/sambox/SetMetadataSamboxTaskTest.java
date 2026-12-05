/*
 * Copyright 2015 by Edi Weissmann (edi.weissmann@gmail.com)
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
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package org.sejda.impl.sambox;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.sejda.impl.sambox.component.DocumentMetadata;
import org.sejda.model.input.PdfSource;
import org.sejda.model.input.PdfStreamSource;
import org.sejda.model.output.ExistingOutputPolicy;
import org.sejda.model.parameter.SetMetadataParameters;
import org.sejda.model.pdf.PdfMetadataFields;
import org.sejda.model.pdf.PdfVersion;
import org.sejda.model.task.Task;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.cos.COSStream;
import org.sejda.sambox.output.WriteOption;
import org.sejda.sambox.pdmodel.PDDocument;
import org.sejda.sambox.pdmodel.PDDocumentInformation;
import org.sejda.sambox.pdmodel.PDPage;
import org.sejda.sambox.pdmodel.common.PDMetadata;
import org.sejda.sambox.util.DateConverter;
import org.sejda.tests.tasks.BaseTaskTest;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpressionException;
import javax.xml.xpath.XPathFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.function.Consumer;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.sejda.tests.TestUtils.customInput;
import static org.sejda.tests.TestUtils.mediumInput;
import static org.sejda.tests.TestUtils.shortInput;
import static org.sejda.tests.TestUtils.stronglyEncryptedInput;

/**
 * set metadata task test for the pdfbox implementation
 *
 * @author Nero Couvalli
 */
public class SetMetadataSamboxTaskTest extends BaseTaskTest<SetMetadataParameters> {
    private SetMetadataParameters parameters = new SetMetadataParameters();

    private void setUpParams(PdfSource<?> source) {
        parameters.setCompress(true);
        parameters.setVersion(PdfVersion.VERSION_1_7);
        parameters.put(PdfMetadataFields.AUTHOR, "test_author");
        parameters.put(PdfMetadataFields.KEYWORDS, "test_keywords");
        parameters.put(PdfMetadataFields.SUBJECT, "test_subject");
        parameters.put(PdfMetadataFields.TITLE, "test_title");
        parameters.put("CreationDate", "D:20150814090348+02'00'");
        parameters.put("ModDate", "D:20170814090348+02'00'");
        parameters.put("Producer", "test_producer");
        parameters.put("Custom field", "custom_field_value");

        parameters.removeAllSources();
        parameters.addSource(source);
        parameters.setExistingOutputPolicy(ExistingOutputPolicy.OVERWRITE);
    }

    @Test
    public void testExecute() throws IOException {
        setUpParams(shortInput());
        doExecute();
    }

    @Test
    public void testExecuteEncrypted() throws IOException {
        setUpParams(stronglyEncryptedInput());
        doExecute();
    }

    @Test
    public void removingField() throws IOException {
        SetMetadataParameters parameters = new SetMetadataParameters();
        parameters.addFieldsToRemove(Arrays.asList("Creator", "Author", "RandomStringThatDoesNotExist"));
        parameters.addSource(shortInput());

        parameters.setExistingOutputPolicy(ExistingOutputPolicy.OVERWRITE);
        testContext.directoryOutputTo(parameters);
        execute(parameters);

        PDDocument document = testContext.assertTaskCompleted();
        PDDocumentInformation info = document.getDocumentInformation();
        assertNull(info.getAuthor());
        assertNull(info.getCreator());
    }

    @Test
    public void multipleFiles() throws IOException {
        SetMetadataParameters parameters = new SetMetadataParameters();
        String author = "test_author_" + new Date().getTime();
        parameters.put(PdfMetadataFields.AUTHOR, author);
        parameters.addSource(shortInput());
        parameters.addSource(mediumInput());

        parameters.setExistingOutputPolicy(ExistingOutputPolicy.OVERWRITE);
        testContext.directoryOutputTo(parameters);
        execute(parameters);

        testContext.assertTaskCompleted();
        testContext.forEachPdfOutput(document -> {
            PDDocumentInformation info = document.getDocumentInformation();
            Assertions.assertEquals(author, info.getAuthor());
        });
    }

    @Test
    public void doesNotChangeProducerAndModificationDate() throws IOException {
        SetMetadataParameters parameters = new SetMetadataParameters();
        parameters.put(PdfMetadataFields.AUTHOR, "test_author");
        parameters.addSource(mediumInput());

        parameters.setUpdateCreatorProducerModifiedDate(false);

        parameters.setExistingOutputPolicy(ExistingOutputPolicy.OVERWRITE);
        testContext.directoryOutputTo(parameters);
        execute(parameters);

        testContext.assertTaskCompleted();
        testContext.forEachPdfOutput(document -> {
            PDDocumentInformation info = document.getDocumentInformation();
            Assertions.assertEquals("iText 2.1.7 by 1T3XT", info.getProducer());
            assertNull(info.getCreator());
            Assertions.assertEquals(DateConverter.toCalendar("D:20111010235709+02'00'"), info.getModificationDate());
        });
    }

    private String getNodeValue(Document xmlDoc, String path) throws XPathExpressionException {
        XPath xPath = XPathFactory.newInstance().newXPath();
        Node node = (Node) xPath.compile(path).evaluate(xmlDoc, XPathConstants.NODE);
        if (node != null) {
            return node.getTextContent();
        } else {
            return null;
        }
    }
    
    @Test
    public void xmpMetadataInvalidXML() throws IOException {
        setUpParams(customInput("pdf/xmp_metadata_invalid_xml.pdf"));
        parameters.put(PdfMetadataFields.CREATOR, "test_creator");
        parameters.put("Producer", "test_producer");

        parameters.setExistingOutputPolicy(ExistingOutputPolicy.OVERWRITE);
        testContext.directoryOutputTo(parameters);

        execute(parameters);

        testContext.assertTaskCompleted();
        testContext.assertTaskWarning("Some metadata elements could not be updated");
    }

    private String getNodeAttrValue(Document xmlDoc, String attrName) throws XPathExpressionException {
        String tagName = attrName.split(":")[1];
        String path = "//*[@" + tagName + "]";
        XPath xPath = XPathFactory.newInstance().newXPath();
        Node node = (Node) xPath.compile(path).evaluate(xmlDoc, XPathConstants.NODE);
        if (node != null) {
            Node attr = node.getAttributes().getNamedItem(attrName);
            if(attr != null){
                return attr.getNodeValue();    
            }
            
        }

        return null;
    }
    
    private void assertNullAttrValue(Document xmlDoc, String attrName) throws XPathExpressionException {
        assertNull(getNodeAttrValue(xmlDoc, attrName));
    }
    
    private void assertNodeEquals(String expected, Document xmlDoc, String nodeName) throws XPathExpressionException {
        assertEquals(expected, getNodeValue(xmlDoc, "//*[name()='" + nodeName +"']"));
    }

    private void assertNullNode(Document xmlDoc, String nodeName) throws XPathExpressionException {
        assertNull(getNodeValue(xmlDoc, "//*[name()='" + nodeName +"']"));
    }

    @Test
    public void updatedXmpMetadata() throws IOException {
        setUpParams(stronglyEncryptedInput());
        parameters.put(PdfMetadataFields.CREATOR, "test_creator");
        parameters.put("Producer", "test_producer");

        parameters.setExistingOutputPolicy(ExistingOutputPolicy.OVERWRITE);
        testContext.directoryOutputTo(parameters);
        
        Date now = new Date();

        // exact second might be different
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm");
        dateFormat.setTimeZone(TimeZone.getTimeZone("UTC"));
        String nowUptoMinute = dateFormat.format(now);
        
        execute(parameters);

        testContext.assertTaskCompleted();
        testContext.forEachPdfOutput(document -> {
            try {
                DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
                DocumentBuilder b = f.newDocumentBuilder();
                Document xmlDoc = b.parse(document.getDocumentCatalog().getMetadata().createInputStream());

                assertEquals("2015-08-14T07:03:48Z", getNodeValue(xmlDoc, "//*[name()='xmp:CreateDate']"));
                assertEquals("2017-08-14T07:03:48Z", getNodeValue(xmlDoc, "//*[name()='xmp:ModifyDate']"));
                assertEquals("test_keywords", getNodeValue(xmlDoc, "//*[name()='pdf:Keywords']"));
                assertEquals("test_producer", getNodeValue(xmlDoc, "//*[name()='pdf:Producer']"));
                assertEquals("test_creator", getNodeValue(xmlDoc, "//*[name()='xmp:CreatorTool']"));

                assertThat(getNodeValue(xmlDoc, "//*[name()='xmp:MetadataDate']"), startsWith(nowUptoMinute));

            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    @Test
    public void invalidXmlChars_updatedXmpMetadata() throws IOException {
        setUpParams(stronglyEncryptedInput());
        parameters.put(PdfMetadataFields.CREATOR, "test_creator\u0000");
        parameters.put("Producer", "test_\u0000producer");

        parameters.setExistingOutputPolicy(ExistingOutputPolicy.OVERWRITE);
        testContext.directoryOutputTo(parameters);

        execute(parameters);

        testContext.assertTaskCompleted();
        testContext.forEachPdfOutput(document -> {
            try {
                DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
                DocumentBuilder b = f.newDocumentBuilder();
                Document xmlDoc = b.parse(document.getDocumentCatalog().getMetadata().createInputStream());

                assertEquals("test_producer", getNodeValue(xmlDoc, "//*[name()='pdf:Producer']"));
                assertEquals("test_creator", getNodeValue(xmlDoc, "//*[name()='xmp:CreatorTool']"));

            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }
    
    @Test
    public void xmpMetadataMissingNamespaceAndWithAttributesInsteadofNodes() throws IOException {
        setUpParams(customInput("pdf/xmp_metadata_missing_xmp_namespace.pdf"));
        parameters.put(PdfMetadataFields.CREATOR, "test_creator");
        parameters.put("Producer", "test_producer");

        parameters.setExistingOutputPolicy(ExistingOutputPolicy.OVERWRITE);
        testContext.directoryOutputTo(parameters);

        execute(parameters);

        testContext.assertTaskCompleted();
        testContext.forEachPdfOutput(document -> {
            try {
                DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
                DocumentBuilder b = f.newDocumentBuilder();
                Document xmlDoc = b.parse(document.getDocumentCatalog().getMetadata().createInputStream());

                // the values written as attributes are written as elements
                assertNullAttrValue(xmlDoc, "xmp:CreateDate");
                assertNullAttrValue(xmlDoc, "xmp:ModifyDate");
                assertNullAttrValue(xmlDoc, "pdf:Producer");
                assertNullAttrValue(xmlDoc, "xmp:CreatorTool");

                assertNodeEquals("2015-08-14T07:03:48Z", xmlDoc, "xmp:CreateDate");
                assertNodeEquals("2017-08-14T07:03:48Z", xmlDoc, "xmp:ModifyDate");
                assertNodeEquals("test_producer", xmlDoc, "pdf:Producer");
                assertNodeEquals("test_creator", xmlDoc, "xmp:CreatorTool");

                // the fields that the XMP didn't have are added
                assertNodeEquals("test_keywords", xmlDoc, "pdf:Keywords");
                assertEquals(List.of("test_title"), getListItems(xmlDoc, "dc:title"));
                assertEquals(List.of("test_author"), getListItems(xmlDoc, "dc:creator"));

                // the xmp prefix is declared now
                assertNamespacesDeclared(document);

            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    @Test
    public void xmpMetadataMissingNamespace_rdf() throws IOException {
        Locale.setDefault(Locale.US);
        setUpParams(customInput("pdf/xmp_metadata_missing_rdf_namespace.pdf"));
        String random = Long.toString(System.currentTimeMillis());
        String producer = "test_producer_" + random;
        String creator = "test_creator_" + random;
        
        parameters.put(PdfMetadataFields.CREATOR, creator);
        parameters.put("Producer", producer);

        parameters.setExistingOutputPolicy(ExistingOutputPolicy.OVERWRITE);
        testContext.directoryOutputTo(parameters);

        execute(parameters);

        testContext.assertTaskCompleted();
        testContext.forEachPdfOutput(document -> {
            try {
                DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
                DocumentBuilder b = f.newDocumentBuilder();
                Document xmlDoc = b.parse(document.getDocumentCatalog().getMetadata().createInputStream());

                assertEquals(producer, getNodeValue(xmlDoc, "//*[name()='pdf:Producer']"));
                // the other declarations of the document are still there
                assertEquals(List.of("da-DK"), getListItems(xmlDoc, "dc:language"));
                assertNamespacesDeclared(document);

            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    @Test
    public void updatedXmpMetadataRemoveFields() throws IOException {
        setUpParams(stronglyEncryptedInput());
        parameters.addFieldsToRemove(Arrays.asList("Producer", "ModDate"));

        parameters.setExistingOutputPolicy(ExistingOutputPolicy.OVERWRITE);
        testContext.directoryOutputTo(parameters);
        execute(parameters);

        testContext.assertTaskCompleted();
        testContext.forEachPdfOutput(document -> {
            try {
                DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
                DocumentBuilder b = f.newDocumentBuilder();
                Document xmlDoc = b.parse(document.getDocumentCatalog().getMetadata().createInputStream());

                assertNullNode(xmlDoc, "xmp:ModifyDate");
                assertNullNode(xmlDoc, "pdf:Producer");

            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    private List<String> getListItems(Document xmlDoc, String nodeName) throws XPathExpressionException {
        XPath xPath = XPathFactory.newInstance().newXPath();
        NodeList nodes = (NodeList) xPath.compile("//*[name()='" + nodeName + "']//*[name()='rdf:li']")
                .evaluate(xmlDoc, XPathConstants.NODESET);
        List<String> items = new ArrayList<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            items.add(nodes.item(i).getTextContent());
        }
        return items;
    }

    private Document parseXmp(PDDocument document) throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        DocumentBuilder b = f.newDocumentBuilder();
        return b.parse(document.getDocumentCatalog().getMetadata().createInputStream());
    }

    // fails if a prefix is used without its namespace being declared
    private static void assertNamespacesDeclared(PDDocument document) throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        f.newDocumentBuilder().parse(document.getDocumentCatalog().getMetadata().createInputStream());
    }

    // =================================================================================================================
    // The standard fields: title, author, subject, keywords, creator, producer, creation date, modification date
    //
    // A PDF stores them twice: in the document information dictionary ("Info" below) and in the XMP metadata.
    // The task treats them as one set of values (see DocumentMetadata):
    //   1. the value of a field is the one in the XMP, or the one in the Info if the XMP doesn't have it
    //   2. the task sets or removes fields
    //   3. all the fields are written to both, which hold the same values afterwards
    //
    // The other fields of the Info are custom fields. When the task sets or removes one, it does it in both too.
    //
    // Each test below makes a small document with the Info and the XMP it needs, runs the task on it and looks at the
    // Info and the XMP of the result:
    //
    //   Result result = setMetadata(pdfWith(INFO, XMP), fields -> fields.put("Title", "new_title"));
    //
    //   assertEquals("new_title", result.info("Title"));
    //   assertEquals(List.of("new_title"), result.xmp("dc:title"));
    //
    // Where each field is in the XMP:
    //   Title        dc:title            Subject    dc:description     Author        dc:creator (a list)
    //   Keywords     pdf:Keywords        Creator    xmp:CreatorTool    Producer      pdf:Producer
    //   CreationDate xmp:CreateDate      ModDate    xmp:ModifyDate
    // =================================================================================================================

    /**
     * Info with a value for each field, all starting with "old_"
     */
    private static final Map<String, String> INFO = Map.of(
            "Title", "old_title",
            "Author", "old_author",
            "Subject", "old_subject",
            "Keywords", "old_keywords",
            "Creator", "old_creator",
            "Producer", "old_producer",
            "CreationDate", "D:20200102030405Z",
            "ModDate", "D:20200102030405Z");

    /**
     * XMP with the same values as {@link #INFO}
     */
    private static final String XMP = xmpWith("""
             <rdf:Description rdf:about="">
              <dc:title><rdf:Alt><rdf:li xml:lang="x-default">old_title</rdf:li></rdf:Alt></dc:title>
              <dc:creator><rdf:Seq><rdf:li>old_author</rdf:li></rdf:Seq></dc:creator>
              <dc:description><rdf:Alt><rdf:li xml:lang="x-default">old_subject</rdf:li></rdf:Alt></dc:description>
              <pdf:Keywords>old_keywords</pdf:Keywords>
              <pdf:Producer>old_producer</pdf:Producer>
              <xmp:CreatorTool>old_creator</xmp:CreatorTool>
              <xmp:CreateDate>2020-01-02T03:04:05Z</xmp:CreateDate>
              <xmp:ModifyDate>2020-01-02T03:04:05Z</xmp:ModifyDate>
              <xmp:MetadataDate>2020-01-02T03:04:05Z</xmp:MetadataDate>
             </rdf:Description>""");

    /**
     * XMP with another value for each field, all starting with "xmp_": two authors, a title in two languages, a
     * creation date in the +02:00 time zone
     */
    private static final String OTHER_XMP = xmpWith("""
             <rdf:Description rdf:about="">
              <dc:title>
               <rdf:Alt>
                <rdf:li xml:lang="fr-FR">xmp_titre</rdf:li>
                <rdf:li xml:lang="x-default">xmp_title</rdf:li>
               </rdf:Alt>
              </dc:title>
              <dc:creator><rdf:Seq><rdf:li>Xmp Author One</rdf:li><rdf:li>Xmp Author Two</rdf:li></rdf:Seq></dc:creator>
              <dc:description><rdf:Alt><rdf:li xml:lang="x-default">xmp_subject</rdf:li></rdf:Alt></dc:description>
              <pdf:Keywords>xmp_keywords</pdf:Keywords>
              <pdf:Producer>xmp_producer</pdf:Producer>
              <xmp:CreatorTool>xmp_creator</xmp:CreatorTool>
              <xmp:CreateDate>2022-03-04T05:06:07+02:00</xmp:CreateDate>
              <xmp:ModifyDate>2023-04-05T06:07:08Z</xmp:ModifyDate>
             </rdf:Description>""");

    /**
     * @return an XMP packet with the given rdf:Description elements. The namespaces of the fields are declared.
     */
    private static String xmpWith(String descriptions) {
        return """
                <?xpacket begin="" id="W5M0MpCehiHzreSzNTczkc9d"?>
                <x:xmpmeta xmlns:x="adobe:ns:meta/">
                <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:xmp="http://ns.adobe.com/xap/1.0/" xmlns:pdf="http://ns.adobe.com/pdf/1.3/">
                %s
                </rdf:RDF>
                </x:xmpmeta>
                <?xpacket end="w"?>""".formatted(descriptions);
    }

    /**
     * @return a one page document with the given Info and metadata stream
     */
    private static PDDocument documentWith(Map<String, String> info, PDMetadata metadata) {
        PDDocument document = new PDDocument();
        document.addPage(new PDPage());
        info.forEach(document.getDocumentInformation()::setCustomMetadataValue);
        document.getDocumentCatalog().setMetadata(metadata);
        return document;
    }

    private static PDMetadata xmpStream(String xmp) throws IOException {
        return new PDMetadata(new ByteArrayInputStream(xmp.getBytes(StandardCharsets.UTF_8)));
    }

    /**
     * @return a one page PDF with the given Info and metadata stream, as an input of the task
     */
    private static PdfSource<?> pdfWith(Map<String, String> info, PDMetadata metadata) throws IOException {
        try (PDDocument document = documentWith(info, metadata)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.writeTo(out, WriteOption.NO_METADATA_PRODUCER_MODIFIED_DATE_UPDATE);
            return PdfStreamSource.newInstanceNoPassword(new ByteArrayInputStream(out.toByteArray()), "metadata.pdf");
        }
    }

    private static PdfSource<?> pdfWith(Map<String, String> info, String xmp) throws IOException {
        return pdfWith(info, xmpStream(xmp));
    }

    /**
     * Runs the task on the PDF and checks that it completed.
     * <p>
     * The task only does what the test asks: the producer, creator and modification date are not updated, as they are
     * by default, unless the test asks for it.
     *
     * @param changes
     *            the fields to set and to remove
     * @return the document made by the task
     */
    private Result setMetadata(PdfSource<?> pdf, Consumer<SetMetadataParameters> changes) throws IOException {
        SetMetadataParameters parameters = new SetMetadataParameters();
        parameters.addSource(pdf);
        parameters.setExistingOutputPolicy(ExistingOutputPolicy.OVERWRITE);
        parameters.setUpdateCreatorProducerModifiedDate(false);
        changes.accept(parameters);
        testContext.directoryOutputTo(parameters);
        execute(parameters);

        return new Result(testContext.assertTaskCompleted());
    }

    /**
     * The document made by the task: what its Info and its XMP hold
     */
    private static class Result {
        private final PDDocument document;
        // null if the document has no XMP, or if it cannot be decoded
        private final String xmpText;
        // null if the XMP is not well formed
        private final Document xmp;

        Result(PDDocument document) {
            this.document = document;
            this.xmpText = read(document.getDocumentCatalog().getMetadata());
            this.xmp = parse(xmpText, false);
        }

        private static String read(PDMetadata metadata) {
            if (metadata == null) {
                return null;
            }
            try (InputStream in = metadata.createInputStream()) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                return null;
            }
        }

        private static Document parse(String xml, boolean namespaceAware) {
            if (xml == null) {
                return null;
            }
            try {
                DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
                factory.setNamespaceAware(namespaceAware);
                return factory.newDocumentBuilder().parse(
                        new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
            } catch (Exception e) {
                return null;
            }
        }

        /**
         * @return the value of the field in the Info, as it is written there (eg: a date is D:20200102030405Z). Null
         *         if the Info doesn't have the field.
         */
        String info(String field) {
            return document.getDocumentInformation().getCustomMetadataValue(field);
        }

        /**
         * @return what the XMP has for a property written as an element (eg: dc:title): the items of a list, or one
         *         text. Empty if the XMP doesn't have the property.
         */
        List<String> xmp(String property) {
            NodeList elements = xmp.getElementsByTagName(property);
            if (elements.getLength() == 0) {
                return List.of();
            }
            Element element = (Element) elements.item(0);
            List<String> values = new ArrayList<>();
            NodeList items = element.getElementsByTagName("rdf:li");
            for (int i = 0; i < items.getLength(); i++) {
                values.add(items.item(i).getTextContent());
            }
            if (values.isEmpty() && !element.getTextContent().isBlank()) {
                values.add(element.getTextContent());
            }
            return values;
        }

        /**
         * @return the value of a property written as an attribute (eg: &lt;rdf:Description
         *         pdf:Producer="value"&gt;), null if the XMP has no such attribute
         */
        String xmpAttribute(String property) {
            NodeList elements = xmp.getElementsByTagName("*");
            for (int i = 0; i < elements.getLength(); i++) {
                Element element = (Element) elements.item(i);
                if (element.hasAttribute(property)) {
                    return element.getAttribute(property);
                }
            }
            return null;
        }

        /**
         * @return true if every prefix used in the XMP has its namespace declared: a parser that checks them accepts
         *         it
         */
        boolean xmpNamespacesAreDeclared() {
            return parse(xmpText, true) != null;
        }
    }

    // ---- Which value a field has: the one in the XMP, or the one in the Info if the XMP doesn't have it

    @Test
    public void xmpValuesAreUsedWhenInfoHasOtherValues() throws IOException {
        // the Info has old_ values, the XMP has xmp_ values. The task sets the subject
        Result result = setMetadata(pdfWith(INFO, OTHER_XMP), fields -> fields.put("Subject", "new_subject"));

        testContext.assertNoTaskWarnings();

        // the subject is the new one. The other fields have the values of the XMP, in the Info...
        assertEquals("new_subject", result.info("Subject"));
        assertEquals("xmp_title", result.info("Title"));
        assertEquals("Xmp Author One; Xmp Author Two", result.info("Author"));
        assertEquals("xmp_keywords", result.info("Keywords"));
        assertEquals("xmp_creator", result.info("Creator"));
        assertEquals("xmp_producer", result.info("Producer"));
        assertEquals("D:20220304050607+02'00'", result.info("CreationDate"));
        assertEquals("D:20230405060708+00'00'", result.info("ModDate"));

        // ... and in the XMP, where dates are written in UTC and the title in its default language only
        assertEquals(List.of("new_subject"), result.xmp("dc:description"));
        assertEquals(List.of("xmp_title"), result.xmp("dc:title"));
        assertEquals(List.of("Xmp Author One", "Xmp Author Two"), result.xmp("dc:creator"));
        assertEquals(List.of("xmp_keywords"), result.xmp("pdf:Keywords"));
        assertEquals(List.of("xmp_creator"), result.xmp("xmp:CreatorTool"));
        assertEquals(List.of("xmp_producer"), result.xmp("pdf:Producer"));
        assertEquals(List.of("2022-03-04T03:06:07Z"), result.xmp("xmp:CreateDate"));
        assertEquals(List.of("2023-04-05T06:07:08Z"), result.xmp("xmp:ModifyDate"));
    }

    @Test
    public void valuesThatAreOnlyInTheXmpAreKept() throws IOException {
        // the Info is empty, the XMP has old_ values. The task sets the author
        Result result = setMetadata(pdfWith(Map.of(), XMP), fields -> fields.put("Author", "new_author"));

        testContext.assertNoTaskWarnings();

        // the XMP has the new author and still has the other fields
        assertEquals(List.of("new_author"), result.xmp("dc:creator"));
        assertEquals(List.of("old_title"), result.xmp("dc:title"));
        assertEquals(List.of("old_subject"), result.xmp("dc:description"));
        assertEquals(List.of("old_keywords"), result.xmp("pdf:Keywords"));
        assertEquals(List.of("old_producer"), result.xmp("pdf:Producer"));
        assertEquals(List.of("old_creator"), result.xmp("xmp:CreatorTool"));
        assertEquals(List.of("2020-01-02T03:04:05Z"), result.xmp("xmp:CreateDate"));
        assertEquals(List.of("2020-01-02T03:04:05Z"), result.xmp("xmp:ModifyDate"));

        // and the Info has them too now
        assertEquals("new_author", result.info("Author"));
        assertEquals("old_title", result.info("Title"));
        assertEquals("old_subject", result.info("Subject"));
        assertEquals("old_keywords", result.info("Keywords"));
        assertEquals("old_producer", result.info("Producer"));
        assertEquals("old_creator", result.info("Creator"));
        assertEquals("D:20200102030405+00'00'", result.info("CreationDate"));
        assertEquals("D:20200102030405+00'00'", result.info("ModDate"));
    }

    @Test
    public void valuesThatAreOnlyInTheInfoAreAddedToTheXmp() throws IOException {
        // the Info has old_ values, the XMP only has the title. The task sets the producer and the subject
        String xmp = xmpWith("""
                 <rdf:Description rdf:about="">
                  <dc:title><rdf:Alt><rdf:li xml:lang="x-default">old_title</rdf:li></rdf:Alt></dc:title>
                  <dc:format>application/pdf</dc:format>
                 </rdf:Description>""");
        Result result = setMetadata(pdfWith(INFO, xmp), fields -> {
            fields.put("Producer", "new_producer");
            fields.put("Subject", "new_subject");
        });

        testContext.assertNoTaskWarnings();

        // the XMP has the two fields set by the task
        assertEquals(List.of("new_producer"), result.xmp("pdf:Producer"));
        assertEquals(List.of("new_subject"), result.xmp("dc:description"));
        assertThat(result.xmpText, containsString("<rdf:li xml:lang=\"x-default\">new_subject</rdf:li>"));

        // and the fields that only the Info had
        assertEquals(List.of("old_title"), result.xmp("dc:title"));
        assertEquals(List.of("old_author"), result.xmp("dc:creator"));
        assertEquals(List.of("old_keywords"), result.xmp("pdf:Keywords"));
        assertEquals(List.of("old_creator"), result.xmp("xmp:CreatorTool"));
        assertEquals(List.of("2020-01-02T03:04:05Z"), result.xmp("xmp:CreateDate"));
        assertEquals(List.of("2020-01-02T03:04:05Z"), result.xmp("xmp:ModifyDate"));

        // what is not one of the fields is kept
        assertEquals(List.of("application/pdf"), result.xmp("dc:format"));
        // dc:subject (the keywords as a list) is only written to the documents that have it
        assertEquals(List.of(), result.xmp("dc:subject"));
        assertTrue(result.xmpNamespacesAreDeclared());
    }

    @Test
    public void sameValueStaysAsItIsWrittenInTheInfo() throws IOException {
        // the Info and the XMP have the same authors and the same creation date, written differently:
        //   Info: authors without a space after the semicolon, the date in the +04:00 time zone
        //   XMP:  authors as a list of two, the date in the +02:00 time zone
        Map<String, String> info = new HashMap<>(INFO);
        info.put("Author", "Xmp Author One;Xmp Author Two");
        info.put("CreationDate", "D:20220304070607+04'00'");

        Result result = setMetadata(pdfWith(info, OTHER_XMP), fields -> {
            fields.put("Subject", "new_subject");
            // the same creation date again, in UTC: what the website does when the date is not edited
            fields.put("CreationDate", "D:20220304030607Z");
        });

        // the Info is not rewritten in another way
        assertEquals("Xmp Author One;Xmp Author Two", result.info("Author"));
        assertEquals("D:20220304070607+04'00'", result.info("CreationDate"));

        assertEquals(List.of("Xmp Author One", "Xmp Author Two"), result.xmp("dc:creator"));
        assertEquals(List.of("2022-03-04T03:06:07Z"), result.xmp("xmp:CreateDate"));
    }

    // ---- Setting and removing fields

    @Test
    public void emptyValueRemovesTheField() throws IOException {
        // the Info and the XMP have old_ values. The task sets three fields to nothing and removes another one
        Result result = setMetadata(pdfWith(INFO, XMP), fields -> {
            fields.put("Keywords", "");
            fields.put("Subject", "");
            fields.put("CreationDate", "");
            fields.addFieldsToRemove(List.of("Creator"));
        });

        // the four fields are gone from the XMP: no empty elements are left
        assertEquals(List.of(), result.xmp("pdf:Keywords"));
        assertEquals(List.of(), result.xmp("dc:description"));
        assertEquals(List.of(), result.xmp("xmp:CreateDate"));
        assertEquals(List.of(), result.xmp("xmp:CreatorTool"));
        assertThat(result.xmpText, not(containsString("<pdf:Keywords")));

        // and from the Info
        assertNull(result.info("Keywords"));
        assertNull(result.info("Subject"));
        assertNull(result.info("CreationDate"));
        assertNull(result.info("Creator"));

        // the other fields are still there
        assertEquals(List.of("old_title"), result.xmp("dc:title"));
        assertEquals(List.of("old_producer"), result.xmp("pdf:Producer"));
        assertEquals(List.of("2020-01-02T03:04:05Z"), result.xmp("xmp:ModifyDate"));
        assertEquals("old_title", result.info("Title"));
    }

    @Test
    public void charactersThatXmlDoesNotAllowAreLeftOutOfTheXmp() throws IOException {
        // control characters cannot be written in XML, not even escaped
        Result result = setMetadata(pdfWith(INFO, XMP), fields -> {
            fields.put("Producer", "a\u0001b￾c");
            fields.put("Title", "ti\u0008tle");
            fields.put("Author", "\u0002");
        });

        // the task did not fail and the XMP was updated
        testContext.assertNoTaskWarnings();
        assertEquals(List.of("abc"), result.xmp("pdf:Producer"));
        assertEquals(List.of("title"), result.xmp("dc:title"));
        // nothing is left of this author
        assertEquals(List.of(), result.xmp("dc:creator"));
    }

    @Test
    public void producerAndModificationDateSetWhenSavingAreInTheXmpToo() throws IOException {
        Date start = new Date();

        // by default the producer, creator and modification date are updated when a document is saved
        Result result = setMetadata(pdfWith(INFO, XMP), fields -> {
            fields.put("Title", "new_title");
            fields.setUpdateCreatorProducerModifiedDate(true);
        });

        PDDocumentInformation info = result.document.getDocumentInformation();
        assertNotEquals("old_producer", info.getProducer());
        assertTrue(info.getModificationDate().getTimeInMillis() >= start.getTime() - 1000);

        // the XMP has the same new values as the Info, not its old ones
        assertEquals(List.of(info.getProducer()), result.xmp("pdf:Producer"));
        assertEquals(List.of(info.getCreator()), result.xmp("xmp:CreatorTool"));
        SimpleDateFormat xmpDateFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX");
        xmpDateFormat.setTimeZone(TimeZone.getTimeZone("UTC"));
        assertEquals(List.of(xmpDateFormat.format(info.getModificationDate().getTime())), result.xmp("xmp:ModifyDate"));

        // the creation date is not touched
        assertEquals(List.of("2020-01-02T03:04:05Z"), result.xmp("xmp:CreateDate"));
    }

    @Test
    public void xmpPacketStartsWithItsHeader() throws IOException {
        Result result = setMetadata(pdfWith(INFO, XMP), fields -> fields.put("Title", "new_title"));

        // no <?xml ...?> declaration is added in front of the packet
        assertThat(result.xmpText, startsWith("<?xpacket begin="));
        assertThat(result.xmpText.trim(), endsWith("<?xpacket end=\"w\"?>"));
    }

    @Test
    public void xmpDoesNotGrowWhenWrittenAgain() throws Exception {
        // without the task: the fields are read and written back twice
        try (PDDocument document = documentWith(INFO, xmpStream(OTHER_XMP))) {
            assertTrue(DocumentMetadata.read(document).write(document));
            String first = new Result(document).xmpText;

            assertTrue(DocumentMetadata.read(document).write(document));
            String second = new Result(document).xmpText;

            // the same XMP, except for the date it was written at
            String metadataDate = "<xmp:MetadataDate>[^<]*";
            assertEquals(first.replaceAll(metadataDate, ""), second.replaceAll(metadataDate, ""));
            // all the fields are in one rdf:Description
            assertEquals(1, first.split("<rdf:Description", -1).length - 1);
        }
    }

    // ---- Lists: multiple authors, the keywords as a list, a title in multiple languages

    /**
     * Info with two authors and two keywords
     */
    private static final Map<String, String> INFO_WITH_LISTS = Map.of(
            "Title", "old_title",
            "Author", "Old Author One; Old Author Two",
            "Subject", "old_subject",
            "Keywords", "old_keyword_1, old_keyword_2");

    /**
     * XMP with the same values as {@link #INFO_WITH_LISTS}: the authors as a list, the keywords both as one text
     * (pdf:Keywords) and as a list (dc:subject), the title in two languages
     */
    private static final String XMP_WITH_LISTS = xmpWith("""
             <rdf:Description rdf:about="">
              <dc:title>
               <rdf:Alt>
                <rdf:li xml:lang="x-default">old_title</rdf:li>
                <rdf:li xml:lang="en-US">old_title</rdf:li>
               </rdf:Alt>
              </dc:title>
              <dc:creator><rdf:Seq><rdf:li>Old Author One</rdf:li><rdf:li>Old Author Two</rdf:li></rdf:Seq></dc:creator>
              <dc:description><rdf:Alt><rdf:li xml:lang="x-default">old_subject</rdf:li></rdf:Alt></dc:description>
              <dc:subject><rdf:Bag><rdf:li>old_keyword_1</rdf:li><rdf:li>old_keyword_2</rdf:li></rdf:Bag></dc:subject>
              <dc:format>application/pdf</dc:format>
              <pdf:Keywords>old_keyword_1, old_keyword_2</pdf:Keywords>
             </rdf:Description>""");

    @Test
    public void listsAreUpdated() throws IOException {
        Result result = setMetadata(pdfWith(INFO_WITH_LISTS, XMP_WITH_LISTS), fields -> {
            fields.put("Title", "new_title");
            // authors are separated by semicolons, a comma is part of a name
            fields.put("Author", "Doe, John; New Author Two");
            // keywords are separated by commas or semicolons
            fields.put("Keywords", "new_keyword_1, new_keyword_2; new_keyword_3");
        });

        assertEquals(List.of("new_title"), result.xmp("dc:title"));
        assertEquals(List.of("Doe, John", "New Author Two"), result.xmp("dc:creator"));
        assertEquals(List.of("new_keyword_1, new_keyword_2; new_keyword_3"), result.xmp("pdf:Keywords"));
        assertEquals(List.of("new_keyword_1", "new_keyword_2", "new_keyword_3"), result.xmp("dc:subject"));

        assertEquals("new_title", result.info("Title"));
        assertEquals("Doe, John; New Author Two", result.info("Author"));
        assertEquals("new_keyword_1, new_keyword_2; new_keyword_3", result.info("Keywords"));
    }

    @Test
    public void listsThatAreNotChangedAreKept() throws IOException {
        Result result = setMetadata(pdfWith(INFO_WITH_LISTS, XMP_WITH_LISTS),
                fields -> fields.put("Title", "new_title"));

        assertEquals(List.of("new_title"), result.xmp("dc:title"));
        assertEquals(List.of("Old Author One", "Old Author Two"), result.xmp("dc:creator"));
        assertEquals(List.of("old_keyword_1", "old_keyword_2"), result.xmp("dc:subject"));
        assertEquals(List.of("old_keyword_1, old_keyword_2"), result.xmp("pdf:Keywords"));
        assertEquals(List.of("old_subject"), result.xmp("dc:description"));

        assertEquals("Old Author One; Old Author Two", result.info("Author"));
        assertEquals("old_keyword_1, old_keyword_2", result.info("Keywords"));
    }

    @Test
    public void listsOfRemovedFieldsAreRemoved() throws IOException {
        Result result = setMetadata(pdfWith(INFO_WITH_LISTS, XMP_WITH_LISTS), fields -> {
            fields.addFieldsToRemove(List.of("Title", "Author", "Keywords"));
            fields.put("Subject", "");
        });

        assertEquals(List.of(), result.xmp("dc:title"));
        assertEquals(List.of(), result.xmp("dc:creator"));
        assertEquals(List.of(), result.xmp("dc:description"));
        assertEquals(List.of(), result.xmp("dc:subject"));
        assertEquals(List.of(), result.xmp("pdf:Keywords"));

        // what is not one of the fields is kept
        assertEquals(List.of("application/pdf"), result.xmp("dc:format"));
    }

    // ---- XMP where the fields are written in other ways: they are found, and written back in the usual way

    @Test
    public void fieldsWithTheOldAdobePrefix() throws IOException {
        // old Adobe products use the xap: prefix where today's use xmp:, for the same namespace
        String xmp = XMP.replace("xmlns:xmp=", "xmlns:xap=").replace("xmp:", "xap:");
        assertThat(xmp, containsString("<xap:CreatorTool>old_creator</xap:CreatorTool>"));

        Result result = setMetadata(pdfWith(INFO, xmp), fields -> {
            fields.put("Creator", "new_creator");
            fields.put("CreationDate", "D:20220304050607Z");
            fields.put("ModDate", "D:20230405060708Z");
        });

        assertEquals(List.of("new_creator"), result.xmp("xmp:CreatorTool"));
        assertEquals(List.of("2022-03-04T05:06:07Z"), result.xmp("xmp:CreateDate"));
        assertEquals(List.of("2023-04-05T06:07:08Z"), result.xmp("xmp:ModifyDate"));
        assertNotEquals(List.of("2020-01-02T03:04:05Z"), result.xmp("xmp:MetadataDate"));

        // the old values are not left behind
        assertEquals(List.of(), result.xmp("xap:CreatorTool"));
        assertEquals(List.of(), result.xmp("xap:CreateDate"));
        assertEquals(List.of(), result.xmp("xap:ModifyDate"));
        assertEquals(List.of(), result.xmp("xap:MetadataDate"));
        assertTrue(result.xmpNamespacesAreDeclared());
    }

    @Test
    public void fieldsWrittenAsAttributes() throws IOException {
        // a field with a simple value can be an attribute of rdf:Description instead of an element inside it
        String xmp = xmpWith("""
                 <rdf:Description rdf:about=""
                   xmp:CreateDate="2020-01-02T03:04:05Z"
                   xmp:CreatorTool="old_creator"
                   pdf:Keywords="old_keywords"
                   pdf:Producer="old_producer"/>""");

        Result result = setMetadata(pdfWith(INFO, xmp), fields -> {
            fields.put("Creator", "new_creator");
            fields.addFieldsToRemove(List.of("Producer"));
        });

        // the fields are elements now
        assertEquals(List.of("new_creator"), result.xmp("xmp:CreatorTool"));
        assertEquals(List.of("old_keywords"), result.xmp("pdf:Keywords"));
        assertEquals(List.of("2020-01-02T03:04:05Z"), result.xmp("xmp:CreateDate"));
        assertEquals(List.of(), result.xmp("pdf:Producer"));

        // and the attributes are gone, also the one of the removed field
        assertNull(result.xmpAttribute("xmp:CreatorTool"));
        assertNull(result.xmpAttribute("pdf:Keywords"));
        assertNull(result.xmpAttribute("xmp:CreateDate"));
        assertNull(result.xmpAttribute("pdf:Producer"));
    }

    @Test
    public void fieldWrittenMoreThanOnce() throws IOException {
        // the producer is in two rdf:Description elements, the keywords are an element and an attribute
        String xmp = XMP.replace("</rdf:RDF>", """
                 <rdf:Description rdf:about="" pdf:Keywords="other_keywords">
                  <pdf:Producer>other_producer</pdf:Producer>
                 </rdf:Description>
                </rdf:RDF>""");

        Result result = setMetadata(pdfWith(INFO, xmp), fields -> fields.put("Producer", "new_producer"));

        // each of them is there once
        assertThat(result.xmpText, containsString("<pdf:Producer>new_producer</pdf:Producer>"));
        assertThat(result.xmpText, not(containsString("old_producer")));
        assertThat(result.xmpText, not(containsString("other_producer")));
        assertThat(result.xmpText, containsString("<pdf:Keywords>old_keywords</pdf:Keywords>"));
        assertThat(result.xmpText, not(containsString("other_keywords")));
    }

    @Test
    public void namespaceThatIsNotDeclared() throws IOException {
        // some producers use the rdf: prefix without declaring its namespace
        String xmp = XMP.replace(" xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\"", "");

        Result result = setMetadata(pdfWith(INFO, xmp), fields -> fields.put("Producer", "new_producer"));

        // the XMP is updated and the namespace is declared now. The other declarations are still there
        testContext.assertNoTaskWarnings();
        assertEquals(List.of("new_producer"), result.xmp("pdf:Producer"));
        assertTrue(result.xmpNamespacesAreDeclared());
    }

    // ---- Custom fields: the other fields of the Info ("Company"). In the XMP they are properties of the pdfx namespace

    /**
     * {@link #XMP}, with a custom field and properties that are not fields: a document id, an editing history and a
     * rights flag written as an attribute
     */
    private static final String XMP_WITH_MORE = XMP.replace("</rdf:RDF>", """
             <rdf:Description rdf:about=""
               xmlns:pdfx="http://ns.adobe.com/pdfx/1.3/"
               xmlns:xmpMM="http://ns.adobe.com/xap/1.0/mm/"
               xmlns:stEvt="http://ns.adobe.com/xap/1.0/sType/ResourceEvent#"
               xmlns:xmpRights="http://ns.adobe.com/xap/1.0/rights/"
               xmpRights:Marked="True">
              <pdfx:Company>old_company</pdfx:Company>
              <xmpMM:DocumentID>uuid:1234</xmpMM:DocumentID>
              <xmpMM:History>
               <rdf:Seq>
                <rdf:li rdf:parseType="Resource"><stEvt:action>saved</stEvt:action></rdf:li>
               </rdf:Seq>
              </xmpMM:History>
             </rdf:Description>
            </rdf:RDF>""");

    @Test
    public void customFieldIsWrittenToTheInfoAndToTheXmp() throws IOException {
        Result result = setMetadata(pdfWith(INFO, XMP), fields -> {
            fields.put("Company", "new_company");
            fields.put("Project code", "42");
        });

        testContext.assertNoTaskWarnings();
        assertEquals("new_company", result.info("Company"));
        assertEquals("42", result.info("Project code"));

        assertEquals(List.of("new_company"), result.xmp("pdfx:Company"));
        // an XML name cannot have a space: it is written as U+2182 and the code of the character, as Acrobat does
        assertEquals(List.of("42"), result.xmp("pdfx:Projectↂ0020code"));
        assertTrue(result.xmpNamespacesAreDeclared());
    }

    @Test
    public void customFieldIsUpdatedInBoth() throws IOException {
        Map<String, String> info = new HashMap<>(INFO);
        info.put("Company", "old_company");

        Result result = setMetadata(pdfWith(info, XMP_WITH_MORE), fields -> fields.put("Company", "new_company"));

        assertEquals("new_company", result.info("Company"));
        assertEquals(List.of("new_company"), result.xmp("pdfx:Company"));
        assertThat(result.xmpText, not(containsString("old_company")));
    }

    @Test
    public void customFieldIsRemovedFromBoth() throws IOException {
        Map<String, String> info = new HashMap<>(INFO);
        info.put("Company", "old_company");

        Result result = setMetadata(pdfWith(info, XMP_WITH_MORE),
                fields -> fields.addFieldsToRemove(List.of("Company")));

        assertNull(result.info("Company"));
        assertEquals(List.of(), result.xmp("pdfx:Company"));
    }

    @Test
    public void customFieldsThatAreNotSetAreLeftAsTheyAre() throws IOException {
        // the custom field is only in the XMP. The task sets the title
        Result result = setMetadata(pdfWith(INFO, XMP_WITH_MORE), fields -> fields.put("Title", "new_title"));

        assertEquals(List.of("old_company"), result.xmp("pdfx:Company"));
        assertNull(result.info("Company"));
    }

    // ---- The other properties of the XMP are kept, and can be removed: a field to remove written as {namespace}name

    @Test
    public void xmpPropertiesThatAreNotFieldsAreKept() throws IOException {
        Result result = setMetadata(pdfWith(INFO, XMP_WITH_MORE), fields -> fields.put("Title", "new_title"));

        assertEquals(List.of("uuid:1234"), result.xmp("xmpMM:DocumentID"));
        assertEquals(List.of("saved"), result.xmp("xmpMM:History"));
        assertEquals("True", result.xmpAttribute("xmpRights:Marked"));
    }

    @Test
    public void xmpPropertiesCanBeRemoved() throws IOException {
        Result result = setMetadata(pdfWith(INFO, XMP_WITH_MORE), fields -> fields.addFieldsToRemove(List.of(
                "{http://ns.adobe.com/xap/1.0/mm/}History",
                // written as an attribute
                "{http://ns.adobe.com/xap/1.0/rights/}Marked",
                // the document doesn't have it
                "{http://example.com/none/}Nothing")));

        testContext.assertNoTaskWarnings();
        assertEquals(List.of(), result.xmp("xmpMM:History"));
        assertNull(result.xmpAttribute("xmpRights:Marked"));

        // the rest is still there
        assertEquals(List.of("uuid:1234"), result.xmp("xmpMM:DocumentID"));
        assertEquals(List.of("old_company"), result.xmp("pdfx:Company"));
        assertEquals(List.of("old_title"), result.xmp("dc:title"));
        assertEquals("old_title", result.info("Title"));
    }

    @Test
    public void xmpPropertyOfANamespaceWithABraceCanBeRemoved() throws IOException {
        String xmp = xmpWith("""
                <rdf:Description rdf:about="" xmlns:odd="http://example.com/a}b/">
                  <odd:name>value</odd:name>
                  <odd:other>kept</odd:other>
                </rdf:Description>""");

        Result result = setMetadata(pdfWith(INFO, xmp),
                fields -> fields.addFieldsToRemove(List.of("{http://example.com/a}b/}name")));

        testContext.assertNoTaskWarnings();
        assertEquals(List.of(), result.xmp("odd:name"));
        assertEquals(List.of("kept"), result.xmp("odd:other"));
    }

    // ---- XMP made to hurt: nothing else is loaded, and what is too large or too deep is not read

    @Test
    public void xmpEntitiesAreNotLoaded() throws IOException {
        // a file on disk that the XMP asks for, as the title
        Path secret = Files.createTempFile("sejda-xmp-entity", ".txt");
        try {
            Files.writeString(secret, "content_of_a_file_on_disk");
            String xmp = XMP.replace("<x:xmpmeta ",
                    "<!DOCTYPE x [<!ENTITY file SYSTEM \"" + secret.toUri() + "\">]>\n<x:xmpmeta ")
                    .replace("old_title", "&file;");
            assertThat(xmp, containsString("&file;"));

            Result result = setMetadata(pdfWith(INFO, xmp), fields -> fields.put("Subject", "new_subject"));

            // not parsed at all: left as it was
            testContext.assertTaskWarning("Some metadata elements could not be updated");
            assertEquals("new_subject", result.info("Subject"));
            assertEquals("old_title", result.info("Title"));
            assertThat(result.xmpText, containsString("&file;"));
            assertThat(result.xmpText, not(containsString("content_of_a_file_on_disk")));
        } finally {
            Files.delete(secret);
        }
    }

    @Test
    public void xmpEntitiesAreNotExpanded() throws IOException {
        // "billion laughs": a few entities that expand to a lot of text
        String xmp = XMP.replace("<x:xmpmeta ", """
                <!DOCTYPE x [<!ENTITY a "aaaaaaaaaa"><!ENTITY b "&a;&a;&a;&a;&a;&a;&a;&a;&a;&a;"><!ENTITY c "&b;&b;&b;&b;&b;&b;&b;&b;&b;&b;">]>
                <x:xmpmeta\s""").replace("old_title", "&c;");

        Result result = setMetadata(pdfWith(INFO, xmp), fields -> fields.put("Subject", "new_subject"));

        testContext.assertTaskWarning("Some metadata elements could not be updated");
        assertEquals("new_subject", result.info("Subject"));
        assertThat(result.xmpText, containsString("&c;"));
    }

    @Test
    public void xmpNestedTooDeepIsNotRead() throws IOException {
        String xmp = xmpWith("<rdf:Description rdf:about=\"\">" + "<dc:a>".repeat(500) + "</dc:a>".repeat(500)
                + "</rdf:Description>");

        Result result = setMetadata(pdfWith(INFO, xmp), fields -> fields.put("Title", "new_title"));

        testContext.assertTaskWarning("Some metadata elements could not be updated");
        assertEquals("new_title", result.info("Title"));
    }

    @Test
    public void xmpTooLargeIsNotRead() throws IOException {
        // 17 MB, mostly padding
        String xmp = XMP.replace("<?xpacket end=", " ".repeat(17 * 1024 * 1024) + "<?xpacket end=");

        Result result = setMetadata(pdfWith(INFO, xmp), fields -> fields.put("Title", "new_title"));

        testContext.assertTaskWarning("Some metadata elements could not be updated");
        assertEquals("new_title", result.info("Title"));
    }

    // ---- XMP that cannot be updated: the task still completes, with a warning, and the Info is updated

    @Test
    public void xmpStreamThatCannotBeDecoded() throws IOException {
        // a metadata stream that says it is compressed, with data that is not
        COSStream notFlate = new COSStream();
        try (OutputStream out = notFlate.createFilteredStream()) {
            out.write("this is not deflated data, the stream cannot be decoded".getBytes(StandardCharsets.ISO_8859_1));
        }
        notFlate.setItem(COSName.FILTER, COSName.FLATE_DECODE);

        Result result = setMetadata(pdfWith(INFO, new PDMetadata(notFlate)),
                fields -> fields.put("Title", "new_title"));

        testContext.assertTaskWarning("Some metadata elements could not be updated");
        assertEquals("new_title", result.info("Title"));
    }

    @Test
    public void xmpThatCannotBeWrittenBack() throws IOException {
        // an attribute with a prefix that is not declared and that we don't know the namespace of
        String xmp = XMP.replace("<x:xmpmeta ", "<x:xmpmeta unknown:attribute=\"1\" ");

        Result result = setMetadata(pdfWith(INFO, xmp), fields -> fields.put("Title", "new_title"));

        testContext.assertTaskWarning("Some metadata elements could not be updated");
        assertEquals("new_title", result.info("Title"));
        // the XMP is as it was
        assertEquals(List.of("old_title"), result.xmp("dc:title"));
    }

    @Test
    public void removeAllMetadata() throws IOException {
        setUpParams(stronglyEncryptedInput());
        parameters.setRemoveAllMetadata(true);

        parameters.setExistingOutputPolicy(ExistingOutputPolicy.OVERWRITE);
        testContext.directoryOutputTo(parameters);
        execute(parameters);

        testContext.assertTaskCompleted();
        testContext.forEachPdfOutput(document -> {
            try {
                PDDocumentInformation info = document.getDocumentInformation();

                assertEquals(0, info.getMetadataKeys().size());

                assertNull(info.getCreator());
                assertNull(info.getAuthor());
                assertNull(info.getProducer());
                assertNull(info.getModificationDate());
                assertNull(info.getCreationDate());
                assertNull(info.getKeywords());
                assertNull(info.getTitle());

                assertNull(document.getDocumentCatalog().getMetadata());

            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    private void doExecute() throws IOException {
        testContext.directoryOutputTo(parameters);
        execute(parameters);
        PDDocument document = testContext.assertTaskCompleted();
        testContext.assertCreator().assertVersion(PdfVersion.VERSION_1_7);
        PDDocumentInformation info = document.getDocumentInformation();
        assertEquals("test_author", info.getAuthor());
        assertEquals("test_keywords", info.getKeywords());
        assertEquals("test_subject", info.getSubject());
        assertEquals("test_title", info.getTitle());
        assertEquals(DateConverter.toCalendar("D:20150814090348+02'00'"), info.getCreationDate());
        assertEquals("custom_field_value", info.getCustomMetadataValue("Custom field"));

        assertEquals("test_producer", info.getProducer());
        assertEquals(DateConverter.toCalendar("D:20170814090348+02'00'"), info.getModificationDate());
    }

    @Override
    public Task<SetMetadataParameters> getTask() {
        return new SetMetadataTask();
    }

}
