package web.mvc.maju_back.persona.dto;

import web.mvc.maju_back.persona.domain.PersonaCategory;

import java.util.List;

public record PersonaCategoriesResponse(
        List<PersonaCategoryResponse> relationships,
        List<PersonaCategoryResponse> personalities,
        List<PersonaCategoryResponse> speechStyles
) {

    public record PersonaCategoryResponse(Long categoryId, String name, String description){
        public static PersonaCategoryResponse from(PersonaCategory  category){

            return new PersonaCategoryResponse(
                    category.getId(),
                    category.getName(),
                    category.getDescription()
            );
        }
    }
}
