package com.urs.spellit.websocket.utils;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;

@Component
@RequiredArgsConstructor
public class MyParser {
    // 기존 메시지 형식(필드 순서, 미정의 필드 거부 등)을 유지
    private final JsonMapper mapper = JsonMapper.builderWithJackson2Defaults().build();

    public Object getBackData(JsonElement data) {
        try{
            Object res = mapper.readValue(data.toString(), Object.class);
            return res;
        }catch (Exception e) {
            return null;
        }
    }
    public String getString(String key, JsonElement json) {
        JsonElement jsonElement = json.getAsJsonObject().get(key);
        if(jsonElement == null) {
            return null;
        }
        return jsonElement.getAsString();
    }
    public boolean getBoolean(String key, JsonElement json) {
        JsonElement jsonElement = json.getAsJsonObject().get(key);
        if(jsonElement == null || jsonElement.isJsonNull()) {
            return false;
        }
        return jsonElement.getAsBoolean();
    }
    public long getLong(String key, JsonElement json) {
        JsonElement jsonElement = json.getAsJsonObject().get(key);
        if(jsonElement == null || jsonElement.isJsonNull()) {
            return 0;
        }
        return jsonElement.getAsLong();
    }
    public <T> T getObject(String key, JsonElement json, Class<T> type) {
        JsonElement jsonElement = json.getAsJsonObject().get(key);
        return mapper.readValue(jsonElement.toString(), type);
    }
    public <T> List<T> getList(String key, JsonElement json, Class<T> type) {
        List<T> list = new ArrayList<>();
        JsonArray jsonArray = json.getAsJsonObject().get(key).getAsJsonArray();
        if(jsonArray.isJsonNull()) return list;
        for(int i = 0; i < jsonArray.size(); i++) {
            list.add(mapper.readValue(jsonArray.get(i).toString(), type));
        }
        return list;
    }
}
