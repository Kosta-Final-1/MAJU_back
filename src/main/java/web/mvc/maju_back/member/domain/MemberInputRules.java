package web.mvc.maju_back.member.domain;

import java.util.Locale;

/** 가입, 로그인, 회원정보 수정에서 공유하는 회원 입력 규칙입니다. */
public final class MemberInputRules {

    public static final String PASSWORD_PATTERN = "[A-Za-z0-9]{4,30}";
    public static final int MIN_NICKNAME_LENGTH = 2;
    public static final int MAX_NICKNAME_LENGTH = 15;

    private MemberInputRules() {
    }

    /** 이메일의 비교 기준을 통일하고, 누락된 값의 검증은 호출자에게 맡깁니다. */
    public static String normalizeEmail(String email) {
        return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }
}
