package com.datasync.organization;

import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

@Component
public class InvitationDelivery {
    private final boolean development;

    public InvitationDelivery(Environment environment) {
        development = environment.acceptsProfiles(Profiles.of("dev"));
    }

    public String developmentToken(String token) {
        return development ? token : null;
    }
}
