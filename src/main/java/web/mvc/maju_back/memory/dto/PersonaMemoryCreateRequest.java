package web.mvc.maju_back.memory.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import web.mvc.maju_back.memory.domain.constant.Season;
import web.mvc.maju_back.memory.domain.constant.YearApprox;

import java.util.Set;

public record PersonaMemoryCreateRequest(
        @NotBlank(message = "기억일 제목은 필수입니다.")
        @Size(max = 255, message = "제목은 255자 이하여야 합니다.")
        String title, //기억일 이름

        @Min(value = 1,message = "연도는 1 이상이어야 합니다.")
        @Max(value = 9999, message = "연도는 9999 이하여야 합니다.")
        Integer year,

        YearApprox yearApprox,  //오래전 or 먼 훗날

        @Min(value = 1, message = "월은 1 이상이어야 합니다.")
        @Max(value = 12, message = "월은 12 이하여야 합니다.")
        Integer month,

        Season season,  //봄,여름,가을,겨울

        @Min(value = 1, message = "일은 1 이상이어야 합니다.")
        @Max(value = 31, message = "일은 31 이하여야 합니다.")
        Integer day,  //null이면 "언젠가"

        Set<@Size(max = 255, message = "카테고리는 255자 이하여야 합니다.")String> categories, //{"categories":["축하","감사"]}

        String content //null일 수 있음
) implements MemoryDate {
}
