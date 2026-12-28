package web.mvc.maju_back.image.service;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Locale;
import java.util.Set;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

import web.mvc.maju_back.image.config.ImageUploadConfig;
import web.mvc.maju_back.image.exception.InvalidImageException;

final class ImageContent {

    private static final int MAX_DIMENSION = 1024;
    private static final int THUMBNAIL_DIMENSION = 320;
    private static final Set<String> INPUT_FORMATS = Set.of("JPEG", "PNG");

    private static void checkSize(long size) {
        if (size > ImageUploadConfig.MAX_IMAGE_SIZE) {
            throw new MaxUploadSizeExceededException(ImageUploadConfig.MAX_IMAGE_SIZE);
        }
    }

    private ImageContent() {
    }

    /** 업로드를 검사하고 메타데이터 없이 PNG로 다시 인코딩합니다. */
    static byte[] toPng(MultipartFile upload) {
        checkSize(upload.getSize());
        if (upload.isEmpty()) {
            throw new InvalidImageException();
        }

        try (var uploadStream = upload.getInputStream();
             var input = new MemoryCacheImageInputStream(uploadStream);
             var output = new ByteArrayOutputStream()) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new InvalidImageException();
            }

            var reader = readers.next();
            try {
                reader.setInput(input, true, true);
                if (!INPUT_FORMATS.contains(reader.getFormatName().toUpperCase(Locale.ROOT))
                        || reader.getWidth(0) > MAX_DIMENSION || reader.getHeight(0) > MAX_DIMENSION) {
                    throw new InvalidImageException();
                }
                if (!ImageIO.write(reader.read(0), "png", output)) {
                    throw new IllegalStateException("PNG encoder unavailable");
                }
                checkSize(output.size());
                return output.toByteArray();
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException exception) {
            throw new InvalidImageException();
        }
    }

    /** 저장된 PNG를 긴 쪽 320px 이하의 JPEG로 줄입니다. 작은 이미지는 키우지 않고, 투명한 부분은 흰색으로 채웁니다. */
    static byte[] toThumbnail(byte[] png) {
        try (var output = new ByteArrayOutputStream()) {
            BufferedImage original = ImageIO.read(new ByteArrayInputStream(png));
            if (original == null) {
                throw new IllegalStateException("Stored image is unreadable");
            }
            double scale = Math.min(1.0,
                    (double) THUMBNAIL_DIMENSION / Math.max(original.getWidth(), original.getHeight()));
            int width = Math.max(1, (int) Math.round(original.getWidth() * scale));
            int height = Math.max(1, (int) Math.round(original.getHeight() * scale));

            var thumbnail = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            Graphics2D pen = thumbnail.createGraphics();
            try {
                pen.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                pen.drawImage(original, 0, 0, width, height, Color.WHITE, null);
            } finally {
                pen.dispose();
            }
            if (!ImageIO.write(thumbnail, "jpeg", output)) {
                throw new IllegalStateException("JPEG encoder unavailable");
            }
            return output.toByteArray();
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not create thumbnail", exception);
        }
    }
}
