package web.mvc.maju_back.notification.service;

import java.util.Arrays;

/**
 * 알림을 보낼 수 있는 페르소나 이름은 알림 제목으로 쓴다.
 * 관계는 프론트에서 고른 칩을 쉼표로 이어 붙인 글자 예: "가족,회사 동료"
 */
public record AnniversaryPersona(Long id, String name, String relationship) {
    // 프론트가 관계 칩을 이어 붙일 때 쓰는 구분자와 같아야 한다.
    private static final String RELATIONSHIP_SEPARATOR = ",";

    /**
     * 이 공휴일을 보낼 대상인지 본다.
     * 칩 이름과 정확히 같은 조각이 있어야 한다. "가족같은 친구"가 가족으로 잡히지 않게 한다.
     */
    public boolean matches(HolidayAudience audience) {
        String chip = audience.relationshipChip();
        if (chip == null) {
            return true;
        }
        if (relationship == null || relationship.isBlank()) {
            return false;
        }
        return Arrays.stream(relationship.split(RELATIONSHIP_SEPARATOR))
                .map(String::trim)
                .anyMatch(chip::equals);
    }
}
