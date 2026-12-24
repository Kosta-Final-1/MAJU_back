package web.mvc.maju_back.persona.analysis.parser;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

//txt 파일 텍스트를 메시지 목록으로 바꾸는 도구
public final class KakaoTxtParser {

    private KakaoTxtParser(){}

    // PC: "[짱구] [오후 3:12] 배고파"
    private static final Pattern PC_MESSAGE = Pattern.compile(
            "^\\[(.+?)] \\[(?:오전|오후) \\d{1,2}:\\d{2}] (.*)$");

    // 메시지가 아닌 줄: PC 날짜 구분선, 입장·퇴장 안내
    // 구분선은 전체 형식만 인식한다. ".*"를 쓰면 긴 '-' 줄에서 백트래킹으로 느려진다
    static final Pattern NOT_MESSAGE = Pattern.compile(
            "^-{3,} \\d{4}년 \\d{1,2}월 \\d{1,2}일 \\S요일 -{3,}$|^.+님(이 (들어왔|나갔)습니다|을 초대했습니다)\\.$");
    static final Pattern NON_TEXT = Pattern.compile("사진( \\d+장)?|동영상|이모티콘|삭제된 메시지입니다\\.?");

    //문자열을 받아서 메시지 목록을 돌려주는 메서드
    public static List<KakaoMessage> parse(String text) {
        List<KakaoMessage> messages = new ArrayList<>();
        try {
            parse(new BufferedReader(new StringReader(text)), messages::add);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return messages;
    }

    //한 줄씩 읽으면서, 완성된 메시지를 하나씩 messages에 넘기는 메서드
    static void parse(BufferedReader reader, Consumer<KakaoMessage> messages) throws IOException {
        //speaker: 메시지의 화자
        String speaker = null;
        //content: 메시지 내용 -> 여러줄을 이어붙어야 하므로 StringBuilder 사용
        StringBuilder content = new StringBuilder();

        String read;
        while ((read = reader.readLine()) != null) {
            //readLine이 나누지 않는 줄바꿈 문자(U+2028 등)까지 나눔("\\R"은 모든 종류의 줄바꿈 명령어를 말함)
            for (String line : read.split("\\R")) {

                //모바일 메시지 모양인지, PC 메시지 모양인지 검사하는 메서드 호출 -> PC만 검사
                Matcher pc = PC_MESSAGE.matcher(line);

                if (pc.matches()) {
                    add(messages, speaker, content);
                    speaker = pc.group(1).strip();
                    content = new StringBuilder(pc.group(2));
                } else if (NOT_MESSAGE.matcher(line).matches()) {
                    add(messages, speaker, content);
                    speaker = null;
                } else if (speaker != null) {
                    content.append('\n').append(line);
                }
            }
        }
        add(messages, speaker, content);
    }

    //쌓고 있던 메시지 하나를 결과 목록에 저장하는 메서드
    //messages : 완성된 메시지를 받는 곳
    //CharSequence : StringBuilder와 String을 모두 받을 수 있는 타입
    private static void add(Consumer<KakaoMessage> messages, String speaker, CharSequence content) {
        if (speaker == null) {
            return;
        }
        String body = content.toString().strip();
        if (!NON_TEXT.matcher(body).matches()) {
            messages.accept(new KakaoMessage(speaker, body));
        }
    }


}
