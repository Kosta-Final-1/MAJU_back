package web.mvc.maju_back.image.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

import web.mvc.maju_back.image.domain.Image;

public interface ImageRepository extends JpaRepository<Image, Long> {

    /** 조회와 교체를 같은 이미지 행에서 직렬화합니다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Image> findByIdAndStoragePathStartingWithAndDeletedAtIsNull(Long id, String prefix);
}
