package web.mvc.maju_back.persona.analysis.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.persona.analysis.dto.KakaoAnalysisResult;
import web.mvc.maju_back.persona.domain.Persona;

@Entity
@Table
@Getter
@NoArgsConstructor
public class KakaoAnalysisJob {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "persona_id", nullable = false)
    private Persona persona;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private KakaoAnalysisStatus status;

    @Column(name = "speaker_name", nullable = false)
    private String speakerName;

    @JdbcTypeCode(SqlTypes.JSON) //Java 객체와 DB 사이에서 데이터를 JSON 형식으로 변환하고 저장·조회하도록 지정하는 어노테이션
    //columnDefinition: DB에 컬럼을 생성할 때 사용할 SQL 자료형
    @Column(name = "result_json", columnDefinition = "jsonb")
    private KakaoAnalysisResult resultJson;

    @Column(name = "error_code")
    private String errorCode;

    private KakaoAnalysisJob(Member member, Persona persona, String speakerName) {
        this.member = member;
        this.persona = persona;
        this.speakerName = speakerName;
    }

    public static KakaoAnalysisJob create(Member member, Persona persona, String speakerName){
        return new KakaoAnalysisJob(
                member,
                persona,
                speakerName
        );
    }

    public void start(){
        status = KakaoAnalysisStatus.PROCESSING;
    }

    public void complete(KakaoAnalysisResult result) {
        status = KakaoAnalysisStatus.COMPLETED;
        resultJson = result;
    }

    public void fail(String errorCode){
        status = KakaoAnalysisStatus.FAILED;
        this.errorCode = errorCode;
    }

}
