package web.mvc.maju_back.subscription.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record SubscriptionCreateRequest(
        @NotNull Long productId,
        @NotBlank String authKey, //카드 등록창에서 받은 값. 한 번만 쓸 수 있음
        @NotBlank String customerKey
) {
}
