package web.mvc.maju_back.subscription.controller;

import web.mvc.maju_back.subscription.exception.RefundNotAllowedException;
import web.mvc.maju_back.subscription.exception.PaymentNotFoundException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import web.mvc.maju_back.common.api.ApiError;
import web.mvc.maju_back.subscription.exception.PaymentDeclinedException;
import web.mvc.maju_back.subscription.exception.SubscriptionAlreadyExistsException;
import web.mvc.maju_back.subscription.exception.SubscriptionErrorCode;
import web.mvc.maju_back.subscription.exception.SubscriptionNotCancelableException;
import web.mvc.maju_back.subscription.exception.SubscriptionNotFoundException;
import web.mvc.maju_back.subscription.exception.SubscriptionProductNotFoundException;
import web.mvc.maju_back.subscription.toss.exception.TossDeclinedException;
import web.mvc.maju_back.subscription.toss.exception.TossResultUnknownException;

//구독 관련 컨트롤러 예외처리
@RestControllerAdvice(assignableTypes = {SubscriptionController.class, PaymentController.class})
public class SubscriptionExceptionHandler {

    //Bean Validation(@Valid) 실패나 JSON 파싱 실패를 공통 400으로 응답
    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ApiError> handleInvalidRequest() {
        return toErrorResponse(SubscriptionErrorCode.INVALID_REQUEST);
    }

    //요청한 구독 상품이 없을 때 404
    @ExceptionHandler(SubscriptionProductNotFoundException.class)
    public ResponseEntity<ApiError> handleProductNotFound() {
        return toErrorResponse(SubscriptionErrorCode.PRODUCT_NOT_FOUND);
    }

    //구독 정보가 없거나(혹은 customerKey/productId가 안 맞아) 404
    @ExceptionHandler(SubscriptionNotFoundException.class)
    public ResponseEntity<ApiError> handleSubscriptionNotFound() {
        return toErrorResponse(SubscriptionErrorCode.SUBSCRIPTION_NOT_FOUND);
    }

    //이미 유료 구독 중인데 다시 체크아웃/구독하려 할 때 409
    @ExceptionHandler(SubscriptionAlreadyExistsException.class)
    public ResponseEntity<ApiError> handleAlreadyExists() {
        return toErrorResponse(SubscriptionErrorCode.SUBSCRIPTION_ALREADY_EXISTS);
    }

    //이미 해지했거나 이용 중이 아닌 구독을 해지하려 할 때 409
    @ExceptionHandler(SubscriptionNotCancelableException.class)
    public ResponseEntity<ApiError> handleNotCancelable() {
        return toErrorResponse(SubscriptionErrorCode.SUBSCRIPTION_NOT_CANCELABLE);
    }

    //없는 결제이거나 다른 회원의 결제일 때 404
    @ExceptionHandler(PaymentNotFoundException.class)
    public ResponseEntity<ApiError> handlePaymentNotFound() {
        return toErrorResponse(SubscriptionErrorCode.PAYMENT_NOT_FOUND);
    }

    //7일이 지났거나, 최근 결제가 아니거나, 이미 환불한 결제일 때 409
    @ExceptionHandler(RefundNotAllowedException.class)
    public ResponseEntity<ApiError> handleRefundNotAllowed() {
        return toErrorResponse(SubscriptionErrorCode.REFUND_NOT_ALLOWED);
    }

    //토스 자동결제 승인이 거절됐거나, 재조회해도 결제를 확인 못했을 때 402
    @ExceptionHandler(PaymentDeclinedException.class)
    public ResponseEntity<ApiError> handlePaymentDeclined() {
        return toErrorResponse(SubscriptionErrorCode.PAYMENT_DECLINED);
    }

    //카드 등록(빌링키 발급) 단계에서 거절됨. 결제가 시도되기 전이라 400으로 응답
    @ExceptionHandler(TossDeclinedException.class)
    public ResponseEntity<ApiError> handleTossDeclined() {
        return toErrorResponse(SubscriptionErrorCode.INVALID_REQUEST);
    }

    //빌링키 발급 단계에서 결과를 모름. 아직 아무 것도 저장되지 않았으므로 502로 응답
    @ExceptionHandler(TossResultUnknownException.class)
    public ResponseEntity<ApiError> handleTossResultUnknown() {
        return toErrorResponse(SubscriptionErrorCode.PAYMENT_PROVIDER_ERROR);
    }

    private ResponseEntity<ApiError> toErrorResponse(SubscriptionErrorCode errorCode) {
        return ResponseEntity.status(errorCode.getHttpStatus())
                .body(ApiError.of(errorCode.name(), errorCode.getMessage()));
    }
}
