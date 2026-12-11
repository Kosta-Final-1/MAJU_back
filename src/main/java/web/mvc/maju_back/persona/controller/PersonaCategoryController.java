package web.mvc.maju_back.persona.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.persona.dto.PersonaCategoryResponse;
import web.mvc.maju_back.persona.service.PersonaService;

@RestController
@RequestMapping("/api/persona-categories")
@RequiredArgsConstructor
public class PersonaCategoryController {

    private final PersonaService personaService;

    /** 페르소나 생성 화면에서 고를 관계 카테고리 목록을 반환 */
    @GetMapping
    public ResponseEntity<List<PersonaCategoryResponse>> getPersonaCategories() {
        return ResponseEntity.ok(personaService.getPersonaCategories());
    }
}
