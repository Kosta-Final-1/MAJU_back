package web.mvc.maju_back.member.image;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.Set;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

import org.springframework.web.multipart.MultipartFile;

final class ProfileImageContent {

    private static final long MAX_UPLOAD_SIZE = 1024 * 1024;
    private static final int MAX_DIMENSION = 1024;
    private static final Set<String> INPUT_FORMATS = Set.of("JPEG", "PNG");

    private ProfileImageContent() {
    }

    /** 업로드를 검사하고 메타데이터 없이 PNG로 다시 인코딩합니다. */
    static byte[] toPng(MultipartFile upload) {
        if (upload.isEmpty() || upload.getSize() > MAX_UPLOAD_SIZE) {
            throw new InvalidProfileImageException();
        }

        try (var uploadStream = upload.getInputStream();
             var input = new MemoryCacheImageInputStream(uploadStream);
             var output = new ByteArrayOutputStream()) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new InvalidProfileImageException();
            }

            var reader = readers.next();
            try {
                reader.setInput(input, true, true);
                if (!INPUT_FORMATS.contains(reader.getFormatName().toUpperCase(Locale.ROOT))
                        || reader.getWidth(0) > MAX_DIMENSION || reader.getHeight(0) > MAX_DIMENSION) {
                    throw new InvalidProfileImageException();
                }
                if (!ImageIO.write(reader.read(0), "png", output)) {
                    throw new IllegalStateException("PNG encoder unavailable");
                }
                return output.toByteArray();
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException exception) {
            throw new InvalidProfileImageException();
        }
    }
}
