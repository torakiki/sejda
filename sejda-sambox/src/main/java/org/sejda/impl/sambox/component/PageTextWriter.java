/*
 * Created on 06 mar 2016
 * Copyright 2015 by Andrea Vacondio (andrea.vacondio@gmail.com).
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

import org.sejda.commons.util.StringUtils;
import org.sejda.impl.sambox.util.FontUtils;
import org.sejda.model.HorizontalAlign;
import org.sejda.model.VerticalAlign;
import org.sejda.model.exception.TaskIOException;
import org.sejda.model.exception.UnsupportedTextException;
import org.sejda.sambox.pdmodel.PDDocument;
import org.sejda.sambox.pdmodel.PDPage;
import org.sejda.sambox.pdmodel.PDPageContentStream;
import org.sejda.sambox.pdmodel.PDPageContentStream.AppendMode;
import org.sejda.sambox.pdmodel.common.PDRectangle;
import org.sejda.sambox.pdmodel.font.PDFont;
import org.sejda.sambox.pdmodel.font.PDType1Font;
import org.sejda.sambox.pdmodel.font.shaping.ShapedText;
import org.sejda.sambox.pdmodel.graphics.color.PDColor;
import org.sejda.sambox.pdmodel.graphics.color.PDDeviceRGB;
import org.sejda.sambox.pdmodel.graphics.state.RenderingMode;
import org.sejda.sambox.util.Matrix;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Color;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.io.IOException;
import java.util.List;

import static java.util.Objects.nonNull;

/**
 * Component capable of writing text to a pdf page
 * 
 * @author Andrea Vacondio
 */
public class PageTextWriter {

    private static final Logger LOG = LoggerFactory.getLogger(PageTextWriter.class);

    private PDDocument document;
    // TODO define as a params member
    public static final Float DEFAULT_MARGIN = 20F;

    /**
     * @param document
     *            the document where we want to write the footer
     */
    public PageTextWriter(PDDocument document) {
        this.document = document;
    }

    public void write(PDPage page, HorizontalAlign hAlign, VerticalAlign vAlign, String rawLabel, PDFont font,
            Double fontSize, Color color) throws TaskIOException {

        try {
            String label = StringUtils.normalizeWhitespace(rawLabel);

            float stringWidth = 0.0f;
            for (TextWithFont stringAndFont : FontUtils.resolveFontsInVisualOrder(label, font, document)) {
                String s = stringAndFont.getText();
                PDFont f = stringAndFont.getFont();
                if (f == null) {
                    // write() tells which text has no font
                    continue;
                }
                ShapedText shaped = FontUtils.shape(stringAndFont);
                stringWidth += (nonNull(shaped) ? shaped.getWidth() : f.getStringWidth(s)) * fontSize.floatValue()
                        / 1000f;
            }

            PDRectangle pageSize = page.getCropBox().rotate(page.getRotation());
            Point2D position = new Point2D.Double(hAlign.position(pageSize.getWidth(), stringWidth, DEFAULT_MARGIN),
                    vAlign.position(pageSize.getHeight(), DEFAULT_MARGIN, fontSize.floatValue()));

            write(page, position, label, font, fontSize, color);
        } catch (IOException e) {
            throw new TaskIOException("An error occurred writing the header or footer of the page.", e);
        }
    }

    public void write(PDPage page, Point2D position, String rawLabel, PDFont font, Double fontSize, Color color)
            throws TaskIOException {
        write(page, position, rawLabel, font, fontSize, toPDColor(color));
    }

    public static PDColor toPDColor(Color color) {
        float[] components = new float[] { color.getRed() / 255f, color.getGreen() / 255f, color.getBlue() / 255f };
        return new PDColor(components, PDDeviceRGB.INSTANCE);
    }

    public void write(PDPage page, Point2D position, String rawLabel, PDFont font, Double fontSize, PDColor color)
            throws TaskIOException {
        write(page, position, rawLabel, font, fontSize, color, RenderingMode.FILL, false);
    }

    public void write(PDPage page, Point2D position, String rawLabel, PDFont font, Double fontSize, PDColor color,
            RenderingMode renderingMode, boolean fauxItalic) throws TaskIOException {
        write(page, position, rawLabel, font, fontSize, color, renderingMode, fauxItalic, null, 0);
    }

    /**
     * @param strokeColor
     *            the color the outlines of the glyphs are drawn with, for the rendering modes that stroke (eg:
     *            FILL_STROKE, which is how text is made to look bold without a bold font). When null no stroke is
     *            set: such a mode strokes with what the page starts with, a black line of 1pt
     * @param strokeWidth
     *            how wide those outlines are drawn, in points. Used when there is a strokeColor
     */
    public void write(PDPage page, Point2D position, String rawLabel, PDFont font, Double fontSize, PDColor color,
            RenderingMode renderingMode, boolean fauxItalic, PDColor strokeColor, float strokeWidth)
            throws TaskIOException {

        String label = StringUtils.normalizeWhitespace(rawLabel);

        // in the order they are drawn from left to right: arabic and hebrew are written right to left
        List<TextWithFont> resolvedStringsToFonts = FontUtils.resolveFontsInVisualOrder(label, font, document);
        // not rounded down to whole points: what each fragment lost added up along the line
        double offset = 0;

        // cropped docs have an offset between crop and media box that needs to be taken into account
        PDRectangle mediaSize = page.getMediaBox();
        PDRectangle cropSize = page.getCropBox();
        double cropOffsetX = cropSize.getLowerLeftX();
        double cropOffsetY = cropSize.getLowerLeftY();

        // adjust for rotation
        if (page.getRotation() == 90) {
            cropOffsetX = cropSize.getLowerLeftY();
            cropOffsetY = mediaSize.getUpperRightX() - cropSize.getUpperRightX();
        } else if (page.getRotation() == 180) {
            cropOffsetX = mediaSize.getUpperRightX() - cropSize.getUpperRightX();
            cropOffsetY = mediaSize.getUpperRightY() - cropSize.getUpperRightY();
        } else if (page.getRotation() == 270) {
            cropOffsetX = mediaSize.getUpperRightY() - cropSize.getUpperRightY();
            cropOffsetY = cropSize.getLowerLeftX();
        }

        LOG.trace("media: {} crop: {}", mediaSize, cropSize);
        LOG.trace("offsets: {}, {} and rotation {}", cropOffsetX, cropOffsetY, page.getRotation());

        // not truncated to whole points: text would end up to 1pt left and below the requested position
        position = new Point2D.Double(position.getX() + cropOffsetX, position.getY() + cropOffsetY);

        try (PDPageContentStream contentStream = new PDPageContentStream(document, page, AppendMode.APPEND, true,
                true)) {
            boolean stroke = nonNull(strokeColor);
            if (stroke) {
                // in a graphics state of its own: what is added to the page after this text is not drawn with them.
                // Before the text begins: a line width cannot be set inside a text object
                contentStream.saveGraphicsState();
                contentStream.setLineWidth(strokeWidth);
                contentStream.setStrokingColor(strokeColor);
            }
            contentStream.beginText();
            contentStream.setTextRenderingMode(renderingMode);
            contentStream.setNonStrokingColor(color);

            for (TextWithFont stringAndFont : resolvedStringsToFonts) {
                try {
                    PDFont resolvedFont = stringAndFont.getFont();

                    double resolvedFontSize = fontSize;
                    String resolvedLabel = stringAndFont.getText();

                    if (resolvedFont == null) {
                        throw new UnsupportedTextException(
                                "Unable to find suitable font for string \"" + StringUtils.asUnicodes(resolvedLabel)
                                        + "\"", resolvedLabel);
                    }
                    
                    for(String textFragment: FontUtils.resolveTextFragments(resolvedLabel, resolvedFont)) {
                        Point2D resolvedPosition = new Point2D.Double(position.getX() + offset, position.getY());

                        contentStream.setFont(resolvedFont, (float) resolvedFontSize);

                        Matrix textMatrix;
                        if (page.getRotation() > 0) {
                            LOG.trace("Unrotated position {}", resolvedPosition);
                            Point2D rotatedPosition = findPositionInRotatedPage(page.getRotation(), mediaSize,
                                    resolvedPosition);

                            LOG.trace("Will write string '{}' using font {} at position {}", textFragment,
                                    resolvedFont.getName(), rotatedPosition);

                            AffineTransform tx = AffineTransform.getTranslateInstance(rotatedPosition.getX(),
                                    rotatedPosition.getY());
                            tx.rotate(Math.toRadians(page.getRotation()));
                            textMatrix = new Matrix(tx);

                        } else {
                            LOG.trace("Will write string '{}' using font {} at position {}", textFragment,
                                    resolvedFont.getName(), resolvedPosition);

                            textMatrix = new Matrix(AffineTransform
                                    .getTranslateInstance(resolvedPosition.getX(), resolvedPosition.getY()));
                        }

                        // an italic font replaced by an upright fallback font keeps its slant
                        boolean italicLost = font != null && FontUtils.isItalic(font) && !FontUtils.isItalic(
                                resolvedFont);
                        if (fauxItalic || italicLost) {
                            AffineTransform at = AffineTransform.getShearInstance(0.35, 0);
                            textMatrix.concatenate(new Matrix(at));
                        }

                        contentStream.setTextMatrix(textMatrix);

                        LOG.trace("Text position {}", resolvedPosition);
                        // complex scripts (eg: devanagari, arabic) are written as the glyphs their shaping gives
                        ShapedText shaped = stringAndFont.isVisual() ? null : FontUtils.shape(textFragment,
                                resolvedFont);
                        if (nonNull(shaped)) {
                            contentStream.showShapedText(shaped);
                        } else {
                            contentStream.showText(textFragment);
                        }

                        double textWidth = nonNull(shaped) ?
                                shaped.getWidth() / 1000 * fontSize :
                                FontUtils.getUnshapedStringWidth(textFragment, resolvedFont, fontSize);

                        offset += textWidth;
                    }
                } catch (IOException e) {
                    throw new TaskIOException("An error occurred writing text to the page.", e);
                }
            }

            contentStream.setTextRenderingMode(RenderingMode.FILL);
            contentStream.endText();
            if (stroke) {
                contentStream.restoreGraphicsState();
            }

        } catch (IOException e) {
            throw new TaskIOException("An error occurred writing the header or footer of the page.", e);
        }
    }

    /**
     * Calculates the string's width.
     * 
     * @throws TaskIOException
     */
    public int getStringWidth(String rawLabel, PDFont font, float fontSize) throws TaskIOException {
        String label = StringUtils.normalizeWhitespace(rawLabel);

        List<TextWithFont> resolvedStringsToFonts = FontUtils.resolveFonts(label, font, document);
        double offset = 0;
        for (TextWithFont stringAndFont : resolvedStringsToFonts) {
            try {
                PDFont resolvedFont = stringAndFont.getFont();
                String resolvedLabel = stringAndFont.getText();

                if (nonNull(resolvedFont)) {
                    double textWidth = FontUtils.getSimpleStringWidth(resolvedLabel, resolvedFont, fontSize);

                    offset += textWidth;
                }
            } catch (IOException e) {
                throw new TaskIOException("An error occurred writing text to the page.", e);
            }
        }

        return (int) offset;
    }

    /**
     * @return how wide the text is when {@link #write(PDPage, Point2D, String, PDFont, Double, PDColor)} writes it:
     *         each part in the font it is written with, fallback fonts included, shaped where it is shaped. Not
     *         rounded.
     * @throws UnsupportedTextException
     *             if there is no font for a part of the text
     */
    public double getTextWidth(String rawLabel, PDFont font, double fontSize) throws TaskIOException {
        String label = StringUtils.normalizeWhitespace(rawLabel);
        double width = 0;
        try {
            for (TextWithFont part : FontUtils.resolveFontsInVisualOrder(label, font, document)) {
                PDFont resolvedFont = part.getFont();
                if (resolvedFont == null) {
                    throw new UnsupportedTextException(
                            "Unable to find suitable font for string \"" + StringUtils.asUnicodes(part.getText()) + "\"",
                            part.getText());
                }
                for (String fragment : FontUtils.resolveTextFragments(part.getText(), resolvedFont)) {
                    ShapedText shaped = part.isVisual() ? null : FontUtils.shape(fragment, resolvedFont);
                    width += nonNull(shaped) ?
                            shaped.getWidth() / 1000 * fontSize :
                            FontUtils.getUnshapedStringWidth(fragment, resolvedFont, fontSize);
                }
            }
        } catch (IOException e) {
            throw new TaskIOException("An error occurred measuring text.", e);
        }
        return width;
    }

    /**
     * @param position
     *            on the page as displayed, with the crop offsets of write applied: where the rotation makes a
     *            coordinate run against an axis of the unrotated page, it is the distance from the right or the top
     *            edge of the media box
     * @return the position in the coordinates of the unrotated page. Those distances are taken from where the right
     *         and top edges of the media box are, not from its width and height: a media box does not have to start at
     *         0,0, and the text was then written that far from its place (eg: 20pt to the right and 50pt up with
     *         /MediaBox [-20 -50 575 792])
     */
    private Point2D findPositionInRotatedPage(int rotation, PDRectangle mediaBox, Point2D position) {
        LOG.debug("Found rotation {}", rotation);
        // flip
        AffineTransform transform = AffineTransform.getScaleInstance(1, -1);
        if (rotation == 90) {
            transform.translate(mediaBox.getUpperRightX(), 0);
        }
        if (rotation == 180) {
            transform.translate(mediaBox.getUpperRightX(), -mediaBox.getUpperRightY());
        }
        if (rotation == 270) {
            transform.translate(0, -mediaBox.getUpperRightY());
        }
        transform.rotate(Math.toRadians(-rotation));
        // flip
        transform.scale(1, -1);
        return transform.transform(position, null);
    }

    public static void writeHeader(PDDocument doc, PDPage page, String text) throws TaskIOException {
        PageTextWriter writer = new PageTextWriter(doc);
        writer.write(page, HorizontalAlign.CENTER, VerticalAlign.TOP, text, PDType1Font.HELVETICA(), 10d, Color.black);
    }
}
