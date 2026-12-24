package web.mvc.maju_back.persona.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.persona.analysis.domain.KakaoAnalysisJob;
import web.mvc.maju_back.persona.analysis.dto.KakaoAnalysisResult;
import web.mvc.maju_back.persona.analysis.exception.AnalysisJobNotFoundException;
import web.mvc.maju_back.persona.analysis.repository.KakaoAnalysisJobRepository;
import web.mvc.maju_back.persona.domain.PersonaStatus;
import web.mvc.maju_back.persona.dto.PersonaCreateRequest;
import web.mvc.maju_back.persona.dto.PersonaDraftResponse;
import web.mvc.maju_back.persona.dto.PersonaPreviewResponse;
import web.mvc.maju_back.persona.dto.PersonaPreviewResult;
import web.mvc.maju_back.persona.exception.AnalysisNotCompletedException;
import web.mvc.maju_back.persona.exception.PersonaSettingsTooLongException;
import web.mvc.maju_back.persona.exception.PreviewGenerationFailedException;
import web.mvc.maju_back.persona.ai.PersonaPreviewClient;

class PersonaPreviewServiceTest {

    private static final KakaoAnalysisResult ANALYSIS = new KakaoAnalysisResult(
            List.of("다정한"), List.of("반말"), "반말을 쓴다.", List.of("ㅎㅎ"));

    private final PersonaService personaService = mock(PersonaService.class);
    private final KakaoAnalysisJobRepository jobRepository = mock(KakaoAnalysisJobRepository.class);
    private final PersonaPreviewClient client = mock(PersonaPreviewClient.class);
    private final PersonaPreviewService service = new PersonaPreviewService(personaService, jobRepository, client);

    @Test
    void generatesWithoutAnalysis() {
        PersonaDraftResponse draft = givenDraft("다정한, 장난스러운 ,", "반말");
        when(client.generate(draft, null, null)).thenReturn(result("지우야 밥은 먹었어?"));

        PersonaPreviewResponse response = service.preview(1L, 2L, null, null);

        assertEquals(List.of("지우야 밥은 먹었어?"), response.messages());
        assertEquals(List.of("다정한", "장난스러운"), response.personalityKeywords());
        assertEquals(List.of("반말"), response.speechStyleKeywords());
        verify(personaService, never()).updateDraft(any(), any(), any()); //피드백이 없으면 저장하지 않는다
    }

    @Test
    void returnsEmptyKeywordsWhenNotSet() {
        PersonaDraftResponse draft = givenDraft(null, " ");
        when(client.generate(draft, null, null)).thenReturn(result("안녕"));

        PersonaPreviewResponse response = service.preview(1L, 2L, null, null);

        assertEquals(List.of(), response.personalityKeywords());
        assertEquals(List.of(), response.speechStyleKeywords());
    }

    @Test
    void passesCompletedAnalysisToClient() {
        PersonaDraftResponse draft = givenDraft("다정한", "반말");
        KakaoAnalysisJob job = job();
        job.complete(ANALYSIS);
        when(jobRepository.findByIdAndMemberId(3L, 1L)).thenReturn(Optional.of(job));
        when(client.generate(draft, ANALYSIS, null)).thenReturn(result("안녕 ㅎㅎ"));

        assertEquals(List.of("안녕 ㅎㅎ"), service.preview(1L, 2L, 3L, null).messages());
    }

    @Test
    void rejectsUnfinishedAnalysis() {
        givenDraft("다정한", "반말");
        when(jobRepository.findByIdAndMemberId(3L, 1L)).thenReturn(Optional.of(job()));

        assertThrows(AnalysisNotCompletedException.class, () -> service.preview(1L, 2L, 3L, null));
        verify(client, never()).generate(any(), any(), any());
    }

    @Test
    void rejectsUnknownAnalysisJob() {
        givenDraft("다정한", "반말");
        when(jobRepository.findByIdAndMemberId(3L, 1L)).thenReturn(Optional.empty());

        assertThrows(AnalysisJobNotFoundException.class, () -> service.preview(1L, 2L, 3L, null));
    }

    @Test
    void cleansAndLimitsMessages() {
        givenDraft("다정한", "반말");
        when(client.generate(any(), any(), any()))
                .thenReturn(result(null, "  ", " 하나 ", "둘", "셋"));

        assertEquals(List.of("하나", "둘"), service.preview(1L, 2L, null, null).messages());
    }

    @Test
    void failsWhenNoUsableMessage() {
        givenDraft("다정한", "반말");
        when(client.generate(any(), any(), any())).thenReturn(result(" ", null));

        assertThrows(PreviewGenerationFailedException.class, () -> service.preview(1L, 2L, null, null));
    }

    @Test
    void failsWhenResultIsNull() {
        givenDraft("다정한", "반말");

        assertThrows(PreviewGenerationFailedException.class, () -> service.preview(1L, 2L, null, null));
    }

    @Test
    void failsWhenAiThrows() {
        givenDraft("다정한", "반말");
        when(client.generate(any(), any(), any())).thenThrow(new IllegalStateException("AI 오류"));

        assertThrows(PreviewGenerationFailedException.class, () -> service.preview(1L, 2L, null, null));
    }

    @Test
    void savesKeywordsFromAiWhenFeedbackGiven() {
        PersonaDraftResponse draft = givenDraft("다정한", "반말");
        when(client.generate(draft, null, "부드럽게 말해줘")).thenReturn(result("안녕"));
        //AI가 말투 키워드를 비워 보냈으므로 말투는 원래 값 "반말"을 지킨다
        PersonaCreateRequest expected = new PersonaCreateRequest("코코", "지우", "친구", "부드러운", "반말", null);
        when(personaService.updateDraft(1L, 2L, expected)).thenReturn(new PersonaDraftResponse(2L,
                PersonaStatus.DRAFT, "코코", "지우", "친구", "부드러운", "반말", null, Instant.now(), null));

        PersonaPreviewResponse response = service.preview(1L, 2L, null, "부드럽게 말해줘");

        assertEquals(List.of("부드러운"), response.personalityKeywords());
        assertEquals(List.of("반말"), response.speechStyleKeywords());
    }

    /** 의견으로 말투 키워드가 바뀌어도 사용자가 직접 쓴 메모(둘째 줄부터)는 남아야 한다. */
    @Test
    void keepsSpeechMemoWhenKeywordsChange() {
        givenDraft("다정한", "반말\n밥은 먹었어?를 자주 말해요");
        when(client.generate(any(), any(), any())).thenReturn(new PersonaPreviewResult(
                List.of(), List.of("존댓말", "다정하게"), "", "", List.of("안녕하세요")));
        String expectedStyle = "존댓말,다정하게\n밥은 먹었어?를 자주 말해요";
        PersonaCreateRequest expected =
                new PersonaCreateRequest("코코", "지우", "친구", "다정한", expectedStyle, null);
        when(personaService.updateDraft(1L, 2L, expected)).thenReturn(new PersonaDraftResponse(2L,
                PersonaStatus.DRAFT, "코코", "지우", "친구", "다정한", expectedStyle, null, Instant.now(), null));

        PersonaPreviewResponse response = service.preview(1L, 2L, null, "존댓말 써");

        assertEquals(List.of("존댓말", "다정하게"), response.speechStyleKeywords());
    }

    /** 메모가 길어 키워드를 바꾸면 1000자를 넘는 경우, 메모를 자르지 않고 저장하지 않는다. */
    @Test
    void rejectsSpeechStyleOverLimitAfterKeywordChange() {
        String memo = "가".repeat(997);
        givenDraft("다정한", "반말\n" + memo); //원래는 정확히 1000자
        when(client.generate(any(), any(), any())).thenReturn(new PersonaPreviewResult(
                List.of(), List.of("존댓말"), "", "", List.of("안녕하세요")));

        assertThrows(PersonaSettingsTooLongException.class, () -> service.preview(1L, 2L, null, "존댓말 써"));
        verify(personaService, never()).updateDraft(any(), any(), any());
    }

    /** 배경에 한 줄을 덧붙여 1000자를 넘어도 저장하지 않는다. */
    @Test
    void rejectsBackgroundOverLimitAfterAddingLine() {
        givenDraft("다정한", "반말", "나".repeat(995));
        when(client.generate(any(), any(), any())).thenReturn(new PersonaPreviewResult(
                List.of(), List.of(), "", "아침 인사를 자주 한다", List.of("안녕")));

        assertThrows(PersonaSettingsTooLongException.class,
                () -> service.preview(1L, 2L, null, "아침 인사 자주 해줘"));
        verify(personaService, never()).updateDraft(any(), any(), any());
    }

    /** 이모지처럼 두 칸(char)을 쓰는 글자도 한 글자로 세서, 1000자이면 저장한다. */
    @Test
    void countsEmojiAsOneCharacter() {
        String memo = "😀".repeat(994);
        givenDraft("다정한", "반말\n" + memo);
        when(client.generate(any(), any(), any())).thenReturn(new PersonaPreviewResult(
                List.of(), List.of("존댓말"), "", "", List.of("안녕하세요")));
        String expectedStyle = "존댓말\n" + memo; //3 + 1 + 994 = 998자
        PersonaCreateRequest expected =
                new PersonaCreateRequest("코코", "지우", "친구", "다정한", expectedStyle, null);
        when(personaService.updateDraft(1L, 2L, expected)).thenReturn(new PersonaDraftResponse(2L,
                PersonaStatus.DRAFT, "코코", "지우", "친구", "다정한", expectedStyle, null, Instant.now(), null));

        service.preview(1L, 2L, null, "존댓말 써");

        verify(personaService).updateDraft(1L, 2L, expected);
    }

    @Test
    void savesCallNameAndAddsBackgroundLine() {
        PersonaDraftResponse draft = givenDraft("다정한", "반말", "산책을 좋아한다");
        when(client.generate(any(), any(), any())).thenReturn(new PersonaPreviewResult(
                List.of(), List.of(), "딸", "아침 인사를 자주 한다", List.of("딸 잘 잤어?")));
        PersonaCreateRequest expected = new PersonaCreateRequest(
                "코코", "딸", "친구", "다정한", "반말", "산책을 좋아한다\n아침 인사를 자주 한다");
        when(personaService.updateDraft(1L, 2L, expected)).thenReturn(draft);

        service.preview(1L, 2L, null, "딸이라고 부르고 아침 인사 자주 해줘");

        verify(personaService).updateDraft(1L, 2L, expected);
    }

    @Test
    void doesNotAddBackgroundLineThatAlreadyExists() {
        PersonaDraftResponse draft = givenDraft("다정한", "반말", "기념일을 잘 챙긴다");
        when(client.generate(any(), any(), any())).thenReturn(new PersonaPreviewResult(
                List.of(), List.of(), "", "기념일을 잘 챙긴다.", List.of("안녕")));
        PersonaCreateRequest expected = new PersonaCreateRequest(
                "코코", "지우", "친구", "다정한", "반말", "기념일을 잘 챙긴다");
        when(personaService.updateDraft(1L, 2L, expected)).thenReturn(draft);

        service.preview(1L, 2L, null, "존댓말로 해줘");

        verify(personaService).updateDraft(1L, 2L, expected);
    }

    @Test
    void keepsCallNameNotWrittenInFeedback() {
        PersonaDraftResponse draft = givenDraft("다정한", "반말");
        when(client.generate(any(), any(), any())).thenReturn(new PersonaPreviewResult(
                List.of(), List.of(), "우리 아가", "", List.of("안녕")));
        PersonaCreateRequest expected = new PersonaCreateRequest("코코", "지우", "친구", "다정한", "반말", null);
        when(personaService.updateDraft(1L, 2L, expected)).thenReturn(draft);

        service.preview(1L, 2L, null, "좀 더 친근하게 불러");

        verify(personaService).updateDraft(1L, 2L, expected);
    }

    @Test
    void doesNotSaveWhenNoUsableMessage() {
        givenDraft("다정한", "반말");
        when(client.generate(any(), any(), any())).thenReturn(result(" "));

        assertThrows(PreviewGenerationFailedException.class,
                () -> service.preview(1L, 2L, null, "부드럽게 말해줘"));
        verify(personaService, never()).updateDraft(any(), any(), any());
    }

    private PersonaDraftResponse givenDraft(String personality, String speechStyle) {
        return givenDraft(personality, speechStyle, null);
    }

    private PersonaDraftResponse givenDraft(String personality, String speechStyle, String background) {
        PersonaDraftResponse draft = new PersonaDraftResponse(2L, PersonaStatus.DRAFT, "코코", "지우", "친구",
                personality, speechStyle, background, Instant.now(), null);
        when(personaService.getDraft(1L, 2L)).thenReturn(draft);
        return draft;
    }

    private KakaoAnalysisJob job() {
        return KakaoAnalysisJob.create(mock(Member.class), "코코");
    }

    private PersonaPreviewResult result(String... messages) {
        return new PersonaPreviewResult(List.of("부드러운"), List.of(), "", "", Arrays.asList(messages));
    }
}
