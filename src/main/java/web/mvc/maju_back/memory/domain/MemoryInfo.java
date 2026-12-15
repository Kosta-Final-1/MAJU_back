package web.mvc.maju_back.memory.domain;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.hibernate.annotations.BatchSize;
import web.mvc.maju_back.common.domain.BaseTimeEntity;
import web.mvc.maju_back.member.domain.Member;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Entity
@NoArgsConstructor //인자가 없는 생성자를 만들지 못하도록 No.. 어노테이션 사용
@Getter
public class MemoryInfo extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @BatchSize(size = 100) //목록 조회 시 여러 기억의 카테고리를 한 번에 가져온다
    @ElementCollection(fetch = FetchType.LAZY)//값 타입(어떤 엔티티에 속해서 그 엔티티의 상태를 표현하는 데이터로, 식별자 값이 없다) 컬렉션임을 jpa에게 알려주는 역할을 함
    @CollectionTable(name = "memory_categories", joinColumns = @JoinColumn(name="memory_info_id")) //이러한 값 타입이 매핑되는 테이블을 알려주는 역할, joincolumn 값 기준으로 값 조회
    @Column(name = "name") //memory_categories 테이블의 name
    private Set<String> memoryCategories = new HashSet<>(); //카테고리 값은 중복이 되면 안되므로 자료구조는 Set이 적합함

    @ManyToOne(fetch = FetchType.LAZY) //하나의 멤버는 여러개의 MemoryInfo를 가질 수 있다.
    @JoinColumn(name = "member_id", nullable = false) //member가 없는 기억은 없다
    private Member member;

    @Column(name = "title", nullable = false) //기억 제목은 필수
    private String title; //기억글 제목

    @Column(name = "content", columnDefinition = "TEXT") //기억글은 없을 수도 있음
    private String content; //기억글 내용

    @Column(name = "deleted_at")
    private Instant deletedAt;

    //목록·상세 조회에서 기억의 날짜 행을 바로 꺼내기 위한 조회용 매핑
    //저장·수정·삭제는 지금처럼 각 repository로 하므로 cascade를 두지 않는다
    @BatchSize(size = 100) //여러 기억의 날짜 행을 기억마다가 아니라 한 번에 가져온다
    @OneToMany(mappedBy = "memoryInfo")
    private List<ExactMemory> exactMemories = new ArrayList<>();

    @BatchSize(size = 100)
    @OneToMany(mappedBy = "memoryInfo")
    private List<ApproxMemory> approxMemories = new ArrayList<>();

    //생성자
    private MemoryInfo(Member member, String title, Set<String> categories, String content) {
        this.member = member;
        this.title = title;
        this.content = content;
        if (categories != null) { //카테고리들은 set 자료구조에 전부추가 //npe 방지를 위해 null 체크
            this.memoryCategories.addAll(categories);
        }
    }

    public static MemoryInfo create(Member member, String title, Set<String> categories, String content) {
        return new MemoryInfo(member, title, categories, content);
    }

    public void update(String title, Set<String> categories, String content, Instant updatedAt) {
        this.title = title;
        this.content = content;
        this.memoryCategories.clear();
        if (categories != null) {
            this.memoryCategories.addAll(categories);
        }
        //카테고리나 날짜만 바뀌어도 수정 시각이 남도록 직접 기록한다
        markUpdated(updatedAt);
    }

    public void markDeleted(Instant deletedAt) {
        this.deletedAt = deletedAt;
    }
}

