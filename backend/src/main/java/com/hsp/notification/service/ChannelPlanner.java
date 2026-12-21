package com.hsp.notification.service;

import com.hsp.notification.api.Channel;
import com.hsp.notification.api.ChannelSender;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.DeliveryStatus;
import com.hsp.notification.api.NotificationCategory;
import com.hsp.notification.api.Priority;
import com.hsp.notification.api.Recipient;
import com.hsp.notification.delivery.ChannelSenders;
import com.hsp.notification.entity.Preference;
import com.hsp.notification.repository.PreferenceRepository;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Design 5.4 "At creation": the status of each external Delivery when its Notification is made; the first matching check wins.
 * Quiet hours ({@code HELD}) are the last step ({@link #quietHoursHold}, slice C T-C4).
 */
@Component
public class ChannelPlanner {

    /** {@code nextAttemptAt} is set for a waiting status, {@code reason} for {@code SKIPPED}. */
    public record Plan(DeliveryStatus status, DeliveryReason reason, Instant nextAttemptAt) {

        static Plan skipped(DeliveryReason reason) {
            return new Plan(DeliveryStatus.SKIPPED, reason, null);
        }
    }

    /** The Preferences switched Off by members of one request, for one Category (absent row = the Category's default). */
    public record Switches(String category, Set<String> off, Set<String> on) {

        boolean isOff(UUID member, Channel channel, boolean defaultOn) {
            String key = member + ":" + channel;
            return off.contains(key) || (!defaultOn && !on.contains(key));
        }
    }

    private final ChannelSenders senders;
    private final PreferenceRepository preferences;
    private com.hsp.notification.delivery.QuietHours quietHours;

    public ChannelPlanner(ChannelSenders senders, PreferenceRepository preferences) {
        this.senders = senders;
        this.preferences = preferences;
    }

    /** One query for all Recipients of a request. */
    public Switches switches(String category, Collection<UUID> members) {
        Set<String> off = new HashSet<>();
        Set<String> on = new HashSet<>();
        if (!members.isEmpty()) {
            for (Preference p : preferences.findByMemberIdInAndCategory(members, category)) {
                (p.isEnabled() ? on : off).add(p.getMemberId() + ":" + p.getChannel());
            }
        }
        return new Switches(category, off, on);
    }

    public Plan plan(Channel channel, NotificationCategory category, Priority priority, Recipient recipient, Switches switches, Instant at) {
        Optional<ChannelSender> sender = senders.of(channel);
        if (sender.isEmpty()) {
            return Plan.skipped(DeliveryReason.NOT_SET_UP);
        }
        boolean urgentPush = channel == Channel.PUSH && priority == Priority.URGENT;
        if (!category.mandatory() && !urgentPush && switches.isOff(recipient.memberId(), channel, category.defaultOn())) {
            return Plan.skipped(DeliveryReason.OFF_BY_YOU);
        }
        if (channel == Channel.EMAIL && !recipient.emailConfirmed()) {
            return Plan.skipped(DeliveryReason.NO_CONFIRMED_EMAIL);
        }
        Optional<DeliveryReason> unreachable = sender.get().unreachable(recipient.memberId());
        if (unreachable.isPresent()) {
            return Plan.skipped(unreachable.get());
        }
        Optional<Plan> quiet = quietHoursHold(channel, category, priority, at);
        if (quiet.isPresent()) {
            return quiet.get();
        }
        return new Plan(DeliveryStatus.QUEUED, null, at);
    }

    /**
     * T-C4 step "quiet hours" (AC-10.1, BR-11, trap 11): a Normal push that would go out between 22:00 and 07:00 India time is HELD until
     * the next 07:00. Not held: Urgent pushes (AC-10.2), the Category "Account" (e-mail code, test message, AC-12.1), e-mail and the inbox.
     */
    Optional<Plan> quietHoursHold(Channel channel, NotificationCategory category, Priority priority, Instant at) {
        if (channel != Channel.PUSH || priority == Priority.URGENT || com.hsp.notification.api.Categories.ACCOUNT.equals(category.code())) {
            return Optional.empty();
        }
        return quietHours.holdUntil(at).map(until -> new Plan(DeliveryStatus.HELD, null, until));
    }

    /** T-C4 (slice C): set by Spring; a setter so the quiet-hours step stays apart from the constructor (slice D adds Preferences there). */
    @org.springframework.beans.factory.annotation.Autowired
    void setQuietHours(com.hsp.notification.delivery.QuietHours quietHours) {
        this.quietHours = quietHours;
    }
}
