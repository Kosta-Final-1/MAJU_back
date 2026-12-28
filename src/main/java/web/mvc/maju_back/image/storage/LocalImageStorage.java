package web.mvc.maju_back.image.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** 이미지 파일을 설정된 로컬 디렉터리에 저장하는 구현입니다. app.storage.image.type=local일 때만 사용합니다. */
@Component
@ConditionalOnProperty(name = "app.storage.image.type", havingValue = "local")
public class LocalImageStorage implements ImageStorage {

    private final Path directory;

    /** 설정된 저장 경로를 정규화한 절대 경로로 보관합니다. */
    public LocalImageStorage(@Value("${app.storage.image.directory:${user.home}/.maju/images}")
            String directory) {
        this.directory = Path.of(directory).toAbsolutePath().normalize();
    }

    /** UUID로 파일 이름을 만들고, 기록에 실패하면 해당 작업이 생성한 불완전한 파일을 정리합니다. */
    @Override
    public String store(long memberId, byte[] png) {
        String key = ImageStorage.memberPrefix(memberId) + UUID.randomUUID() + ".png";
        Path file = pathFor(key);
        try {
            Files.createDirectories(directory);
            Files.createFile(file);
            try {
                Files.write(file, png);
            } catch (IOException writeFailure) {
                try {
                    Files.deleteIfExists(file);
                } catch (IOException cleanupFailure) {
                    writeFailure.addSuppressed(cleanupFailure);
                }
                throw writeFailure;
            }
            return key;
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not store profile image", exception);
        }
    }

    /** 작은 이미지를 원본과 같은 디렉터리에 저장합니다. */
    @Override
    public void storeThumbnail(String key, byte[] jpeg) {
        try {
            Files.write(pathFor(ImageStorage.thumbnailKey(key)), jpeg);
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not store thumbnail", exception);
        }
    }

    /** 파일 없음은 빈 값으로 반환하고, 그 외 읽기 오류는 예외로 전달합니다. */
    @Override
    public Optional<byte[]> read(String key) {
        try {
            return Optional.of(Files.readAllBytes(pathFor(key)));
        } catch (NoSuchFileException exception) {
            return Optional.empty();
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not read profile image", exception);
        }
    }

    /** 파일이 존재할 때만 삭제해 정리 작업을 다시 실행할 수 있게 합니다. */
    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(pathFor(key));
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not remove profile image", exception);
        }
    }

    /** UUID 기반 원본(PNG)·작은 이미지(JPEG) 키만 허용하고 저장 디렉터리 아래의 파일 경로를 반환합니다. */
    private Path pathFor(String key) {
        if (!key.matches("[0-9]+-[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}(?:\\.png|-thumb\\.jpg)")) {
            throw new IllegalArgumentException("Invalid profile image key");
        }
        return directory.resolve(key);
    }
}
