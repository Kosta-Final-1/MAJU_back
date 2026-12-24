package web.mvc.maju_back.persona.domain;

import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.BatchSize;
import web.mvc.maju_back.persona.analysis.domain.KakaoAnalysisJob;

@Entity
@Table(
        name = "persona_info",
        schema = "public",
        check = {
                @CheckConstraint(
                        name = "ck_persona_info_name_length",
                        constraint = "char_length(name) BETWEEN 1 AND 30"),
                @CheckConstraint(
                        name = "ck_persona_info_user_call_name_length",
                        constraint = "char_length(user_call_name) BETWEEN 1 AND 30")
        }
)
@Getter
@BatchSize(size = 100) //기억 목록에서 여러 페르소나 이름을 한 번에 가져온다
public class PersonaInfo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30)
    private String name;

    @Column(name = "user_call_name", nullable = false, length = 30)
    private String userCallName;

    @Column(name = "relationship_description", nullable = false, columnDefinition = "TEXT")
    private String relationshipDescription;

    @Column(name = "personality_description", columnDefinition = "TEXT")
    private String personalityDescription;

    @Column(name = "speech_style", columnDefinition = "TEXT")
    private String speechStyle;

    @Column(name = "background_rules", columnDefinition = "TEXT")
    private String backgroundRules;

    /** 말투와 성격을 가져온 카톡 분석입니다. 카톡 없이 만들었으면 null입니다. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "kakao_analysis_job_id")
    private KakaoAnalysisJob kakaoAnalysisJob;

    protected PersonaInfo() {
    }

    /** 요청에서 검증한 작성 폼 값을 묶어 새 상세정보를 만들거나 기존 상세정보를 수정하는 데 사용합니다. */
    public PersonaInfo(
            String name,
            String userCallName,
            String relationshipDescription,
            String personalityDescription,
            String speechStyle,
            String backgroundRules
    ) {
        this.name = name;
        this.userCallName = userCallName;
        this.relationshipDescription = relationshipDescription;
        this.personalityDescription = personalityDescription;
        this.speechStyle = speechStyle;
        this.backgroundRules = backgroundRules;
    }

    /** 채팅에서 말투 요약과 자주 쓰는 표현을 읽을 수 있게 카톡 분석을 연결합니다. 다시 분석하면 새 분석으로 바뀝니다. */
    public void connectAnalysis(KakaoAnalysisJob kakaoAnalysisJob) {
        this.kakaoAnalysisJob = kakaoAnalysisJob;
    }

    /** 작성 폼 전체를 기존 상세정보 행에 반영해 페르소나와 상세정보의 연결을 유지합니다. */
    void updateFrom(PersonaInfo details) {
        name = details.name;
        userCallName = details.userCallName;
        relationshipDescription = details.relationshipDescription;
        personalityDescription = details.personalityDescription;
        speechStyle = details.speechStyle;
        backgroundRules = details.backgroundRules;
    }

    /** 설정 화면은 바꾼 항목만 보내서, 보내지 않은(null) 항목은 원래 값을 그대로 둔다. */
    void updatePartially(
            String name,
            String userCallName,
            String relationshipDescription,
            String personalityDescription,
            String speechStyle,
            String backgroundRules
    ) {
        if (name != null) {
            this.name = name;
        }
        if (userCallName != null) {
            this.userCallName = userCallName;
        }
        if (relationshipDescription != null) {
            this.relationshipDescription = relationshipDescription;
        }
        if (personalityDescription != null) {
            this.personalityDescription = personalityDescription;
        }
        if (speechStyle != null) {
            this.speechStyle = speechStyle;
        }
        if (backgroundRules != null) {
            this.backgroundRules = backgroundRules;
        }
    }
}
