package web.mvc.maju_back.chat.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatLastMessageResponse;
import web.mvc.maju_back.chat.dto.ChatRoomCreateResponse;
import web.mvc.maju_back.chat.dto.ChatRoomSummaryResponse;
import web.mvc.maju_back.chat.exception.PersonaInactiveException;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaStatus;
import web.mvc.maju_back.persona.exception.PersonaNotFoundException;
import web.mvc.maju_back.persona.repository.PersonaRepository;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ChatRoomService {
    private final ChatRoomRepository chatRoomRepository;
    private final PersonaRepository personaRepository;
private final ChatMessageRepository chatMessageRepository;
    // A-01 채팅방 생성·기존 방 재사용
    @Transactional
    public ChatRoomCreateResponse create(Long memberId, Long personaId) {
        // 내 페르소나인지 확인하면서 잠금 (동시에 방이 두 개 생기는 것 방지), 없으면 404
        Persona persona = personaRepository.findOwnedForUpdate(personaId, memberId).orElseThrow(PersonaNotFoundException::new);
        if (persona.getStatus() != PersonaStatus.ACTIVE) { // 사용 중(ACTIVE)이 아니면 409
            throw new PersonaInactiveException();
        }
        Optional<ChatRoom> found = chatRoomRepository.findByPersonaId(personaId); // 기존 방 찾기
        if (found.isPresent()) {
            ChatRoom room = found.get();
            return new ChatRoomCreateResponse(String.valueOf(room.getId()), String.valueOf(personaId), false); // 기존 방
        }
        ChatRoom newRoom = ChatRoom.builder().persona(persona).build(); // 새 방 만들기
        ChatRoom saved = chatRoomRepository.save(newRoom); // DB에 저장 (이때 방 번호가 생김)
        return new ChatRoomCreateResponse(String.valueOf(saved.getId()), String.valueOf(personaId), true); // 새 방
    }
        @Transactional(readOnly = true)
        public List<ChatRoomSummaryResponse> getRooms(Long memberId){
            return chatRoomRepository
                    .findByPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNullOrderByUpdatedAtDescIdDesc(memberId)
                    .stream()
                    .map(room -> ChatRoomSummaryResponse.from(
                            room,
                            chatMessageRepository.findFirstByChatRoomIdAndStatusTrueOrderByIdDesc(room.getId())
                                    .map(ChatLastMessageResponse::from)
                                    .orElse(null)))
                    .toList();
        }
    }

