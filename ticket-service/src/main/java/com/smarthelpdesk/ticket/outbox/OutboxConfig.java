package com.smarthelpdesk.ticket.outbox;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling   // turns on @Scheduled; the relay is the only user (and only exists when outbox.relay.enabled)
@EnableConfigurationProperties(OutboxProperties.class)
class OutboxConfig {
}
