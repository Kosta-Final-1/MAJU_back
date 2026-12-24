package web.mvc.maju_back.persona.analysis.service;

import lombok.RequiredArgsConstructor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.persona.analysis.domain.KakaoAnalysisJob;
import web.mvc.maju_back.persona.analysis.domain.KakaoAnalysisStatus;
import web.mvc.maju_back.persona.analysis.dto.AnalysisJobResponse;
import web.mvc.maju_back.persona.analysis.dto.AnalysisJobResultResponse;
import web.mvc.maju_back.persona.analysis.exception.*;
import web.mvc.maju_back.persona.analysis.parser.KakaoFileParser;
import web.mvc.maju_back.persona.analysis.parser.KakaoMessage;
import web.mvc.maju_back.persona.analysis.parser.SensitiveInfoMasker;
import web.mvc.maju_back.persona.analysis.repository.KakaoAnalysisJobRepository;
import web.mvc.maju_back.persona.exception.InactiveMemberException;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

@RequiredArgsConstructor
@Service
//사용자가 고른 화자의 말투 분석하고 + DB에 저장해달라는 요청을 한다. 그리고 분석 스레드에게 분석 작업을 시작 시킨다.
@lombok.extern.slf4j.Slf4j
public class KakaoAnalysisServiceImpl implements KakaoAnalysisService{

    //TODO: redis를 이용해서 작업 중인 내용 저장해서 이어서 처리하기

    private static final int MIN_MESSAGES = 10; //메시지가 10개보다 적으면 분석을 거절함
    private static final int MAX_MESSAGES = 500; //최근 500개까지만 분석
    //이 시간 안에 만든 미완료 작업이 있으면 새 요청을 막는다. 지나면 멈춘 작업으로 보고 허용한다
    private static final Duration BLOCK_DURATION = Duration.ofMinutes(1);

    private final MemberRepository memberRepository;
    private final KakaoAnalysisJobRepository kakaoAnalysisJobRepository;
    private final KakaoAnalysisJobStateService kakaoAnalysisJobStateService; //분석 작업의 상태를 DB에서 바꾸는 역할을 한다
    private final KakaoAnalysisWorker worker; //작업의 상태를 바꾸고, AI에게 카카오톡 분석을 요청하는 역할으 한다
    private final ThreadPoolTaskExecutor analysisExecutor; //분석용 스레드 풀

    //트랜잭션을 걸지 않는다 -> save가 먼저 커밋 되어야 작업자가 작업 행을 볼 수 있게하기
    @Override
    public AnalysisJobResponse requestAnalysis(Long memberId,MultipartFile file, String speakerName){

        //1. 회원 확인하기
        var member = findActiveMember(memberId);

        //2. 화자의 메시지 뽑기
        List<KakaoMessage> messages = readMessages(file, speakerName);

        //3. 메시지가 비어있는지 확인하기
        if (messages.isEmpty()) {
            throw new NoMessagesException();
        }

        //4. 작업 저장하기(상태는 PENDING)
        var job = KakaoAnalysisJob.create(member, speakerName);

        //이미 진행중인 분석이 있으면 에러 발생
        //List.of(...): 값 여러개를 한번에 목록으로 만드는 문법
        if (kakaoAnalysisJobRepository.existsByMemberIdAndStatusInAndCreatedAtAfter(
                memberId,
                List.of(KakaoAnalysisStatus.PENDING, KakaoAnalysisStatus.PROCESSING),
                Instant.now().minus(BLOCK_DURATION))) {
            throw new AnalysisInProgressException();
        }
        kakaoAnalysisJobRepository.save(job);

        //5. 말투 분석 시작하기
        startAnalysis(job.getId(), speakerName, messages);

        //작업 번호와 상태를 응답하기
        /**
         * 1. 요청 스레드 : ai에게 분석을 요청하기 전에 엔티티 생성 -> DB에 저장 -> 말투분석 메서드 실행하면서 분석 스레드에게 일 맡김
         * -> 202 응답
         * 2. 요청 스레드 : 분석 시작 -> ai 분석 -> COMPLETED
         */
        return new AnalysisJobResponse(job.getId(), job.getStatus());
    }

    //분석 결과 조회
    @Transactional(readOnly = true)
    @Override
    public AnalysisJobResultResponse getResult(Long memberId, Long jobId) {

        findActiveMember(memberId);

        var job = kakaoAnalysisJobRepository.findByIdAndMemberId(jobId, memberId)
                .orElseThrow(AnalysisJobNotFoundException::new);

        return AnalysisJobResultResponse.from(job);
    }

    //========================헬퍼 메서드==========================//
    //활성 멤버인지 확인하기
    private Member findActiveMember(Long memberId) {
        return memberRepository
                .findByIdAndStatusAndDeletedAtIsNull(memberId, MemberStatus.ACTIVE)
                .orElseThrow(InactiveMemberException::new);
    }

    //파일이 비어있지는 않은지, 메시지 수가 너무 적지는 않은지 등을 확인
    private List<KakaoMessage> readMessages(MultipartFile file, String speakerName){
        if (file.isEmpty()){
            throw new EmptyKakaoFileException(); //파일이 비어 있으면 에러
        }

        //파일이 커도 메모리를 적게 쓰도록, 고른 화자의 최근 메시지만 남기면서 읽는다
        Deque<KakaoMessage> recent = new ArrayDeque<>();
        boolean[] hasAnyMessage = {false};

        try (InputStream input = file.getInputStream()) {
            KakaoFileParser.parse(input, message -> {
                hasAnyMessage[0] = true;
                if (message.speaker().equals(speakerName)) { //사용자가 고른 화자의 것이면
                    recent.addLast(message);
                    if (recent.size() > MAX_MESSAGES) {
                        recent.removeFirst(); //오래된 것부터 버림
                    }
                }
            });
        } catch (IOException e) { //파일을 못읽으면 에러 발생
            throw new UncheckedIOException(e);
        }

        if (!hasAnyMessage[0]) { //메시지가 하나도 없으면 에러 발생하기
            throw new NoMessagesException();
        }
        if (recent.isEmpty()) {
            throw new SpeakerNotFoundException(); //화자와 관련된 메시지가 없으면 에러
        }
        if (recent.size() < MIN_MESSAGES) {
            throw new NotEnoughMessageException(); //메시지가 10개 이하이면 애러
        }

        //개인정보를 가려서 반환하기
        return recent.stream()
                .map(message -> new KakaoMessage(speakerName, SensitiveInfoMasker.mask(message.content())))
                .toList();
    }

    //카톡 분석
    private void startAnalysis(Long jobId, String speakerName, List<KakaoMessage> messages){
        try{
            //분석 스레드에게 worker.run을 실행하라고 요청한다
            analysisExecutor.execute(() -> worker.run(jobId, speakerName, messages));
        }catch (TaskRejectedException e){ //대기 큐가 꽉 차면
            kakaoAnalysisJobStateService.markFailed(jobId);
            log.warn("카카오톡 분석 대기열 초과 jobId={}", jobId);
            throw new AnalysisBusyException();
        }
        log.info("카카오톡 분석 접수 jobId={}", jobId);
    }

}
