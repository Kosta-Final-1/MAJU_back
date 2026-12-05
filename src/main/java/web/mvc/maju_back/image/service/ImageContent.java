package web.mvc.maju_back.image.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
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
}
