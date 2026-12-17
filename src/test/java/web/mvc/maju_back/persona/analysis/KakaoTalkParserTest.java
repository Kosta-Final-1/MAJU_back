package web.mvc.maju_back.persona.analysis;

import org.junit.jupiter.api.Test;
import web.mvc.maju_back.persona.analysis.parser.KakaoMessage;
import web.mvc.maju_back.persona.analysis.parser.KakaoTalkParser;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class KakaoTalkParserTest {

    @Test
    void 연도로_시작하는_연속행은_본문에_남는다() {
        assertEquals(List.of(new KakaoMessage("민수", "사진\n2026년 계획\n마지막 줄")),
                KakaoTalkParser.parse("[민수] [오후 3:12] 사진\n2026년 계획\n마지막 줄"));
    }

    @Test
    void 날짜_구분선은_본문에_붙지_않는다() {
        assertEquals(List.of(new KakaoMessage("민수", "안녕"), new KakaoMessage("철수", "응")),
                KakaoTalkParser.parse("""
                        [민수] [오후 3:12] 안녕
                        --------------- 2026년 11월 2일 월요일 ---------------
                        [철수] [오전 8:40] 응
                        """));
    }

    @Test
    void 긴_하이픈_줄도_빠르게_처리한다() {
        String line = "--- " + "-".repeat(100_000) + "x";

        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> KakaoTalkParser.parse(line));
    }
}
