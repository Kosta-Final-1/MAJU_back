package web.mvc.maju_back.persona.analysis.dto;

import java.util.List;

public record SpeakerListResponse(
        List<SpeakerResponse> speakers
) {
}
