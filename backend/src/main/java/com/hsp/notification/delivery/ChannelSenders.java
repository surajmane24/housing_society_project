package com.hsp.notification.delivery;

import com.hsp.notification.api.Channel;
import com.hsp.notification.api.ChannelSender;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** The {@link ChannelSender} beans by Channel (recipe 2.3 step 7). Two senders for one Channel stop the start. */
@Component
public class ChannelSenders {

    private final Map<Channel, ChannelSender> byChannel = new EnumMap<>(Channel.class);

    public ChannelSenders(List<ChannelSender> senders) {
        for (ChannelSender s : senders) {
            if (s.channel() == Channel.IN_APP) {
                throw new IllegalStateException("The in-app Channel is the inbox; it has no sender");
            }
            if (byChannel.put(s.channel(), s) != null) {
                throw new IllegalStateException("Two senders for the Channel " + s.channel());
            }
        }
    }

    /** The status word of the Channel for the start-up line: {@code off} when it has no sender (AC-19.2). */
    public String statusOf(Channel channel) {
        ChannelSender s = byChannel.get(channel);
        return s == null ? "off" : s.statusText();
    }

    /** The sender of the Channel when it is set up on this server. */
    public Optional<ChannelSender> of(Channel channel) {
        ChannelSender s = byChannel.get(channel);
        return s != null && s.isSetUp() ? Optional.of(s) : Optional.empty();
    }
}
