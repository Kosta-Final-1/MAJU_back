package web.mvc.maju_back.subscription.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaStatus;
import web.mvc.maju_back.persona.repository.PersonaRepository;

//구독 상태가 바뀔 때 페르소나를 끄고 켠다. 호출하는 쪽의 트랜잭션 안에서, 회원 행을 잠근 뒤 부른다
@Service
@RequiredArgsConstructor
@Transactional
public class PersonaActivationService {

    private final PersonaRepository personaRepository;

    //최근 수정한 limit개만 남기고 끔
    public void deactivateOverLimit(Long memberId, int limit) {
        find(memberId, PersonaStatus.ACTIVE).stream()
                .skip(limit)
                .forEach(Persona::deactivate);
    }

    //남는 자리만큼 다시 켬
    public void restore(Long memberId, int limit) {
        int room = Math.max(0, limit - find(memberId, PersonaStatus.ACTIVE).size());
        find(memberId, PersonaStatus.INACTIVE).stream()
                .limit(room)
                .forEach(Persona::activate);
    }

    private List<Persona> find(Long memberId, PersonaStatus status) {
        return personaRepository.findByMemberIdAndStatusAndDeletedAtIsNullOrderByUpdatedAtDescIdDesc(memberId, status);
    }
}
