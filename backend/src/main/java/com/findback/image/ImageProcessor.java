package com.findback.image;

import com.findback.common.ApiException;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import org.springframework.stereotype.Component;

/**
 * Validates and normalises uploaded photos.
 *
 * <ul>
 *   <li>The format is detected from the bytes (not the file name or client content type); only JPEG and PNG pass.</li>
 *   <li>Dimensions are checked before decoding to block decompression bombs.</li>
 *   <li>The image is decoded and re-encoded as a fresh JPEG, which drops all metadata (EXIF GPS, camera serials).</li>
 *   <li>Large images are downscaled so the long edge is at most {@value #MAX_EDGE}px.</li>
 * </ul>
 */
@Component
public class ImageProcessor {

    public static final int MAX_BYTES = 5 * 1024 * 1024;
    static final int MAX_EDGE = 1600;
    private static final long MAX_PIXELS = 40_000_000L;
    private static final Set<String> ALLOWED_FORMATS = Set.of("jpeg", "png");

    public byte[] process(byte[] upload) {
        if (upload == null || upload.length == 0) {
            throw ApiException.badRequest("EMPTY_FILE", "The file is empty");
        }
        if (upload.length > MAX_BYTES) {
            throw ApiException.badRequest("FILE_TOO_LARGE", "Images must be 5 MB or smaller");
        }
        BufferedImage source = decode(upload);
        BufferedImage normalised = toRgb(scale(source));
        return encodeJpeg(normalised);
    }

    private static BufferedImage decode(byte[] bytes) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                throw unsupported();
            }
            ImageReader reader = readers.next();
            try {
                if (!ALLOWED_FORMATS.contains(reader.getFormatName().toLowerCase(Locale.ROOT))) {
                    throw unsupported();
                }
                reader.setInput(in, true, true);
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels > MAX_PIXELS) {
                    throw ApiException.badRequest("IMAGE_TOO_LARGE", "Image dimensions are too large");
                }
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof ApiException api) {
                throw api;
            }
            throw ApiException.badRequest("INVALID_IMAGE", "This file could not be read as an image");
        }
    }

    private static ApiException unsupported() {
        return ApiException.badRequest("UNSUPPORTED_IMAGE", "Only JPEG and PNG images are supported");
    }

    private static BufferedImage scale(BufferedImage image) {
        int longEdge = Math.max(image.getWidth(), image.getHeight());
        if (longEdge <= MAX_EDGE) {
            return image;
        }
        double ratio = (double) MAX_EDGE / longEdge;
        int width = Math.max(1, (int) Math.round(image.getWidth() * ratio));
        int height = Math.max(1, (int) Math.round(image.getHeight() * ratio));
        BufferedImage scaled = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = scaled.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(image, 0, 0, width, height, null);
        g.dispose();
        return scaled;
    }

    /** Flattens transparency onto white so PNGs encode cleanly as JPEG. */
    private static BufferedImage toRgb(BufferedImage image) {
        BufferedImage rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, image.getWidth(), image.getHeight());
        g.drawImage(image, 0, 0, null);
        g.dispose();
        return rgb;
    }

    private static byte[] encodeJpeg(BufferedImage image) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(ios);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.85f);
            writer.write(null, new IIOImage(image, null, null), param);
        } catch (IOException e) {
            throw new IllegalStateException("JPEG encoding failed", e);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }
}
