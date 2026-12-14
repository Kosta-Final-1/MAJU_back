package web.mvc.maju_back.memory.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import web.mvc.maju_back.memory.domain.constant.Season;
import web.mvc.maju_back.memory.domain.constant.YearApprox;

import java.util.Set;

//전체 교체 방식: 보내지 않은 값은 비운 것으로 저장한다
public record MemoryUpdateRequest(
        Set<Long> personaId, //나의 기억에서만 사용. null이거나 비어 있으면 '모든' 페르소나

        @NotBlank(message = "기억일 제목은 필수입니다.")
        @Size(max = 255, message = "제목은 255자 이하여야 합니다.")
        String title,

        @Min(value = 1, message = "연도는 1 이상이어야 합니다.")
        @Max(value = 9999, message = "연도는 9999 이하여야 합니다.")
        Integer year,

        YearApprox yearApprox,

        @Min(value = 1, message = "월은 1 이상이어야 합니다.")
        @Max(value = 12, message = "월은 12 이하여야 합니다.")
        Integer month,

        Season season,

        @Min(value = 1, message = "일은 1 이상이어야 합니다.")
        @Max(value = 31, message = "일은 31 이하여야 합니다.")
        Integer day,

        Set<@Size(max = 255, message = "카테고리는 255자 이하여야 합니다.") String> categories,

        String content
) implements MemoryDate {
}
