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

/** Persistence stack for the academic module: its own database, entities, repositories and transaction manager. */
@Configuration(proxyBeanMethods = false)
@EnableJpaRepositories(
        basePackages = "com.school.academic.repository",
        entityManagerFactoryRef = "academicEntityManagerFactory",
        transactionManagerRef = "academicTransactionManager")
public class AcademicPersistenceConfig {

    @Bean(name = "academicDataSource", destroyMethod = "close")
    public DataSource academicDataSource(Environment env) {
        DataSource dataSource = ModuleJpa.dataSource(env, "academic");
        // Daily Schedule "Session": an optional column that must exist before Hibernate validates the schema.
        ModuleJpa.addColumnIfMissing(dataSource, "class_schedule", "session_name", "VARCHAR(100)");
        return dataSource;
    }

    @Bean(name = "academicEntityManagerFactory")
    public LocalContainerEntityManagerFactoryBean academicEntityManagerFactory(
            @Qualifier("academicDataSource") DataSource dataSource, JpaProperties jpa, HibernateProperties hibernate) {
        return ModuleJpa.entityManagerFactory(dataSource, "academic", "com.school.academic.entity", jpa, hibernate);
    }

    @Bean(name = "academicTransactionManager")
    public PlatformTransactionManager academicTransactionManager(
            @Qualifier("academicEntityManagerFactory") EntityManagerFactory emf) {
        return ModuleJpa.transactionManager(emf);
    }
}
