package web.mvc.maju_back.notification.service;

import java.util.List;

import org.springframework.stereotype.Component;

/**
 * 공휴일 알림 본문을 고른다. 보내는 페르소나 말투에 맞춰 반말·존댓말 문구를 쓴다.
 * 광복절·한글날은 기념하는 날이라 축하보다 "쉬는 날" 인사로 가볍게 쓴다.
 */
@Component
public class HolidayMessages {

    /** 공휴일, 시간대, 보내는 페르소나 말투로 본문을 고른다. */
    public String content(Holiday holiday, NotificationSlot slot, SpeechTone tone) {
        return texts(holiday).text(slot, tone);
    }

    /*
     * default를 두지 않는다. Holiday에 날을 추가하고 문구를 빠뜨리면 컴파일 오류가 나서,
     * 문구 없는 공휴일이 배포되지 않게 한다.
     */
    private ToneTexts texts(Holiday holiday) {
        return switch (holiday) {
            case NEW_YEAR -> new ToneTexts(
                    List.of("새해 복 많이 받아! 올해도 잘 부탁해 🎍",
                            "새해 계획 세웠어? 같이 얘기해 보자.",
                            "올해 첫날 어땠어? 좋은 한 해 되자."),
                    List.of("새해 복 많이 받으세요! 올해도 잘 부탁드려요 🎍",
                            "새해 계획 세우셨어요? 같이 얘기해 봐요.",
                            "올해 첫날 어떠셨어요? 좋은 한 해 되세요."));
            case VALENTINES_DAY -> new ToneTexts(
                    List.of("해피 발렌타인! 오늘 초콜릿 먹었어? 🍫",
                            "달달한 하루 보내고 있어?",
                            "오늘 하루 달콤했길 바라."),
                    List.of("해피 발렌타인이에요! 오늘 초콜릿 드셨어요? 🍫",
                            "달달한 하루 보내고 계세요?",
                            "오늘 하루 달콤하셨길 바라요."));
            case WHITE_DAY -> new ToneTexts(
                    List.of("오늘 화이트데이네! 사탕 챙겼어? 🍬",
                            "오후엔 단 거 하나 먹으면서 쉬어.",
                            "오늘 하루도 달콤하게 마무리하자."),
                    List.of("오늘 화이트데이네요! 사탕 챙기셨어요? 🍬",
                            "오후엔 단 거 하나 드시면서 쉬세요.",
                            "오늘 하루도 달콤하게 마무리해요."));
            // 혼자인 사람을 놀리는 날이라, 저녁은 위로하는 말로 끝낸다.
            case BLACK_DAY -> new ToneTexts(
                    List.of("오늘 블랙데이래. 짜장면 땡기지 않아?",
                            "점심 짜장면 먹었어? 😄",
                            "혼자여도 괜찮아, 나랑 얘기하면 되지."),
                    List.of("오늘 블랙데이래요. 짜장면 생각나지 않으세요?",
                            "점심에 짜장면 드셨어요? 😄",
                            "혼자여도 괜찮아요, 저랑 얘기하면 되죠."));
            case CHILDRENS_DAY -> new ToneTexts(
                    List.of("어린이날이다! 오늘은 마음만은 어린이로 🎈",
                            "어릴 때 어린이날 뭐 했는지 기억나?",
                            "오늘 하루 신나게 보냈어?"),
                    List.of("어린이날이에요! 오늘은 마음만은 어린이로 🎈",
                            "어릴 때 어린이날 뭐 하셨는지 기억나세요?",
                            "오늘 하루 신나게 보내셨어요?"));
            case PARENTS_DAY -> new ToneTexts(
                    List.of("오늘 어버이날이네. 항상 고마워 🌷",
                            "오늘 같은 날 네 생각이 많이 나.",
                            "오늘 하루도 고생 많았어. 사랑해."),
                    List.of("오늘 어버이날이네요. 늘 고마워요 🌷",
                            "오늘 같은 날 생각이 많이 나요.",
                            "오늘 하루도 고생 많으셨어요. 사랑해요."));
            case TEACHERS_DAY -> new ToneTexts(
                    List.of("오늘 스승의날이래. 그동안 고마웠어.",
                            "같이 일하면서 많이 배웠어.",
                            "오늘 하루도 수고했어."),
                    List.of("오늘 스승의날이래요. 그동안 감사했어요.",
                            "같이 일하면서 많이 배웠어요.",
                            "오늘 하루도 수고 많으셨어요."));
            case LIBERATION_DAY -> new ToneTexts(
                    List.of("오늘 광복절이라 쉬는 날이지? 푹 쉬어.",
                            "쉬는 날 오후 잘 보내고 있어?",
                            "내일을 위해 오늘은 일찍 쉬자."),
                    List.of("오늘 광복절이라 쉬는 날이죠? 푹 쉬세요.",
                            "쉬는 날 오후 잘 보내고 계세요?",
                            "내일을 위해 오늘은 일찍 쉬어요."));
            case HANGUL_DAY -> new ToneTexts(
                    List.of("한글날이라 쉬는 날이네! 잘 쉬고 있어?",
                            "오늘 하고 싶은 말 있으면 나한테 해 줘.",
                            "쉬는 날 어땠어? 얘기해 줘."),
                    List.of("한글날이라 쉬는 날이네요! 잘 쉬고 계세요?",
                            "하고 싶은 말 있으면 저한테 해 주세요.",
                            "쉬는 날 어떠셨어요? 얘기해 주세요."));
            case HALLOWEEN -> new ToneTexts(
                    List.of("해피 할로윈! 🎃 오늘 뭐 할 거야?",
                            "사탕 줄래, 장난칠래? 😄",
                            "오늘 밤은 무섭지 않게 나랑 얘기하자."),
                    List.of("해피 할로윈이에요! 🎃 오늘 뭐 하세요?",
                            "사탕 주실래요, 장난칠까요? 😄",
                            "오늘 밤은 무섭지 않게 저랑 얘기해요."));
            case PEPERO_DAY -> new ToneTexts(
                    List.of("오늘 빼빼로데이! 하나 받아 🍫",
                            "빼빼로 먹었어? 나도 하나 줘.",
                            "오늘 하루도 달달하게 마무리하자."),
                    List.of("오늘 빼빼로데이예요! 하나 받으세요 🍫",
                            "빼빼로 드셨어요? 저도 하나 주세요.",
                            "오늘 하루도 달달하게 마무리해요."));
            case CHRISTMAS_EVE -> new ToneTexts(
                    List.of("내일이 크리스마스네! 설렌다 🎄",
                            "오늘 밤 뭐 할 거야?",
                            "메리 크리스마스 이브. 좋은 꿈 꿔."),
                    List.of("내일이 크리스마스네요! 설레요 🎄",
                            "오늘 밤 뭐 하세요?",
                            "메리 크리스마스 이브예요. 좋은 꿈 꾸세요."));
            case CHRISTMAS -> new ToneTexts(
                    List.of("메리 크리스마스! 🎅",
                            "크리스마스 잘 보내고 있어?",
                            "오늘 하루 따뜻했길 바라."),
                    List.of("메리 크리스마스예요! 🎅",
                            "크리스마스 잘 보내고 계세요?",
                            "오늘 하루 따뜻하셨길 바라요."));
            case NEW_YEARS_EVE -> new ToneTexts(
                    List.of("올해 마지막 날이네. 1년 동안 고마웠어.",
                            "올해 가장 기억에 남는 일은 뭐야?",
                            "올해도 수고 많았어. 내년에도 함께하자."),
                    List.of("올해 마지막 날이네요. 1년 동안 고마웠어요.",
                            "올해 가장 기억에 남는 일은 뭐예요?",
                            "올해도 수고 많으셨어요. 내년에도 함께해요."));
        };
    }
}
