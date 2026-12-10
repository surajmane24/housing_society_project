package com.hsp.common.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code hsp.security.public-paths}: paths that need no login. Set per profile; production = health only. */
@ConfigurationProperties("hsp.security")
public record HspSecurityProperties(List<String> publicPaths) {
    public HspSecurityProperties {
        publicPaths = publicPaths == null ? List.of() : List.copyOf(publicPaths);
    }
}
