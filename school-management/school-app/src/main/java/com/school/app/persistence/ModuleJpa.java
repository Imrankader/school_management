package com.school.app.persistence;

import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateProperties;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateSettings;
import org.springframework.boot.autoconfigure.orm.jpa.JpaProperties;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;

import javax.sql.DataSource;
import java.util.HashMap;
import java.util.Map;

/**
 * Shared plumbing for the six per-module persistence stacks (DataSource, EntityManagerFactory,
 * TransactionManager). Everything is built from the same {@code spring.datasource.*} and
 * {@code spring.jpa.*} properties the six services used before, so environment variables such as
 * DB_USERNAME, DB_PASSWORD or SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE keep working unchanged.
 * Only the JDBC URL is per module: {@code school.databases.<module>.url} (AUTH_DB_URL, ...).
 *
 * There is intentionally NO @Primary DataSource / EntityManagerFactory / TransactionManager: anything
 * that forgets to name its module fails loudly instead of silently talking to the wrong database.
 */
final class ModuleJpa {

    private ModuleJpa() {
    }

    static HikariDataSource dataSource(Environment env, String module) {
        Binder binder = Binder.get(env);
        DataSourceProperties props = binder.bind("spring.datasource", DataSourceProperties.class)
                .orElseGet(DataSourceProperties::new);
        props.setUrl(env.getRequiredProperty("school.databases." + module + ".url"));
        HikariDataSource dataSource = props.initializeDataSourceBuilder().type(HikariDataSource.class).build();
        binder.bind("spring.datasource.hikari", Bindable.ofInstance(dataSource));
        dataSource.setPoolName("hikari-" + module);
        return dataSource;
    }

    /**
     * The monolith validates the schema at start-up and never alters it, so a new OPTIONAL column the entities
     * now map has to exist before validation. This adds one, once: nullable, no default, repeatable, so it is
     * instant, safe on a live table, and harmless to the previous version (which simply ignores the column).
     * A failure is logged, not thrown: start-up validation then names the real problem.
     */
    static void addColumnIfMissing(DataSource dataSource, String table, String column, String type) {
        String sql = "ALTER TABLE IF EXISTS " + table + " ADD COLUMN IF NOT EXISTS " + column + " " + type;
        try (java.sql.Connection conn = dataSource.getConnection(); java.sql.Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
        } catch (java.sql.SQLException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(ModuleJpa.class).warn("Could not run '{}' (start-up validation will report it): {}", sql, e.getMessage());
        }
    }

    /**
     * Same idea for a NEW table: runs one idempotent "CREATE ... IF NOT EXISTS" statement before validation.
     * A new table is invisible to the previous version, so rolling back stays safe.
     * A failure is logged, not thrown: start-up validation then names the real problem.
     */
    static void runIdempotentDdl(DataSource dataSource, String sql) {
        try (java.sql.Connection conn = dataSource.getConnection(); java.sql.Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
        } catch (java.sql.SQLException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(ModuleJpa.class).warn("Could not run '{}' (start-up validation will report it): {}", sql, e.getMessage());
        }
    }

    static LocalContainerEntityManagerFactoryBean entityManagerFactory(
            DataSource dataSource, String persistenceUnit, String entityPackage,
            JpaProperties jpa, HibernateProperties hibernate) {
        LocalContainerEntityManagerFactoryBean emf = new LocalContainerEntityManagerFactoryBean();
        emf.setDataSource(dataSource);
        emf.setPersistenceUnitName(persistenceUnit);
        emf.setPackagesToScan(entityPackage);
        HibernateJpaVendorAdapter adapter = new HibernateJpaVendorAdapter();
        adapter.setShowSql(jpa.isShowSql());
        emf.setJpaVendorAdapter(adapter);
        // Boot's own property resolution: naming strategies, spring.jpa.hibernate.ddl-auto and
        // spring.jpa.properties.* -- identical to what each single-service app got automatically.
        Map<String, Object> properties = new HashMap<>(hibernate.determineHibernateProperties(
                jpa.getProperties(), new HibernateSettings().ddlAuto(() -> "none")));
        emf.setJpaPropertyMap(properties);
        return emf;
    }

    static JpaTransactionManager transactionManager(EntityManagerFactory emf) {
        return new JpaTransactionManager(emf);
    }
}
