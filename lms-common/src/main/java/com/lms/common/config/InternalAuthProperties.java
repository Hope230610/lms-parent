package com.lms.common.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "internal.auth")
public class InternalAuthProperties {

    private boolean enabled = true;

    private String serviceName;

    private String secret;

    private long maxSkewSeconds = 300;
}
