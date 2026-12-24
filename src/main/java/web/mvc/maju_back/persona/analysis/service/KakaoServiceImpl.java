package web.mvc.maju_back.persona.analysis.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.persona.analysis.dto.SpeakerListResponse;
import web.mvc.maju_back.persona.analysis.dto.SpeakerResponse;
import web.mvc.maju_back.persona.analysis.exception.EmptyKakaoFileException;
import web.mvc.maju_back.persona.analysis.exception.NoMessagesException;
import web.mvc.maju_back.persona.analysis.parser.KakaoFileParser;
import web.mvc.maju_back.persona.analysis.parser.KakaoMessage;
import web.mvc.maju_back.persona.exception.InactiveMemberException;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class KakaoServiceImpl implements KakaoSpeakerService {

    private final MemberRepository memberRepository;

    @Transactional(readOnly = true)
    @Override
    public SpeakerListResponse listSpeakers(Long memberId, MultipartFile file) {

        //멤버가 액티브 상태인지 확인하기
        memberRepository.findByIdAndStatusAndDeletedAtIsNull(memberId, MemberStatus.ACTIVE)
                .orElseThrow(() -> new InactiveMemberException());

        //파일이 커도 메모리를 적게 쓰도록, 메시지는 버리고 화자 이름만 중복 없이(나온 순서대로) 모은다
        Set<String> names = new LinkedHashSet<>();

        if (file.isEmpty()) {
            throw new EmptyKakaoFileException(); //빈 파일이면 에러
        }
        try (InputStream input = file.getInputStream()) {
            KakaoFileParser.parse(input, message -> names.add(message.speaker()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        //파일에 내용이 없으면 에러 발생
        if (names.isEmpty()) {
            throw new NoMessagesException();
        }

        return new SpeakerListResponse(names.stream()
                .map(name -> new SpeakerResponse(name))
                .toList());
    }
}
