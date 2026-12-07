package web.mvc.maju_back.image.config;

import jakarta.servlet.MultipartConfigElement;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ImageUploadConfig {

    public static final long MAX_IMAGE_SIZE = 5L * 1024 * 1024;
    private static final long MAX_MULTIPART_REQUEST_SIZE = 6L * 1024 * 1024;

    /** 파일과 multipart 전체 요청에 각각 용량 제한을 적용합니다. */
    @Bean
    public MultipartConfigElement multipartConfigElement() {
        return new MultipartConfigElement("", MAX_IMAGE_SIZE, MAX_MULTIPART_REQUEST_SIZE, 0);
    }
}
