package web.mvc.maju_back.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import web.mvc.maju_back.notification.repository.AnniversaryQueryRepository;
import web.mvc.maju_back.persona.analysis.dto.KakaoAnalysisResult;

class PersonaToneReaderTest {

    private final AnniversaryQueryRepository queryRepository = mock(AnniversaryQueryRepository.class);
    private final PersonaToneReader reader = new PersonaToneReader(queryRepository);

    @Test
    @DisplayName("읽을 페르소나가 없으면 DB를 부르지 않는다")
    void emptyIdsSkipQuery() {
        assertThat(reader.read(List.of())).isEmpty();

        verifyNoInteractions(queryRepository);
    }

    @Test
    @DisplayName("카톡 분석이 있으면 말투 요약과 자주 쓰는 표현을 쉼표로 이어 담는다")
    void readsAnalysis() {
        KakaoAnalysisResult analysis = new KakaoAnalysisResult(
                List.of("다정한"), List.of("반말"), "짧고 다정하게 말한다", List.of("밥은 먹었어?", "아이고"));
        when(queryRepository.findPersonaTones(List.of(1L))).thenReturn(rows(
                new Object[] {1L, "엄마", "딸", "가족", "다정한", "반말", analysis}));

        PersonaTone tone = reader.read(List.of(1L)).get(1L);

        assertThat(tone).isEqualTo(new PersonaTone(
                1L, "엄마", "딸", "가족", "다정한", "반말", "짧고 다정하게 말한다", "밥은 먹었어?, 아이고"));
    }

    @Test
    @DisplayName("카톡 분석이 없으면 요약과 표현은 비어 있다")
    void noAnalysis() {
        when(queryRepository.findPersonaTones(List.of(2L))).thenReturn(rows(
                new Object[] {2L, "친구", "지우", "친구", null, null, null}));

        PersonaTone tone = reader.read(List.of(2L)).get(2L);

        assertThat(tone.analysisSummary()).isNull();
        assertThat(tone.analysisExpressions()).isNull();
        assertThat(tone.userCallName()).isEqualTo("지우");
    }

    @Test
    @DisplayName("분석은 있지만 자주 쓰는 표현 목록이 없으면 표현만 비어 있다")
    void analysisWithoutExpressions() {
        KakaoAnalysisResult analysis = new KakaoAnalysisResult(null, null, "담백하게 말한다", null);
        when(queryRepository.findPersonaTones(List.of(3L))).thenReturn(rows(
                new Object[] {3L, "팀장님", "주임님", "회사 동료", null, "존댓말", analysis}));

        PersonaTone tone = reader.read(List.of(3L)).get(3L);

        assertThat(tone.analysisSummary()).isEqualTo("담백하게 말한다");
        assertThat(tone.analysisExpressions()).isNull();
    }

    @Test
    @DisplayName("조회에 없는 페르소나는 결과에도 없다")
    void missingPersonaIsAbsent() {
        when(queryRepository.findPersonaTones(List.of(1L, 9L))).thenReturn(rows(
                new Object[] {1L, "엄마", "딸", "가족", null, "반말", null}));

        Map<Long, PersonaTone> tones = reader.read(List.of(1L, 9L));

        assertThat(tones).containsOnlyKeys(1L);
    }

    private List<Object[]> rows(Object[]... rows) {
        return List.of(rows);
    }
}
