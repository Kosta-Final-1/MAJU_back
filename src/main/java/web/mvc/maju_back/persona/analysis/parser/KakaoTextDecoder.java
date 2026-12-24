package web.mvc.maju_back.persona.analysis.parser;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;


//파일의 바이트를 한글 문자열로 바꾸는 용도
//UTF-8이 아닌 파일(EUC-KR 등)을 걸러냄
public class KakaoTextDecoder {

    //객체를 만들 필요가 없으므로 생성자를 private으로 막음
    private KakaoTextDecoder(){}

    //파일 전체를 메모리에 올리지 않고 글자로 바꿔 가며 읽는다.
    //UTF-8이 아닌 바이트를 만나면 읽는 도중에 CharacterCodingException이 발생한다
    public static BufferedReader open(InputStream input) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(input,
                StandardCharsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)));

        //BOM(utf8 파일 맨 앞에 있는 눈에 안보이는 글자 \uFEFF)은 건너뜀
        reader.mark(1);
        if (reader.read() != '\uFEFF') {
            reader.reset();
        }
        return reader;
    }

}
