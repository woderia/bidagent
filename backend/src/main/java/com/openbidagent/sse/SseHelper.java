package com.openbidagent.sse;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;

/**
 * SSE 格式工具，实现与 Python 版完全兼容的 SSE 事件格式。
 */
@Slf4j
public class SseHelper {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * 创建标准 SSE Emitter。
     */
    public static SseEmitter createEmitter(long timeoutMs) {
        return new SseEmitter(timeoutMs);
    }

    /**
     * 输出增量文本块: {"chunk":"..."}
     */
    public static void sendChunk(SseEmitter emitter, String chunk) throws IOException {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("chunk", chunk);
        sendEvent(emitter, node);
    }

    /**
     * 输出进度事件: {"type":"progress","message":"..."}
     */
    public static void sendProgress(SseEmitter emitter, String message) throws IOException {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("type", "progress");
        node.put("message", message);
        sendEvent(emitter, node);
    }

    /**
     * 输出结果事件: {"type":"result", ...payload}
     */
    public static void sendResult(SseEmitter emitter, Map<String, Object> payload) throws IOException {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("type", "result");
        payload.forEach((key, value) -> node.set(key, MAPPER.valueToTree(value)));
        sendEvent(emitter, node);
    }

    /**
     * 输出错误事件: {"error":true,"message":"..."}
     */
    public static void sendError(SseEmitter emitter, String message) throws IOException {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("error", true);
        node.put("message", message);
        sendEvent(emitter, node);
    }

    /**
     * 输出结束标记: [DONE]
     */
    public static void sendDone(SseEmitter emitter) throws IOException {
        emitter.send(SseEmitter.event().data("[DONE]"));
        emitter.complete();
    }

    /**
     * 发送任意 JSON data 事件。
     */
    private static void sendEvent(SseEmitter emitter, Object data) throws IOException {
        String json = MAPPER.writeValueAsString(data);
        emitter.send(SseEmitter.event().data(json));
    }

    /**
     * 安全发送 - 捕获异常并记录日志。
     */
    public static boolean safeSendChunk(SseEmitter emitter, String chunk) {
        try {
            sendChunk(emitter, chunk);
            return true;
        } catch (Exception e) {
            log.debug("SSE chunk 发送失败: {}", e.getMessage());
            return false;
        }
    }

    public static boolean safeSendProgress(SseEmitter emitter, String message) {
        try {
            sendProgress(emitter, message);
            return true;
        } catch (Exception e) {
            log.debug("SSE progress 发送失败: {}", e.getMessage());
            return false;
        }
    }

    public static boolean safeSendResult(SseEmitter emitter, Map<String, Object> payload) {
        try {
            sendResult(emitter, payload);
            return true;
        } catch (Exception e) {
            log.debug("SSE result 发送失败: {}", e.getMessage());
            return false;
        }
    }

    public static boolean safeSendError(SseEmitter emitter, String message) {
        try {
            sendError(emitter, message);
            return true;
        } catch (Exception e) {
            log.debug("SSE error 发送失败: {}", e.getMessage());
            return false;
        }
    }

    public static void safeSendDone(SseEmitter emitter) {
        try {
            sendDone(emitter);
        } catch (Exception e) {
            log.debug("SSE done 发送失败: {}", e.getMessage());
        }
    }
}
