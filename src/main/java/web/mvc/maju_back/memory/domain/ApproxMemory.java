package web.mvc.maju_back.memory.domain;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.persona.domain.Persona;

@Entity
@RequiredArgsConstructor
@AllArgsConstructor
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
}
