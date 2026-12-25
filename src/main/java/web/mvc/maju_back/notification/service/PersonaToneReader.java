package web.mvc.maju_back.notification.service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import web.mvc.maju_back.notification.repository.AnniversaryQueryRepository;
import web.mvc.maju_back.persona.analysis.dto.KakaoAnalysisResult;

/**
 * 알림 문구를 AI로 다시 쓸 페르소나의 말투 정보를 읽는다.
 * 조회만 짧은 트랜잭션으로 끝내고, AI 호출은 트랜잭션이 끝난 뒤 부르는 쪽에서 한다.
 */
@Component
@RequiredArgsConstructor
public class PersonaToneReader {

    // 자주 쓰는 표현을 한 줄로 이을 때 쓴다. 채팅 프롬프트(ChatSpeechHabit)와 같게 둔다.
    private static final String EXPRESSION_SEPARATOR = ", ";

    private final AnniversaryQueryRepository queryRepository;

    /**
     * 페르소나 id별 말투 정보를 돌려준다. 그새 삭제된 페르소나는 결과에 없다.
     * 새 계획이 없는 시간대에는 id가 비어 있으므로 DB를 부르지 않는다.
     */
    @Transactional(readOnly = true)
    public Map<Long, PersonaTone> read(Collection<Long> personaIds) {
        Map<Long, PersonaTone> tones = new LinkedHashMap<>();
        if (personaIds.isEmpty()) {
            return tones;
        }
        for (Object[] row : queryRepository.findPersonaTones(personaIds)) {
            PersonaTone tone = toTone(row);
            tones.put(tone.personaId(), tone);
        }
        return tones;
    }

    // 조회 칸 순서는 findPersonaTones 주석과 같다.
    private PersonaTone toTone(Object[] row) {
        KakaoAnalysisResult analysis = (KakaoAnalysisResult) row[6];
        return new PersonaTone((Long) row[0], (String) row[1], (String) row[2], (String) row[3],
                (String) row[4], (String) row[5], summaryOf(analysis), expressionsOf(analysis));
    }

    // 카톡 분석 없이 만든 페르소나면 null이다. 프롬프트에 넣을 때 "(분석 결과 없음)"으로 바뀐다.
    private String summaryOf(KakaoAnalysisResult analysis) {
        return analysis == null ? null : analysis.speechStyleSummary();
    }

    private String expressionsOf(KakaoAnalysisResult analysis) {
        if (analysis == null || analysis.frequentExpressions() == null) {
            return null;
        }
        List<String> expressions = analysis.frequentExpressions();
        return String.join(EXPRESSION_SEPARATOR, expressions);
    }
}
