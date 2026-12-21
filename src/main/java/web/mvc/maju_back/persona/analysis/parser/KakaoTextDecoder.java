package web.mvc.maju_back.persona.analysis.parser;

import web.mvc.maju_back.persona.analysis.exception.InvalidFileEncodingException;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;


//파일의 바이트를 한글 문자열로 바꾸는 용도
//UTF-8이 아닌 파일(EUC-KR 등)을 걸러냄
public class KakaoTextDecoder {

    //객체를 만들 필요가 없으므로 생성자를 private으로 막음
    private KakaoTextDecoder(){}

    public static String decode(byte[] bytes){

        try{
            //업로드 된 모든 형식의 파일들은 바이트 덩어리로 도착함 -> 그 바이트를 어떤 글자로 읽을지를 결정하는 별도의 인코딩이 필요함
            String text = StandardCharsets.UTF_8.newDecoder() //utf8을 규칙으로 바이트를 글자로 바꾸는 변환기를 만듦

                    //변환 중에 utf8 규칙에 맞지 않는 바이트를 만나면 예외를 던지게
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)

                    .decode(ByteBuffer.wrap(bytes))//bytes를 변환기가 읽을 수 있는 ByteBuffer로 감싸 변환하고, 결과를 String으로 꺼냄
                    .toString();

            //BOM(utf8 파일 맨 앞에 있는 눈에 안보이는 글자 \uFEFF)을 제거함
            //있으면 자르고, 없으면 그대로 돌려줌
            return text.startsWith("\uFEFF") ? text.substring(1) : text;

        }catch (CharacterCodingException exception){
            throw new InvalidFileEncodingException();
        }
    }

}
