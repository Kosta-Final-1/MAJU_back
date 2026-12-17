package web.mvc.maju_back.chat.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Array;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 대화 묶음(메시지 범위) 하나의 임베딩 벡터입니다. 테이블·컬럼 철자는 ERD를 그대로 따릅니다.
 * 원문은 저장하지 않으며, 검색 결과의 내용은 메시지 범위로 원문을 다시 조회해 만듭니다.
 */
@Entity
@Table(name = "chat_embbed")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatEmbbed {

    // bge-m3 출력 차원입니다. DB 컬럼 vector(1024)와 같아야 합니다.
    public static final int EMBEDDING_DIMENSIONS = 1024;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "chat_rooms_id", nullable = false)
    private ChatRoom chatRoom;

    // columnDefinition은 vector 타입을 모르는 H2 테스트 DB에서도 서버가 뜨도록 DB 타입을 직접 적은 것이다.
    @JdbcTypeCode(SqlTypes.VECTOR)
    @Array(length = EMBEDDING_DIMENSIONS)
    @Column(name = "embbed", nullable = false, columnDefinition = "vector(1024)")
    private float[] embedding;

    @Column(name = "start_messege_id", nullable = false)
    private Long startMessageId;

    @Column(name = "end_messege_id", nullable = false)
    private Long endMessageId;

    /** 방·벡터·메시지 범위로 묶음 벡터를 만듭니다. 벡터 차원과 범위가 맞지 않으면 거부합니다. */
    @Builder
    public ChatEmbbed(ChatRoom chatRoom, float[] embedding, Long startMessageId, Long endMessageId) {
        if (chatRoom == null) {
            throw new IllegalArgumentException("chatRoom은 필수입니다.");
        }
        if (embedding == null || embedding.length != EMBEDDING_DIMENSIONS) {
            throw new IllegalArgumentException("embedding은 " + EMBEDDING_DIMENSIONS + "차원이어야 합니다.");
        }
        if (startMessageId == null || endMessageId == null || startMessageId <= 0 || startMessageId > endMessageId) {
            throw new IllegalArgumentException("메시지 범위는 1 이상이고 시작이 끝보다 클 수 없습니다.");
        }
        this.chatRoom = chatRoom;
        this.embedding = embedding.clone();
        this.startMessageId = startMessageId;
        this.endMessageId = endMessageId;
    }

    /** 바깥에서 벡터 값을 바꾸지 못하도록 복사본을 돌려줍니다. */
    public float[] getEmbedding() {
        return embedding.clone();
    }
}
