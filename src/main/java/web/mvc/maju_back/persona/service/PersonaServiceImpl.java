package web.mvc.maju_back.persona.service;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.memory.domain.MemoryInfo;
import web.mvc.maju_back.memory.repository.ApproxMemoryRepository;
import web.mvc.maju_back.memory.repository.ExactMemoryRepository;
import web.mvc.maju_back.memory.repository.MemoryInfoRepository;
import web.mvc.maju_back.persona.analysis.domain.KakaoAnalysisJob;
import web.mvc.maju_back.persona.analysis.domain.KakaoAnalysisStatus;
import web.mvc.maju_back.persona.analysis.exception.AnalysisJobNotFoundException;
import web.mvc.maju_back.persona.analysis.repository.KakaoAnalysisJobRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaCategory;
import web.mvc.maju_back.persona.domain.PersonaCategoryStatus;
import web.mvc.maju_back.persona.domain.PersonaInfo;
import web.mvc.maju_back.persona.domain.PersonaStatus;
import web.mvc.maju_back.persona.dto.PersonaCategoriesResponse;
import web.mvc.maju_back.persona.dto.PersonaCreateRequest;
import web.mvc.maju_back.persona.dto.PersonaCreateResponse;
import web.mvc.maju_back.persona.dto.PersonaDetailResponse;
import web.mvc.maju_back.persona.dto.PersonaDraftResponse;
import web.mvc.maju_back.persona.dto.PersonaDraftSummary;
import web.mvc.maju_back.persona.dto.PersonaSummaryResponse;
import web.mvc.maju_back.persona.dto.PersonaUpdateRequest;
import web.mvc.maju_back.persona.exception.AnalysisNotCompletedException;
import web.mvc.maju_back.persona.exception.InactiveMemberException;
import web.mvc.maju_back.persona.exception.PersonaDraftNotFoundException;
import web.mvc.maju_back.persona.exception.PersonaLimitExceededException;
import web.mvc.maju_back.persona.exception.PersonaNotFoundException;
import web.mvc.maju_back.persona.repository.PersonaCategoryRepository;
import web.mvc.maju_back.persona.repository.PersonaRepository;
import web.mvc.maju_back.subscription.service.PersonaLimitService;

@Service
@RequiredArgsConstructor
public class PersonaServiceImpl implements PersonaService {

    static final int DRAFT_CLEANUP_BATCH_SIZE = 100;

    private final MemberRepository memberRepository;
    private final PersonaRepository personaRepository;
    private final PersonaCategoryRepository personaCategoryRepository;
    private final MemoryInfoRepository memoryInfoRepository;
    private final ExactMemoryRepository exactMemoryRepository;
    private final ApproxMemoryRepository approxMemoryRepository;
    private final PersonaLimitService personaLimitService;
    private final KakaoAnalysisJobRepository kakaoAnalysisJobRepository;

    /** 조회와 정리에서 같은 보관 기간을 쓰도록 설정을 공유합니다. */
    @Value("${app.persona.draft.retention:7d}")
    private Duration draftRetention;

    /** 작성 화면에서 한 번만 호출하도록 전체 카테고리를 조회해 관계·성격·말투로 나눕니다. */
    @Override
    @Transactional(readOnly = true)
    public PersonaCategoriesResponse getPersonaCategories() {
        List<PersonaCategory> categories = personaCategoryRepository.findAll(Sort.by("id"));
        return new PersonaCategoriesResponse(
                filterByStatus(categories, PersonaCategoryStatus.RELATIONSHIP),
                filterByStatus(categories, PersonaCategoryStatus.PERSONALITY),
                filterByStatus(categories, PersonaCategoryStatus.SPEECH)
        );
    }

    /**
     * 만드는 중인 초안은 초안 목록 API(/drafts)가 맡아서 여기서는 뺀다.
     * DTO로 바꿀 때 상세정보를 읽어야 해서, DB 연결이 열려 있는 이 메서드 안에서 변환까지 끝낸다.
     */
    @Override
    @Transactional(readOnly = true)
    public List<PersonaSummaryResponse> getPersonas(Long memberId) {
        return personaRepository.findByMemberIdAndStatusNotAndDeletedAtIsNullOrderByUpdatedAtDescIdDesc(
                        memberId, PersonaStatus.DRAFT)
                .stream()
                .map(PersonaSummaryResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public long countPersonas(Long memberId) {
        return personaRepository.countByMemberIdAndStatusNotAndDeletedAtIsNull(memberId, PersonaStatus.DRAFT);
    }

    /**
     * 내 회원 ID로만 찾기 때문에, 남의 페르소나를 요청하면 없는 것과 똑같이 404가 된다.
     * 초안은 초안 상세 API(/drafts/{personaId})가 맡아서 DRAFT도 404로 답한다.
     */
    @Override
    @Transactional(readOnly = true)
    public PersonaDetailResponse getPersona(Long memberId, Long personaId) {
        Persona persona = personaRepository
                .findByIdAndMemberIdAndStatusNotAndDeletedAtIsNull(personaId, memberId, PersonaStatus.DRAFT)
                .orElseThrow(PersonaNotFoundException::new);
        return PersonaDetailResponse.from(persona);
    }

    /**
     * 남의 것이나 DRAFT를 고치려고 하면 없는 것과 똑같이 404로 답한다.
     * 응답을 만들기 전에 먼저 DB에 저장한다. 저장할 때 수정 시각이 한 번 더 기록돼서,
     * 먼저 응답을 만들면 응답의 수정 시각과 DB의 수정 시각이 조금 달라지기 때문이다.
     */
    @Override
    @Transactional
    public PersonaDetailResponse updatePersona(Long memberId, Long personaId, PersonaUpdateRequest request) {
        Persona persona = lockCompletedPersona(memberId, personaId);
        persona.updateInfo(
                request.name(), request.userCallName(), request.relationshipDescription(),
                request.personalityDescription(), request.speechStyle(), request.backgroundRules(),
                Instant.now());
        connectAnalysis(persona, memberId, request.analysisJobId());
        personaRepository.flush();
        return PersonaDetailResponse.from(persona);
    }

    /** 행은 남기고 지운 시각만 적는다. 이미 지운 것은 찾지 못해서 두 번 지우면 404가 된다. */
    @Override
    @Transactional
    public void deletePersona(Long memberId, Long personaId) {
        Persona persona = lockCompletedPersona(memberId, personaId);
        persona.softDelete(Instant.now());
    }

    /** 첫 저장에서 회원과 작성 폼을 연결한 DRAFT를 만들고 이어쓰기에 사용할 ID를 반환합니다. */
    @Override
    @Transactional
    public PersonaCreateResponse createPersona(Long memberId, PersonaCreateRequest request) {
        // 탈퇴·프로필 수정과 같은 회원 행 잠금을 잡아, 탈퇴가 먼저 커밋되면 생성이 저장되지 않게 한다
        Member member = lockActiveMember(memberId);
        personaLimitService.checkCanAdd(memberId); //다 작성한 뒤에야 막히지 않도록 생성 때도 검사
        Persona persona = Persona.create(member, toPersonaInfo(request));
        connectAnalysis(persona, memberId, request.analysisJobId());
        return PersonaCreateResponse.from(personaRepository.save(persona));
    }

    /** 실제로 다시 열 수 있는 초안만 목록에 표시하도록 회원, 상태, 만료 여부를 함께 조회합니다. */
    @Override
    @Transactional(readOnly = true)
    public List<PersonaDraftSummary> getDrafts(Long memberId) {
        return personaRepository.findByMemberIdAndStatusAndDeletedAtIsNullAndUpdatedAtAfterOrderByUpdatedAtDescIdDesc(
                        memberId, PersonaStatus.DRAFT, expirationCutoff())
                .stream().map(PersonaDraftSummary::from).toList();
    }

    /** 소유권과 만료 여부를 확인한 뒤 기존 폼에 채울 상세 응답을 구성합니다. */
    @Override
    @Transactional(readOnly = true)
    public PersonaDraftResponse getDraft(Long memberId, Long personaId) {
        Persona persona = personaRepository.findByIdAndMemberIdAndDeletedAtIsNull(personaId, memberId)
                .orElseThrow(PersonaDraftNotFoundException::new);
        requireCurrentDraft(persona);
        return PersonaDraftResponse.from(persona);
    }

    /** 잠금을 확보한 초안에 편집 내용을 저장합니다. flush로 감사 시각을 반영한 뒤 응답을 구성합니다. */
    @Override
    @Transactional
    public PersonaDraftResponse updateDraft(Long memberId, Long personaId, PersonaCreateRequest request) {
        Persona persona = lockDraft(memberId, personaId);
        persona.updateDraft(toPersonaInfo(request), Instant.now());
        connectAnalysis(persona, memberId, request.analysisJobId());
        personaRepository.flush();
        return PersonaDraftResponse.from(persona);
    }

    /** 회원 행을 잠가, 동시에 생성·활성화해도 한도를 넘지 않게 합니다. */
    @Override
    @Transactional
    public List<PersonaSummaryResponse> selectActivePersonas(Long memberId, List<Long> personaIds) {
        lockActiveMember(memberId);

        Set<Long> selected = new HashSet<>(personaIds);
        if (selected.size() > personaLimitService.getLimit(memberId)) {
            throw new PersonaLimitExceededException();
        }

        List<Persona> personas = personaRepository.findByMemberIdAndStatusNotAndDeletedAtIsNullOrderByUpdatedAtDescIdDesc(
                memberId, PersonaStatus.DRAFT);
        Set<Long> ownedIds = personas.stream().map(Persona::getId).collect(Collectors.toSet());
        if (!ownedIds.containsAll(selected)) { //남의 것, 삭제한 것, 초안은 404
            throw new PersonaNotFoundException();
        }

        List<Long> unselected = ownedIds.stream().filter(id -> !selected.contains(id)).toList();
        if (!selected.isEmpty()) {
            personaRepository.changeStatus(List.copyOf(selected), PersonaStatus.ACTIVE);
        }
        if (!unselected.isEmpty()) {
            personaRepository.changeStatus(unselected, PersonaStatus.INACTIVE);
        }
        //읽어 둔 엔티티는 바뀌기 전 상태라서 바꾼 상태를 넣어 응답함
        return personas.stream()
                .map(persona -> PersonaSummaryResponse.from(persona,
                        selected.contains(persona.getId()) ? PersonaStatus.ACTIVE : PersonaStatus.INACTIVE))
                .toList();
    }

    /** 저장된 초안을 같은 ID로 활성화하고 변경이 반영된 상태와 시각을 응답에 담습니다. */
    @Override
    @Transactional
    public PersonaDraftResponse activateDraft(Long memberId, Long personaId) {
        Persona persona = lockDraft(memberId, personaId); //회원 행을 잠그므로 동시에 눌러도 한도를 넘지 않는다
        personaLimitService.checkCanAdd(memberId);
        persona.activate();
        personaRepository.flush();
        return PersonaDraftResponse.from(persona);
    }

    /** 만료 후보를 잠근 다음 상태와 수정 시각을 다시 검사해 정리 조건을 충족하는 초안과 상세정보를 삭제합니다. */
    @Override
    @Transactional
    public int deleteExpiredDrafts() {
        Instant cutoff = expirationCutoff();
        List<Persona> expired = personaRepository
                .findByStatusAndDeletedAtIsNullAndUpdatedAtLessThanEqualOrderByUpdatedAtAscIdAsc(
                        PersonaStatus.DRAFT, cutoff, PageRequest.of(0, DRAFT_CLEANUP_BATCH_SIZE));
        List<Persona> draftsToDelete = expired.stream()
                .filter(persona -> persona.getStatus() == PersonaStatus.DRAFT
                        && persona.getDeletedAt() == null && !persona.getUpdatedAt().isAfter(cutoff))
                .toList();

        //페르소나를 삭제하기 전, 페르소나와 연결된 기억을 삭제합니다
        deletePersonaMemories(draftsToDelete);

        personaRepository.deleteAll(draftsToDelete);
        return expired.size();
    }

    /** 전체 카테고리에서 한 종류만 골라 응답에 담을 칩 목록으로 바꿉니다. */
    private List<PersonaCategoriesResponse.PersonaCategoryResponse> filterByStatus(
            List<PersonaCategory> categories, PersonaCategoryStatus status
    ) {
        return categories.stream()
                .filter(category -> category.getStatus() == status)
                .map(PersonaCategoriesResponse.PersonaCategoryResponse::from)
                .toList();
    }

    /** 쓰기 작업에서 회원 탈퇴와 같은 행 잠금을 사용해 비활성 회원의 초안 저장이나 활성화를 막습니다. */
    private Member lockActiveMember(Long memberId) {
        return memberRepository.findForUpdateByIdAndStatusAndDeletedAtIsNull(memberId, MemberStatus.ACTIVE)
                .orElseThrow(InactiveMemberException::new);
    }

    /** 회원 행과 초안 행 순서로 잠그고, 수정 또는 활성화할 수 있는 상태인지 잠금 안에서 확인합니다. */
    private Persona lockDraft(Long memberId, Long personaId) {
        lockActiveMember(memberId);
        Persona persona = personaRepository.findOwnedForUpdate(personaId, memberId)
                .orElseThrow(PersonaDraftNotFoundException::new);
        requireCurrentDraft(persona);
        return persona;
    }

    /** 상세 조회와 쓰기에서 같은 조건을 적용해 만료되거나 활성화된 페르소나를 초안으로 다루지 않도록 합니다. */
    private void requireCurrentDraft(Persona persona) {
        if (persona.getStatus() != PersonaStatus.DRAFT || !persona.getUpdatedAt().isAfter(expirationCutoff())) {
            throw new PersonaDraftNotFoundException();
        }
    }

    /**
     * 수정·삭제할 완성된 페르소나를 잠그고 가져온다. 초안 수정(lockDraft)과 같은 순서로 회원 → 페르소나를 잠근다.
     * 회원을 먼저 잠그면 탈퇴가 먼저 끝난 회원은 여기서 막힌다(401).
     * 페르소나를 잠그면 같은 페르소나에 요청이 겹쳐도 뒤 요청이 앞 요청이 끝날 때까지 기다렸다가 최신 값을 읽는다.
     * 그래서 지운 페르소나가 다시 살아나거나 먼저 고친 값이 덮어써지지 않는다.
     * 잠그는 조회는 초안도 가져와서, 초안이면 직접 "없음"(404)으로 답한다.
     */
    private Persona lockCompletedPersona(Long memberId, Long personaId) {
        lockActiveMember(memberId);
        Persona persona = personaRepository.findOwnedForUpdate(personaId, memberId)
                .orElseThrow(PersonaNotFoundException::new);
        if (persona.getStatus() == PersonaStatus.DRAFT) {
            throw new PersonaNotFoundException();
        }
        return persona;
    }

    /** 현재 시각에서 보관 기간을 빼 조회와 삭제에 공통으로 사용할 만료 경계를 계산합니다. */
    private Instant expirationCutoff() {
        return Instant.now().minus(draftRetention);
    }

    /** 생성과 수정에서 프론트가 전달한 관계·성격·말투 문자열을 그대로 저장합니다. */
    private PersonaInfo toPersonaInfo(PersonaCreateRequest request) {
        return new PersonaInfo(
                request.name(),
                request.userCallName(),
                request.relationshipDescription(),
                request.personalityDescription(),
                request.speechStyle(),
                request.backgroundRules()
        );
    }

    /** 분석 번호를 보냈을 때만 연결합니다. 남의 분석이면 없는 것과 똑같이 404로, 끝나지 않은 분석이면 409로 답합니다. */
    private void connectAnalysis(Persona persona, Long memberId, Long analysisJobId) {
        if (analysisJobId == null) {
            return;
        }
        KakaoAnalysisJob job = kakaoAnalysisJobRepository.findByIdAndMemberId(analysisJobId, memberId)
                .orElseThrow(AnalysisJobNotFoundException::new);
        if (job.getStatus() != KakaoAnalysisStatus.COMPLETED) {
            throw new AnalysisNotCompletedException();
        }
        persona.getPersonaInfo().connectAnalysis(job);
    }

    //기억의 날짜 행이 페르소나를 참조하므로, draft인 persona를 지우기 전에 그 페르소나에 대한 기억을 먼저 지웁니다
    private void deletePersonaMemories(List<Persona> personas) {
        if (personas.isEmpty()) {
            return;
        }

        List<MemoryInfo> memories = memoryInfoRepository.findAllPersonaMemories(
                personas.stream()
                        .map(p-> p.getId())
                        .toList()
        );

        for (MemoryInfo memory : memories) {
            exactMemoryRepository.deleteAll(memory.getExactMemories());
            approxMemoryRepository.deleteAll(memory.getApproxMemories());
        }

        memoryInfoRepository.deleteAll(memories);
    }
}
