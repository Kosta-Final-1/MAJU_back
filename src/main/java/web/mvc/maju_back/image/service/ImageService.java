package web.mvc.maju_back.image.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import web.mvc.maju_back.image.domain.Image;
import web.mvc.maju_back.image.dto.ImageResponse;
import web.mvc.maju_back.image.exception.ImageNotFoundException;
import web.mvc.maju_back.image.repository.ImageRepository;
import web.mvc.maju_back.image.storage.ImageStorage;

@Service
@RequiredArgsConstructor
@Slf4j
public class ImageService {

    private final ImageRepository imageRepository;
    private final ImageStorage storage;

    /** 이미지를 저장하고 다른 도메인에서 참조할 이미지 ID를 발급합니다. */
    @Transactional
    public ImageResponse create(Long memberId, MultipartFile file) {
        byte[] png = ImageContent.toPng(file);
        String key = storeFile(memberId, png, null);
        return ImageResponse.from(imageRepository.saveAndFlush(new Image(key, png.length)));
    }

    /** 소유자의 이미지 ID를 유지하면서 저장 파일을 교체합니다. */
    @Transactional
    public ImageResponse replace(Long id, Long memberId, MultipartFile file) {
        byte[] png = ImageContent.toPng(file);
        Image image = findOwnedImage(id, memberId);
        String oldKey = image.getStoragePath();
        String newKey = storeFile(memberId, png, oldKey);
        image.replaceFile(newKey, png.length);
        imageRepository.flush();
        return ImageResponse.from(image);
    }

    /** 교체에 사용하는 행 잠금을 획득해 이미지 키와 파일을 함께 읽습니다. */
    @Transactional
    public byte[] read(Long id, Long memberId) {
        Image image = findOwnedImage(id, memberId);
        return storage.read(image.getStoragePath()).orElseThrow(ImageNotFoundException::new);
    }

    /**
     * 작은 이미지를 읽습니다. 처음 볼 때 한 번 만들어 저장하고, 다음부터는 원본을 읽지 않고 저장한 것을 씁니다.
     * 이미지 행을 잠그므로 같은 이미지를 동시에 요청해도 한 번만 만듭니다.
     */
    @Transactional
    public byte[] readThumbnail(Long id, Long memberId) {
        String key = findOwnedImage(id, memberId).getStoragePath();
        return storage.read(ImageStorage.thumbnailKey(key)).orElseGet(() -> {
            byte[] original = storage.read(key).orElseThrow(ImageNotFoundException::new);
            byte[] thumbnail = ImageContent.toThumbnail(original);
            storage.storeThumbnail(key, thumbnail);
            return thumbnail;
        });
    }

    /** 페르소나 사진·대화방 배경처럼 이미지 ID를 연결하기 전에 내 이미지인지 확인합니다. 없거나 남의 이미지면 404입니다. */
    @Transactional(readOnly = true)
    public void requireOwned(Long id, Long memberId) {
        if (!imageRepository.existsByIdAndStoragePathStartingWithAndDeletedAtIsNull(
                id, ImageStorage.memberPrefix(memberId))) {
            throw new ImageNotFoundException();
        }
    }

    /** 소유권을 확인하고 파일 교체와 조회에 공통으로 사용하는 행 잠금을 획득합니다. */
    private Image findOwnedImage(Long id, Long memberId) {
        return imageRepository.findByIdAndStoragePathStartingWithAndDeletedAtIsNull(
                        id, ImageStorage.memberPrefix(memberId))
                .orElseThrow(ImageNotFoundException::new);
    }

    /** 새 파일을 저장하고 트랜잭션 결과에 따른 파일 정리를 예약합니다. */
    private String storeFile(long memberId, byte[] png, String oldKey) {
        String newKey = storage.store(memberId, png);
        registerCleanup(oldKey, newKey);
        return newKey;
    }

    /** 커밋하면 이전 파일을, 롤백하면 이번에 만든 파일을 삭제합니다. */
    private void registerCleanup(String oldKey, String newKey) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                deleteImage(oldKey);
            }

            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    deleteImage(newKey);
                }
            }
        });
    }

    /** 원본과 작은 이미지를 함께 지웁니다. 파일 정리 실패를 기록해 이미 확정된 DB 처리 결과를 보존합니다. */
    private void deleteImage(String key) {
        if (key != null) {
            try {
                storage.delete(key);
                storage.delete(ImageStorage.thumbnailKey(key));
            } catch (RuntimeException exception) {
                log.warn("Could not clean up image {}", key, exception);
            }
        }
    }
}
