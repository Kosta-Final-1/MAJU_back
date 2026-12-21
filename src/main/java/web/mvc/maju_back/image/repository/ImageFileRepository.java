package web.mvc.maju_back.image.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import web.mvc.maju_back.image.domain.ImageFile;

/** 저장 키로 이미지 바이트를 저장, 조회, 삭제합니다. */
public interface ImageFileRepository extends JpaRepository<ImageFile, String> {
}
