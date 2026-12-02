package com.mousa.recleagueapp.service;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.zip.CRC32;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImageScalerTest {

    final ImageScaler scaler = new ImageScaler();

    @Test
    void smallImagesPassThroughUntouched() throws Exception {
        byte[] png = png(800, 600);
        ImageScaler.Scaled out = scaler.shrinkToFit(png, "image/png", 4000);
        assertThat(out.bytes()).isSameAs(png);
    }

    @Test
    void largeImagesAreShrunkToTheMaxEdge() throws Exception {
        ImageScaler.Scaled out = scaler.shrinkToFit(png(3000, 1500), "image/png", 1000);
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(out.bytes()));
        assertThat(out.contentType()).isEqualTo("image/jpeg");
        assertThat(img.getWidth()).isEqualTo(1000);
        assertThat(img.getHeight()).isEqualTo(500);
    }

    @Test
    void decompressionBombIsRefusedBeforeDecoding() throws Exception {
        // A tiny real PNG whose header claims 100,000 x 100,000 pixels (10 gigapixels).
        byte[] bomb = withDeclaredSize(png(1, 1), 100_000, 100_000);
        assertThat(bomb.length).isLessThan(1000);

        assertThatThrownBy(() -> scaler.shrinkToFit(bomb, "image/png", 4000))
                .isInstanceOf(ScorecardUnreadableException.class)
                .hasMessageContaining("too large");
    }

    @Test
    void unknownFormatsPassThrough() {
        byte[] notAnImage = "definitely not an image".getBytes();
        assertThat(scaler.shrinkToFit(notAnImage, "image/heic", 4000).bytes()).isSameAs(notAnImage);
    }

    private static byte[] png(int w, int h) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    /** Rewrites the IHDR width/height of a PNG and fixes up the chunk CRC. */
    private static byte[] withDeclaredSize(byte[] png, int width, int height) {
        byte[] b = png.clone();
        // 8-byte signature, then IHDR: length(4) "IHDR"(4) width(4) height(4) ... CRC after 13 data bytes.
        ByteBuffer.wrap(b, 16, 8).putInt(width).putInt(height);
        CRC32 crc = new CRC32();
        crc.update(b, 12, 4 + 13);
        ByteBuffer.wrap(b, 12 + 4 + 13, 4).putInt((int) crc.getValue());
        return b;
    }
}
