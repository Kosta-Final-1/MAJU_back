package web.mvc.maju_back.member.image;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class LocalProfileImageStorage implements ProfileImageStorage {

    private final Path directory;

    public LocalProfileImageStorage(@Value("${app.storage.profile-image.directory:${user.home}/.maju/profile-images}")
            String directory) {
        this.directory = Path.of(directory).toAbsolutePath().normalize();
    }

    @Override
    public String store(byte[] png) {
        String key = UUID.randomUUID() + ".png";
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

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(pathFor(key));
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not remove profile image", exception);
        }
    }

    private Path pathFor(String key) {
        if (!key.matches("[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}\\.png")) {
            throw new IllegalArgumentException("Invalid profile image key");
        }
        return directory.resolve(key);
    }
}
