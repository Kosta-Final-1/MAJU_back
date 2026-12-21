package web.mvc.maju_back.persona.analysis.parser;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.List;

//파일 형식(txt, csv)에 맞는 파서를 골라서 메시지 목록을 만드는 도구
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class KakaoFileParser {

    //맥북에서 내보낸 csv 파일의 첫 줄(Date,User,Message이면 csv 파일이라고 판단한다)
    private static final String CSV_HEADER = "Date,User,Message";

    //확장자나 Content-Type은 바뀔 수 있어서, 파일의 첫 줄을 보고 형식을 구분한다
    public static List<KakaoMessage> parse(String text) {
        String firstLine = text.lines().findFirst().orElse("");

        if (firstLine.strip().equals(CSV_HEADER)) {
            return KakaoCsvParser.parse(text);
        }
        return KakaoTxtParser.parse(text);
    }
}
