package web.mvc.maju_back.subscription.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

//환불 사유는 토스에 필수로 보내야 함
public record RefundRequest(
        @NotBlank
        @Size(max = 200)
        String reason
) {
}
