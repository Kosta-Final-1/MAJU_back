package web.mvc.maju_back;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.repository.MemberRepository;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:maju-auditing",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@Transactional
class MajuBackApplicationTests {

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void recordsMemberCreationAndModificationTimes() {
        Member member = new Member("audit@example.com", "test-hash", "감사테스트", "Asia/Seoul");
        memberRepository.saveAndFlush(member);

        assertNotNull(member.getCreatedAt());
        assertEquals(member.getCreatedAt(), member.getUpdatedAt());
        assertNull(member.getDeletedAt());

        entityManager.clear();
        Member persisted = memberRepository.findById(member.getId()).orElseThrow();
        var createdAt = persisted.getCreatedAt();
        var updatedAt = persisted.getUpdatedAt();

        ReflectionTestUtils.setField(persisted, "nickname", "수정테스트");
        memberRepository.flush();
        entityManager.clear();

        Member modified = memberRepository.findById(member.getId()).orElseThrow();
        assertEquals(createdAt, modified.getCreatedAt());
        assertTrue(modified.getUpdatedAt().isAfter(updatedAt));
        assertNull(modified.getDeletedAt());
    }
}
