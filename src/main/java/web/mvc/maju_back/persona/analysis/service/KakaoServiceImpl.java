package web.mvc.maju_back.persona.analysis.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import web.mvc.maju_back.persona.analysis.dto.SpeakerListResponse;
import web.mvc.maju_back.persona.analysis.dto.SpeakerResponse;
import web.mvc.maju_back.persona.analysis.exception.EmptyKakaoFileException;
import web.mvc.maju_back.persona.analysis.exception.NoMessagesException;
import web.mvc.maju_back.persona.analysis.parser.KakaoMessage;
import web.mvc.maju_back.persona.analysis.parser.KakaoTalkParser;
import web.mvc.maju_back.persona.analysis.parser.KakaoTextDecoder;
import web.mvc.maju_back.persona.exception.PersonaNotFoundException;
import web.mvc.maju_back.persona.repository.PersonaRepository;

import javax.swing.*;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

@Service
@RequiredArgsConstructor
public class KakaoServiceImpl implements KakaoSpeakerService {

    private final PersonaRepository personaRepository;

    @Transactional(readOnly = true)
    @Override
    public SpeakerListResponse listSpeakers(Long memberId, Long personaId, MultipartFile file) {

        var persona = personaRepository.findByIdAndMemberIdAndDeletedAtIsNull(personaId, memberId)
                .orElseThrow(() -> new PersonaNotFoundException());

        List<KakaoMessage> messages = KakaoTalkParser.parse(KakaoTextDecoder.decode(read(file)));

        //파일에 내용이 없으면 에러 발생
        if (messages.isEmpty()) {
            throw new NoMessagesException();
        }

        //화자의 이름을 중복없이 뽑아내고, 페르소나의 이름과 같으면 true
        String personaName =
                persona.getPersonaInfo().getName();

        List<SpeakerResponse> speakers = messages.stream()
                .map(KakaoMessage::speaker)
                .distinct() //분리
                .map(name -> new SpeakerResponse(name, name.equals(personaName)))
                .toList();

        return new SpeakerListResponse(speakers);
    }

    //빈 파일이면 에러를 발생시킥고, 아니면 파일 내용을 바이트로 읽어 반환함
    private byte[] read(MultipartFile file){
        if (file.isEmpty()){
            throw new EmptyKakaoFileException();
        }

        //예외처리
        try{
            return file.getBytes();
        }catch (IOException e){
            throw new UncheckedIOException(e);
        }
    }
}
