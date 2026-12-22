package web.mvc.maju_back.notification.service;

import java.time.Clock;
import java.time.Instant;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

import web.mvc.maju_back.notification.domain.PushDevice;
import web.mvc.maju_back.notification.exception.PushDeviceConflictException;
import web.mvc.maju_back.notification.repository.PushDeviceRepository;

/** 로그인한 회원의 기기를 푸시 알림 대상으로 등록하고 해제한다. */
@Service
@RequiredArgsConstructor
public class PushDeviceService {

    private final PushDeviceRepository pushDeviceRepository;
    private final Clock clock;

    /** 앱을 켤 때마다 같은 토큰이 다시 오므로, 있으면 주인과 등록 시각만 갱신하고 없으면 새로 만든다. */
    @Transactional
    public void register(Long memberId, String token) {
        pushDeviceRepository.findByToken(token)
                .ifPresentOrElse(
                        device -> device.reassignTo(memberId, Instant.now(clock)),
                        () -> saveNewDevice(memberId, token));
    }

    /** 남의 기기는 지우지 않도록 회원 ID를 조건에 넣는다. 없어도 오류로 보지 않는다(여러 번 불러도 같은 결과). */
    @Transactional
    public void unregister(Long memberId, String token) {
        pushDeviceRepository.deleteByMemberIdAndToken(memberId, token);
    }

    private void saveNewDevice(Long memberId, String token) {
        try {
            // 동시 등록으로 생긴 중복을 이 자리에서 잡으려고 INSERT를 바로 실행한다.
            pushDeviceRepository.saveAndFlush(new PushDevice(memberId, token));
        } catch (DataIntegrityViolationException exception) {
            // 같은 토큰이 거의 동시에 들어온 경우만 충돌로 바꾸고, 다른 제약 위반은 숨기지 않고 그대로 던진다.
            if (exception.getCause() instanceof ConstraintViolationException violation
                    && PushDevice.TOKEN_UNIQUE_CONSTRAINT.equals(violation.getConstraintName())) {
                throw new PushDeviceConflictException();
            }
            throw exception;
        }
    }
}
