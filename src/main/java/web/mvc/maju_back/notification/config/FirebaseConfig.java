package web.mvc.maju_back.notification.config;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.google.auth.oauth2.ServiceAccountCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;

// 키 파일 경로(APP_FIREBASE_CREDENTIALS_PATH)가 설정된 환경(운영 서버, 키를 받은 개발자 컴퓨터)에서만 켠다.
// 키가 없는 팀원 컴퓨터, CI, 테스트에서는 이 설정 전체가 빠지고 푸시만 보내지 않는다(나머지 기능은 정상).
// 값이 비어 있어도(APP_FIREBASE_CREDENTIALS_PATH=) 끈다. 빈 경로로 켜지면 파일을 못 열어 앱 시작 자체가 실패한다.
// 로컬에서 푸시를 테스트하려면 Firebase 콘솔(maju-push) > 프로젝트 설정 > 서비스 계정에서 키를 각자 받아
// 레포 밖에 두고, 실행 환경변수 APP_FIREBASE_CREDENTIALS_PATH에 그 파일 경로를 넣는다.
@Configuration
@ConditionalOnExpression("!'${app.firebase.credentials-path:}'.isBlank()")
public class FirebaseConfig {

    /** 서비스 계정 키로 Firebase에 접속해, 푸시를 보낼 때 쓸 FirebaseMessaging을 만든다. */
    @Bean
    FirebaseMessaging firebaseMessaging(@Value("${app.firebase.credentials-path}") String credentialsPath)
            throws IOException {
        // 파일을 다 읽으면 자동으로 닫히게 try-with-resources로 연다.
        try (InputStream credentials = new FileInputStream(credentialsPath)) {
            // "이 키로 접속한다"는 Firebase 접속 설정을 만든다.
            // GoogleCredentials.fromStream은 이 버전에서 사용 중단 표시가 있어, 키 종류(서비스 계정)를 정해 읽는다.
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(ServiceAccountCredentials.fromStream(credentials))
                    .build();

            // 같은 JVM에서 두 번 초기화하면 오류가 나서, 초기화된 앱이 없을 때만 새로 만들고 있으면 그걸 쓴다.
            FirebaseApp app = FirebaseApp.getApps().isEmpty()
                    ? FirebaseApp.initializeApp(options)
                    : FirebaseApp.getInstance();

            // 그 앱으로 푸시를 보내는 객체를 꺼내 Bean으로 돌려준다.
            return FirebaseMessaging.getInstance(app);
        }
    }
}
