package web.mvc.maju_back.member.image;

import java.util.Optional;

public interface ProfileImageStorage {

    String store(byte[] png);

    Optional<byte[]> read(String key);

    void delete(String key);
}
