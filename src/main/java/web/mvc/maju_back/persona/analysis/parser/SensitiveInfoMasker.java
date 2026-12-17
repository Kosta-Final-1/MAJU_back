package web.mvc.maju_back.persona.analysis.parser;

import java.util.regex.Pattern;

//대화 내용을 ai에게 보내기 전에 개인정보를 가리는 용도
//ex. 내 번호는 010-0000-0000이야. => 내 번호는 [전화번호]야.
public class SensitiveInfoMasker {

    //객체 생성 막음
    private SensitiveInfoMasker() {}

    private static final Pattern RRN = Pattern.compile("\\d{6}-?[1-4]\\d{6}");
    private static final Pattern CARD = Pattern.compile("\\d{4}-\\d{4}-\\d{4}-\\d{4}");
    private static final Pattern PHONE = Pattern.compile("01[016789]-?\\d{3,4}-?\\d{4}");
    //앞의 lookbehind는 단어 중간에서 다시 찾기 시작하는 것을 막는다(긴 단어에서 처리 시간이 급증하는 것 방지)
    private static final Pattern EMAIL = Pattern.compile("(?<![\\w.+-])[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
    private static final Pattern ACCOUNT = Pattern.compile("\\d{2,6}-\\d{2,6}-\\d{2,8}(-\\d{1,4})?");

    //긴 패턴이 짧은 패턴에 먼저 잘리지 않도록 순서를 지킨다
    public static String mask(String text) {
        String result = RRN.matcher(text).replaceAll("[주민등록번호]");
        result = CARD.matcher(result).replaceAll("[카드번호]");
        result = PHONE.matcher(result).replaceAll("[전화번호]");
        result = EMAIL.matcher(result).replaceAll("[이메일]");
        return ACCOUNT.matcher(result).replaceAll("[계좌번호]");
    }
}
