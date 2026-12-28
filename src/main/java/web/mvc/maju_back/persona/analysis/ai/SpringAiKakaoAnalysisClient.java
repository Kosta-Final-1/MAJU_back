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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

//spring ai로 llm을 호출해서 말투를 분석
@Component
@RequiredArgsConstructor
public class SpringAiKakaoAnalysisClient implements KakaoAnalysisClient {

    private static final int CHUNK_LENGTH = 30_000; //AI에 한 번에 보낼 글자 수
    private static final int MIN_EXPRESSION_COUNT = 3; //자주 쓰는 표현으로 인정할 최소 메시지 수
    private static final int MAX_EXPRESSIONS = 7;

    private final ChatClient chatClient;
    private final PersonaCategoryRepository personaCategoryRepository;

    @Value("classpath:prompts/kakao-analysis/system.md")
    private Resource systemPrompt;

    @Value("classpath:prompts/kakao-analysis/user.md")
    private Resource userPrompt;

    @Value("classpath:prompts/kakao-analysis/merge-system.md")
    private Resource mergeSystemPrompt;

    @Value("classpath:prompts/kakao-analysis/merge-user.md")
    private Resource mergeUserPrompt;

    @Override
    public KakaoAnalysisResult analyze(String speakerName, List<KakaoMessage> messages){
        List<KakaoAnalysisResult> partials = split(messages).stream()
                .map(chunk -> analyzeChunk(speakerName, chunk))
                .toList();

        if (partials.size() == 1) { //짧은 대화는 AI를 한 번만 부른다
            return partials.getFirst();
        }

        KakaoAnalysisResult merged = merge(speakerName, partials);
        if (merged == null) {
            return null; //worker가 FAILED 처리한다
        }
        return new KakaoAnalysisResult(
                merged.personalityKeywords(),
                merged.speechStyleKeywords(),
                merged.speechStyleSummary(),
                topExpressions(partials, messages));
    }

    //메시지를 글자 수 기준으로 나눈다. 순서는 오래된 것부터 그대로다
    private List<List<KakaoMessage>> split(List<KakaoMessage> messages) {
        List<List<KakaoMessage>> chunks = new ArrayList<>();
        List<KakaoMessage> current = new ArrayList<>();
        int length = 0;
        for (KakaoMessage message : messages) {
            int messageLength = message.content().length() + 1; //줄바꿈 1글자 포함
            if (!current.isEmpty() && length + messageLength > CHUNK_LENGTH) {
                chunks.add(current);
                current = new ArrayList<>();
                length = 0;
            }
            current.add(message);
            length += messageLength;
        }
        chunks.add(current);
        return chunks;
    }

    //조각 하나를 분석한다
    private KakaoAnalysisResult analyzeChunk(String speakerName, List<KakaoMessage> messages) {
        //메시지 하나를 한 줄로 만들기. 메시지 안의 줄바꿈은 "/"로 바꾼다
        String lines = messages.stream()
                .map(message -> message.content().replace("\n"," / "))
                .collect(Collectors.joining("\n")); //내용 사이에 줄바꿈 넣기
        /*
            예를 들어 메시지 하나 안에 있는 줄바꿈은 /로 바꿈(ex. 심심해 (줄바꿈) 놀자 -> 심심해/놀자)
            joining 옵션을 통해서 메시지와 메시지 사이에 줄바꿈을 넣음(ex. 야 뭐해 (줄바꿈) 심심해/놀자)
         */

        KakaoAnalysisResult result = chatClient.prompt()
                .system(systemPrompt) //ai에게 보낼 역할과 규칙 프롬프트 전송
                .user(user -> user.text(userPrompt) //분석을 요청할 본문을 넣음
                        .param("speaker_name", speakerName) //{speaker_name} 자리에 화자의 이름 넣기
                        .param("personality_options", categoryNames(PersonaCategoryStatus.PERSONALITY))
                        .param("speech_options", categoryNames(PersonaCategoryStatus.SPEECH))
                        .param("messages", lines)) //{messages} 자리에 한줄로 만든 문자열을 넣음
                .call() //응답을 기다리는 방식으로 호출하겠다고 지정하기
                .entity(KakaoAnalysisResult.class); //실제 요청을 보내고, 응답을 KakaoAnalysisResult 객체로 반환

        if (result == null) {
            throw new IllegalStateException("AI 분석 결과가 비어 있습니다.");
        }
        return result;
    }

    //조각별 결과를 하나로 합친다
    private KakaoAnalysisResult merge(String speakerName, List<KakaoAnalysisResult> partials) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < partials.size(); i++) {
            KakaoAnalysisResult partial = partials.get(i);
            text.append("### 조각 ").append(i + 1).append('\n')
                    .append("- 성격: ").append(join(partial.personalityKeywords())).append('\n')
                    .append("- 말투: ").append(join(partial.speechStyleKeywords())).append('\n')
                    .append("- 요약: ").append(Objects.toString(partial.speechStyleSummary(), "")).append("\n\n");
        }

        return chatClient.prompt()
                .system(mergeSystemPrompt)
                .user(user -> user.text(mergeUserPrompt)
                        .param("speaker_name", speakerName)
                        .param("partial_results", text.toString()))
                .call()
                .entity(KakaoAnalysisResult.class);
    }

    private String join(List<String> values) {
        return values == null ? "" : String.join(", ", values);
    }

    //AI는 전체 횟수를 알 수 없으므로, 후보만 AI가 뽑고 횟수는 Java로 센다
    private List<String> topExpressions(List<KakaoAnalysisResult> partials, List<KakaoMessage> messages) {
        Map<String, Long> counts = partials.stream()
                .map(KakaoAnalysisResult::frequentExpressions)
                .filter(Objects::nonNull)
                .flatMap(List::stream)
                .filter(expression -> expression != null && !expression.isBlank())
                .distinct()
                .collect(Collectors.toMap(Function.identity(), expression -> messages.stream()
                        .filter(message -> message.content().contains(expression))
                        .count()));

        return counts.entrySet().stream()
                .filter(entry -> entry.getValue() >= MIN_EXPRESSION_COUNT)
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(MAX_EXPRESSIONS)
                .map(Map.Entry::getKey)
                .toList();
    }

    //DB에 있는 기존 선택지의 이름을 "다정한, 담백한" 형태와 같이 문자열 하나로 만든다(ai에게 알려주는 용도)
    private String categoryNames(PersonaCategoryStatus status) {
        return personaCategoryRepository.findAllByStatus(status, Sort.by("id"))
                .stream()//해당 종류의 선택지를 id순으로 조회하기
                .map(PersonaCategory::getName)//객체에서 이름만 꺼낸다
                .collect(Collectors.joining(", ")); //,으로 이어붙인다
    }
}
