package com.hsp.common.limit;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.security.CurrentUser;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** The limits behind {@link RequestLimit}, made once from the settings. */
@Component
public class RequestLimits {

    private static final String TEXT = "error.RATE_LIMITED.requests";

    private final ActionLimiter limiter;
    private final Map<LimitedRequest, List<ActionLimit>> limits = new EnumMap<>(LimitedRequest.class);

    public RequestLimits(ActionLimiter limiter, LimitProperties properties) {
        this.limiter = limiter;
        for (LimitedRequest request : LimitedRequest.values()) {
            limits.put(request, limitsOf(request, properties.of(request.key())));
        }
    }

    private static List<ActionLimit> limitsOf(LimitedRequest request, LimitProperties.Figures f) {
        List<ActionLimit> out = new ArrayList<>();
        out.add(new ActionLimit(request.key(), request.action(), request.action() + "_NOTED", AuditAction.REQUEST_LIMIT_REACHED, f.person(), f.personWindow(),
                ActionLimit.Scope.PERSON, TEXT));
        if (f.society() != null) {
            out.add(new ActionLimit(request.key() + "-society", request.action(), request.action() + "_SOC_NOTED", AuditAction.REQUEST_LIMIT_REACHED, f.society(),
                    f.societyWindow(), ActionLimit.Scope.SOCIETY, TEXT));
        }
        return List.copyOf(out);
    }

    /** @throws com.hsp.common.error.HspException {@code RATE_LIMITED} when this person or his society has no place left */
    public void take(CurrentUser caller, LimitedRequest request) {
        limiter.takeAlone(caller.societyId(), caller.memberId(), limits.get(request));
    }
}
