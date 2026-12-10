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

    @Column(name = "owner_id", nullable = false, updatable = false)
    private Long ownerId;

    @Column(name = "storage_path", nullable = false)
    private String storagePath;

    @Column(name = "file_name", nullable = false)
    private String fileName;

    @Column(name = "content_type", nullable = false)
    private String contentType;

    @Column(name = "file_size", nullable = false)
    private int fileSize;

    private String caption;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Image() {
    }

    public Image(Long ownerId, String storagePath, int fileSize) {
        this.ownerId = ownerId;
        replaceFile(storagePath, fileSize);
    }

    public void replaceFile(String storagePath, int fileSize) {
        this.storagePath = storagePath;
        this.fileName = storagePath;
        this.contentType = "image/png";
        this.fileSize = fileSize;
    }
}
