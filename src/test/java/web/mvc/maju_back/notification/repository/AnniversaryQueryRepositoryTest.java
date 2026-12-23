package web.mvc.maju_back.notification.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import web.mvc.maju_back.common.config.JpaAuditingConfig;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.memory.domain.ExactMemory;
import web.mvc.maju_back.memory.domain.MemoryInfo;
import web.mvc.maju_back.memory.repository.ExactMemoryRepository;
import web.mvc.maju_back.memory.repository.MemoryInfoRepository;
import web.mvc.maju_back.notification.domain.PushDevice;
import web.mvc.maju_back.notification.service.AnniversaryTarget;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaInfo;
import web.mvc.maju_back.persona.repository.PersonaRepository;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import(JpaAuditingConfig.class)
class AnniversaryQueryRepositoryTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 15);
    private static final Set<String> EXCLUDED = Set.of("비밀", "후회", "흑역사");

    @Autowired
    private AnniversaryQueryRepository anniversaryQueryRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private PersonaRepository personaRepository;
    @Autowired
    private MemoryInfoRepository memoryInfoRepository;
    @Autowired
    private ExactMemoryRepository exactMemoryRepository;
    @Autowired
    private PushDeviceRepository pushDeviceRepository;

    private Member member;
    private Persona zennam;

    @BeforeEach
    void setUp() {
        member = memberRepository.save(new Member("anniversary@example.com", "test-hash", "테스트"));
        zennam = saveActivePersona(member, "젠남");
    }

    @Test
    @DisplayName("오늘과 월·일이 같은 기억만 찾고, 연도는 보지 않는다")
    void findsSameMonthAndDayOfAnyYear() {
        MemoryInfo firstMet = saveMemory(member, "처음 만난 날", Set.of("기념"));
        saveExact(zennam, firstMet, LocalDate.of(2020, 3, 15));
        saveExact(zennam, saveMemory(member, "다른 날", Set.of("기념")), LocalDate.of(2020, 3, 16));

        List<AnniversaryTarget> targets = findToday();

        assertThat(targets).extracting(AnniversaryTarget::title).containsExactly("처음 만난 날");
        assertThat(targets.getFirst().personaId()).isEqualTo(zennam.getId());
        assertThat(targets.getFirst().memberId()).isEqualTo(member.getId());
    }

    @Test
    @DisplayName("카테고리가 없거나 직접 입력한 카테고리만 있으면 보내고, 비밀·후회·흑역사가 하나라도 있으면 뺀다")
    void excludesOnlyBlockedCategories() {
        saveExact(zennam, saveMemory(member, "카테고리 없음", Set.of()), TODAY);
        saveExact(zennam, saveMemory(member, "직접 입력", Set.of("결혼기념일")), TODAY);
        saveExact(zennam, saveMemory(member, "이별", Set.of("이별")), TODAY);
        saveExact(zennam, saveMemory(member, "흑역사 섞임", Set.of("기념", "흑역사")), TODAY);
        saveExact(zennam, saveMemory(member, "비밀", Set.of("비밀")), TODAY);

        assertThat(findToday()).extracting(AnniversaryTarget::title)
                .containsExactlyInAnyOrder("카테고리 없음", "직접 입력", "이별");
    }

    @Test
    @DisplayName("삭제한 기억, 탈퇴한 회원, 쓰지 않는 페르소나의 기억은 빼고 나의 날은 남긴다")
    void excludesDeletedWithdrawnAndInactive() {
        saveExact(null, saveMemory(member, "나의 날", Set.of("축하")), TODAY);

        MemoryInfo deleted = saveMemory(member, "삭제한 기억", Set.of("기념"));
        saveExact(zennam, deleted, TODAY);
        deleted.markDeleted(Instant.now());

        Persona draft = personaRepository.save(Persona.create(member, personaInfo("작성 중")));
        saveExact(draft, saveMemory(member, "작성 중 페르소나", Set.of("기념")), TODAY);

        Persona removed = saveActivePersona(member, "지운 페르소나");
        saveExact(removed, saveMemory(member, "지운 페르소나 기억", Set.of("기념")), TODAY);
        removed.softDelete(Instant.now());

        Member withdrawn = memberRepository.save(new Member("gone@example.com", "test-hash", "탈퇴"));
        saveExact(null, saveMemory(withdrawn, "탈퇴 회원 기억", Set.of("기념")), TODAY);
        withdrawn.withdraw(Instant.now());

        List<AnniversaryTarget> targets = findToday();

        assertThat(targets).extracting(AnniversaryTarget::title).containsExactly("나의 날");
        assertThat(targets.getFirst().personaId()).isNull();
    }

    @Test
    @DisplayName("기억마다 붙은 카테고리를 한 번에 가져온다")
    void findsCategoriesOfMemories() {
        MemoryInfo memory = saveMemory(member, "축하할 날", Set.of("축하", "감사"));

        List<Object[]> rows = anniversaryQueryRepository.findCategories(List.of(memory.getId()));

        assertThat(rows).extracting(row -> row[1]).containsExactlyInAnyOrder("축하", "감사");
        assertThat(rows).allSatisfy(row -> assertThat(row[0]).isEqualTo(memory.getId()));
    }

    @Test
    @DisplayName("여러 회원의 ACTIVE 페르소나만 회원·id 순서로 이름과 함께 한 번에 가져온다")
    void findsActivePersonasInIdOrder() {
        Persona mom = saveActivePersona(member, "엄마");
        personaRepository.save(Persona.create(member, personaInfo("작성 중")));
        Persona removed = saveActivePersona(member, "지운 페르소나");
        removed.softDelete(Instant.now());
        Member other = memberRepository.save(new Member("other@example.com", "test-hash", "다른회원"));
        Persona otherPersona = saveActivePersona(other, "다른 회원 페르소나");
        Member notAsked = memberRepository.save(new Member("skip@example.com", "test-hash", "안물어봄"));
        saveActivePersona(notAsked, "조회 안 함");
        personaRepository.flush();

        List<Object[]> rows = anniversaryQueryRepository.findActivePersonas(List.of(member.getId(), other.getId()));

        assertThat(rows).extracting(row -> row[1]).containsExactly(zennam.getId(), mom.getId(), otherPersona.getId());
        assertThat(rows).extracting(row -> row[0]).containsExactly(member.getId(), member.getId(), other.getId());
        assertThat(rows).extracting(row -> row[2]).containsExactly("젠남", "엄마", "다른 회원 페르소나");
        assertThat(rows).extracting(row -> row[3]).containsOnly("가족");
        assertThat(rows).extracting(row -> row[4]).containsOnly("반말");
    }

    @Test
    @DisplayName("공휴일 대상은 기기가 있는 회원의 ACTIVE 페르소나만 관계·말투와 함께 회원·id 순서로 가져오고, 기기가 여러 대여도 한 번만 나온다")
    void findsPushablePersonas() {
        pushDeviceRepository.save(new PushDevice(member.getId(), "token-member-1"));
        pushDeviceRepository.save(new PushDevice(member.getId(), "token-member-2"));
        Persona coworker = saveActivePersona(member, "팀장님", "회사 동료", "짧고 담백하게\n존댓말로 말해요");
        personaRepository.save(Persona.create(member, personaInfo("작성 중")));
        Persona removed = saveActivePersona(member, "지운 페르소나");
        removed.softDelete(Instant.now());

        Member noDevice = memberRepository.save(new Member("nodevice@example.com", "test-hash", "기기없음"));
        saveActivePersona(noDevice, "기기 없는 회원 페르소나");

        Member withdrawn = memberRepository.save(new Member("gone@example.com", "test-hash", "탈퇴"));
        pushDeviceRepository.save(new PushDevice(withdrawn.getId(), "token-withdrawn"));
        saveActivePersona(withdrawn, "탈퇴 회원 페르소나");
        withdrawn.withdraw(Instant.now());
        memberRepository.flush();

        List<Object[]> rows = anniversaryQueryRepository.findPushablePersonas();

        assertThat(rows).extracting(row -> row[1]).containsExactly(zennam.getId(), coworker.getId());
        assertThat(rows).extracting(row -> row[0]).containsOnly(member.getId());
        assertThat(rows).extracting(row -> row[2]).containsExactly("젠남", "팀장님");
        assertThat(rows).extracting(row -> row[3]).containsExactly("가족", "회사 동료");
        assertThat(rows).extracting(row -> row[4]).containsExactly("반말", "짧고 담백하게\n존댓말로 말해요");
    }

    private List<AnniversaryTarget> findToday() {
        memberRepository.flush();
        return anniversaryQueryRepository.findTargets(
                TODAY.getMonthValue(), List.of(TODAY.getDayOfMonth()), EXCLUDED);
    }

    private Persona saveActivePersona(Member owner, String name) {
        return saveActivePersona(owner, name, "가족", "반말");
    }

    private Persona saveActivePersona(Member owner, String name, String relationship, String speechStyle) {
        Persona persona = Persona.create(owner, personaInfo(name, relationship, speechStyle));
        persona.activate();
        return personaRepository.save(persona);
    }

    private PersonaInfo personaInfo(String name) {
        return personaInfo(name, "가족", "반말");
    }

    private PersonaInfo personaInfo(String name, String relationship, String speechStyle) {
        return new PersonaInfo(name, "강아지", relationship, null, speechStyle, null);
    }

    private MemoryInfo saveMemory(Member owner, String title, Set<String> categories) {
        return memoryInfoRepository.save(MemoryInfo.create(owner, title, categories, null));
    }

    private void saveExact(Persona persona, MemoryInfo memoryInfo, LocalDate date) {
        exactMemoryRepository.save(ExactMemory.create(persona, memoryInfo, "USER", date));
    }
}
