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
import web.mvc.maju_back.persona.dto.PersonaDraftResponse;
import web.mvc.maju_back.persona.dto.PersonaPreviewResponse;
import web.mvc.maju_back.persona.dto.PersonaPreviewResult;
import web.mvc.maju_back.persona.exception.AnalysisNotCompletedException;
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
        when(client.generate(draft, null)).thenReturn(result("지우야 밥은 먹었어?"));

        PersonaPreviewResponse response = service.preview(1L, 2L, null);

        assertEquals(List.of("지우야 밥은 먹었어?"), response.messages());
        assertEquals(List.of("다정한", "장난스러운"), response.personalityKeywords());
        assertEquals(List.of("반말"), response.speechStyleKeywords());
    }

    @Test
    void returnsEmptyKeywordsWhenNotSet() {
        PersonaDraftResponse draft = givenDraft(null, " ");
        when(client.generate(draft, null)).thenReturn(result("안녕"));

        PersonaPreviewResponse response = service.preview(1L, 2L, null);

        assertEquals(List.of(), response.personalityKeywords());
        assertEquals(List.of(), response.speechStyleKeywords());
    }

    @Test
    void passesCompletedAnalysisToClient() {
        PersonaDraftResponse draft = givenDraft("다정한", "반말");
        KakaoAnalysisJob job = job();
        job.complete(ANALYSIS);
        when(jobRepository.findByIdAndMemberId(3L, 1L)).thenReturn(Optional.of(job));
        when(client.generate(draft, ANALYSIS)).thenReturn(result("안녕 ㅎㅎ"));

        assertEquals(List.of("안녕 ㅎㅎ"), service.preview(1L, 2L, 3L).messages());
    }

    @Test
    void rejectsUnfinishedAnalysis() {
        givenDraft("다정한", "반말");
        when(jobRepository.findByIdAndMemberId(3L, 1L)).thenReturn(Optional.of(job()));

        assertThrows(AnalysisNotCompletedException.class, () -> service.preview(1L, 2L, 3L));
        verify(client, never()).generate(any(), any());
    }

    @Test
    void rejectsUnknownAnalysisJob() {
        givenDraft("다정한", "반말");
        when(jobRepository.findByIdAndMemberId(3L, 1L)).thenReturn(Optional.empty());

        assertThrows(AnalysisJobNotFoundException.class, () -> service.preview(1L, 2L, 3L));
    }

    @Test
    void cleansAndLimitsMessages() {
        givenDraft("다정한", "반말");
        when(client.generate(any(), any()))
                .thenReturn(result(null, "  ", " 하나 ", "둘", "셋"));

        assertEquals(List.of("하나", "둘"), service.preview(1L, 2L, null).messages());
    }

    @Test
    void failsWhenNoUsableMessage() {
        givenDraft("다정한", "반말");
        when(client.generate(any(), any())).thenReturn(result(" ", null));

        assertThrows(PreviewGenerationFailedException.class, () -> service.preview(1L, 2L, null));
    }

    @Test
    void failsWhenResultIsNull() {
        givenDraft("다정한", "반말");

        assertThrows(PreviewGenerationFailedException.class, () -> service.preview(1L, 2L, null));
    }

    @Test
    void failsWhenAiThrows() {
        givenDraft("다정한", "반말");
        when(client.generate(any(), any())).thenThrow(new IllegalStateException("AI 오류"));

        assertThrows(PreviewGenerationFailedException.class, () -> service.preview(1L, 2L, null));
    }

    private PersonaDraftResponse givenDraft(String personality, String speechStyle) {
        PersonaDraftResponse draft = new PersonaDraftResponse(2L, PersonaStatus.DRAFT, "코코", "지우", "친구",
                personality, speechStyle, null, Instant.now());
        when(personaService.getDraft(1L, 2L)).thenReturn(draft);
        return draft;
    }

    private KakaoAnalysisJob job() {
        return KakaoAnalysisJob.create(mock(Member.class), "코코");
    }

    private PersonaPreviewResult result(String... messages) {
        return new PersonaPreviewResult(Arrays.asList(messages));
    }
}
