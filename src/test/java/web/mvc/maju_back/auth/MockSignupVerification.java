package web.mvc.maju_back.auth;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.annotation.ElementType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import web.mvc.maju_back.email.service.EmailVerificationService;

/** 회원 생성이 사전 준비인 테스트에서만 인증을 대체한다. 실제 검증은 EmailVerificationApiTest가 담당한다. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@MockitoBean(types = EmailVerificationService.class)
public @interface MockSignupVerification {
}
