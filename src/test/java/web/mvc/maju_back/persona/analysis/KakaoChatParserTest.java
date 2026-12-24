package web.mvc.maju_back.persona.analysis;

import org.junit.jupiter.api.Test;
import web.mvc.maju_back.persona.analysis.parser.KakaoFileParser;
import web.mvc.maju_back.persona.analysis.parser.KakaoMessage;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KakaoChatParserTest {

    private static final List<KakaoMessage> EXPECTED = List.of(new KakaoMessage("민수", "안녕"));

    @Test
    void 첫_줄이_csv_제목이면_csv로_읽는다() {
        String csv = "Date,User,Message\n2026-11-16 17:50:58,\"민수\",\"안녕\"\n";

        assertEquals(EXPECTED, KakaoFileParser.parse(csv));
    }

    @Test
    void 줄바꿈이_윈도우_방식이거나_제목_앞뒤에_공백이_있어도_csv로_읽는다() {
        String csv = " Date,User,Message \r\n2026-11-16 17:50:58,\"민수\",\"안녕\"\r\n";

        assertEquals(EXPECTED, KakaoFileParser.parse(csv));
    }

    @Test
    void BOM이_붙은_csv_파일도_읽는다() {
        byte[] bytes = ("\uFEFFDate,User,Message\n2026-11-16 17:50:58,\"민수\",\"안녕\"\n")
                .getBytes(StandardCharsets.UTF_8);

        List<KakaoMessage> messages = new ArrayList<>();
        KakaoFileParser.parse(new ByteArrayInputStream(bytes), messages::add);

        assertEquals(EXPECTED, messages);
    }

    @Test
    void csv_제목이_아니면_기존_txt로_읽는다() {
        assertEquals(EXPECTED, KakaoFileParser.parse("[민수] [오후 3:12] 안녕"));
    }

    @Test
    void 빈_글자는_빈_목록이다() {
        assertEquals(List.of(), KakaoFileParser.parse(""));
    }
}
