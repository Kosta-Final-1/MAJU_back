package web.mvc.maju_back.chat.service;

import org.junit.jupiter.api.Test;
import web.mvc.maju_back.chat.domain.ChatReadPosition;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatRoomDetailResponse;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatReadPositionRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaInfo;
import web.mvc.maju_back.persona.domain.PersonaStatus;
import web.mvc.maju_back.persona.repository.PersonaRepository;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ChatRoomServiceDetailTest {

    private final ChatRoomRepository chatRoomRepository = mock(ChatRoomRepository.class);
    private final PersonaRepository personaRepository = mock(PersonaRepository.class);
    private final ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
    private final ChatReadPositionRepository chatReadPositionRepository = mock(ChatReadPositionRepository.class);

    private final ChatRoomService service = new ChatRoomService(
            chatRoomRepository, personaRepository, chatMessageRepository, chatReadPositionRepository,
            new ChatSelectedContentResolver(chatMessageRepository));

    @Test
    void roomNotOwnedIsNotFound() {
        when(chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(1L, 7L))
                .thenReturn(Optional.empty());

        assertThrows(ChatRoomNotFoundException.class, () -> service.getRoom(7L, 1L));
    }

    /** 내 방(번호 1, 활성, 페르소나 5)을 준비합니다. */
    private void givenMyRoom() {
        Persona persona = mock(Persona.class);
        PersonaInfo info = mock(PersonaInfo.class);
        when(persona.getId()).thenReturn(5L);
        when(persona.getPersonaInfo()).thenReturn(info);
        when(info.getName()).thenReturn("테스트 페르소나");
        when(persona.getStatus()).thenReturn(PersonaStatus.ACTIVE);

        ChatRoom room = mock(ChatRoom.class);
        when(room.getId()).thenReturn(1L);
        when(room.getPersona()).thenReturn(persona);
        when(room.getStatus()).thenReturn("ACTIVE");
        when(chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(1L, 7L))
                .thenReturn(Optional.of(room));
    }

    @Test
    void noReadRecordMeansLastReadIdIsZero() {
        givenMyRoom();
        when(chatReadPositionRepository.findAllByIdChatRoomId(1L)).thenReturn(List.of());

        ChatRoomDetailResponse response = service.getRoom(7L, 1L);

        assertEquals("0", response.lastReadMessageId());
        assertEquals("1", response.chatRoomId());
        assertEquals("5", response.persona().personaId());
        assertEquals("테스트 페르소나", response.persona().name());
        assertEquals("ACTIVE", response.persona().status());
    }

    @Test
    void lastReadIdIsTheLargestSavedPosition() {
        givenMyRoom();
        when(chatReadPositionRepository.findAllByIdChatRoomId(1L))
                .thenReturn(List.of(new ChatReadPosition(1L, 3L), new ChatReadPosition(1L, 9L)));

        ChatRoomDetailResponse response = service.getRoom(7L, 1L);

        assertEquals("9", response.lastReadMessageId());
    }


}
