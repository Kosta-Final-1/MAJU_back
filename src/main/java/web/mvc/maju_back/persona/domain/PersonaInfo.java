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

    /** 이어쓰기에서 기존 관계 선택을 복원할 수 있도록 카테고리를 연결합니다. 직접 입력한 관계는 연결 없이 저장합니다. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private PersonaCategory category;

    @Column(name = "personality_description", columnDefinition = "TEXT")
    private String personalityDescription;

    @Column(name = "speech_style", columnDefinition = "TEXT")
    private String speechStyle;

    @Column(name = "background_rules", columnDefinition = "TEXT")
    private String backgroundRules;

    protected PersonaInfo() {
    }

    /** 요청에서 검증한 작성 폼 값을 묶어 새 상세정보를 만들거나 기존 상세정보를 수정하는 데 사용합니다. */
    public PersonaInfo(
            String name,
            String userCallName,
            String relationshipDescription,
            PersonaCategory category,
            String personalityDescription,
            String speechStyle,
            String backgroundRules
    ) {
        this.name = name;
        this.userCallName = userCallName;
        this.relationshipDescription = relationshipDescription;
        this.category = category;
        this.personalityDescription = personalityDescription;
        this.speechStyle = speechStyle;
        this.backgroundRules = backgroundRules;
    }

    /** 작성 폼 전체를 기존 상세정보 행에 반영해 페르소나와 상세정보의 연결을 유지합니다. */
    void updateFrom(PersonaInfo details) {
        name = details.name;
        userCallName = details.userCallName;
        relationshipDescription = details.relationshipDescription;
        category = details.category;
        personalityDescription = details.personalityDescription;
        speechStyle = details.speechStyle;
        backgroundRules = details.backgroundRules;
    }
}
