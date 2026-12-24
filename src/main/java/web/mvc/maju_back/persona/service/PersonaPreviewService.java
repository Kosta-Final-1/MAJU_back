package web.mvc.maju_back.persona.service;

import java.util.ArrayList;
import java.util.List;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import web.mvc.maju_back.persona.ai.PersonaPreviewClient;
import web.mvc.maju_back.persona.analysis.domain.KakaoAnalysisJob;
import web.mvc.maju_back.persona.analysis.domain.KakaoAnalysisStatus;
import web.mvc.maju_back.persona.analysis.dto.KakaoAnalysisResult;
import web.mvc.maju_back.persona.analysis.exception.AnalysisJobNotFoundException;
import web.mvc.maju_back.persona.analysis.repository.KakaoAnalysisJobRepository;
import web.mvc.maju_back.persona.dto.PersonaCreateRequest;
import web.mvc.maju_back.persona.dto.PersonaDraftResponse;
import web.mvc.maju_back.persona.dto.PersonaPreviewResponse;
import web.mvc.maju_back.persona.dto.PersonaPreviewResult;
import web.mvc.maju_back.persona.exception.AnalysisNotCompletedException;
import web.mvc.maju_back.persona.exception.PersonaSettingsTooLongException;
import web.mvc.maju_back.persona.exception.PreviewGenerationFailedException;

/**
 * 초안을 저장하기 전에 말투를 확인하는 예시 채팅을 만든다. 만든 채팅은 저장하지 않는다.
 * 피드백이 있으면 AI가 다시 정한 성격·말투·호칭·배경을 초안에 저장한다.
 * AI 응답을 기다리는 동안 DB 연결을 잡고 있지 않도록 @Transactional을 붙이지 않는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PersonaPreviewService {

    private static final int MAX_MESSAGES = 2; //화면에는 예시 채팅을 최대 2개만 보여준다
    private static final int MAX_CALL_NAME_LENGTH = 30; //호칭 칸에 저장할 수 있는 최대 글자 수

    private final PersonaService personaService;
    private final KakaoAnalysisJobRepository kakaoAnalysisJobRepository;
    private final PersonaPreviewClient previewClient;

    public PersonaPreviewResponse preview(Long memberId, Long personaId, Long analysisJobId, String feedback) {
        //1. 내 초안인지 확인하면서 초안 내용을 가져온다 (남의 초안, 이미 저장한 페르소나면 404)
        PersonaDraftResponse draft = personaService.getDraft(memberId, personaId);

        //2. 카톡 분석 결과를 가져온다 (분석을 안 했으면 null)
        KakaoAnalysisResult analysis = null;
        if (analysisJobId != null) {
            analysis = findAnalysisResult(memberId, analysisJobId);
        }

        //3. AI로 예시 채팅을 만든다
        PersonaPreviewResult result = generate(draft, analysis, feedback);
        List<String> messages = cleanMessages(result, personaId);

        //4. 피드백이 있을 때만 AI가 준 설정을 초안에 저장한다
        if (feedback != null && !feedback.isBlank()) {
            draft = saveSettings(memberId, draft, result, feedback);
        }

        //5. 화면의 '성격, 말투'는 초안에 저장된 값을 콤마로 나눠서 보여준다
        return new PersonaPreviewResponse(
                messages,
                splitByComma(draft.personalityDescription()),
                splitByComma(firstLine(draft.speechStyle())));
    }

    //내 분석 작업이면서 완료된 것만 쓸 수 있다
    private KakaoAnalysisResult findAnalysisResult(Long memberId, Long analysisJobId) {
        KakaoAnalysisJob job = kakaoAnalysisJobRepository.findByIdAndMemberId(analysisJobId, memberId)
                .orElseThrow(AnalysisJobNotFoundException::new);

        if (job.getStatus() != KakaoAnalysisStatus.COMPLETED) {
            throw new AnalysisNotCompletedException();
        }
        return job.getResultJson();
    }

    //이름과 관계는 바꾸지 않고 초안 값 그대로 저장한다
    private PersonaDraftResponse saveSettings(
            Long memberId, PersonaDraftResponse draft, PersonaPreviewResult result, String feedback) {

        //존댓말 <-> 반말 처럼 반대되는 단어가 들어가는 걸 방지하기 위해 덮어쓴디
        PersonaCreateRequest request = new PersonaCreateRequest(
                draft.name(),
                //호칭은 검사후 저장
                callNameOrOriginal(result.userCallName(), feedback, draft.userCallName()),
                draft.relationshipDescription(),
                //성격
                joinOrKeep(result.personalityKeywords(), draft.personalityDescription()),
                //말투
                replaceKeywordsKeepingMemo(result.speechStyleKeywords(), draft.speechStyle()),
                //배경추가
                addLine(draft.backgroundRules(), result.backgroundToAdd()));
        checkLength(request);
        return personaService.updateDraft(memberId, draft.personaId(), request);
    }

    //updateDraft는 길이를 다시 검사하지 않는다. 합친 결과가 한도를 넘으면 메모를 자르지 않고 초안을 그대로 둔다
    private void checkLength(PersonaCreateRequest request) {
        if (tooLong(request.personalityDescription())
                || tooLong(request.speechStyle())
                || tooLong(request.backgroundRules())) {
            throw new PersonaSettingsTooLongException();
        }
    }

    //요청 검증(@CodePointLength)과 같은 기준으로 글자 수를 센다
    private boolean tooLong(String text) {
        return text != null
                && text.codePointCount(0, text.length()) > PersonaCreateRequest.DESCRIPTION_MAX_LENGTH;
    }

    //["다정한", "부드러운"] -> "다정한,부드러운". AI가 키워드를 안 줬으면 원래 값을 그대로 둔다
    private String joinOrKeep(List<String> keywords, String original) {
        if (keywords == null) {
            return original;
        }
        String joined = String.join(",", keywords);
        if (joined.isBlank()) {
            return original;
        }
        return joined;
    }

    //말투 칸은 첫 줄이 키워드, 다음 줄부터 사용자가 직접 쓴 메모다. 키워드만 바꾸고 메모는 그대로 둔다
    private String replaceKeywordsKeepingMemo(List<String> keywords, String original) {
        String joined = joinOrKeep(keywords, firstLine(original));
        int memoStart = original == null ? -1 : original.indexOf('\n');
        return memoStart < 0 ? joined : joined + original.substring(memoStart);
    }

    private String firstLine(String text) {
        return text == null ? null : text.split("\n", 2)[0];
    }

    //AI가 없는 호칭을 지어내지 않도록, 피드백에 직접 적힌 호칭일 때만 바꾼다
    private String callNameOrOriginal(String callName, String feedback, String original) {
        if (callName == null || callName.isBlank()) {
            return original;
        }
        String name = callName.strip(); //앞뒤 공백 제거
        if (name.length() > MAX_CALL_NAME_LENGTH || !feedback.contains(name)) {
            return original;
        }
        return name;
    }

    //기존 배경은 지우지 않고 다음 줄에 덧붙인다
    private String addLine(String original, String line) {
        if (line == null || line.isBlank()) {
            return original;
        }
        if (original == null || original.isBlank()) {
            return line.strip();
        }
        //이미 있는 문장이면 덧붙이지 않는다 (끝의 마침표는 무시)
        if (original.contains(line.strip().replaceAll("[.]+$", ""))) {
            return original;
        }
        return original + "\n" + line.strip();
    }

    private PersonaPreviewResult generate(PersonaDraftResponse draft, KakaoAnalysisResult analysis, String feedback) {
        try {
            return previewClient.generate(draft, analysis, feedback);
        } catch (RuntimeException e) {
            log.error("예시 채팅 생성 실패 personaId={}", draft.personaId(), e);
            throw new PreviewGenerationFailedException();
        }
    }

    //빈 메시지는 빼고, 최대 2개까지만 담는다
    private List<String> cleanMessages(PersonaPreviewResult result, Long personaId) {
        List<String> messages = new ArrayList<>();
        if (result != null && result.messages() != null) {
            for (String message : result.messages()) {
                if (message != null && !message.isBlank() && messages.size() < MAX_MESSAGES) {
                    messages.add(message.strip());
                }
            }
        }

        //쓸 수 있는 메시지가 하나도 없으면 실패로 본다
        if (messages.isEmpty()) {
            log.error("예시 채팅이 비어 있음 personaId={}", personaId);
            throw new PreviewGenerationFailedException();
        }
        log.info("예시 채팅 생성 완료 personaId={} count={}", personaId, messages.size());
        return messages;
    }

    //"다정한, 장난스러운" -> ["다정한", "장난스러운"]. 공백뿐인 항목은 뺀다
    private List<String> splitByComma(String text) {
        List<String> keywords = new ArrayList<>();
        if (text == null) {
            return keywords;
        }
        for (String keyword : text.split(",")) {
            if (!keyword.isBlank()) {
                keywords.add(keyword.strip());
            }
        }
        return keywords;
    }
}
