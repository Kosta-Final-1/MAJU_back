package web.mvc.maju_back.persona.dto;

import web.mvc.maju_back.persona.domain.PersonaCategory;

public record PersonaCategoryResponse(
        Long id,
        String name,
        String description
) {

    public static PersonaCategoryResponse from(PersonaCategory category) {
        return new PersonaCategoryResponse(
                category.getId(),
                category.getName(),
                category.getDescription()
        );
    }
}
