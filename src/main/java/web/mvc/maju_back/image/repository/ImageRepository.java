package web.mvc.maju_back.image.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

import web.mvc.maju_back.image.domain.Image;

public interface ImageRepository extends JpaRepository<Image, Long> {

    /** 조회와 교체를 같은 이미지 행에서 직렬화합니다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Image> findByIdAndStoragePathStartingWithAndDeletedAtIsNull(Long id, String prefix);

    /** 다른 도메인에 연결하기 전에 회원이 올린 이미지인지 잠그지 않고 확인합니다. */
    boolean existsByIdAndStoragePathStartingWithAndDeletedAtIsNull(Long id, String prefix);

    /** 내 사진 중 지우지 않은 한 장을 찾습니다. 앨범에 넣기 전에 씁니다. */
    Optional<Image> findByIdAndStoragePathStartingWithAndDeletedAtIsNullAndPersonaIdIsNull(Long id, String prefix);

    /** 페르소나의 추억 앨범 사진을 최근에 넣은 순서로 가져옵니다. */
    List<Image> findByPersonaIdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(Long personaId);

    /** 페르소나 앨범에 있는 사진 한 장을 찾습니다. */
    Optional<Image> findByIdAndPersonaIdAndDeletedAtIsNull(Long id, Long personaId);
}
