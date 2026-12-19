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

/** Persistence stack for the fee module: its own database, entities, repositories and transaction manager. */
@Configuration(proxyBeanMethods = false)
@EnableJpaRepositories(
        basePackages = "com.school.fee.repository",
        entityManagerFactoryRef = "feeEntityManagerFactory",
        transactionManagerRef = "feeTransactionManager")
public class FeePersistenceConfig {

    @Bean(name = "feeDataSource", destroyMethod = "close")
    public DataSource feeDataSource(Environment env) {
        return ModuleJpa.dataSource(env, "fee");
    }

    @Bean(name = "feeEntityManagerFactory")
    public LocalContainerEntityManagerFactoryBean feeEntityManagerFactory(
            @Qualifier("feeDataSource") DataSource dataSource, JpaProperties jpa, HibernateProperties hibernate) {
        return ModuleJpa.entityManagerFactory(dataSource, "fee", "com.school.fee.entity", jpa, hibernate);
    }

    @Bean(name = "feeTransactionManager")
    public PlatformTransactionManager feeTransactionManager(
            @Qualifier("feeEntityManagerFactory") EntityManagerFactory emf) {
        return ModuleJpa.transactionManager(emf);
    }
}
