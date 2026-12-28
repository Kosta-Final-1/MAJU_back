package web.mvc.maju_back.image.storage;

import java.util.Optional;
import java.util.UUID;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import web.mvc.maju_back.image.domain.ImageFile;
import web.mvc.maju_back.image.repository.ImageFileRepository;

/**
 * 이미지 바이트를 DB image_files 테이블에 저장하는 구현입니다. 기본 저장소이며,
 * app.storage.image.type=local이면 LocalImageStorage를 대신 사용합니다.
 */
@Component
@ConditionalOnProperty(name = "app.storage.image.type", havingValue = "database", matchIfMissing = true)
public class DatabaseImageStorage implements ImageStorage {

    private final ImageFileRepository imageFileRepository;
    private final TransactionTemplate deleteTransaction;

    /** 삭제는 커밋 이후 정리 단계에서도 불리므로 항상 새 트랜잭션으로 실행합니다. */
    public DatabaseImageStorage(ImageFileRepository imageFileRepository, PlatformTransactionManager transactionManager) {
        this.imageFileRepository = imageFileRepository;
        this.deleteTransaction = new TransactionTemplate(transactionManager);
        this.deleteTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** 회원 접두사와 UUID로 키를 만들어 바이트를 저장합니다. 호출한 트랜잭션이 롤백되면 함께 취소됩니다. */
    @Override
    public String store(long memberId, byte[] png) {
        String key = ImageStorage.memberPrefix(memberId) + UUID.randomUUID() + ".png";
        imageFileRepository.save(new ImageFile(key, png));
        return key;
    }

    /** 작은 이미지를 원본과 같은 테이블에 별도 행으로 저장합니다. */
    @Override
    public void storeThumbnail(String key, byte[] jpeg) {
        imageFileRepository.save(new ImageFile(ImageStorage.thumbnailKey(key), jpeg));
    }

    /** 저장 키의 바이트를 조회하며, 행이 없으면 빈 값을 반환합니다. */
    @Override
    public Optional<byte[]> read(String key) {
        return imageFileRepository.findById(key).map(ImageFile::getData);
    }

    /** 저장 키의 행을 삭제합니다. 이미 없는 키는 삭제된 상태로 처리합니다. */
    @Override
    public void delete(String key) {
        deleteTransaction.executeWithoutResult(status -> imageFileRepository.deleteById(key));
    }
}
