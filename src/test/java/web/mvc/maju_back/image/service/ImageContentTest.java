package web.mvc.maju_back.image.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

class ImageContentTest {

    @Test
    void thumbnailShrinksLongSideTo320AndKeepsRatio() throws IOException {
        BufferedImage thumbnail = thumbnailOf(new BufferedImage(1024, 512, BufferedImage.TYPE_INT_RGB));

        assertEquals(320, thumbnail.getWidth());
        assertEquals(160, thumbnail.getHeight());
    }

    @Test
    void smallImageIsNotEnlarged() throws IOException {
        BufferedImage thumbnail = thumbnailOf(new BufferedImage(100, 60, BufferedImage.TYPE_INT_RGB));

        assertEquals(100, thumbnail.getWidth());
        assertEquals(60, thumbnail.getHeight());
    }

    @Test
    void transparentPartBecomesWhite() throws IOException {
        BufferedImage thumbnail = thumbnailOf(new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB));

        // JPEG는 색이 조금 달라질 수 있어 거의 흰색인지만 본다.
        assertTrue((thumbnail.getRGB(20, 20) & 0xFF) > 250);
    }

    private BufferedImage thumbnailOf(BufferedImage image) throws IOException {
        var png = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "png", png));
        return ImageIO.read(new ByteArrayInputStream(ImageContent.toThumbnail(png.toByteArray())));
    }
}
