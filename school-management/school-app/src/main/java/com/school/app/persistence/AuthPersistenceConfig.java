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

/** Persistence stack for the auth module: its own database, entities, repositories and transaction manager. */
@Configuration(proxyBeanMethods = false)
@EnableJpaRepositories(
        basePackages = "com.school.auth.repository",
        entityManagerFactoryRef = "authEntityManagerFactory",
        transactionManagerRef = "authTransactionManager")
public class AuthPersistenceConfig {

    @Bean(name = "authDataSource", destroyMethod = "close")
    public DataSource authDataSource(Environment env) {
        DataSource dataSource = ModuleJpa.dataSource(env, "auth");
        // School theme colour: an optional column that must exist before Hibernate validates the schema.
        ModuleJpa.addColumnIfMissing(dataSource, "schools", "theme_color", "VARCHAR(7)");
        ModuleJpa.addColumnIfMissing(dataSource, "users", "status", "VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'");
        ModuleJpa.addColumnIfMissing(dataSource, "users", "designation", "VARCHAR(100)");
        ModuleJpa.runIdempotentDdl(dataSource, "CREATE TABLE IF NOT EXISTS management_permissions (" +
                "id BIGSERIAL PRIMARY KEY, user_id BIGINT NOT NULL, permission_key VARCHAR(60) NOT NULL, " +
                "allowed BOOLEAN NOT NULL DEFAULT false, " +
                "CONSTRAINT uq_mgmt_perm_user_key UNIQUE (user_id, permission_key))");
        // the owner (business) login: its own tables, only ever added to
        for (String sql : com.school.app.business.BusinessSchema.statements()) {
            ModuleJpa.runIdempotentDdl(dataSource, sql);
        }
        return dataSource;
    }

    @Bean(name = "authEntityManagerFactory")
    public LocalContainerEntityManagerFactoryBean authEntityManagerFactory(
            @Qualifier("authDataSource") DataSource dataSource, JpaProperties jpa, HibernateProperties hibernate) {
        return ModuleJpa.entityManagerFactory(dataSource, "auth", "com.school.auth.entity", jpa, hibernate);
    }

    @Bean(name = "authTransactionManager")
    public PlatformTransactionManager authTransactionManager(
            @Qualifier("authEntityManagerFactory") EntityManagerFactory emf) {
        return ModuleJpa.transactionManager(emf);
    }
}
