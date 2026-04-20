package com.bluefoxhost.events;

import net.dv8tion.jda.api.events.RawGatewayEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.utils.data.DataObject;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ReplyContextTracker extends ListenerAdapter {
    private static final long TTL_MS = 5L * 60L * 1000L;
    private static final int MAX_ENTRIES = 10_000;
    private static final Map<Long, ReplyContext> CONTEXT_BY_INTERACTION_ID = new ConcurrentHashMap<>();

    @Override
    public void onRawGateway(RawGatewayEvent event) {
        if (!"INTERACTION_CREATE".equals(event.getType())) {
            return;
        }
        DataObject payload = event.getPayload();
        long interactionId = payload.getUnsignedLong("id", 0L);
        if (interactionId <= 0L) {
            return;
        }

        ReplyContext context = extractReplyContext(payload);
        if (context == null) {
            return;
        }

        CONTEXT_BY_INTERACTION_ID.put(interactionId, context);
        if (CONTEXT_BY_INTERACTION_ID.size() > MAX_ENTRIES) {
            prune(System.currentTimeMillis());
        }
    }

    public static ReplyContext consume(long interactionId) {
        if (interactionId <= 0L) {
            return null;
        }
        ReplyContext context = CONTEXT_BY_INTERACTION_ID.remove(interactionId);
        if (context == null) {
            return null;
        }
        if ((System.currentTimeMillis() - context.getCapturedAtMs()) > TTL_MS) {
            return null;
        }
        return context;
    }

    private static ReplyContext extractReplyContext(DataObject payload) {
        long channelId = payload.getUnsignedLong("channel_id", 0L);
        long messageId = 0L;

        DataObject messageReference = payload.optObject("message_reference").orElse(null);
        if (messageReference != null) {
            messageId = messageReference.getUnsignedLong("message_id", 0L);
        }

        DataObject message = payload.optObject("message").orElse(null);
        if (message != null) {
            if (channelId <= 0L) {
                channelId = message.getUnsignedLong("channel_id", 0L);
            }
            if (messageId <= 0L) {
                DataObject nestedRef = message.optObject("message_reference").orElse(null);
                if (nestedRef != null) {
                    messageId = nestedRef.getUnsignedLong("message_id", 0L);
                }
            }
        }

        DataObject data = payload.optObject("data").orElse(null);
        if (data != null && messageId <= 0L) {
            long targetId = data.getUnsignedLong("target_id", 0L);
            if (targetId > 0L) {
                messageId = targetId;
            }
        }

        if (messageId <= 0L || channelId <= 0L) {
            return null;
        }
        return new ReplyContext(channelId, messageId, System.currentTimeMillis());
    }

    private static void prune(long now) {
        for (Map.Entry<Long, ReplyContext> entry : CONTEXT_BY_INTERACTION_ID.entrySet()) {
            ReplyContext context = entry.getValue();
            if (context == null || (now - context.getCapturedAtMs()) > TTL_MS) {
                CONTEXT_BY_INTERACTION_ID.remove(entry.getKey());
            }
        }
    }

    public static final class ReplyContext {
        private final long channelId;
        private final long messageId;
        private final long capturedAtMs;

        public ReplyContext(long channelId, long messageId, long capturedAtMs) {
            this.channelId = channelId;
            this.messageId = messageId;
            this.capturedAtMs = capturedAtMs;
        }

        public long getChannelId() {
            return channelId;
        }

        public long getMessageId() {
            return messageId;
        }

        public long getCapturedAtMs() {
            return capturedAtMs;
        }
    }
}
