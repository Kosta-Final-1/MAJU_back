package web.mvc.maju_back.memory.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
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

import java.time.Duration;
import java.time.YearMonth;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class MemoryServiceImpl implements MemoryService {
    private final ApproxMemoryRepository approxMemoryRepository;
    private final ExactMemoryRepository exactMemoryRepository;
    private final MemoryInfoRepository memoryInfoRepository;
    private final MemberRepository memberRepository;
    private final PersonaRepository personaRepository;

    //DRAFT 정리 작업과 같은 보관 기간을 사용한다
    @Value("${app.persona.draft.retention:7d}")
    private Duration draftRetention; //Duration: 기간을 담는 타입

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
        var persona = findWritablePersona(memberId, personaId);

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
        //같은 회원의 기억 수정과 삭제가 동시에 실행되지 않도록 회원 행 잠금을 획득
        findActiveMember(memberId);
        var memoryInfo = findOwnedMemory(memberId, memoryId);

        memoryInfo.markDeleted(Instant.now());
    }

    //4. 기억일 수정 (나에 대한 기억, 페르소나에 대한 기억 공통)
    @Transactional
    @Override
    public MemoryUpdateResponse updateMemory(Long memberId, Long memoryId, MemoryUpdateRequest request) {
        validateDate(request);

        //같은 회원의 기억 수정과 삭제가 동시에 실행되지 않도록 회원 행 잠금을 획득
        findActiveMember(memberId);
        var memoryInfo = findOwnedMemory(memberId, memoryId);

        var exactRows = exactMemoryRepository.findByMemoryInfoId(memoryId);
        var approxRows = approxMemoryRepository.findByMemoryInfoId(memoryId);

        //페르소나에 대한 기억은 대상이 바뀌지 않으므로 지우기 전에 기존 페르소나를 꺼내 둔다
        Persona originalPersona = null;

        //가지고온 exactRow랑 approxRow가 PERSONA에 대한 기억인지 USER에 대한 기억인지 확인
        for (ExactMemory row : exactRows) {
            if ("PERSONA".equals(row.getMemorySubject())) {
                originalPersona = row.getPersona();
            }
        }
        for (ApproxMemory row : approxRows) {
            if ("PERSONA".equals(row.getMemorySubject())) {
                originalPersona = row.getPersona();
            }
        }

        memoryInfo.update(request.title(), request.categories(), request.content(), Instant.now());

        //정확한 날짜와 대략적인 날짜가 서로 바뀔 수 있어 날짜 행은 지우고 다시 저장한다
        exactMemoryRepository.deleteAll(exactRows);
        approxMemoryRepository.deleteAll(approxRows);

        //수정한 내용을 누구에게 저장할지 정한 다음 저장
        Set<Long> personaIds = request.personaId(); //프론트에서 고른 대상을 담아둠

        //페르소나에 대한 기억이면
        if (originalPersona != null) {
            //request의 새로 받은 날짜를 페르소나에게 저장함
            saveDate(memoryInfo, originalPersona, "PERSONA", request);
            //응답할때는 프론트가 보낸 값이 실제 저장한 번호를 담음
            personaIds = Set.of(originalPersona.getId());

            //나에 대한 기억이고 + 모든 대상이면
        } else if (personaIds == null || personaIds.isEmpty()) {
            //페르소나 null로 -> 즉 '모든 페르소나' 로 저장함
            saveDate(memoryInfo, null, "USER", request);
        } else {

            //나에 대한 기억이고 + 대상을 골랐으면 -> 고른 번호를 하나씩 꺼내서
            for (Long personaId : personaIds) {
                //findOwnedPersona를 통해 내 페르소나인지 확인하고 저장하기
                saveDate(memoryInfo, findOwnedPersona(memberId, personaId), "USER", request);
            }
        }

        return MemoryUpdateResponse.from(memoryInfo, personaIds, request.toDateText());
    }

    //5. 기억 상세 조회 (나에 대한 기억, 페르소나에 대한 기억 공통)
    @Transactional(readOnly = true, isolation=Isolation.REPEATABLE_READ)
    @Override
    public MemoryDetailResponse getMemory(Long memberId, Long memoryId) {
        var memoryInfo = findOwnedMemory(memberId, memoryId);
        var exactRows = exactMemoryRepository.findByMemoryInfoId(memoryId);
        var approxRows = approxMemoryRepository.findByMemoryInfoId(memoryId);

        //연결된 페르소나 번호 모으기 (페르소나가 null인 행은 '모든' 페르소나라서 넣지 않음)
        Set<Long> personaIds = new HashSet<>();
        for (ExactMemory row : exactRows) {
            if (row.getPersona() != null) {
                personaIds.add(row.getPersona().getId());
            }
        }
        for (ApproxMemory row : approxRows) {
            if (row.getPersona() != null) {
                personaIds.add(row.getPersona().getId());
            }
        }

        //한 기억은 exact, approx 중 한 곳에만 행이 있다(exact이면 exact response로 응답하고, approx이면 approx response로 응답)
        if (!exactRows.isEmpty()) {
            ExactMemory row = exactRows.get(0); //기억에 대한 주체와 기억에 대한 날짜는 같으므로 0번째 행만 가져옴
            return MemoryDetailResponse.ofExact(memoryInfo, row.getMemorySubject(), personaIds, row.getMemoryDate());
        }

        ApproxMemory row = approxRows.get(0);
        return MemoryDetailResponse.ofApprox(memoryInfo, row.getMemorySubject(), personaIds, row.getMemoryDate());
    }

    //6. 나에 대한 기억 목록 조회
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public List<MemorySummaryResponse> getMyMemories(Long memberId) {
        List<MemorySummaryResponse> result = new ArrayList<>();
        for (MemoryInfo memoryInfo : memoryInfoRepository.findUserMemories(memberId)) {
            result.add(toSummary(memoryInfo));
        }
        return result;
    }

    //7. 페르소나에 대한 기억 목록 조회
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public List<MemorySummaryResponse> getPersonaMemories(Long memberId, Long personaId) {
        //내 페르소나가 아니면 에러(DRAFT 상태인 페르소나도 조회한다)
        findOwnedPersonaWithDraft(memberId, personaId);

        List<MemorySummaryResponse> result = new ArrayList<>();
        for (MemoryInfo memoryInfo : memoryInfoRepository.findPersonaMemories(personaId)) {
            result.add(toSummary(memoryInfo));
        }
        return result;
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

    //기억 하나를 목록용 응답으로 만드는 메서드
    private MemorySummaryResponse toSummary(MemoryInfo memoryInfo) {
        //memoryInfo는 member를 기준으로 조회한다
        List<ExactMemory> exactRows = memoryInfo.getExactMemories();
        List<ApproxMemory> approxRows = memoryInfo.getApproxMemories();

        //Exact memory 또는 Approx memory에 연결된 페르소나 모으기 (하나의 기억은 exact, approx 중 한 곳에만 행이 있다)
        List<Persona> linked = new ArrayList<>();
        for (ExactMemory row : exactRows) {
            linked.add(row.getPersona());
        }
        for (ApproxMemory row : approxRows) {
            linked.add(row.getPersona());
        }

        //한 행은 기억 하나 이고, 이 기억 하나에 null이 하나라도 포함되어 있으면 true로 처리한다
        boolean allPersonas = linked.contains(null);

        List<MemorySummaryResponse.PersonaSummary> personas = linked.stream()
                //페르소나가 null이 아니고 + 삭제 되지 않은 것만 필터링
                .filter(persona -> persona != null && persona.getDeletedAt() == null)
                //id가 작은 순서대로 정렬
                .sorted(Comparator.comparing(Persona::getId))
                //Persona 엔티티를 PersonaSummary 형태로 바꿔서 리스트화
                .map(persona -> new MemorySummaryResponse.PersonaSummary(
                        persona.getId(), persona.getPersonaInfo().getName()))
                .toList();

        boolean exactDate = !exactRows.isEmpty(); //정확한 날짜로 저장된 기억인지 확인하기
        String date = exactDate
                ? exactRows.get(0).getMemoryDate().toString() //정확한 날짜이면 LocalDate 타입을 꺼내서 toString
                : approxRows.get(0).getMemoryDate(); //아니면 그냥 꺼냄

        return MemorySummaryResponse.from(memoryInfo, allPersonas, personas, date, exactDate);
    }

    //본인의 삭제되지 않은 기억 하나를 찾는 메서드
    private MemoryInfo findOwnedMemory(Long memberId, Long memoryId) {
        //없는 기억, 다른 회원의 기억, 삭제된 기억은 모두 같은 404로 응답
        return memoryInfoRepository.findById(memoryId)
                .filter(memory -> memory.getMember().getId().equals(memberId))
                .filter(memory -> memory.getDeletedAt() == null)
                .orElseThrow(() -> new MemoryNotFoundException());
    }

    //활성된 멤버인지 확인하는 메서드
    private Member findActiveMember(Long memberId) {
        return memberRepository.findForUpdateByIdAndStatusAndDeletedAtIsNull(memberId, MemberStatus.ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    //DRAFT 상태인 페르소나를 가진 member가 맞는지 확인하는 메서드
    private Persona findOwnedPersonaWithDraft(Long memberId, Long personaId){
        return personaRepository.findByIdAndMemberIdAndDeletedAtIsNull(personaId,memberId)
                .orElseThrow(() -> new PersonaNotFoundException());
    }

    //기억을 저장할 페르소나: 정리 작업과 겹치지 않게 행을 잠그고, 만료된 DRAFT는 거부
    private Persona findWritablePersona(Long memberId, Long personaId) {
        return personaRepository.findOwnedForUpdate(personaId, memberId)
                //완성된 페르소나이거나 아직 만료되지 않은 DRAFT 상태이면 통과시키고,만료된 DRAFT이면 예외 던지기
                .filter(persona -> persona.getStatus() != PersonaStatus.DRAFT
                        //보관기간 7일이 지나지 않았는지 지금 시간 기준으로 확인
                        || persona.getUpdatedAt().isAfter(Instant.now().minus(draftRetention)))
                .orElseThrow(() -> new PersonaNotFoundException());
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
