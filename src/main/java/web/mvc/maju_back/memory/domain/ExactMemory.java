package web.mvc.maju_back.memory.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import web.mvc.maju_back.persona.domain.Persona;

import java.time.LocalDate;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExactMemory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    //ManyToOne: 하나의 Persona는 여러개의 ExactMemory를 가질 수 있다.
    //Persona는 ExactMemory를 알 필요가 없으므로 양방향 매핑을 해주지 않는다.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "persona_id") //persona_id를 fk로 가진다.  //null일 수 있다.
    private Persona persona;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "memory_info_id", nullable = false)
    private MemoryInfo memoryInfo;

    @Column(nullable = false)
    private String memorySubject;

    @Column(name = "exact_date", nullable = false)
    private LocalDate memoryDate;

    //생성자
    private ExactMemory(Persona persona, MemoryInfo memoryInfo, String memorySubject, LocalDate memoryDate) {
        this.persona = persona;
        this.memoryInfo = memoryInfo;
        this.memorySubject = memorySubject;
        this.memoryDate = memoryDate;
    }

    public static ExactMemory create(Persona persona, MemoryInfo memoryInfo, String memorySubject, LocalDate memoryDate) {
        return new ExactMemory(persona, memoryInfo, memorySubject, memoryDate);
    }
}
