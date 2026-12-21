package web.mvc.maju_back.chat.service;

import org.junit.jupiter.api.Test;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatRoomCreateResponse;
import web.mvc.maju_back.chat.exception.PersonaInactiveException;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatReadPositionRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaStatus;
import web.mvc.maju_back.persona.exception.PersonaNotFoundException;
import web.mvc.maju_back.persona.repository.PersonaRepository;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChatRoomServiceCreateTest {

    private final ChatRoomRepository chatRoomRepository = mock(ChatRoomRepository.class);
    private final PersonaRepository personaRepository = mock(PersonaRepository.class);
    private final ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
    private final ChatReadPositionRepository chatReadPositionRepository = mock(ChatReadPositionRepository.class);

    private final ChatRoomService service = new ChatRoomService(
            chatRoomRepository, personaRepository, chatMessageRepository, chatReadPositionRepository,
            new ChatSelectedContentResolver(chatMessageRepository));

    /** 내 페르소나(번호 5)를 준비합니다. 상태는 받아서 넣습니다. */
    private void givenMyPersona(PersonaStatus status) {
        Persona persona = mock(Persona.class);
        when(persona.getStatus()).thenReturn(status);
        when(personaRepository.findOwnedForUpdate(5L, 7L)).thenReturn(Optional.of(persona));
    }

    @Test
    void personaNotOwnedIsNotFound() {
        when(personaRepository.findOwnedForUpdate(5L, 7L)).thenReturn(Optional.empty());

        assertThrows(PersonaNotFoundException.class, () -> service.create(7L, 5L));
        verify(chatRoomRepository, never()).save(any(ChatRoom.class));
    }

    @Test
    void inactivePersonaIsRejected() {
        givenMyPersona(PersonaStatus.INACTIVE);

        assertThrows(PersonaInactiveException.class, () -> service.create(7L, 5L));
        verify(chatRoomRepository, never()).save(any(ChatRoom.class));
    }

    @Test
    void existingRoomIsReusedWithoutSaving() {
        givenMyPersona(PersonaStatus.ACTIVE);
        ChatRoom existing = mock(ChatRoom.class);
        when(existing.getId()).thenReturn(1L);
        when(chatRoomRepository.findByPersonaId(5L)).thenReturn(Optional.of(existing));

        ChatRoomCreateResponse response = service.create(7L, 5L);

        assertEquals("1", response.chatRoomId());
        assertEquals("5", response.personaId());
        assertEquals(false, response.created());
        verify(chatRoomRepository, never()).save(any(ChatRoom.class));
    }

    @Test
    void newRoomIsSavedWhenNoneExists() {
        givenMyPersona(PersonaStatus.ACTIVE);
        when(chatRoomRepository.findByPersonaId(5L)).thenReturn(Optional.empty());
        ChatRoom saved = mock(ChatRoom.class);
        when(saved.getId()).thenReturn(2L);
        when(chatRoomRepository.save(any(ChatRoom.class))).thenReturn(saved);

        ChatRoomCreateResponse response = service.create(7L, 5L);

        assertEquals("2", response.chatRoomId());
        assertEquals(true, response.created());
        verify(chatRoomRepository).save(any(ChatRoom.class));
    }
}
