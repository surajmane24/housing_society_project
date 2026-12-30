package com.hsp.notification.email;

import com.hsp.auth.service.LoginCodePlaces;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** The mail places of a login code, taken from the {@link MailBudget} (F-025 design 5.4). Always a bean, whichever sender is set up. */
@Component
public class MailLoginCodePlaces implements LoginCodePlaces {

    private final MailBudget budget;

    public MailLoginCodePlaces(MailBudget budget) {
        this.budget = budget;
    }

    @Override
    public Result take(String mailHash, UUID societyId, boolean known) {
        return switch (budget.takeForLoginCode(mailHash, societyId, known)) {
            case TAKEN -> Result.TAKEN;
            case ADDRESS_LIMIT -> Result.ADDRESS_LIMIT;
            case SOCIETY_LIMIT -> Result.SOCIETY_LIMIT;
            case INSTALLATION_LIMIT -> Result.INSTALLATION_LIMIT;
        };
    }
}
