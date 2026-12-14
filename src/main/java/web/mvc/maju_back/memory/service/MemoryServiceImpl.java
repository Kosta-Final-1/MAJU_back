package web.mvc.maju_back.memory.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.memory.domain.ApproxMemory;
import web.mvc.maju_back.memory.domain.ExactMemory;
import web.mvc.maju_back.memory.domain.MemoryInfo;
import web.mvc.maju_back.memory.dto.*;
import web.mvc.maju_back.memory.exception.InvalidDateException;
import web.mvc.maju_back.memory.exception.InvalidMonthException;
import web.mvc.maju_back.memory.exception.InvalidYearException;
import web.mvc.maju_back.memory.exception.MemoryNotFoundException;
import web.mvc.maju_back.memory.repository.ApproxMemoryRepository;
import web.mvc.maju_back.memory.repository.ExactMemoryRepository;
import web.mvc.maju_back.memory.repository.MemoryInfoRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaStatus;
import web.mvc.maju_back.persona.exception.PersonaNotFoundException;
import web.mvc.maju_back.persona.repository.PersonaRepository;

import java.time.YearMonth;
import java.time.Instant;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class MemoryServiceImpl implements MemoryService {
    private final ApproxMemoryRepository approxMemoryRepository;
    private final ExactMemoryRepository exactMemoryRepository;
    private final MemoryInfoRepository memoryInfoRepository;
    private final MemberRepository memberRepository;
    private final PersonaRepository personaRepository;

    //1. 나에 대한 기억일 저장
    @Transactional
    @Override
    public MyMemoryCreateResponse createMyMemory(Long memberId, MyMemoryCreateRequest request){
        //날짜 검증
        validateDate(request);

        //활성 멤버 찾고 객체 생성 //없으면 에러 발생
        var member = findActiveMember(memberId);

        //memoryInfo 생성
        var memoryInfo = MemoryInfo.create(
                member, request.title(), request.categories(), request.content()
        );

        //생성 후 저장
        memoryInfoRepository.save(memoryInfo);

        //페르소나가 null 이거나 비어 있으면 '모든' 페르소나
        Set<Long> personaIds = request.personaId();

        if (personaIds == null || personaIds.isEmpty()) {
            //exact or approx 에 저장
            saveDate(memoryInfo, null, "USER", request); //personaId가 없으면 null로 들어간다
        } else {
            for (Long personaId : personaIds) { //personaId가 하나라도 있을 경우
                saveDate(memoryInfo, findOwnedPersona(memberId, personaId), "USER", request);
            }
        }

        return MyMemoryCreateResponse.from(memoryInfo, personaIds, request.toDateText());

    }

    //2. 페르소나에 대한 기억일 저장
    @Transactional
    @Override
    public PersonaMemoryCreateResponse createPersonaMemory(Long memberId, Long personaId,
                                                           PersonaMemoryCreateRequest request){
        validateDate(request);

        var member = findActiveMember(memberId);
        var persona = findOwnedPersona(memberId, personaId);

        //memoryInfo 생성
        var memoryInfo = MemoryInfo.create(
                member, request.title(), request.categories(), request.content()
        );

        //생성 후 저장
        memoryInfoRepository.save(memoryInfo);

        //exact or approx 에 저장
        saveDate(memoryInfo, persona, "PERSONA", request);

        return PersonaMemoryCreateResponse.from(memoryInfo, personaId, request.toDateText());
    }

    //3. 기억일 삭제 (나에 대한 기억, 페르소나에 대한 기억 공통)
    @Transactional
    @Override
    public void deleteMemory(Long memberId, Long memoryId) {
        //해당 id에 해당하는 기억이 없거나 다른 회원의 기억이거나 삭제된 기억인지 확인하고 에러를 발생시킴
        MemoryInfo memoryInfo = memoryInfoRepository.findById(memoryId)
                .filter(memory -> memory.getMember().getId().equals(memberId))
                .filter(memory -> memory.getDeletedAt() == null)
                .orElseThrow(() -> new MemoryNotFoundException());

        memoryInfo.markDeleted(Instant.now());
    }

    //=============날짜 검증===============//
    private void validateDate(MemoryDate date){
        validateYear(date);
        validateMonth(date);
        validateDay(date);
    }

    private void validateYear(MemoryDate date) {
        boolean bothEmpty = date.year() == null && date.yearApprox() == null; //둘다 null이면 true
        boolean bothFilled = date.year() != null && date.yearApprox() != null; //둘다 값이 있으면 true

        if (bothEmpty || bothFilled) { //값이 비었거나 둘다 채워져있으면 true를 반환하고 에러 발생
            throw new InvalidYearException();
        }
    }

    private void validateMonth(MemoryDate date) {
        boolean bothEmpty = date.month() == null && date.season() == null;
        boolean bothFilled = date.month() != null && date.season() != null;

        if (bothEmpty || bothFilled) {
            throw new InvalidMonthException();
        }
    }

    // 연월일이 모두 숫자일 때, 달력에 있는 날짜인지 확인
    private void validateDay(MemoryDate date) {
        if (!date.hasExactDate()) {
            return;
        }
        YearMonth yearMonth = YearMonth.of(date.year(), date.month());
        if (!yearMonth.isValidDay(date.day())) {
            throw new InvalidDateException();
        }
    }

    //=============헬퍼 메서드===============//

    //활성된 멤버인지 확인하는 메서드
    private Member findActiveMember(Long memberId) {
        return memberRepository.findForUpdateByIdAndStatusAndDeletedAtIsNull(memberId, MemberStatus.ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    //해당 페르소나를 가진 member가 맞는지 확인하는 메서드
    private Persona findOwnedPersona(Long memberId, Long personaId) {
        //해당 member에 대한 것이고, 삭제되지 않은 페르소나 하나를 번호로 찾기
        return personaRepository.findByIdAndMemberIdAndDeletedAtIsNull(personaId, memberId)
                //초안(DRAFT)은 만료되면 삭제되므로 기억을 연결하지 않음
                .filter(persona -> persona.getStatus() != PersonaStatus.DRAFT)
                .orElseThrow(() -> new PersonaNotFoundException());
    }

    //정확한 날짜이면 exact memory에 저장하고, 아니면 approx 메모리에 저장
    private void saveDate(MemoryInfo memoryInfo, Persona persona, String subject, MemoryDate date) {
        if (date.hasExactDate()) { //만약 날짜를 다 정확하게 입력했으면 ..
            var exactMemory = ExactMemory.create(persona, memoryInfo, subject, date.toExactDate());
            exactMemoryRepository.save(exactMemory);
        } else {
            var approxMemory = ApproxMemory.create(persona, memoryInfo, subject, date.toApproxText());
            approxMemoryRepository.save(approxMemory);
        }
    }

}
