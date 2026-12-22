package com.hsp.notification.delivery;

import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import java.io.IOException;
import java.net.ConnectException;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.channels.UnresolvedAddressException;
import java.nio.charset.StandardCharsets;
import java.util.function.BiFunction;

/**
 * The one HTTP call of a push provider (FCM, APNs) and the rule for failures without an answer (design 5.7, R-1): the connection could
 * not be opened → temporary {@code NO_CONNECTION} (nothing was sent); no answer in time, or the connection broke after the request went
 * out → permanent {@code TIMEOUT} / {@code PROVIDER_ERROR}, because the provider may have taken it and it must never reach the phone
 * twice. Never logs anything.
 */
final class PushHttp {

    private PushHttp() {}

    /** Sends the request; an answer goes to {@code answer(status, body)}, a failure without an answer is mapped here. */
    static SendResult call(HttpClient http, HttpRequest request, BiFunction<Integer, String, SendResult> answer) {
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpConnectTimeoutException | ConnectException | UnresolvedAddressException e) {
            return SendResult.temporary(DeliveryReason.NO_CONNECTION);
        } catch (HttpTimeoutException e) {
            return SendResult.permanent(DeliveryReason.TIMEOUT);
        } catch (IOException e) {
            return connectFailure(e) ? SendResult.temporary(DeliveryReason.NO_CONNECTION) : SendResult.permanent(DeliveryReason.PROVIDER_ERROR);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return SendResult.permanent(DeliveryReason.TIMEOUT);
        }
        return answer.apply(response.statusCode(), response.body());
    }

    /** A failure before anything was sent (the connection could not be opened). */
    static boolean connectFailure(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof ConnectException || t instanceof HttpConnectTimeoutException || t instanceof UnresolvedAddressException) {
                return true;
            }
        }
        return false;
    }
}
