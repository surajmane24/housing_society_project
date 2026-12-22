package com.hsp.notification.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Design 5.7, R-1: how the answers of several phones make the one result of the Delivery (never twice to a phone that may have it). */
class PushChannelSenderTest {

    static final SendResult OK = SendResult.accepted();
    static final SendResult BUSY = SendResult.temporary(DeliveryReason.PROVIDER_BUSY);
    static final SendResult GONE = SendResult.permanent(DeliveryReason.DEVICE_NOT_REGISTERED);
    static final SendResult OFF = SendResult.permanent(DeliveryReason.NOT_SET_UP);
    static final SendResult UNKNOWN = SendResult.permanent(DeliveryReason.TIMEOUT);
    static final SendResult ERROR = SendResult.permanent(DeliveryReason.PROVIDER_ERROR);

    @Test
    void anyAcceptedPhoneMakesItSent() {
        assertThat(PushChannelSender.combine(List.of(BUSY, OK))).isEqualTo(OK);
        assertThat(PushChannelSender.combine(List.of(UNKNOWN, OK))).isEqualTo(OK);
        assertThat(PushChannelSender.combine(List.of(GONE, ERROR, OK))).isEqualTo(OK);
    }

    @Test
    void aPhoneThatMayHaveItBeatsABusyOne() {
        assertThat(PushChannelSender.combine(List.of(BUSY, UNKNOWN))).isEqualTo(UNKNOWN);
        assertThat(PushChannelSender.combine(List.of(ERROR, BUSY))).isEqualTo(ERROR);
        assertThat(PushChannelSender.combine(List.of(GONE, UNKNOWN))).isEqualTo(UNKNOWN);
    }

    @Test
    void goneOrOffPhonesWithBusyOnesAreTriedAgain() {
        assertThat(PushChannelSender.combine(List.of(GONE, BUSY))).isEqualTo(BUSY);
        assertThat(PushChannelSender.combine(List.of(OFF, BUSY))).isEqualTo(BUSY);
    }

    @Test
    void onlyGoneOrOffPhonesFailWithTheirReason() {
        assertThat(PushChannelSender.combine(List.of(GONE))).isEqualTo(GONE);
        assertThat(PushChannelSender.combine(List.of(GONE, OFF))).isEqualTo(GONE);
        assertThat(PushChannelSender.combine(List.of(OFF))).isEqualTo(OFF);
        assertThat(PushChannelSender.combine(List.of())).isEqualTo(SendResult.permanent(DeliveryReason.NO_DEVICE));
    }
}
