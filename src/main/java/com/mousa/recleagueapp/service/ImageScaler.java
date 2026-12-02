package com.mousa.recleagueapp.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Shrinks oversized phone photos before they go to the vision model.
 *
 * Claude samples images down to a longest edge of ~1568px anyway, so sending a 12MP
 * original just spends upload time and tokens for no extra detail. Images already within
 * the limit are passed through untouched, which also keeps their EXIF orientation intact.
 */
@Component
public class ImageScaler {

    private static final Logger log = LoggerFactory.getLogger(ImageScaler.class);

    public record Scaled(byte[] bytes, String contentType) {}

    public Scaled shrinkToFit(byte[] original, String contentType, int maxEdge) {
        try {
            BufferedImage source = ImageIO.read(new java.io.ByteArrayInputStream(original));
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
}
