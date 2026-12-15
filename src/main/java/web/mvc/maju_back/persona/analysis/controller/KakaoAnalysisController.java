package web.mvc.maju_back.persona.analysis.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import web.mvc.maju_back.persona.analysis.dto.SpeakerListResponse;
import web.mvc.maju_back.persona.analysis.service.KakaoSpeakerService;

import java.awt.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/personas/{personaId}/analysis-jobs")
public class KakaoAnalysisController {

    private final KakaoSpeakerService kakaoSpeakerService;

    //txt 파일 속 화자를 보여주고 사용자가 페르소나에 해당하는 화자를 고르게 하는 api
    @PostMapping(value = "/speakers", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<SpeakerListResponse> listSpeakers(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("personaId") Long personaId,
            @RequestPart("file") MultipartFile file
    ){
        return ResponseEntity.ok(kakaoSpeakerService.listSpeakers(Long.valueOf(jwt.getSubject()), personaId, file));
    }
}
