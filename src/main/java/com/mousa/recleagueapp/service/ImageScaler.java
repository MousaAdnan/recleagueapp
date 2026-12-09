package com.mousa.recleagueapp.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;

/**
 * Shrinks oversized photos before they go to Cloud Vision, which has a request size limit.
 * Images already within the limit are passed through untouched, which also keeps their
 * EXIF orientation intact.
 *
 * Also refuses images whose header claims more than {@link #MAX_PIXELS} pixels before
 * decoding them: a few-KB file can declare enormous dimensions ("decompression bomb"),
 * and decoding it would try to allocate gigabytes.
 */
@Component
public class ImageScaler {

    private static final Logger log = LoggerFactory.getLogger(ImageScaler.class);

    /** Comfortably above a 48MP phone photo (8064 x 6048). */
    static final long MAX_PIXELS = 60_000_000L;

    public record Scaled(byte[] bytes, String contentType) {}

    public Scaled shrinkToFit(byte[] original, String contentType, int maxEdge) {
        try {
            long[] size = declaredSize(original);
            if (size != null && size[0] * size[1] > MAX_PIXELS) {
                throw new ScorecardUnreadableException(
                        "That image is too large (" + size[0] + " x " + size[1] + " pixels). Try a normal phone photo.");
            }

            BufferedImage source = ImageIO.read(new ByteArrayInputStream(original));
            if (source == null) {
                // Not a format ImageIO handles (HEIC, say) — let the API decide about it.
                return new Scaled(original, contentType);
            }

            int longestEdge = Math.max(source.getWidth(), source.getHeight());
            if (longestEdge <= maxEdge) {
                return new Scaled(original, contentType);
            }

            double scale = (double) maxEdge / longestEdge;
            int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
            int height = Math.max(1, (int) Math.round(source.getHeight() * scale));

            BufferedImage resized = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = resized.createGraphics();
            try {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.setRenderingHint(RenderingHints.KEY_RENDERING,
                        RenderingHints.VALUE_RENDER_QUALITY);
                g.drawImage(source, 0, 0, width, height, null);
            } finally {
                g.dispose();
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(resized, "jpg", out);
            log.debug("Scaled scorecard from {}x{} to {}x{}",
                    source.getWidth(), source.getHeight(), width, height);
            return new Scaled(out.toByteArray(), "image/jpeg");

        } catch (IOException e) {
            log.warn("Could not resize scorecard image, sending it as-is", e);
            return new Scaled(original, contentType);
        }
    }

    /** Width and height from the image header, without decoding pixels; null if unknown. */
    private static long[] declaredSize(byte[] bytes) throws IOException {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (in == null) return null;
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) return null;
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                return new long[] {reader.getWidth(0), reader.getHeight(0)};
            } finally {
                reader.dispose();
            }
        }
    }
}
