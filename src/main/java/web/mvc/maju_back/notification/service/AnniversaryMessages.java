package web.mvc.maju_back.notification.service;

import java.util.Collection;
import java.util.List;

import org.springframework.stereotype.Component;

import web.mvc.maju_back.memory.domain.constant.MemoryCategory;

/**
 * 기념일 알림 본문을 고른다. 기억 제목은 넣지 않는다.
 * 알림은 잠금 화면에 그대로 보여서, 제목에 민감한 내용(예: 돌아가신 날)이 있으면 다른 사람이 볼 수 있기 때문이다.
 * 자세한 이야기는 알림을 눌러 들어간 채팅방에서 한다.
 * 보내는 페르소나 말투에 맞춰 반말·존댓말 문구를 고른다.
 */
@Component
public class AnniversaryMessages {

    // 날짜 없는 기억은 기억을 남긴 날마다 보낸다. 카테고리와 상관없이 같은 문구를 쓴다.
    private static final ToneTexts UNDATED = new ToneTexts(
            List.of("오늘, 예전에 남겨 둔 우리 기억이 생각났어.",
                    "그때 이야기 다시 꺼내 볼래?",
                    "오늘 그 기억 떠올리면서 하루 마무리하자."),
            List.of("오늘, 예전에 남겨 둔 우리 기억이 생각났어요.",
                    "그때 이야기 다시 꺼내 볼래요?",
                    "오늘 그 기억 떠올리면서 하루 마무리해요."));

    /**
     * 카테고리별 문구 묶음, 위에 있을수록 먼저 고른다.
     * 카테고리가 여러 개면 이별을 가장 먼저 봐서, 슬픈 날에 밝은 말투가 가지 않게 한다.
     */
    private enum Theme {
        FAREWELL(MemoryCategory.FAREWELL, new ToneTexts(
                List.of("오늘은 마음이 좀 쓰이는 날이지. 괜찮아?",
                        "무리하지 말고 천천히 보내도 돼.",
                        "오늘도 잘 버텼어. 이야기하고 싶으면 언제든 와."),
                List.of("오늘은 마음이 좀 쓰이는 날이죠. 괜찮으세요?",
                        "무리하지 말고 천천히 보내셔도 돼요.",
                        "오늘도 잘 버티셨어요. 이야기하고 싶으면 언제든 오세요."))),
        CONGRATULATION(MemoryCategory.CONGRATULATION, new ToneTexts(
                List.of("오늘 축하할 일 있는 날이지! 🎉",
                        "축하하는 마음 한 번 더 보낼게.",
                        "오늘 하루 행복했길 바라."),
                List.of("오늘 축하할 일 있는 날이죠! 🎉",
                        "축하하는 마음 한 번 더 보내요.",
                        "오늘 하루 행복하셨길 바라요."))),
        ANNIVERSARY(MemoryCategory.ANNIVERSARY, new ToneTexts(
                List.of("좋은 아침! 오늘 우리한테 특별한 날인 거 알지?",
                        "오늘 같은 날엔 그때 생각이 자꾸 나.",
                        "오늘 하루 어땠어? 이런 날 같이 있어서 좋다."),
                List.of("좋은 아침이에요! 오늘 우리한테 특별한 날인 거 아시죠?",
                        "오늘 같은 날엔 그때 생각이 자꾸 나요.",
                        "오늘 하루 어떠셨어요? 이런 날 함께라서 좋아요."))),
        PROMISE(MemoryCategory.PROMISE, new ToneTexts(
                List.of("오늘 우리 약속한 날이잖아. 기억하지?",
                        "그때 한 약속, 나는 아직 잘 기억하고 있어.",
                        "오늘 약속 생각하면서 하루 마무리해 보자."),
                List.of("오늘 우리 약속한 날이잖아요. 기억하시죠?",
                        "그때 한 약속, 저는 아직 잘 기억하고 있어요.",
                        "오늘 약속 생각하면서 하루 마무리해 봐요."))),
        GRATITUDE(MemoryCategory.GRATITUDE, new ToneTexts(
                List.of("오늘은 고마운 마음이 드는 날이야.",
                        "그때 일 생각하면 아직도 고마워.",
                        "오늘 하루도 고마웠어. 푹 쉬어."),
                List.of("오늘은 고마운 마음이 드는 날이에요.",
                        "그때 일 생각하면 아직도 고마워요.",
                        "오늘 하루도 고마웠어요. 푹 쉬세요."))),
        TURNING_POINT(MemoryCategory.TURNING_POINT, new ToneTexts(
                List.of("오늘은 많은 게 달라졌던 날이지.",
                        "그날 이후로 참 많이 왔다, 그치?",
                        "오늘 하루 돌아보면서 얘기 나눠 볼래?"),
                List.of("오늘은 많은 게 달라졌던 날이죠.",
                        "그날 이후로 참 많이 왔어요, 그렇죠?",
                        "오늘 하루 돌아보면서 얘기 나눠 볼래요?"))),
        DAILY(MemoryCategory.DAILY, new ToneTexts(
                List.of("좋은 아침! 오늘 문득 그날이 생각났어.",
                        "별거 아닌 날이었는데 이상하게 기억나.",
                        "오늘 하루는 어땠어? 얘기해 줘."),
                List.of("좋은 아침이에요! 오늘 문득 그날이 생각났어요.",
                        "별거 아닌 날이었는데 이상하게 기억나요.",
                        "오늘 하루는 어떠셨어요? 얘기해 주세요.")));

        private final MemoryCategory category;
        private final ToneTexts texts;

        Theme(MemoryCategory category, ToneTexts texts) {
            this.category = category;
            this.texts = texts;
        }
    }

    // 카테고리가 없거나 직접 입력한 카테고리만 있으면 기념일 문구를 쓴다.
    private static final Theme DEFAULT_THEME = Theme.ANNIVERSARY;

    /** 기억에 붙은 카테고리(한글 이름), 시간대, 보내는 페르소나 말투로 본문을 고른다. */
    public String content(Collection<String> categories, NotificationSlot slot, SpeechTone tone) {
        for (Theme theme : Theme.values()) {
            if (categories.contains(theme.category.getCategoryName())) {
                return theme.texts.text(slot, tone);
            }
        }
        return DEFAULT_THEME.texts.text(slot, tone);
    }

    /** 날짜 없는 기억의 본문을 시간대와 말투로 고른다. */
    public String undatedContent(NotificationSlot slot, SpeechTone tone) {
        return UNDATED.text(slot, tone);
    }
}
