package web.mvc.maju_back.persona.dto;

import java.util.List;

import jakarta.validation.constraints.NotNull;

//ACTIVE로 둘 페르소나 목록. 여기에 없는 것은 INACTIVE가 된다
public record PersonaActiveRequest(
        @NotNull List<@NotNull Long>
        personaIds
) {
}
