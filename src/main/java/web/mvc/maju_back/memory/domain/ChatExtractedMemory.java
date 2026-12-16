package web.mvc.maju_back.memory.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import web.mvc.maju_back.persona.domain.Persona;

@Entity
@Table(name = "chat_memory")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatExtractedMemory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    //ManyToOne: 하나의 Persona는 여러개의 ExactMemory를 가질 수 있다.
    //Persona는 ExactMemory를 알 필요가 없으므로 양방향 매핑을 해주지 않는다.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "persona_id", nullable = false) //persona_id를 fk로 가진다.
    private Persona persona;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "memory_info_id" , nullable = false)
    private MemoryInfo memoryInfo;

    //근거 메시지 번호
    //@JoinColumn(name = "chat_message_id")

    //생성자
    private ChatExtractedMemory(Persona persona, MemoryInfo memoryInfo) {
        this.persona = persona;
        this.memoryInfo = memoryInfo;
    }

    public static ChatExtractedMemory create(Persona persona, MemoryInfo memoryInfo) {
        return new ChatExtractedMemory(persona, memoryInfo);
    }
}
