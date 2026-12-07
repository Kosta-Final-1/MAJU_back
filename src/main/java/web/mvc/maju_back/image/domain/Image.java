package web.mvc.maju_back.image.domain;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import web.mvc.maju_back.common.domain.BaseTimeEntity;

@Entity
@Table(name = "images", schema = "public")
@Getter
public class Image extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private Long ownerId;

    @Column(name = "storage_key", nullable = false)
    private String storageKey;

    protected Image() {
    }

    public Image(Long ownerId, String storageKey) {
        this.ownerId = ownerId;
        this.storageKey = storageKey;
    }

    public void replaceFile(String storageKey) {
        this.storageKey = storageKey;
    }
}
