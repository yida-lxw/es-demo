package com.esdemo.common.utils;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Type;
import java.util.List;
import java.util.Map;

/**
 * Gson工具类，提供常用的JSON序列化/反序列化方法
 */
public class GsonUtils {

    private static final Logger logger = LoggerFactory.getLogger(GsonUtils.class);

    /**
     * 线程安全的Gson实例（紧凑输出）
     */
    private static final Gson GSON = new GsonBuilder()
            .disableHtmlEscaping()
            .create();

    /**
     * 线程安全的Gson实例（格式化输出）
     */
    private static final Gson GSON_PRETTY = new GsonBuilder()
            .disableHtmlEscaping()
            .setPrettyPrinting()
            .create();

    // ================================================================
    // 序列化（Object → JSON String）
    // ================================================================

    /**
     * 将对象序列化为JSON字符串（紧凑格式）
     *
     * @param obj 要序列化的对象
     * @return JSON字符串，obj为null时返回"null"
     */
    public static String toJson(Object obj) {
        return GSON.toJson(obj);
    }

    /**
     * 将对象序列化为JSON字符串（格式化输出，便于阅读）
     *
     * @param obj 要序列化的对象
     * @return 格式化的JSON字符串
     */
    public static String toJsonPretty(Object obj) {
        return GSON_PRETTY.toJson(obj);
    }

    /**
     * 将对象序列化为JsonElement
     *
     * @param obj 要序列化的对象
     * @return JsonElement
     */
    public static JsonElement toJsonTree(Object obj) {
        return GSON.toJsonTree(obj);
    }

    // ================================================================
    // 反序列化（JSON String → Object）
    // ================================================================

    /**
     * 将JSON字符串反序列化为指定类型的对象
     *
     * @param json  JSON字符串
     * @param clazz 目标类型
     * @return 反序列化后的对象，json为null或空时返回null
     */
    public static <T> T fromJson(String json, Class<T> clazz) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            return GSON.fromJson(json, clazz);
        } catch (Exception e) {
            logger.error("JSON反序列化失败，目标类型: {}, JSON: {}", clazz.getSimpleName(), json, e);
            throw e;
        }
    }

    /**
     * 将JSON字符串反序列化为指定类型（支持泛型）
     * <p>
     * 使用示例：
     * <pre>
     * List&lt;User&gt; users = GsonUtils.fromJson(json, new TypeToken&lt;List&lt;User&gt;&gt;(){});
     * Map&lt;String, User&gt; map = GsonUtils.fromJson(json, new TypeToken&lt;Map&lt;String, User&gt;&gt;(){});
     * </pre>
     *
     * @param json      JSON字符串
     * @param typeToken TypeToken描述的目标类型
     * @return 反序列化后的对象
     */
    public static <T> T fromJson(String json, TypeToken<T> typeToken) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            return GSON.fromJson(json, typeToken.getType());
        } catch (Exception e) {
            logger.error("JSON反序列化失败，目标类型: {}, JSON: {}", typeToken.getType(), json, e);
            throw e;
        }
    }

    /**
     * 将JSON字符串反序列化为指定类型（使用Type参数）
     *
     * @param json JSON字符串
     * @param type 目标Type
     * @return 反序列化后的对象
     */
    public static <T> T fromJson(String json, Type type) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            return GSON.fromJson(json, type);
        } catch (Exception e) {
            logger.error("JSON反序列化失败，目标类型: {}, JSON: {}", type, json, e);
            throw e;
        }
    }

    /**
     * 将JsonElement反序列化为指定类型的对象
     *
     * @param jsonElement JsonElement
     * @param clazz       目标类型
     * @return 反序列化后的对象
     */
    public static <T> T fromJsonTree(JsonElement jsonElement, Class<T> clazz) {
        if (jsonElement == null) {
            return null;
        }
        try {
            return GSON.fromJson(jsonElement, clazz);
        } catch (Exception e) {
            logger.error("JsonElement反序列化失败，目标类型: {}", clazz.getSimpleName(), e);
            throw e;
        }
    }

    // ================================================================
    // 常用快捷方法
    // ================================================================

    /**
     * 将JSON字符串转为List
     *
     * @param json  JSON字符串
     * @param clazz List中元素的类型
     * @return List对象
     */
    public static <T> List<T> toList(String json, Class<T> clazz) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        Type type = TypeToken.getParameterized(List.class, clazz).getType();
        try {
            return GSON.fromJson(json, type);
        } catch (Exception e) {
            logger.error("JSON转List失败，元素类型: {}", clazz.getSimpleName(), e);
            throw e;
        }
    }

    /**
     * 将JSON字符串转为Map（键为String）
     *
     * @param json       JSON字符串
     * @param valueClazz Map中value的类型
     * @return Map对象
     */
    public static <V> Map<String, V> toMap(String json, Class<V> valueClazz) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        Type type = TypeToken.getParameterized(Map.class, String.class, valueClazz).getType();
        try {
            return GSON.fromJson(json, type);
        } catch (Exception e) {
            logger.error("JSON转Map失败，value类型: {}", valueClazz.getSimpleName(), e);
            throw e;
        }
    }

    /**
     * 将JSON字符串转为Map&lt;String, Object&gt;
     *
     * @param json JSON字符串
     * @return Map对象
     */
    public static Map<String, Object> toMap(String json) {
        return toMap(json, Object.class);
    }

    // ================================================================
    // JsonElement操作
    // ================================================================

    /**
     * 将JSON字符串解析为JsonObject
     *
     * @param json JSON字符串
     * @return JsonObject，json不是合法JSON对象时抛异常
     */
    public static JsonObject parseJsonObject(String json) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            return JsonParser.parseString(json).getAsJsonObject();
        } catch (Exception e) {
            logger.error("JSON解析为JsonObject失败: {}", json, e);
            throw e;
        }
    }

    /**
     * 将JSON字符串解析为JsonElement
     *
     * @param json JSON字符串
     * @return JsonElement
     */
    public static JsonElement parseJson(String json) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            return JsonParser.parseString(json);
        } catch (Exception e) {
            logger.error("JSON解析失败: {}", json, e);
            throw e;
        }
    }

    /**
     * 从JsonObject中获取指定key的值，并反序列化为目标类型
     *
     * @param jsonObject JsonObject
     * @param key        键名
     * @param clazz      目标类型
     * @return 反序列化后的对象，key不存在时返回null
     */
    public static <T> T getFromJsonObject(JsonObject jsonObject, String key, Class<T> clazz) {
        if (jsonObject == null || !jsonObject.has(key)) {
            return null;
        }
        try {
            return GSON.fromJson(jsonObject.get(key), clazz);
        } catch (Exception e) {
            logger.error("JsonObject取值失败，key: {}, 目标类型: {}", key, clazz.getSimpleName(), e);
            throw e;
        }
    }

    // ================================================================
    // 获取Gson实例（供需要自定义配置的场景使用）
    // ================================================================

    /**
     * 获取紧凑格式的Gson实例
     *
     * @return Gson实例
     */
    public static Gson getGson() {
        return GSON;
    }

    /**
     * 获取格式化输出的Gson实例
     *
     * @return Gson实例
     */
    public static Gson getGsonPretty() {
        return GSON_PRETTY;
    }
}
