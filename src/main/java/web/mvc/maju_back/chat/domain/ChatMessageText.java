package web.mvc.maju_back.chat.domain;

import web.mvc.maju_back.image.domain.Image;

/**
 * 메시지를 AI·문맥용 글로 바꿉니다. AI는 사진을 볼 수 없어서 사진(IMAGE) 메시지는 사진 이야기를 글로 풀어 줍니다.
 * 사진 행을 읽으므로 트랜잭션 안에서 부릅니다.
 */
public final class ChatMessageText {

    private static final String PHOTO_LABEL = "[추억 앨범 사진]";
    private static final String DELETED_PHOTO_LABEL = "[추억 앨범 사진(지금은 지운 사진)]";

    private ChatMessageText() {
    }

    /** 방금 보낸 질문 글. IMAGE면 사진 이야기와 함께, 지어내지 말라는 지시를 붙입니다. */
    public static String forQuestion(ChatMessage message) {
        if (!isImage(message)) {
            return message.getContent();
        }
        String caption = caption(message.getImage());
        StringBuilder text = new StringBuilder("(사용자가 추억 앨범 사진을 보냈다. 너는 사진을 직접 볼 수 없다. ");
        if (caption == null) {
            text.append("사진 이야기는 적혀 있지 않다. 사진에 무엇이 있는지 지어내지 말고 어떤 사진인지 물어봐라.)");
        } else {
            text.append("사진 이야기를 바탕으로 그때를 떠올리며 답하고, 사진 이야기에 없는 내용은 지어내지 마라.)\n사진 이야기: ")
                    .append(caption);
        }
        appendWords(text, message.getContent(), "\n");
        return text.toString();
    }

    /** 최근 대화·대화 묶음에 넣을 한 줄. TEXT는 내용 그대로, IMAGE는 "[추억 앨범 사진] 사진 이야기: …"입니다. */
    public static String forHistory(ChatMessage message) {
        if (!isImage(message)) {
            return message.getContent();
        }
        Image image = message.getImage();
        if (image == null || image.getDeletedAt() != null) {
            StringBuilder text = new StringBuilder(DELETED_PHOTO_LABEL);
            appendWords(text, message.getContent(), " / ");
            return text.toString();
        }
        String caption = caption(image);
        StringBuilder text = new StringBuilder(PHOTO_LABEL);
        if (caption != null) {
            text.append(" 사진 이야기: ").append(caption);
        }
        appendWords(text, message.getContent(), " / ");
        return text.toString();
    }

    private static boolean isImage(ChatMessage message) {
        return "IMAGE".equals(message.getMessageType());
    }

    // 사진 이야기가 비었으면 null
    private static String caption(Image image) {
        if (image == null || image.getCaption() == null || image.getCaption().isBlank()) {
            return null;
        }
        return image.getCaption();
    }

    // 사진과 함께 보낸 말이 있으면 덧붙인다.
    private static void appendWords(StringBuilder text, String words, String separator) {
        if (words != null && !words.isBlank()) {
            text.append(separator).append("함께 보낸 말: ").append(words);
        }
    }
}
