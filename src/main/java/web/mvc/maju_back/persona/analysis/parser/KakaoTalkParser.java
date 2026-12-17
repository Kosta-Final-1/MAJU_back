package web.mvc.maju_back.persona.analysis.parser;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

//파일 텍스트를 메시지 목록으로 바꾸는 도구
public final class KakaoTalkParser {

    private KakaoTalkParser(){}

    // PC: "[짱구] [오후 3:12] 배고파"
    private static final Pattern PC_MESSAGE = Pattern.compile(
            "^\\[(.+?)] \\[(?:오전|오후) \\d{1,2}:\\d{2}] (.*)$");

    // 메시지가 아닌 줄: PC 날짜 구분선, 입장·퇴장 안내
    // 구분선은 전체 형식만 인식한다. ".*"를 쓰면 긴 '-' 줄에서 백트래킹으로 느려진다
    private static final Pattern NOT_MESSAGE = Pattern.compile(
            "^-{3,} \\d{4}년 \\d{1,2}월 \\d{1,2}일 \\S요일 -{3,}$|^.+님(이 (들어왔|나갔)습니다|을 초대했습니다)\\.$");
    private static final Pattern NON_TEXT = Pattern.compile("사진( \\d+장)?|동영상|이모티콘|삭제된 메시지입니다\\.?");

    //파일 내용 전체(문자열)를 받아서 메시지 목록을 돌려주는 메서드
    public static List<KakaoMessage> parse(String text) {
        //완성된 메시지를 모아 저장
        List<KakaoMessage> messages = new ArrayList<>();
        //speaker: 메시지의 화자
        String speaker = null;
        //content: 메시지 내용 -> 여러줄을 이어붙어야 하므로 StringBuilder 사용
        StringBuilder content = new StringBuilder();

        //전체 문자열을 줄 단위로 잘라서 한줄씩 line에 넣고 반복("\\R"은 모든 종류의 줄바꿈 명령어를 말함)
        for (String line : text.split("\\R")) {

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
        add(messages, speaker, content);
        return messages;
    }

    //쌓고 있던 메시지 하나를 결과 목록에 저장하는 메서드
    //message : 결과를 모으는 목록
    //CharSequence : StringBuilder와 String을 모두 받을 수 있는 타입
    private static void add(List<KakaoMessage> messages, String speaker, CharSequence content) {
        if (speaker == null) {
            return;
        }
        String body = content.toString().strip();
        if (!NON_TEXT.matcher(body).matches()) {
            messages.add(new KakaoMessage(speaker, body));
        }
    }


}
