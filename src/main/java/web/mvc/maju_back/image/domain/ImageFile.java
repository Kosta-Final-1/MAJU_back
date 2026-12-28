package web.mvc.maju_back.image.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.Getter;

/**
 * 이미지 바이트를 저장 키와 함께 DB에 보관합니다. images 행은 storage_path로 원본(PNG) 행을 가리킵니다.
 * 작은 이미지(JPEG)는 원본 키에서 만든 별도 키("...-thumb.jpg")로 저장합니다.
 */
@Entity
@Table(name = "image_files", schema = "public")
@Getter
public class ImageFile {

    @Id
    @Column(name = "storage_key", nullable = false)
    private String storageKey;

    @Column(name = "data", nullable = false)
    private byte[] data;

    protected ImageFile() {
    }

    public ImageFile(String storageKey, byte[] data) {
        this.storageKey = storageKey;
        this.data = data;
    }
}
