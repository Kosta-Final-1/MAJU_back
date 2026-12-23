package web.mvc.maju_back.notification.service;

/**
 * 공휴일 알림을 어떤 페르소나가 보낼지 정한다.
 * 관계 칩 이름은 프론트의 관계 선택지(persona_categories의 RELATIONSHIP 이름)와 같아야 한다.
 * 칩 이름이 바뀌면 여기만 고치면 된다.
 */
public enum HolidayAudience {

    // 관계와 상관없이 ACTIVE 페르소나 모두가 보낸다.
    ALL(null),
    // 관계에 "가족"이 있는 페르소나만 보낸다.
    FAMILY("가족"),
    // 관계에 "회사 동료"가 있는 페르소나만 보낸다.
    COWORKER("회사 동료");

    private final String relationshipChip;

    HolidayAudience(String relationshipChip) {
        this.relationshipChip = relationshipChip;
    }

    /** 비교할 관계 칩 이름이다. 모두에게 보내는 경우에는 null이다. */
    public String relationshipChip() {
        return relationshipChip;
    }
}
