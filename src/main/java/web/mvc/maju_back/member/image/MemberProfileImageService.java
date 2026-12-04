package web.mvc.maju_back.member.image;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.dto.MemberResponse;
import web.mvc.maju_back.member.repository.MemberRepository;

@Service
@RequiredArgsConstructor
@Slf4j
public class MemberProfileImageService {

    private final MemberRepository memberRepository;
    private final ProfileImageStorage storage;

    /** 검증된 이미지 파일을 저장하고 본인 회원의 이미지 키를 갱신합니다. */
    @Transactional
    public Optional<MemberResponse> replace(Long memberId, MultipartFile file) {
        byte[] png = ProfileImageContent.toPng(file);
        return memberRepository.findByIdAndStatusAndDeletedAtIsNull(memberId, MemberStatus.ACTIVE)
                .map(member -> {
                    String oldKey = member.getProfileImageKey();
                    String newKey = storage.store(png);
                    registerCleanup(oldKey, newKey);
                    member.changeProfileImage(newKey);
                    memberRepository.flush();
                    return MemberResponse.from(member);
                });
    }

    /** 활성 회원의 현재 프로필 이미지를 읽습니다. */
    @Transactional(readOnly = true)
    public Optional<byte[]> read(Long memberId) {
        return memberRepository.findById(memberId)
                .filter(member -> member.getStatus() == MemberStatus.ACTIVE && member.getDeletedAt() == null)
                .map(Member::getProfileImageKey)
                .flatMap(storage::read);
    }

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

    private void deleteImage(String key) {
        if (key != null) {
            try {
                storage.delete(key);
            } catch (RuntimeException exception) {
                log.warn("Could not clean up profile image {}", key, exception);
            }
        }
    }
}
