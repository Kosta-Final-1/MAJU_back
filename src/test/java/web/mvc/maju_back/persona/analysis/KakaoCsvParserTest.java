package web.mvc.maju_back.persona.analysis;

import org.junit.jupiter.api.Test;
import web.mvc.maju_back.persona.analysis.exception.NoMessagesException;
import web.mvc.maju_back.persona.analysis.parser.KakaoCsvParser;
import web.mvc.maju_back.persona.analysis.parser.KakaoMessage;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

// 실제 대화가 아니라 직접 만든 가짜 대화로 검증한다
class KakaoCsvParserTest {

    private static final String HEADER = "Date,User,Message\n";

    @Test
    void 화자와_메시지를_읽는다() {
        String csv = HEADER + """
                2026-11-16 17:50:58,"민수","안녕하세요"
                2026-11-16 17:51:00,"철수","반가워"
                """;

        assertEquals(List.of(new KakaoMessage("민수", "안녕하세요"), new KakaoMessage("철수", "반가워")),
                KakaoCsvParser.parse(csv));
    }

    @Test
    void 따옴표_안의_줄바꿈은_한_메시지로_읽는다() {
        String csv = HEADER + """
                2026-11-16 17:54:35,"민수","첫 줄
                둘째 줄"
                2026-11-16 17:54:40,"철수","다음 메시지"
                """;

        assertEquals(List.of(new KakaoMessage("민수", "첫 줄\n둘째 줄"), new KakaoMessage("철수", "다음 메시지")),
                KakaoCsvParser.parse(csv));
    }

    @Test
    void 윈도우_줄바꿈은_줄바꿈_하나로_맞춘다() {
        String csv = HEADER + "2026-11-16 17:54:35,\"민수\",\"첫 줄\r\n둘째 줄\"\n";

        assertEquals(List.of(new KakaoMessage("민수", "첫 줄\n둘째 줄")), KakaoCsvParser.parse(csv));
    }

    @Test
    void 메시지_안의_쉼표와_따옴표를_그대로_읽는다() {
        String csv = HEADER + """
                2026-11-16 17:52:00,"민수","밥 먹자, 같이"
                2026-11-16 17:52:10,"철수","그가 ""안녕""이라고 했어"
                """;

        assertEquals(List.of(new KakaoMessage("민수", "밥 먹자, 같이"), new KakaoMessage("철수", "그가 \"안녕\"이라고 했어")),
                KakaoCsvParser.parse(csv));
    }

    @Test
    void 화자가_없는_삭제된_메시지는_건너뛴다() {
        String csv = HEADER + """
                2026-11-16 17:50:58,"민수","안녕"
                ,,"메시지가 삭제되었습니다."
                """;

        assertEquals(List.of(new KakaoMessage("민수", "안녕")), KakaoCsvParser.parse(csv));
    }

    @Test
    void 입장_퇴장_초대_안내는_안내문이_여러_줄이어도_건너뛴다() {
        String csv = HEADER + """
                2026-11-16 17:50:23,"철수","철수님이 들어왔습니다.
                타인, 기관 등의 사칭에 유의해 주세요."
                2026-11-16 17:50:30,"민수","민수님이 철수님을 초대했습니다."
                2026-11-16 17:50:40,"철수","철수님이 나갔습니다."
                2026-11-16 17:50:50,"민수","안녕"
                """;

        assertEquals(List.of(new KakaoMessage("민수", "안녕")), KakaoCsvParser.parse(csv));
    }

    @Test
    void 사진_동영상_이모티콘은_건너뛴다() {
        String csv = HEADER + """
                2026-11-16 17:50:01,"민수","사진"
                2026-11-16 17:50:02,"민수","사진 3장"
                2026-11-16 17:50:03,"민수","동영상"
                2026-11-16 17:50:04,"민수","이모티콘"
                2026-11-16 17:50:05,"민수","사진 잘 나왔다"
                """;

        assertEquals(List.of(new KakaoMessage("민수", "사진 잘 나왔다")), KakaoCsvParser.parse(csv));
    }

    @Test
    void 칸이_모자라거나_메시지가_빈_줄은_건너뛴다() {
        String csv = HEADER + """
                2026-11-16 17:50:01,"민수"
                2026-11-16 17:50:02,"민수",""
                2026-11-16 17:50:03,"민수","안녕"
                """;

        assertEquals(List.of(new KakaoMessage("민수", "안녕")), KakaoCsvParser.parse(csv));
    }

    @Test
    void 제목만_있으면_빈_목록이다() {
        assertEquals(List.of(), KakaoCsvParser.parse("Date,User,Message\n"));
    }

    @Test
    void 따옴표가_닫히지_않은_파일은_메시지가_없는_것으로_본다() {
        String csv = HEADER + "2026-11-16 17:50:58,\"민수\",\"닫히지 않은 따옴표\n";

        assertThrows(NoMessagesException.class, () -> KakaoCsvParser.parse(csv));
    }
}
