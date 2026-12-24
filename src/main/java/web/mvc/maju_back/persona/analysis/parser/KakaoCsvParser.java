package web.mvc.maju_back.persona.analysis.parser;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import web.mvc.maju_back.persona.analysis.exception.NoMessagesException;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.charset.CharacterCodingException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

//맥북에서 내보낸 csv(Date,User,Message) 텍스트를 메시지 목록으로 바꾸는 도구
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class KakaoCsvParser {

    //첫 줄(Date,User,Message)을 제목으로 읽고(데이터에서는 빠짐), 제목 앞뒤 공백은 무시하는 설정
    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder()
            .setHeader() //첫줄을 이름표로 사용
            .setIgnoreSurroundingSpaces(true) //이름표 앞뒤 공백 무시
            .get(); //설정 완성

    public static List<KakaoMessage> parse(String text) {
        List<KakaoMessage> messages = new ArrayList<>();

        try {
            parse(new StringReader(text), messages::add);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return messages;
    }

    static void parse(Reader reader, Consumer<KakaoMessage> messages) throws IOException {
        //따옴표 안의 줄바꿈(여러 줄 메시지)은 CSV 라이브러리가 하나의 칸으로 읽어준다
        try (CSVParser parser = FORMAT.parse(reader)) {
            for (CSVRecord record : parser) {
                addIfChat(messages, record);
            }
        } catch (CharacterCodingException e) {
            throw e; //인코딩 오류는 부른 쪽에서 처리
        } catch (UncheckedIOException e) {
            if (e.getCause() instanceof CharacterCodingException encoding) {
                throw encoding;
            }
            throw new NoMessagesException();
        } catch (IOException | IllegalStateException e) {
            //따옴표가 닫히지 않는 등 csv 모양이 깨진 파일은 읽을 메시지가 없는 것으로 본다
            throw new NoMessagesException();
        }
    }

    //사람이 보낸 글자 메시지일 때만 목록에 담는다
    private static void addIfChat(Consumer<KakaoMessage> messages, CSVRecord record) {
        if (!record.isSet("Message")) { //칸이 모자라는 줄
            return;
        }

        String speaker = record.get("User").strip();
        String content = record.get("Message").replace("\r\n", "\n").strip();

        //화자가 없는 줄(예: "메시지가 삭제되었습니다.")이나 빈 메시지
        if (speaker.isEmpty() || content.isEmpty()) {
            return;
        }
        if (isNotChat(content)) {
            return;
        }
        messages.accept(new KakaoMessage(speaker, content));
    }

    //입장·퇴장 안내, 사진, 이모티콘 같은 것인지 확인
    private static boolean isNotChat(String content) {
        //입장 안내는 뒤에 안내문이 여러 줄 붙어 있어서 첫 줄만 검사한다
        String firstLine = content.split("\n")[0];

        return KakaoTxtParser.NOT_MESSAGE.matcher(firstLine).matches()
                || KakaoTxtParser.NON_TEXT.matcher(content).matches();
    }
}
