CREATE TABLE public.persona_categories (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    description VARCHAR(255),
    status VARCHAR(255) NOT NULL,

    CONSTRAINT ck_persona_categories_status
        CHECK (status IN ('PERSONALITY', 'RELATIONSHIP', 'SPEECH'))
);

INSERT INTO public.persona_categories (name, description, status)
VALUES ('가족', '부모님, 형제자매, 조부모 등 가족', 'RELATIONSHIP'),
       ('반려동물', '함께 지낸 반려동물', 'RELATIONSHIP'),
       ('전애인', '예전에 사귀었던 사람', 'RELATIONSHIP'),
       ('회사 동료', '직장에서 함께 일한 사람', 'RELATIONSHIP'),
       ('애니메이션 캐릭터', '좋아하는 애니메이션·만화 속 캐릭터', 'RELATIONSHIP'),
       ('다정한', '따뜻하게 챙겨주는 성격', 'PERSONALITY'),
       ('담백한', '꾸밈없이 솔직한 성격', 'PERSONALITY'),
       ('반말', '편하게 말하기', 'SPEECH'),
       ('짧고 담백하게', '짧은 문장 위주', 'SPEECH');
