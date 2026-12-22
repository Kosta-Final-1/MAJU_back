package web.mvc.maju_back.notification.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import com.google.firebase.messaging.FirebaseMessaging;

class FirebaseConfigConditionTest {

    // FirebaseConfig만 올려 보는 가벼운 스프링 컨텍스트다. 키 파일 없이 "켜지는지/꺼지는지"만 본다.
    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner().withUserConfiguration(FirebaseConfig.class);

    // 키 경로 설정이 아예 없으면(CI, 키 없는 팀원 컴퓨터) Firebase를 켜지 않는다.
    @Test
    void staysOffWithoutCredentialsPath() {
        contextRunner.run(context -> assertThat(context).doesNotHaveBean(FirebaseMessaging.class));
    }

    // 값이 비어 있으면(APP_FIREBASE_CREDENTIALS_PATH=) 빈 경로로 파일을 열다 앱 시작이 실패하지 않게 끈다.
    @Test
    void staysOffWithEmptyCredentialsPath() {
        contextRunner.withPropertyValues("app.firebase.credentials-path=")
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(FirebaseMessaging.class));
    }

    // 공백만 있어도 비어 있는 것과 같게 본다.
    @Test
    void staysOffWithBlankCredentialsPath() {
        contextRunner.withPropertyValues("app.firebase.credentials-path=   ")
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(FirebaseMessaging.class));
    }

    // 경로가 있으면 켜진다. 없는 파일을 가리키면 시작이 실패해, 잘못된 경로를 바로 알아챌 수 있다.
    @Test
    void turnsOnWithCredentialsPath() {
        contextRunner.withPropertyValues("app.firebase.credentials-path=/no/such/firebase-key.json")
                .run(context -> assertThat(context).hasFailed());
    }
}
