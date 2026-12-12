package web.mvc.maju_back.memory.domain;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.persona.domain.Persona;

import java.time.LocalDate;

@Entity
@RequiredArgsConstructor
@AllArgsConstructor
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
}
