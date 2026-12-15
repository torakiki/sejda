/*
 * Copyright 2024 by Edi Weissmann (edi.weissmann@gmail.com)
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
package org.sejda.tests;

import com.github.romankh3.image.comparison.ImageComparison;
import com.github.romankh3.image.comparison.model.ImageComparisonResult;
import com.github.romankh3.image.comparison.model.ImageComparisonState;
import net.coobird.thumbnailator.Thumbnails;
import net.coobird.thumbnailator.resizers.configurations.ScalingMode;
import org.apache.commons.lang3.SystemUtils;
import org.junit.jupiter.api.Test;
import org.sejda.io.SeekableSources;
import org.sejda.sambox.input.PDFParser;
import org.sejda.sambox.pdmodel.PDDocument;
import org.sejda.sambox.rendering.PDFRenderer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.awt.image.DataBuffer;
import java.awt.image.DataBufferInt;
import java.awt.image.SinglePixelPackedSampleModel;
import java.awt.image.WritableRaster;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.fail;
import static org.sejda.tests.TestUtils.customInput;

public class PixelCompareUtils {

    private static final Logger LOG = LoggerFactory.getLogger(PixelCompareUtils.class);
    
    private double percentSimilarityThreshold;
    
    public PixelCompareUtils(){
        this(99.99);
    }
    public PixelCompareUtils(double percentSimilarityThreshold) {
        this.percentSimilarityThreshold = percentSimilarityThreshold;
    }

    public static void assertIsSimilar(PDDocument actual, String doc2ResourcePath) {
        new PixelCompareUtils().assertSimilar(actual, doc2ResourcePath);
    }
    
    public void assertSimilar(PDDocument actual, String doc2ResourcePath) {
        try {
            PDDocument expected;
            if(new File(doc2ResourcePath).exists()) {
                expected = PDFParser.parse(SeekableSources.seekableSourceFrom(new File(doc2ResourcePath)));
            } else {
                expected = PDFParser.parse(SeekableSources.onTempFileSeekableSourceFrom(
                        customInput(doc2ResourcePath).getSource()));
            }
            
            assertSimilar(actual, expected, Integer.MAX_VALUE);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public void assertSimilar(PDDocument actual, PDDocument expected) {
        assertSimilar(actual, expected, Integer.MAX_VALUE);
    }

    public void assertSimilar(PDDocument actual, PDDocument expected, int maxNumberOfPages) {
        try {
            if(actual.getNumberOfPages() != expected.getNumberOfPages()) {
                fail("Documents have different number of pages:" + actual.getNumberOfPages() + ", " + expected.getNumberOfPages());
            }

            int numOfPages = Math.min(actual.getNumberOfPages(), maxNumberOfPages);

            for (int i = 0; i < numOfPages; i++) {
                LOG.info("Comparing page " + (i + 1));

                BufferedImage actualPage = takeScreenshotOf(actual, i);
                BufferedImage expectedPage = takeScreenshotOf(expected, i);
                if (samePixels(actualPage, expectedPage)) {
                    // the usual case. Same pixels give the same resized images, which always match
                    continue;
                }
                BufferedImage p1 = resizeTo(actualPage, 1024);
                BufferedImage p2 = resizeTo(expectedPage, 1024);
                if (isSimilar(p1, p2, this.percentSimilarityThreshold)) {
                    continue;
                }
                // not similar, or we could not tell: the image comparison library has the last word
                ImageComparisonResult comparisonResult = new ImageComparison(p1, p2).compareImages();
                if(ImageComparisonState.MATCH != comparisonResult.getImageComparisonState()) {
                    double percentSimilarity = 100 - comparisonResult.getDifferencePercent();
                    if(percentSimilarity < this.percentSimilarityThreshold) {

                        // we want a stable output file across test runs
                        // so when the test is run again it produces the same files
                        String testName = getJunitTestName();

                        File baseFolder = new File(SystemUtils.getJavaIoTmpDir(), "sejda-similarity-tests");
                        File folder = new File(baseFolder, testName);
                        folder.mkdirs();

                        File f1 = new File(folder, "p" + (i + 1) + "_actual.png");
                        File f2 = new File(folder, "p" + (i + 1) + "_expected.png");
                        ImageIO.write(p1, "png", f1);
                        ImageIO.write(p2, "png", f2);

                        File f3 = new File(folder, "p" + (i + 1) + "_comparison.png");
                        ImageIO.write(comparisonResult.getResult(), "png", f3);

                        LOG.error("Troubleshoot:\n" + f1 + "\n" + f2 + "\n\n" + f3);

                        fail("Page " + (i + 1) + " differs, similarity: " + percentSimilarity + "%");
                    }
                }
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
    
    private static String getJunitTestName() {
        StackTraceElement[] trace = Thread.currentThread().getStackTrace();
        for (int i = trace.length - 1; i > 0; --i) {
            StackTraceElement ste = trace[i];
            try {
                Class<?> cls = Class.forName(ste.getClassName());
                Method method = cls.getDeclaredMethod(ste.getMethodName());
                Test annotation = method.getAnnotation(Test.class);
                if (annotation != null) {
                    return ste.getClassName() + "." + ste.getMethodName();
                }
            } catch (ClassNotFoundException e) {
            } catch (NoSuchMethodException e) {
            } catch (SecurityException e) {
            }
        }
        
        return "unknownTest" + new Date().getTime();
    }

    public static BufferedImage takeScreenshotOf(PDDocument doc, int pageIndex) throws IOException {
        PDFRenderer pdfRenderer = new PDFRenderer(doc);
        return pdfRenderer.renderImageWithDPI(pageIndex, 150);
    }

    // what the image comparison library uses with its default pixel tolerance level of 0.1: two pixels are different
    // when the square of the distance of their colors is over this
    private static final double DIFFERENCE_CONSTANT = Math.pow(0.1 * Math.sqrt(Math.pow(255, 2) * 3), 2);

    /**
     * @return true if the two images have the same size and the same pixels
     */
    static boolean samePixels(BufferedImage first, BufferedImage second) {
        if (first.getWidth() != second.getWidth() || first.getHeight() != second.getHeight()) {
            return false;
        }
        int[] firstPixels = pixels(first);
        int[] secondPixels = pixels(second);
        // without alpha, the high byte is not part of the pixel
        int mask = (first.getColorModel().hasAlpha() || second.getColorModel().hasAlpha()) ? 0xffffffff : 0x00ffffff;
        for (int i = 0; i < firstPixels.length; i++) {
            if (((firstPixels[i] ^ secondPixels[i]) & mask) != 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * Same outcome as comparing the two images with the image comparison library (default settings) and then
     * checking the similarity against the threshold, when the outcome is that they are similar. Much faster than
     * the library, which for every pixel creates a Point, runs a stream on its empty list of excluded areas and reads
     * the pixel on its own from the image, and does the last one again for the difference percent.
     *
     * @return true if the images are similar, false if they are not or if we cannot tell (different sizes)
     */
    static boolean isSimilar(BufferedImage first, BufferedImage second, double percentSimilarityThreshold) {
        if (first.getWidth() != second.getWidth() || first.getHeight() != second.getHeight()) {
            return false;
        }
        int[] firstPixels = pixels(first);
        int[] secondPixels = pixels(second);
        long differentPixels = 0;
        long diff = 0;
        for (int i = 0; i < firstPixels.length; i++) {
            int rgb1 = firstPixels[i];
            int rgb2 = secondPixels[i];
            if (((rgb1 ^ rgb2) & 0xffffff) != 0) {
                int red = ((rgb1 >> 16) & 0xff) - ((rgb2 >> 16) & 0xff);
                int green = ((rgb1 >> 8) & 0xff) - ((rgb2 >> 8) & 0xff);
                int blue = (rgb1 & 0xff) - (rgb2 & 0xff);
                if (red * red + green * green + blue * blue > DIFFERENCE_CONSTANT) {
                    differentPixels++;
                }
                diff += Math.abs(red) + Math.abs(green) + Math.abs(blue);
            }
        }
        if (differentPixels == 0) {
            // a match for the library
            return true;
        }
        // the difference percent of the library, and the similarity we get from it
        long maxDiff = 3L * 255 * first.getWidth() * first.getHeight();
        float differencePercent = (float) (100.0 * diff / maxDiff);
        double percentSimilarity = 100 - differencePercent;
        return percentSimilarity >= percentSimilarityThreshold;
    }

    /**
     * @return the pixels of the image as BufferedImage.getRGB returns them, except for the high byte of the pixels of
     * an image without alpha, which can have any value. Rendered pages are TYPE_INT_RGB: we return their own array of
     * pixels, where getRGB would go through the color model for each of the 2 million pixels of a page.
     */
    private static int[] pixels(BufferedImage image) {
        int type = image.getType();
        if (type == BufferedImage.TYPE_INT_RGB || type == BufferedImage.TYPE_INT_ARGB) {
            WritableRaster raster = image.getRaster();
            DataBuffer buffer = raster.getDataBuffer();
            if (buffer instanceof DataBufferInt && buffer.getNumBanks() == 1 && buffer.getOffset() == 0
                    && buffer.getSize() == image.getWidth() * image.getHeight() && raster.getParent() == null
                    && raster.getSampleModel() instanceof SinglePixelPackedSampleModel
                    && ((SinglePixelPackedSampleModel) raster.getSampleModel()).getScanlineStride()
                    == image.getWidth()) {
                return ((DataBufferInt) buffer).getData();
            }
        }
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }

    private static BufferedImage resizeTo(BufferedImage image, int width) throws IOException {
        return Thumbnails.of(image).scalingMode(ScalingMode.PROGRESSIVE_BILINEAR).width(width).asBufferedImage();
    }
}
