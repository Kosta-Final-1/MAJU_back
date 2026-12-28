package web.mvc.maju_back.image.storage;

import java.util.Optional;

/** 이미지 파일의 저장, 조회, 삭제를 저장소 구현과 독립적으로 정의합니다. */
public interface ImageStorage {

    /** 검증 및 변환을 마친 PNG 바이트를 저장하고 내부 저장 키를 반환합니다. */
    String store(long memberId, byte[] png);

    // 구분자를 포함해 회원 1과 10의 저장 키가 서로 일치하지 않도록 합니다.
    static String memberPrefix(long memberId) {
        return memberId + "-";
    }

    /** 원본 저장 키로 작은 이미지의 저장 키를 만듭니다. */
    static String thumbnailKey(String key) {
        return key.replaceFirst("\\.png$", "-thumb.jpg");
    }

    /** 원본 저장 키에 딸린 작은 이미지(JPEG)를 저장합니다. 읽고 지울 때는 thumbnailKey로 만든 키를 씁니다. */
    void storeThumbnail(String key, byte[] jpeg);

    /** 저장 키에 해당하는 바이트를 조회하며, 파일이 없으면 빈 Optional을 반환합니다. */
    Optional<byte[]> read(String key);

    /** 저장 키에 해당하는 파일을 삭제합니다. 이미 없는 파일은 삭제된 상태로 처리합니다. */
    void delete(String key);
}
