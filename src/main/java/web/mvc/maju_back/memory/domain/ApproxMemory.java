package web.mvc.maju_back.memory.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import web.mvc.maju_back.persona.domain.Persona;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ApproxMemory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY) //null일 수 있다.
    @JoinColumn(name = "persona_id") //persona_id를 fk로 가진다.
    private Persona persona;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "memory_info_id", nullable = false)
    private MemoryInfo memoryInfo;

    @Column(name = "memory_subject", nullable = false)
    private String memorySubject;

    @Column(name = "approx_date", nullable = false) //"오래전 봄 언젠가" 같은 대략적인 시점
    private String memoryDate;

    //생성자
    private ApproxMemory(Persona persona, MemoryInfo memoryInfo, String memorySubject, String memoryDate) {
        this.persona = persona;
        this.memoryInfo = memoryInfo;
        this.memorySubject = memorySubject;
        this.memoryDate = memoryDate;
    }

    public static ApproxMemory create(Persona persona, MemoryInfo memoryInfo, String memorySubject, String memoryDate) {
        return new ApproxMemory(persona, memoryInfo, memorySubject, memoryDate);
    }
}
