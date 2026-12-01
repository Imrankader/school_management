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
        // Board Results cross-school sharing: owner school (existing school_id column, repurposed)
        // stays the source of truth; these are the new, independent "who else sees it" controls.
        ModuleJpa.addColumnIfMissing(dataSource, "board_results", "shared_with_all", "BOOLEAN DEFAULT FALSE");
        ModuleJpa.addColumnIfMissing(dataSource, "board_results", "shared_with_school_id", "BIGINT");
        // Marks "Section Subjects": which subjects each class + section studies (pre-selects the mark sheet columns).
        ModuleJpa.runIdempotentDdl(dataSource, "CREATE TABLE IF NOT EXISTS section_subjects ("
                + "id BIGSERIAL PRIMARY KEY, school_id BIGINT NOT NULL, class_name VARCHAR(50) NOT NULL, "
                + "section VARCHAR(50) NOT NULL, subject_id BIGINT NOT NULL)");
        ModuleJpa.runIdempotentDdl(dataSource, "CREATE UNIQUE INDEX IF NOT EXISTS ux_section_subjects "
                + "ON section_subjects (school_id, class_name, section, subject_id)");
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
