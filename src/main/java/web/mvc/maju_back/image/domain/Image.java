package web.mvc.maju_back.image.domain;

import java.time.Instant;

import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import web.mvc.maju_back.common.domain.BaseTimeEntity;

@Entity
@Table(name = "images", schema = "public", check = @CheckConstraint(
        name = "ck_images_file_size", constraint = "file_size BETWEEN 1 AND 5242880"))
@Getter
public class Image extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "storage_path", nullable = false)
    private String storagePath;

    @Column(name = "file_name", nullable = false)
    private String fileName;

    @Column(name = "content_type", nullable = false)
    private String contentType;

    @Column(name = "file_size", nullable = false)
    private int fileSize;

    private String caption;

    // 추억 앨범 사진이면 그 페르소나 번호다. 프로필·배경 사진은 null이다.
    @Column(name = "persona_id")
    private Long personaId;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Image() {
    }

    public Image(String storagePath, int fileSize) {
        replaceFile(storagePath, fileSize);
    }

    /** 내 사진을 페르소나의 추억 앨범에 넣고 사진 이야기를 적습니다. */
    public void addToAlbum(Long personaId, String caption) {
        this.personaId = personaId;
        this.caption = caption;
    }

    /** 앨범 사진의 이야기를 바꿉니다. 빈 값이면 이야기를 지웁니다. */
    public void changeCaption(String caption) {
        this.caption = caption;
    }

    /** 앨범에서 지운 사진은 행을 남기고 지운 시각만 적습니다. 이후 조회·연결에서 제외됩니다. */
    public void softDelete(Instant deletedAt) {
        this.deletedAt = deletedAt;
    }

    public void replaceFile(String storagePath, int fileSize) {
        this.storagePath = storagePath;
        this.fileName = storagePath;
        this.contentType = "image/png";
        this.fileSize = fileSize;
    }
}
