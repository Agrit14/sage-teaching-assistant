package com.sage.teachingassistant.research.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Broadcasts real-time research progress updates over Server-Sent Events (SSE).
 */
@Component
public class ResearchProgressPublisher {

    private static final Logger log = LoggerFactory.getLogger(ResearchProgressPublisher.class);
    private final Map<String, List<SseEmitter>> emittersByTask = new ConcurrentHashMap<>();

    public SseEmitter subscribe(String researchId) {
        SseEmitter emitter = new SseEmitter(600_000L); // 10 minutes
        emittersByTask.computeIfAbsent(researchId, k -> new CopyOnWriteArrayList<>()).add(emitter);

        emitter.onCompletion(() -> remove(researchId, emitter));
        emitter.onTimeout(() -> remove(researchId, emitter));
        emitter.onError(e -> remove(researchId, emitter));
        return emitter;
    }

    public void publish(String researchId, String eventName, Object payload) {
        List<SseEmitter> emitters = emittersByTask.get(researchId);
        if (emitters == null || emitters.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name(eventName).data(payload));
            } catch (IOException | IllegalStateException e) {
                remove(researchId, emitter);
                log.debug("Removed disconnected SSE emitter for research {}: {}", researchId, e.getMessage());
            }
        }
    }

    public void complete(String researchId) {
        List<SseEmitter> emitters = emittersByTask.remove(researchId);
        if (emitters != null) {
            for (SseEmitter emitter : emitters) {
                try {
                    emitter.complete();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private void remove(String researchId, SseEmitter emitter) {
        List<SseEmitter> emitters = emittersByTask.get(researchId);
        if (emitters != null) {
            emitters.remove(emitter);
            if (emitters.isEmpty()) {
                emittersByTask.remove(researchId);
            }
        }
    }
}
