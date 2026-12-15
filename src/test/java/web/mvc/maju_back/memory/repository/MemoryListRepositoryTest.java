package web.mvc.maju_back.memory.repository;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import web.mvc.maju_back.common.config.JpaAuditingConfig;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.memory.domain.ApproxMemory;
import web.mvc.maju_back.memory.domain.ExactMemory;
import web.mvc.maju_back.memory.domain.MemoryInfo;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaInfo;
import web.mvc.maju_back.persona.repository.PersonaRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import(JpaAuditingConfig.class)
@Slf4j
public class MemoryListRepositoryTest {

    @Autowired
    private MemoryInfoRepository memoryInfoRepository;
    @Autowired
    private ExactMemoryRepository exactMemoryRepository;
    @Autowired
    private ApproxMemoryRepository approxMemoryRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private PersonaRepository personaRepository;

    private Member member;
    private Persona grandma;
    private Persona friend;

    @BeforeEach
    void setUp() {
        member = memberRepository.save(new Member("test@example.com", "test-hash", "테스트"));
        grandma = savePersona(member, "할머니");
        friend = savePersona(member, "친구");
    }

    @Test
    @DisplayName("나의 기억 목록: 삭제, 페르소나 기억, 다른 회원 기억은 빼고 최신순")
    void findUserMemories() {
        MemoryInfo forTwo = saveMemory(member, "둘에게");
        saveExact(grandma, forTwo, "USER");
        saveExact(friend, forTwo, "USER"); //행이 2개여도 기억은 한 번만 나와야 함

        MemoryInfo forAll = saveMemory(member, "모두에게");
        saveApprox(null, forAll, "USER");

        MemoryInfo personaMemory = saveMemory(member, "페르소나 기억");
        saveExact(grandma, personaMemory, "PERSONA");

        MemoryInfo deleted = saveMemory(member, "삭제한 기억");
        saveExact(null, deleted, "USER");
        deleted.markDeleted(Instant.now());

        Member other = memberRepository.save(new Member("other@example.com", "test-hash", "다른회원"));
        saveExact(null, saveMemory(other, "남의 기억"), "USER");

        List<MemoryInfo> result = memoryInfoRepository.findUserMemories(member.getId());

        assertEquals(List.of(forAll, forTwo), result);
    }

    @Test
    @DisplayName("페르소나의 기억 목록: 그 페르소나의 기억만 최신순")
    void findPersonaMemories() {
        MemoryInfo exact = saveMemory(member, "정확한 날짜");
        saveExact(grandma, exact, "PERSONA");

        MemoryInfo approx = saveMemory(member, "대략적인 날짜");
        saveApprox(grandma, approx, "PERSONA");

        //나의 기억을 할머니에게 연결한 것은 페르소나의 기억이 아님
        saveExact(grandma, saveMemory(member, "나의 기억"), "USER");
        saveExact(friend, saveMemory(member, "친구의 기억"), "PERSONA");

        MemoryInfo deleted = saveMemory(member, "삭제한 기억");
        saveApprox(grandma, deleted, "PERSONA");
        deleted.markDeleted(Instant.now());

        List<MemoryInfo> result = memoryInfoRepository.findPersonaMemories(grandma.getId());

        assertEquals(List.of(approx, exact), result);
    }

    //============= 테스트 데이터 =============//

    private Persona savePersona(Member owner, String name) {
        PersonaInfo info = new PersonaInfo(name, "강아지", "가족", null, null, null);
        return personaRepository.save(Persona.create(owner, info));
    }

    private MemoryInfo saveMemory(Member owner, String title) {
        return memoryInfoRepository.save(MemoryInfo.create(owner, title, Set.of("기념"), null));
    }

    private void saveExact(Persona persona, MemoryInfo memoryInfo, String subject) {
        exactMemoryRepository.save(ExactMemory.create(persona, memoryInfo, subject, LocalDate.of(2026, 3, 1)));
    }

    private void saveApprox(Persona persona, MemoryInfo memoryInfo, String subject) {
        approxMemoryRepository.save(ApproxMemory.create(persona, memoryInfo, subject, "오래전 봄 언젠가"));
    }
}
