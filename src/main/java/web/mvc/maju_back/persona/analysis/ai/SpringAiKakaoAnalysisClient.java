package web.mvc.maju_back.persona.analysis.ai;

import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import web.mvc.maju_back.persona.analysis.dto.KakaoAnalysisResult;
import web.mvc.maju_back.persona.analysis.parser.KakaoMessage;
import web.mvc.maju_back.persona.domain.PersonaCategory;
import web.mvc.maju_back.persona.domain.PersonaCategoryStatus;
import web.mvc.maju_back.persona.repository.PersonaCategoryRepository;

import java.util.List;
import java.util.stream.Collectors;

//spring ai로 llm을 호출해서 말투를 분석
@Component
@RequiredArgsConstructor
public class SpringAiKakaoAnalysisClient implements KakaoAnalysisClient {

    private final ChatClient chatClient;
    private final PersonaCategoryRepository personaCategoryRepository;

    @Value("classpath:prompts/kakao-analysis/system.md")
    private Resource systemPrompt;

    @Value("classpath:prompts/kakao-analysis/user.md")
    private Resource userPrompt;

    @Override
    public KakaoAnalysisResult analyze(String speakerName, List<KakaoMessage> messages){
        //메시지 하나를 한 줄로 만들기. 메시지 안의 줄바꿈은 "/"로 바꾼다
        String lines = messages.stream()
                .map(message -> message.content().replace("\n"," / "))
                .collect(Collectors.joining("\n")); //내용 사이에 줄바꿈 넣기
        /*
            예를 들어 메시지 하나 안에 있는 줄바꿈은 /로 바꿈(ex. 심심해 (줄바꿈) 놀자 -> 심심해/놀자)
            joining 옵션을 통해서 메시지와 메시지 사이에 줄바꿈을 넣음(ex. 야 뭐해 (줄바꿈) 심심해/놀자)
         */

        return chatClient.prompt()
                .system(systemPrompt) //ai에게 보낼 역할과 규칙 프롬프트 전송
                .user(user -> user.text(userPrompt) //분석을 요청할 본문을 넣음
                        .param("speaker_name", speakerName) //{speaker_name} 자리에 화자의 이름 넣기
                        .param("personality_options", categoryNames(PersonaCategoryStatus.PERSONALITY))
                        .param("speech_options", categoryNames(PersonaCategoryStatus.SPEECH))
                        .param("messages", lines)) //{messages} 자리에 한줄로 만든 문자열을 넣음
                .call() //응답을 기다리는 방식으로 호출하겠다고 지정하기
                .entity(KakaoAnalysisResult.class); //실제 요청을 보내고, 응답을 KakaoAnalysisResult 객체로 반환
    }

    //DB에 있는 기존 선택지의 이름을 "다정한, 담백한" 형태와 같이 문자열 하나로 만든다(ai에게 알려주는 용도)
    private String categoryNames(PersonaCategoryStatus status) {
        return personaCategoryRepository.findAllByStatus(status, Sort.by("id"))
                .stream()//해당 종류의 선택지를 id순으로 조회하기
                .map(PersonaCategory::getName)//객체에서 이름만 꺼낸다
                .collect(Collectors.joining(", ")); //,으로 이어붙인다
    }
}
