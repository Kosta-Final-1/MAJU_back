package web.mvc.maju_back.memory.dto;

import java.util.Set;

public record MyMemoryCreateResponse(
        Long memoryInfoId,
        Set<Long> personaIds, //null 이면 모든 persona
        String title,
        Set<String> categories,   //기억에 대한 카테고리
        String date   //언제인지: "2026-03-01" or "오래전 봄 언젠가"
) {
}
