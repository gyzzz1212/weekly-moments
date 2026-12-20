package cn.weeklymoments.guard;

import android.content.Context;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

final class KnowledgeDeck {
    private final JSONObject intro, curriculum;
    private final JSONArray introCards, curriculumCards;

    KnowledgeDeck(Context context) {
        try {
            intro = read(context,"knowledge/cards.json");
            curriculum = read(context,"knowledge/curriculum.json");
            introCards = intro.getJSONArray("cards");
            curriculumCards = curriculum.getJSONArray("cards");
        } catch (IOException | JSONException ex) {
            throw new IllegalStateException("本机知识卡片读取失败",ex);
        }
    }

    private static JSONObject read(Context context, String path) throws IOException, JSONException {
        try (InputStream input = context.getAssets().open(path); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer,0,count);
            return new JSONObject(new String(output.toByteArray(), StandardCharsets.UTF_8));
        }
    }

    JSONObject card(RoutineData routine, java.time.LocalDate date, int day, int slot) {
        if (day >= 0) return curriculumCards.optJSONObject(day*3+slot);
        return introCards.optJSONObject(RoutineEngine.cardIndex(routine,date,slot,introCards.length()));
    }

    JSONObject source(JSONObject card, boolean original) {
        return (original ? intro : curriculum).optJSONObject("sources").optJSONObject(card.optString("source"));
    }
}
