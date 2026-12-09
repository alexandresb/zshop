package com.zshop.orderplacement.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@Configuration(proxyBeanMethods = false)
@EnableJpaAuditing//activation de l'audit JPA via annotations d'audit
public class JpaAuditingConfiguration {
}
