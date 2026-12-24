package web.mvc.maju_back.subscription.service;

import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import web.mvc.maju_back.subscription.repository.SubscriptionRepository;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:maju-subscription-scheduler",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.security.jwt.secret-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
@web.mvc.maju_back.auth.MockSignupVerification
class SubscriptionSchedulerTest {

    @Autowired
    private SubscriptionScheduler scheduler;

    @MockitoBean
    private SubscriptionRepository subscriptionRepository;

    //구독 처리가 오래 걸려도 예약 스레드는 바로 돌아와야 다른 예약 작업이 돈다
    @Test
    void doesNotBlockTheSchedulingThread() throws Exception {
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        when(subscriptionRepository.findMemberIdsToExpire(any())).thenAnswer(call -> {
            started.countDown();
            release.await(10, TimeUnit.SECONDS);
            return List.of();
        });

        assertTimeoutPreemptively(Duration.ofSeconds(5), scheduler::run);
        assertTrue(started.await(5, TimeUnit.SECONDS));
        release.countDown();
    }
}
