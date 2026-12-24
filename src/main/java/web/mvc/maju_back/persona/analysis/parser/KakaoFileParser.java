package web.mvc.maju_back.persona.analysis.parser;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import web.mvc.maju_back.persona.analysis.exception.InvalidFileEncodingException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.charset.CharacterCodingException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

//파일 형식(txt, csv)에 맞는 파서를 골라서 메시지 목록을 만드는 도구
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class KakaoFileParser {

    //맥북에서 내보낸 csv 파일의 첫 줄(Date,User,Message이면 csv 파일이라고 판단한다)
    private static final String CSV_HEADER = "Date,User,Message";

    //첫 줄을 미리 보는 길이. 제목 줄보다 넉넉하면 된다
    private static final int HEAD_LENGTH = 1024;

    //확장자나 Content-Type은 바뀔 수 있어서, 파일의 첫 줄을 보고 형식을 구분한다.
    //메시지는 목록에 쌓지 않고 하나씩 consumer에 넘긴다
    public static void parse(BufferedReader reader, Consumer<KakaoMessage> consumer) throws IOException {
        reader.mark(HEAD_LENGTH);
        char[] head = new char[HEAD_LENGTH];
        int length = 0;
        int read;
        while (length < HEAD_LENGTH && (read = reader.read(head, length, HEAD_LENGTH - length)) != -1) {
            length += read;
        }
        reader.reset();
        String firstLine = new String(head, 0, length).lines().findFirst().orElse("");

        if (firstLine.strip().equals(CSV_HEADER)) {
            KakaoCsvParser.parse(reader, consumer);
        } else {
            KakaoTxtParser.parse(reader, consumer);
        }
    }

    //업로드 파일을 읽어 메시지를 하나씩 consumer에 넘긴다
    public static void parse(InputStream input, Consumer<KakaoMessage> consumer) {
        try (BufferedReader reader = KakaoTextDecoder.open(input)) {
            parse(reader, consumer);
        } catch (CharacterCodingException e) {
            throw new InvalidFileEncodingException();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static List<KakaoMessage> parse(String text) {
        List<KakaoMessage> messages = new ArrayList<>();
        try {
            parse(new BufferedReader(new StringReader(text)), messages::add);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return messages;
    }
}
