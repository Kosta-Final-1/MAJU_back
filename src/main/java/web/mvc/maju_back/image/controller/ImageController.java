package web.mvc.maju_back.image.controller;

import java.net.URI;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;

import web.mvc.maju_back.image.dto.ImageResponse;
import web.mvc.maju_back.image.service.ImageService;

@RestController
@RequestMapping("/api/images")
@RequiredArgsConstructor
public class ImageController {

    private final ImageService imageService;

    /** 이미지 파일을 등록합니다. */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImageResponse> create(
            @AuthenticationPrincipal Jwt jwt,
            @RequestPart("file") MultipartFile file
    ) {
        ImageResponse image = imageService.create(Long.valueOf(jwt.getSubject()), file);
        return ResponseEntity.created(URI.create("/api/images/" + image.id()))
                .cacheControl(CacheControl.noStore()).body(image);
    }

    /** 소유한 이미지를 PNG로 조회합니다. */
    @GetMapping(path = "/{imageId}", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> read(@PathVariable Long imageId, @AuthenticationPrincipal Jwt jwt) {
        byte[] bytes = imageService.read(imageId, Long.valueOf(jwt.getSubject()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.IMAGE_PNG).body(bytes);
    }

    /** 소유한 이미지를 작게 줄인 JPEG로 조회합니다. 사진을 한꺼번에 많이 보여 주는 화면에서 씁니다. */
    @GetMapping(path = "/{imageId}/thumbnail", produces = MediaType.IMAGE_JPEG_VALUE)
    public ResponseEntity<byte[]> readThumbnail(@PathVariable Long imageId, @AuthenticationPrincipal Jwt jwt) {
        byte[] bytes = imageService.readThumbnail(imageId, Long.valueOf(jwt.getSubject()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.IMAGE_JPEG).body(bytes);
    }

    /** 소유한 이미지의 파일을 교체합니다. */
    @PutMapping(path = "/{imageId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImageResponse> replace(
            @PathVariable Long imageId,
            @AuthenticationPrincipal Jwt jwt,
            @RequestPart("file") MultipartFile file
    ) {
        ImageResponse image = imageService.replace(imageId, Long.valueOf(jwt.getSubject()), file);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(image);
    }
}
