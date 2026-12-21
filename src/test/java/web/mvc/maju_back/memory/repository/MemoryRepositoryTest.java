package web.mvc.maju_back.memory.repository;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import web.mvc.maju_back.common.config.JpaAuditingConfig;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.memory.domain.MemoryInfo;

import java.util.Set;

//create-drop: 테스트 시작시 테이블을 만들고 끝나면 지움
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop") //JPA만 띄움 + 메모리 DB
@Import(JpaAuditingConfig.class) //생성일시 자동 입력
@Slf4j
public class MemoryRepositoryTest {

    @Autowired
    private MemoryInfoRepository memoryInfoRepository;
    @Autowired
    private MemberRepository memberRepository;

    @Test
    @DisplayName("기억 저장")
    void memoryInfoInsert() {
        Member member = memberRepository.save(new Member("test@example.com", "test-hash", "테스트"));

        MemoryInfo memoryInfo = memoryInfoRepository.save(
                MemoryInfo.create(member, "내 생일", Set.of("기념"), "생일 파티"));

        log.info("저장된 기억 번호 = {}", memoryInfo.getId());
    }
}
