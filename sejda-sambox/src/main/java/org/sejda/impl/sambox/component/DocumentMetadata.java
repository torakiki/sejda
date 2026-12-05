/*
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
package org.sejda.impl.sambox.component;

import org.sejda.sambox.pdmodel.PDDocument;
import org.sejda.sambox.pdmodel.PDDocumentInformation;
import org.sejda.sambox.pdmodel.common.PDMetadata;
import org.sejda.sambox.util.DateConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoField;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

/**
 * The standard metadata fields of a document: title, author, subject, keywords, creator, producer, creation date and
 * modification date.
 * <p>
 * A PDF stores them twice, in the document information dictionary and in the XMP metadata stream, and viewers differ
 * in which of the two they show. This class lets a task work with one set of values:
 * <ol>
 * <li>{@link #read(PDDocument)}: the value of a field is the one in the XMP metadata, or the one in the document
 * information if the XMP doesn't have it</li>
 * <li>{@link #set(String, String)} and {@link #remove(String)} change the values</li>
 * <li>{@link #write(PDDocument)} writes the values to both, which hold the same values afterwards</li>
 * </ol>
 * Fields are named by their document information key ("Title", "CreationDate") and their values are written as in the
 * document information: dates in the PDF date format (D:20200102030405Z), multiple authors separated by semicolons.
 * A value that doesn't change keeps the way it is written in the document information (the time zone of a date, the
 * spacing between authors).
 * <p>
 * Other fields of the document information are custom fields ("Company"). They can be set and removed too: a custom
 * field is written to the document information and to the XMP, as a property of the pdfx namespace, which is where
 * Acrobat keeps them. Custom fields that are not set or removed are left as they are.
 * <p>
 * The XMP can have many more properties (editing history, rights, ...). They are kept, unless removed with
 * {@link #removeXmpProperty(String, String)}.
 * <p>
 * A document without XMP metadata doesn't get one. XMP metadata that cannot be read or parsed is left as it is: the
 * values are then the ones of the document information, and {@link #write(PDDocument)} tells that the XMP was not
 * updated.
 * <p>
 * In the XMP, the fields are found whatever prefix the document uses for their namespace and whether they are written
 * as elements or as attributes. They are written back in one form, in a rdf:Description of their own. Everything else
 * in the XMP is kept.
 */
public class DocumentMetadata {

    private static final Logger LOG = LoggerFactory.getLogger(DocumentMetadata.class);

    public static final String TITLE = "Title";
    public static final String AUTHOR = "Author";
    public static final String SUBJECT = "Subject";
    public static final String KEYWORDS = "Keywords";
    public static final String CREATOR = "Creator";
    public static final String PRODUCER = "Producer";
    public static final String CREATION_DATE = "CreationDate";
    public static final String MODIFICATION_DATE = "ModDate";

    /**
     * The document information keys of the fields
     */
    public static final List<String> FIELDS = List.of(TITLE, AUTHOR, SUBJECT, KEYWORDS, CREATOR, PRODUCER,
            CREATION_DATE, MODIFICATION_DATE);

    private static final String NS_RDF = "http://www.w3.org/1999/02/22-rdf-syntax-ns#";
    private static final String NS_DC = "http://purl.org/dc/elements/1.1/";
    private static final String NS_XMP = "http://ns.adobe.com/xap/1.0/";
    private static final String NS_PDF = "http://ns.adobe.com/pdf/1.3/";
    private static final String NS_PDFX = "http://ns.adobe.com/pdfx/1.3/";

    /**
     * The usual prefix of the namespaces, also the ones that some producers use without declaring their namespace
     */
    private static final Map<String, String> WELL_KNOWN_PREFIXES = Map.of("rdf", NS_RDF, "dc", NS_DC, "xmp", NS_XMP,
            "xap", NS_XMP, "pdf", NS_PDF, "x", "adobe:ns:meta/", "xmpMM", "http://ns.adobe.com/xap/1.0/mm/",
            "xmpRights", "http://ns.adobe.com/xap/1.0/rights/", "pdfx", NS_PDFX, "pdfaid",
            "http://www.aiim.org/pdfa/ns/id/");

    /**
     * Where each field is in the XMP: namespace and name of its property
     */
    private static final Map<String, String[]> XMP_PROPERTIES = Map.of(
            TITLE, new String[] { NS_DC, "title" },
            AUTHOR, new String[] { NS_DC, "creator" },
            SUBJECT, new String[] { NS_DC, "description" },
            KEYWORDS, new String[] { NS_PDF, "Keywords" },
            CREATOR, new String[] { NS_XMP, "CreatorTool" },
            PRODUCER, new String[] { NS_PDF, "Producer" },
            CREATION_DATE, new String[] { NS_XMP, "CreateDate" },
            MODIFICATION_DATE, new String[] { NS_XMP, "ModifyDate" });

    // the standard fields
    private final Map<String, String> values = new LinkedHashMap<>();
    // the custom fields that were set, and the removed ones with a null value
    private final Map<String, String> customFields = new LinkedHashMap<>();
    // namespace and name of the XMP properties to remove
    private final List<String[]> xmpPropertiesToRemove = new ArrayList<>();
    // null if the document has no XMP metadata, or if it could not be parsed
    private Document xmp;
    private boolean xmpNotReadable = false;

    private DocumentMetadata() {
        // see read
    }

    public static boolean isStandardField(String key) {
        return FIELDS.contains(key);
    }

    /**
     * @return the values of the fields of the document
     */
    public static DocumentMetadata read(PDDocument document) {
        DocumentMetadata metadata = new DocumentMetadata();

        PDMetadata stream = document.getDocumentCatalog().getMetadata();
        if (stream != null) {
            try (InputStream in = stream.createInputStream()) {
                byte[] xml = in.readNBytes(MAX_XMP_SIZE + 1);
                if (xml.length > MAX_XMP_SIZE) {
                    // eg: a small compressed stream that grows to gigabytes when decoded
                    throw new IOException("XMP metadata is larger than " + MAX_XMP_SIZE + " bytes");
                }
                metadata.xmp = parse(xml);
                declareWellKnownNamespaces(metadata.xmp);
            } catch (IOException | SAXException ex) {
                // a stream that cannot be decoded, XML that is not well formed
                LOG.warn("Failed to read XMP metadata, using the document information only", ex);
                metadata.xmp = null;
                metadata.xmpNotReadable = true;
            }
        }

        PDDocumentInformation info = document.getDocumentInformation();
        for (String field : FIELDS) {
            String infoValue = info.getCustomMetadataValue(field);
            String xmpValue = metadata.xmp != null ? metadata.xmpValue(field, infoValue) : null;
            metadata.set(field, xmpValue != null ? xmpValue : infoValue);
        }
        return metadata;
    }

    /**
     * @return the value of the standard field, null if the document doesn't have it
     */
    public String get(String field) {
        return values.get(field);
    }

    /**
     * @param field
     *            a standard field, or the name of a custom one
     * @param value
     *            null or empty removes the field
     */
    public void set(String field, String value) {
        if (!isStandardField(field)) {
            customFields.put(field, value == null || value.isEmpty() ? null : value);
            return;
        }
        if (value == null || value.isEmpty()) {
            values.remove(field);
        } else if (!isSameDate(field, value, values.get(field))) {
            values.put(field, value);
        }
    }

    /**
     * @return true for a date field set to the date it already has, written in another way (eg: in another time
     *         zone). The date is then left as it is written.
     */
    private static boolean isSameDate(String field, String value, String current) {
        if (!CREATION_DATE.equals(field) && !MODIFICATION_DATE.equals(field)) {
            return false;
        }
        Calendar date = DateConverter.toCalendar(value);
        Calendar currentDate = DateConverter.toCalendar(current);
        return date != null && currentDate != null && date.getTimeInMillis() == currentDate.getTimeInMillis();
    }

    public void remove(String field) {
        set(field, null);
    }

    /**
     * Removes a property from the XMP, eg: the editing history is namespace http://ns.adobe.com/xap/1.0/mm/ and name
     * History. For the properties that are not fields: a field is removed with {@link #remove(String)}.
     */
    public void removeXmpProperty(String namespace, String name) {
        xmpPropertiesToRemove.add(new String[] { namespace, name });
    }

    /**
     * Writes the values to the document information and to the XMP metadata of the document.
     *
     * @return false if the document has XMP metadata that was not updated, because it cannot be read, parsed or
     *         written back
     */
    public boolean write(PDDocument document) {
        PDDocumentInformation info = document.getDocumentInformation();
        for (String field : FIELDS) {
            if (values.containsKey(field)) {
                info.setCustomMetadataValue(field, values.get(field));
            } else {
                info.removeMetadataField(field);
            }
        }
        for (Map.Entry<String, String> custom : customFields.entrySet()) {
            if (custom.getValue() != null) {
                info.setCustomMetadataValue(custom.getKey(), custom.getValue());
            } else {
                info.removeMetadataField(custom.getKey());
            }
        }

        if (xmp == null) {
            return !xmpNotReadable;
        }

        try {
            if (!writeXmpProperties()) {
                LOG.warn("Failed to update XMP metadata, it has no rdf:RDF element");
                return false;
            }
            document.getDocumentCatalog().setMetadata(new PDMetadata(new ByteArrayInputStream(serialize(xmp))));
            return true;
        } catch (IOException | TransformerException ex) {
            LOG.warn("Failed to update XMP metadata", ex);
            return false;
        }
    }

    // ---- reading the XMP

    /**
     * @param infoValue
     *            the value in the document information, kept when the XMP has the same one written differently (the
     *            same date in another time zone, the same authors as a list)
     * @return the value of the field in the XMP, null if it doesn't have it
     */
    private String xmpValue(String field, String infoValue) {
        String[] property = XMP_PROPERTIES.get(field);
        List<String> items = itemsOf(firstProperty(property[0], property[1]));

        switch (field) {
        case AUTHOR:
            if (items.isEmpty()) {
                return null;
            }
            return items.equals(split(infoValue, ";")) ? infoValue : String.join("; ", items);
        case KEYWORDS:
            if (items.isEmpty()) {
                // the keywords as a list
                items = itemsOf(firstProperty(NS_DC, "subject"));
            }
            return items.isEmpty() ? null : String.join("; ", items);
        case CREATION_DATE:
        case MODIFICATION_DATE:
            Calendar date = items.isEmpty() ? null : parseXmpDate(items.get(0));
            if (date == null) {
                return null;
            }
            Calendar infoDate = DateConverter.toCalendar(infoValue);
            if (infoDate != null && infoDate.getTimeInMillis() == date.getTimeInMillis()) {
                return infoValue;
            }
            return DateConverter.toString(date);
        default:
            return items.isEmpty() ? null : items.get(0);
        }
    }

    /**
     * @return the non empty values of a property: its text, or the text of its items if it holds a list. For a text
     *         in multiple languages, the default one is first.
     */
    private static List<String> itemsOf(Node property) {
        List<String> items = new ArrayList<>();
        if (property instanceof Element) {
            NodeList children = ((Element) property).getElementsByTagName("*");
            for (int i = 0; i < children.getLength(); i++) {
                Element child = (Element) children.item(i);
                if (child.getNodeName().endsWith(":li") && !child.getTextContent().isBlank()) {
                    if ("x-default".equals(child.getAttribute("xml:lang"))) {
                        items.add(0, child.getTextContent().trim());
                    } else {
                        items.add(child.getTextContent().trim());
                    }
                }
            }
        }
        if (items.isEmpty() && property != null && !property.getTextContent().isBlank()) {
            items.add(property.getTextContent().trim());
        }
        return items;
    }

    private static final DateTimeFormatter XMP_DATE = new DateTimeFormatterBuilder()
            // YYYY, YYYY-MM, YYYY-MM-DD, then optionally Thh:mm, Thh:mm:ss, Thh:mm:ss.s with Z or +hh:mm
            .appendValue(ChronoField.YEAR, 4)
            .optionalStart().appendLiteral('-').appendValue(ChronoField.MONTH_OF_YEAR, 2)
            .optionalStart().appendLiteral('-').appendValue(ChronoField.DAY_OF_MONTH, 2)
            .optionalStart().appendLiteral('T').appendValue(ChronoField.HOUR_OF_DAY, 2).appendLiteral(':')
            .appendValue(ChronoField.MINUTE_OF_HOUR, 2)
            .optionalStart().appendLiteral(':').appendValue(ChronoField.SECOND_OF_MINUTE, 2)
            .optionalStart().appendFraction(ChronoField.NANO_OF_SECOND, 1, 9, true).optionalEnd()
            .optionalEnd()
            .optionalStart().appendOffsetId().optionalEnd()
            .optionalEnd().optionalEnd().optionalEnd()
            .parseDefaulting(ChronoField.MONTH_OF_YEAR, 1).parseDefaulting(ChronoField.DAY_OF_MONTH, 1)
            .parseDefaulting(ChronoField.HOUR_OF_DAY, 0).parseDefaulting(ChronoField.MINUTE_OF_HOUR, 0)
            .parseDefaulting(ChronoField.SECOND_OF_MINUTE, 0).toFormatter();

    /**
     * @return the date, null if it cannot be parsed. A date without time zone is taken as UTC.
     */
    private static Calendar parseXmpDate(String value) {
        try {
            TemporalAccessor parsed = XMP_DATE.parse(value.trim());
            ZoneOffset offset = parsed.isSupported(ChronoField.OFFSET_SECONDS) ? ZoneOffset.from(parsed)
                    : ZoneOffset.UTC;
            return GregorianCalendar.from(LocalDateTime.from(parsed).withNano(0).atOffset(offset).toZonedDateTime());
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private static List<String> split(String value, String separators) {
        List<String> items = new ArrayList<>();
        if (value != null) {
            for (String item : value.split("[" + separators + "]")) {
                if (!item.isBlank()) {
                    items.add(item.trim());
                }
            }
        }
        return items;
    }

    // ---- writing the XMP

    /**
     * Removes the fields from the XMP, in whatever form they are, and adds them back in a rdf:Description of their own.
     * The same for the custom fields that were set or removed. Removes the properties to remove.
     *
     * @return false if the XMP has no rdf:RDF element to write them to
     */
    private boolean writeXmpProperties() {
        Element rdf = rdfElement();
        if (rdf == null) {
            return false;
        }
        String rdfPrefix = prefixOf(rdf.getNodeName());

        // the keywords as a list, written only to the documents that have it
        boolean hasKeywordsList = !properties(NS_DC, "subject").isEmpty();

        List<Node> existing = new ArrayList<>();
        for (String[] property : XMP_PROPERTIES.values()) {
            existing.addAll(properties(property[0], property[1]));
        }
        existing.addAll(properties(NS_DC, "subject"));
        existing.addAll(properties(NS_XMP, "MetadataDate"));
        for (String key : customFields.keySet()) {
            existing.addAll(properties(NS_PDFX, pdfxName(key)));
        }
        for (String[] property : xmpPropertiesToRemove) {
            existing.addAll(properties(property[0], property[1]));
        }
        Set<Element> descriptions = new LinkedHashSet<>();
        for (Node node : existing) {
            if (node instanceof Attr) {
                Element owner = ((Attr) node).getOwnerElement();
                owner.removeAttributeNode((Attr) node);
                descriptions.add(owner);
            } else {
                descriptions.add((Element) node.getParentNode());
                remove(node);
            }
        }
        for (Element description : descriptions) {
            if (isEmptyDescription(description)) {
                remove(description);
            }
        }

        Element description = xmp.createElement(qualified(rdfPrefix, "Description"));
        description.setAttribute(qualified(rdfPrefix, "about"), "");
        description.setAttribute("xmlns:dc", NS_DC);
        description.setAttribute("xmlns:xmp", NS_XMP);
        description.setAttribute("xmlns:pdf", NS_PDF);

        addList(description, "dc:title", rdfPrefix, "Alt", one(values.get(TITLE)));
        addList(description, "dc:creator", rdfPrefix, "Seq", split(values.get(AUTHOR), ";"));
        addList(description, "dc:description", rdfPrefix, "Alt", one(values.get(SUBJECT)));
        if (hasKeywordsList) {
            addList(description, "dc:subject", rdfPrefix, "Bag", split(values.get(KEYWORDS), ",;"));
        }
        addText(description, "pdf:Keywords", values.get(KEYWORDS));
        addText(description, "pdf:Producer", values.get(PRODUCER));
        addText(description, "xmp:CreatorTool", values.get(CREATOR));
        addText(description, "xmp:CreateDate", formatXmpDate(DateConverter.toCalendar(values.get(CREATION_DATE))));
        addText(description, "xmp:ModifyDate", formatXmpDate(DateConverter.toCalendar(values.get(MODIFICATION_DATE))));
        addText(description, "xmp:MetadataDate", formatXmpDate(Calendar.getInstance()));
        for (Map.Entry<String, String> custom : customFields.entrySet()) {
            if (custom.getValue() != null && !TRAPPED.equals(custom.getKey())) {
                description.setAttribute("xmlns:pdfx", NS_PDFX);
                addText(description, "pdfx:" + pdfxName(custom.getKey()), custom.getValue());
            }
        }
        description.appendChild(xmp.createTextNode("\n "));

        Node last = rdf.getLastChild();
        if (isWhitespace(last)) {
            // before the line break that precedes the closing tag
            rdf.insertBefore(xmp.createTextNode("\n "), last);
            rdf.insertBefore(description, last);
        } else {
            rdf.appendChild(xmp.createTextNode("\n "));
            rdf.appendChild(description);
            rdf.appendChild(xmp.createTextNode("\n"));
        }
        return true;
    }

    // not a text and not a custom field: it has a property of its own in the XMP (pdf:Trapped), which is left alone
    private static final String TRAPPED = "Trapped";

    /**
     * @return the name of the pdfx property of a custom field. A character that an XML name cannot have is written as
     *         U+2182 and its four hexadecimal digits, as Acrobat does: the space of "my field" is U+2182 and 0020
     */
    static String pdfxName(String key) {
        StringBuilder name = new StringBuilder();
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            boolean nameStart = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || c == '_'
                    || (c >= 0xC0 && Character.isLetter(c));
            boolean nameChar = nameStart || (c >= '0' && c <= '9') || c == '-' || c == '.';
            if (nameStart || (nameChar && i > 0)) {
                name.append(c);
            } else {
                name.append('\u2182').append(String.format("%04X", (int) c));
            }
        }
        return name.toString();
    }

    private static List<String> one(String value) {
        return value == null ? List.of() : List.of(value);
    }

    private void addText(Element description, String name, String value) {
        String text = value == null ? "" : validXmlChars(value);
        if (!text.isEmpty()) {
            Element property = xmp.createElement(name);
            property.setTextContent(text);
            description.appendChild(xmp.createTextNode("\n  "));
            description.appendChild(property);
        }
    }

    /**
     * eg: &lt;dc:title&gt;&lt;rdf:Alt&gt;&lt;rdf:li xml:lang="x-default"&gt;value&lt;/rdf:li&gt;&lt;/rdf:Alt&gt;&lt;/dc:title&gt;
     *
     * @param listType
     *            Alt (text in multiple languages), Seq or Bag
     */
    private void addList(Element description, String name, String rdfPrefix, String listType, List<String> values) {
        Element list = xmp.createElement(qualified(rdfPrefix, listType));
        for (String value : values) {
            String text = validXmlChars(value);
            if (!text.isEmpty()) {
                Element item = xmp.createElement(qualified(rdfPrefix, "li"));
                if ("Alt".equals(listType)) {
                    item.setAttribute("xml:lang", "x-default");
                }
                item.setTextContent(text);
                list.appendChild(item);
            }
        }
        if (list.hasChildNodes()) {
            Element property = xmp.createElement(name);
            property.appendChild(list);
            description.appendChild(xmp.createTextNode("\n  "));
            description.appendChild(property);
        }
    }

    private static String formatXmpDate(Calendar calendar) {
        if (calendar == null) {
            return null;
        }
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX");
        dateFormat.setTimeZone(TimeZone.getTimeZone("UTC"));
        return dateFormat.format(calendar.getTime());
    }

    /**
     * @return the text without the characters that XML 1.0 doesn't allow (most control characters, unpaired
     *         surrogates), which cannot be written to XMP
     */
    private static String validXmlChars(String value) {
        StringBuilder result = new StringBuilder(value.length());
        value.codePoints().filter(c -> c == 0x9 || c == 0xA || c == 0xD || (c >= 0x20 && c <= 0xD7FF)
                || (c >= 0xE000 && c <= 0xFFFD) || (c >= 0x10000 && c <= 0x10FFFF)).forEach(result::appendCodePoint);
        return result.toString();
    }

    private static boolean isWhitespace(Node node) {
        return node != null && node.getNodeType() == Node.TEXT_NODE && node.getNodeValue().isBlank();
    }

    /**
     * Removes the node and the white space before it
     */
    private static void remove(Node node) {
        Node parent = node.getParentNode();
        if (isWhitespace(node.getPreviousSibling())) {
            parent.removeChild(node.getPreviousSibling());
        }
        parent.removeChild(node);
    }

    /**
     * @return true if the rdf:Description has no properties left, only rdf:about and namespace declarations
     */
    private static boolean isEmptyDescription(Element description) {
        for (Node child = description.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element) {
                return false;
            }
        }
        NamedNodeMap attributes = description.getAttributes();
        for (int i = 0; i < attributes.getLength(); i++) {
            String name = attributes.item(i).getNodeName();
            if (!name.startsWith("xmlns:") && !name.equals("about") && !name.endsWith(":about")) {
                return false;
            }
        }
        return true;
    }

    // ---- finding properties in the XMP
    //
    // The XMP is parsed without namespace support, because some producers don't declare the prefixes they use, which a
    // parser with namespace support refuses. Properties are looked up by name, for each prefix that the document
    // declares for their namespace (eg: old Adobe products use xap: instead of xmp:).

    private static String prefixOf(String qualifiedName) {
        int colon = qualifiedName.indexOf(':');
        return colon > 0 ? qualifiedName.substring(0, colon) : null;
    }

    private static String qualified(String prefix, String localName) {
        return prefix == null ? localName : prefix + ":" + localName;
    }

    private static List<Element> elements(Document document) {
        NodeList nodes = document.getElementsByTagName("*");
        List<Element> elements = new ArrayList<>(nodes.getLength());
        for (int i = 0; i < nodes.getLength(); i++) {
            elements.add((Element) nodes.item(i));
        }
        return elements;
    }

    /**
     * @return the names the property can have in this document: one for each prefix that the document declares for the
     *         namespace, then the one with the usual prefix
     */
    private Set<String> names(String namespace, String localName) {
        Set<String> names = new LinkedHashSet<>();
        for (Element element : elements(xmp)) {
            NamedNodeMap attributes = element.getAttributes();
            for (int i = 0; i < attributes.getLength(); i++) {
                Node attribute = attributes.item(i);
                if (attribute.getNodeName().startsWith("xmlns:") && namespace.equals(attribute.getNodeValue())) {
                    names.add(attribute.getNodeName().substring("xmlns:".length()) + ":" + localName);
                }
            }
        }
        for (Map.Entry<String, String> wellKnown : WELL_KNOWN_PREFIXES.entrySet()) {
            if (wellKnown.getValue().equals(namespace)) {
                names.add(wellKnown.getKey() + ":" + localName);
            }
        }
        return names;
    }

    private Element rdfElement() {
        Set<String> names = names(NS_RDF, "RDF");
        for (Element element : elements(xmp)) {
            if (names.contains(element.getNodeName())) {
                return element;
            }
        }
        return null;
    }

    /**
     * @return the property of the document, in all the places and forms it is written: as an element inside a
     *         rdf:Description, or as an attribute of a rdf:Description
     */
    private List<Node> properties(String namespace, String localName) {
        List<Node> properties = new ArrayList<>();
        Element rdf = rdfElement();
        if (rdf == null) {
            return properties;
        }
        Set<String> names = names(namespace, localName);
        for (Node description = rdf.getFirstChild(); description != null; description = description
                .getNextSibling()) {
            if (!(description instanceof Element)) {
                continue;
            }
            for (Node child = description.getFirstChild(); child != null; child = child.getNextSibling()) {
                if (child instanceof Element && names.contains(child.getNodeName())) {
                    properties.add(child);
                }
            }
            for (String name : names) {
                Attr attribute = ((Element) description).getAttributeNode(name);
                if (attribute != null) {
                    properties.add(attribute);
                }
            }
        }
        return properties;
    }

    private Node firstProperty(String namespace, String localName) {
        List<Node> properties = properties(namespace, localName);
        return properties.isEmpty() ? null : properties.get(0);
    }

    // ---- parsing and writing the XML

    // The XMP comes from the document, which can be made to hurt: larger or deeper than any real XMP is not read.
    // Real ones are a few KB, or a few MB with thumbnails, and about 10 elements deep
    private static final int MAX_XMP_SIZE = 16 * 1024 * 1024;
    private static final int MAX_XMP_DEPTH = 100;

    /**
     * Parses without ever loading something else: no DOCTYPE (so no entities, which could point to files on disk or to
     * URLs, or expand to gigabytes), no external DTD, no XInclude.
     */
    private static Document parse(byte[] xml) throws IOException, SAXException {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setAttribute("jdk.xml.maxElementDepth", String.valueOf(MAX_XMP_DEPTH));
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature("http://xml.org/sax/features/external-general-entities", false);
            f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            f.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            f.setXIncludeAware(false);
            f.setExpandEntityReferences(false);
            return f.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
        } catch (ParserConfigurationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static boolean isPrefixDeclared(Element element, String prefix) {
        for (Node node = element; node instanceof Element; node = node.getParentNode()) {
            if (((Element) node).hasAttribute("xmlns:" + prefix)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Some producers use prefixes like rdf: or xmp: without declaring their namespace. Declares the well known ones on
     * the root element, so that the XMP written back is valid.
     */
    private static void declareWellKnownNamespaces(Document document) {
        Element root = document.getDocumentElement();
        for (Element element : elements(document)) {
            Set<String> prefixes = new LinkedHashSet<>();
            prefixes.add(prefixOf(element.getNodeName()));
            NamedNodeMap attributes = element.getAttributes();
            for (int i = 0; i < attributes.getLength(); i++) {
                prefixes.add(prefixOf(attributes.item(i).getNodeName()));
            }

            for (String prefix : prefixes) {
                if (prefix == null || "xml".equals(prefix) || "xmlns".equals(prefix)
                        || isPrefixDeclared(element, prefix)) {
                    continue;
                }
                String namespace = WELL_KNOWN_PREFIXES.get(prefix);
                if (namespace != null && !root.hasAttribute("xmlns:" + prefix)) {
                    LOG.warn("Metadata seems to be missing xmlns:{} namespace definition, adding it", prefix);
                    root.setAttribute("xmlns:" + prefix, namespace);
                }
            }
        }
    }

    private static byte[] serialize(Document document) throws TransformerException {
        try {
            TransformerFactory transformerFactory = TransformerFactory.newInstance();
            transformerFactory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            transformerFactory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            transformerFactory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
            transformerFactory.setURIResolver((href, base) -> null);

            Transformer transformer = transformerFactory.newTransformer();
            // an XMP packet starts with its <?xpacket?> header
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");

            StringWriter writer = new StringWriter();
            transformer.transform(new DOMSource(document), new StreamResult(writer));
            return writer.getBuffer().toString().getBytes(StandardCharsets.UTF_8);
        } catch (RuntimeException ex) {
            // eg: an attribute with a prefix whose namespace is not declared
            throw new TransformerException(ex);
        }
    }
}
