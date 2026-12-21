package web.mvc.maju_back.chat.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;
import web.mvc.maju_back.image.service.ImageService;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.persona.domain.PersonaStatus;

/** 대화방 배경 이미지를 연결하거나 기본 배경으로 되돌립니다. */
@Service
@RequiredArgsConstructor
public class ChatRoomBackgroundService {

    private final ChatRoomRepository chatRoomRepository;
    private final ImageService imageService;

    /** 내 활성 방인지 확인하고, 이미지가 있으면 내 이미지인지 확인한 뒤 바꿉니다. 아니면 404입니다. */
    @Transactional
    public void changeBackground(Long memberId, Long roomId, Long imageId) {
        ChatRoom room = chatRoomRepository
                .findAccessibleRoom(roomId, memberId, PersonaStatus.ACTIVE, MemberStatus.ACTIVE)
                .orElseThrow(ChatRoomNotFoundException::new);
        if (imageId != null) {
            imageService.requireOwned(imageId, memberId);
        }
        room.changeBackground(imageId);
    }
}
