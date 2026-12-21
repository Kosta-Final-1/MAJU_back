-- MAJU-159: 이미지 PNG 바이트를 서버 디스크 대신 DB에 저장한다.
-- images.storage_path가 image_files.storage_key를 가리킨다. 파일을 먼저 저장하고 images 행을 만들어서 FK는 두지 않는다.
-- ddl-auto=validate라서 이 변경을 적용한 뒤에 백엔드를 배포해야 시작된다.
BEGIN;

CREATE TABLE public.image_files (
    storage_key VARCHAR(255) PRIMARY KEY,
    data BYTEA NOT NULL
);

COMMIT;
