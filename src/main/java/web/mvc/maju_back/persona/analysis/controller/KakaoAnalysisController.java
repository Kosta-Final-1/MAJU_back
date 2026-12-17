package web.mvc.maju_back.persona.analysis.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import web.mvc.maju_back.persona.analysis.dto.AnalysisJobResponse;
import web.mvc.maju_back.persona.analysis.dto.AnalysisJobResultResponse;
import web.mvc.maju_back.persona.analysis.dto.SpeakerListResponse;
import web.mvc.maju_back.persona.analysis.service.KakaoAnalysisService;
import web.mvc.maju_back.persona.analysis.service.KakaoSpeakerService;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/analysis-jobs")
public class KakaoAnalysisController {

    private final KakaoSpeakerService kakaoSpeakerService;
    private final KakaoAnalysisService kakaoAnalysisService;

    //txt 파일 속 화자를 보여주고 사용자가 페르소나에 해당하는 화자를 고르게 하는 api
    @PostMapping(value = "/speakers", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<SpeakerListResponse> listSpeakers(
            @AuthenticationPrincipal Jwt jwt,
            @RequestPart("file") MultipartFile file
    ){
        return ResponseEntity.ok(kakaoSpeakerService.listSpeakers(Long.valueOf(jwt.getSubject()), file));
    }

    //화자(분석 대상 = 페르소나)를 받아서 분석 작업을 만드는 api
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<AnalysisJobResponse> requestAnalysis(
            @AuthenticationPrincipal Jwt jwt,
            @RequestPart("file") MultipartFile file,
            @RequestParam("speakerName") String speakerName,
            @RequestParam("consentAgreed") boolean consentAgreed

    ){
        var result = kakaoAnalysisService.requestAnalysis(
                Long.valueOf(jwt.getSubject()),file, speakerName, consentAgreed
        );
        return ResponseEntity.accepted().body(result);
    }

    //분석 작업의 상태와 결과를 조회하는 api
    @GetMapping("/{jobId}")
    public ResponseEntity<AnalysisJobResultResponse> getResult(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("jobId") Long jobId
    ) {
        return ResponseEntity.ok(
                kakaoAnalysisService.getResult(Long.valueOf(jwt.getSubject()), jobId));
    }
}
