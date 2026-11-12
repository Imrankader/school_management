package com.school.app.persistence;

import jakarta.persistence.EntityManagerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateProperties;
import org.springframework.boot.autoconfigure.orm.jpa.JpaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;

/** Persistence stack for the notification module: its own database, entities, repositories and transaction manager. */
@Configuration(proxyBeanMethods = false)
@EnableJpaRepositories(
        basePackages = "com.school.notification.repository",
        entityManagerFactoryRef = "notificationEntityManagerFactory",
        transactionManagerRef = "notificationTransactionManager")
public class NotificationPersistenceConfig {

    @Bean(name = "notificationDataSource", destroyMethod = "close")
    public DataSource notificationDataSource(Environment env) {
        return ModuleJpa.dataSource(env, "notification");
    }

    @Bean(name = "notificationEntityManagerFactory")
    public LocalContainerEntityManagerFactoryBean notificationEntityManagerFactory(
            @Qualifier("notificationDataSource") DataSource dataSource, JpaProperties jpa, HibernateProperties hibernate) {
        return ModuleJpa.entityManagerFactory(dataSource, "notification", "com.school.notification.entity", jpa, hibernate);
    }

    @Bean(name = "notificationTransactionManager")
    public PlatformTransactionManager notificationTransactionManager(
            @Qualifier("notificationEntityManagerFactory") EntityManagerFactory emf) {
        return ModuleJpa.transactionManager(emf);
    }
}
