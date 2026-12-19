package com.school.app.persistence;

import org.springframework.boot.autoconfigure.orm.jpa.HibernateProperties;
import org.springframework.boot.autoconfigure.orm.jpa.JpaProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Boot's JPA auto-configuration backs off when there is more than one DataSource, and that is also what normally
 * registers these two property holders. Register them here so spring.jpa.* binds exactly as before.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({JpaProperties.class, HibernateProperties.class})
public class PersistenceCommonConfig {
}
