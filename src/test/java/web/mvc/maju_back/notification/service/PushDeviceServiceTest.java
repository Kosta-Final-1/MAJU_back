package web.mvc.maju_back.notification.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import web.mvc.maju_back.notification.domain.PushDevice;
import web.mvc.maju_back.notification.exception.PushDeviceConflictException;
import web.mvc.maju_back.notification.repository.PushDeviceRepository;

class PushDeviceServiceTest {

    // 등록 시각을 검사할 수 있게 시계를 한 시각에 고정한다.
    private static final Instant NOW = Instant.parse("2026-12-21T00:00:00Z");
    private static final String TOKEN = "fcm-token";

    private final PushDeviceRepository repository = mock(PushDeviceRepository.class);
    private final PushDeviceService service = new PushDeviceService(repository, Clock.fixed(NOW, ZoneOffset.UTC));

    // 처음 보는 토큰이면 새 기기로 저장한다.
    @Test
    void savesNewDeviceWhenTokenIsNew() {
        when(repository.findByToken(TOKEN)).thenReturn(Optional.empty());

        service.register(1L, TOKEN);

        verify(repository).saveAndFlush(any(PushDevice.class));
    }

    // 이미 있는 토큰이면 새로 저장하지 않고 주인과 등록 시각만 바꾼다.
    @Test
    void reassignsExistingDeviceToNewMember() {
        PushDevice device = new PushDevice(1L, TOKEN);
        when(repository.findByToken(TOKEN)).thenReturn(Optional.of(device));

        service.register(2L, TOKEN);

        assertEquals(2L, device.getMemberId());
        assertEquals(NOW, device.getUpdatedAt());
        verify(repository, never()).saveAndFlush(any());
    }

    // 같은 토큰이 동시에 들어와 토큰 고유 제약에 걸리면 충돌 예외로 바꾼다.
    @Test
    void throwsConflictWhenTokenUniqueConstraintIsViolated() {
        when(repository.findByToken(TOKEN)).thenReturn(Optional.empty());
        when(repository.saveAndFlush(any())).thenThrow(violation(PushDevice.TOKEN_UNIQUE_CONSTRAINT));

        assertThrows(PushDeviceConflictException.class, () -> service.register(1L, TOKEN));
    }

    // 토큰 말고 다른 제약(예: 없는 회원)에 걸리면 원래 예외를 숨기지 않고 그대로 던진다.
    @Test
    void rethrowsOtherConstraintViolation() {
        DataIntegrityViolationException original = violation("fk_push_devices_member_id");
        when(repository.findByToken(TOKEN)).thenReturn(Optional.empty());
        when(repository.saveAndFlush(any())).thenThrow(original);

        DataIntegrityViolationException thrown =
                assertThrows(DataIntegrityViolationException.class, () -> service.register(1L, TOKEN));

        assertSame(original, thrown);
    }

    // 해제할 때는 회원 ID와 토큰을 함께 조건으로 넘겨 남의 기기는 지우지 않는다.
    @Test
    void unregistersOnlyOwnDevice() {
        service.unregister(1L, TOKEN);

        verify(repository).deleteByMemberIdAndToken(1L, TOKEN);
    }

    // DB가 제약 위반을 알릴 때와 같은 모양(바깥은 Spring 예외, 안쪽 원인은 Hibernate 예외)을 만든다.
    private DataIntegrityViolationException violation(String constraintName) {
        return new DataIntegrityViolationException("duplicate",
                new ConstraintViolationException("duplicate", null, constraintName));
    }
}
