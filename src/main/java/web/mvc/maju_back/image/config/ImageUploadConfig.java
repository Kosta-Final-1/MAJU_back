package web.mvc.maju_back.image.config;

import jakarta.servlet.MultipartConfigElement;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.multipart.MultipartResolver;
import org.springframework.web.multipart.support.StandardServletMultipartResolver;

@Configuration
public class ImageUploadConfig {

    public static final long MAX_IMAGE_SIZE = 5L * 1024 * 1024;
    //multipart 제한은 모든 업로드에 함께 적용되므로 가장 큰 카카오톡 파일에 맞춘다. 이미지는 MAX_IMAGE_SIZE로 따로 검사한다
    private static final long MAX_UPLOAD_FILE_SIZE = 100L * 1024 * 1024;
    private static final long MAX_MULTIPART_REQUEST_SIZE = 101L * 1024 * 1024;

    /** 파일과 multipart 전체 요청에 각각 용량 제한을 적용합니다. */
    @Bean
    public MultipartConfigElement multipartConfigElement() {
        return new MultipartConfigElement("", MAX_UPLOAD_FILE_SIZE, MAX_MULTIPART_REQUEST_SIZE, 0);
    }

    //컨트롤러를 찾은 뒤에 카톡 파일을 읽어서, 크기 초과 예외를 우리 핸들러가 처리하게 함
    @Bean
    //MultipartResolver: multipart 요청을 해석하는 객체를 만드는 메서드
    public MultipartResolver multipartResolver() {
        StandardServletMultipartResolver resolver = new StandardServletMultipartResolver();
        resolver.setResolveLazily(true); //파일을 컨트롤러를 찾은 뒤에 해석하도록 설정
        return resolver;
    }
}
