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

/** Persistence stack for the attendance module: its own database, entities, repositories and transaction manager. */
@Configuration(proxyBeanMethods = false)
@EnableJpaRepositories(
        basePackages = "com.school.attendance.repository",
        entityManagerFactoryRef = "attendanceEntityManagerFactory",
        transactionManagerRef = "attendanceTransactionManager")
public class AttendancePersistenceConfig {

    @Bean(name = "attendanceDataSource", destroyMethod = "close")
    public DataSource attendanceDataSource(Environment env) {
        return ModuleJpa.dataSource(env, "attendance");
    }

    @Bean(name = "attendanceEntityManagerFactory")
    public LocalContainerEntityManagerFactoryBean attendanceEntityManagerFactory(
            @Qualifier("attendanceDataSource") DataSource dataSource, JpaProperties jpa, HibernateProperties hibernate) {
        return ModuleJpa.entityManagerFactory(dataSource, "attendance", "com.school.attendance.entity", jpa, hibernate);
    }

    @Bean(name = "attendanceTransactionManager")
    public PlatformTransactionManager attendanceTransactionManager(
            @Qualifier("attendanceEntityManagerFactory") EntityManagerFactory emf) {
        return ModuleJpa.transactionManager(emf);
    }
}
