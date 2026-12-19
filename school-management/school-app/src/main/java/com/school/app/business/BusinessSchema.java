package com.school.app.business;

import java.util.List;

/**
 * The business_* tables and their starting values. Every statement can run any number of times and only adds
 * things, so the previous release (which does not know these tables) keeps working, and the owner's edits
 * are never overwritten. Run by AuthPersistenceConfig before Hibernate validates the schema.
 */
public final class BusinessSchema {

    private BusinessSchema() { }

    private static final String NOW_IST = "(now() AT TIME ZONE 'Asia/Kolkata')";

    public static List<String> statements() {
        return List.of(
                "CREATE TABLE IF NOT EXISTS business_plans (" +
                        "id BIGSERIAL PRIMARY KEY, name VARCHAR(60) NOT NULL, min_students INT NOT NULL, max_students INT, " +
                        "annual_price NUMERIC(12,2) NOT NULL, extra_per_student NUMERIC(12,2) NOT NULL DEFAULT 0, " +
                        "setup_fee NUMERIC(12,2) NOT NULL DEFAULT 0)",
                "CREATE TABLE IF NOT EXISTS business_contracts (" +
                        "school_id BIGINT PRIMARY KEY, school_name VARCHAR(255) NOT NULL, " +
                        "agreed_annual_price NUMERIC(12,2) NOT NULL, setup_fee NUMERIC(12,2) NOT NULL DEFAULT 0, " +
                        "start_date DATE NOT NULL, end_date DATE, note VARCHAR(500), updated_by VARCHAR(255), " +
                        "updated_at TIMESTAMP NOT NULL DEFAULT " + NOW_IST + ")",
                "CREATE TABLE IF NOT EXISTS business_payments (" +
                        "id BIGSERIAL PRIMARY KEY, school_id BIGINT NOT NULL, school_name VARCHAR(255) NOT NULL, " +
                        "amount NUMERIC(12,2) NOT NULL, type VARCHAR(20) NOT NULL, paid_on DATE NOT NULL, " +
                        "method VARCHAR(60), note VARCHAR(500), created_by VARCHAR(255), " +
                        "created_at TIMESTAMP NOT NULL DEFAULT " + NOW_IST + ", " +
                        "voided_at TIMESTAMP, void_reason VARCHAR(500))",
                "CREATE INDEX IF NOT EXISTS idx_business_payments_school ON business_payments (school_id)",
                "CREATE TABLE IF NOT EXISTS business_costs (" +
                        "id BIGSERIAL PRIMARY KEY, name VARCHAR(120) NOT NULL, category VARCHAR(20) NOT NULL, " +
                        "provider VARCHAR(120), calc_mode VARCHAR(10) NOT NULL, amount NUMERIC(12,2) NOT NULL DEFAULT 0, " +
                        "currency VARCHAR(3) NOT NULL, billing_cycle VARCHAR(10) NOT NULL, start_date DATE NOT NULL, " +
                        "end_date DATE, covered_by_credits BOOLEAN NOT NULL DEFAULT false, " +
                        "oracle_ocpus NUMERIC(10,2), oracle_memory_gb NUMERIC(10,2), oracle_disk_gb NUMERIC(10,2), " +
                        "oracle_vpu INT, oracle_free_allowance BOOLEAN, note VARCHAR(500))",
                "CREATE TABLE IF NOT EXISTS business_cost_bills (" +
                        "cost_id BIGINT NOT NULL REFERENCES business_costs (id), bill_month DATE NOT NULL, " +
                        "amount NUMERIC(12,2) NOT NULL, currency VARCHAR(3) NOT NULL, note VARCHAR(500), " +
                        "PRIMARY KEY (cost_id, bill_month))",
                "CREATE TABLE IF NOT EXISTS business_usage_daily (" +
                        "school_id BIGINT NOT NULL, usage_date DATE NOT NULL, " +
                        "requests BIGINT NOT NULL DEFAULT 0 CHECK (requests >= 0), " +
                        "logins BIGINT NOT NULL DEFAULT 0 CHECK (logins >= 0), PRIMARY KEY (school_id, usage_date))",
                "CREATE TABLE IF NOT EXISTS business_active_users (" +
                        "usage_month DATE NOT NULL, school_id BIGINT NOT NULL, user_id BIGINT NOT NULL, " +
                        "PRIMARY KEY (usage_month, school_id, user_id))",
                // school_id 0 holds the size of the whole database on that day
                "CREATE TABLE IF NOT EXISTS business_storage_daily (" +
                        "school_id BIGINT NOT NULL, snapshot_date DATE NOT NULL, data_bytes BIGINT NOT NULL, " +
                        "PRIMARY KEY (school_id, snapshot_date))",
                "CREATE TABLE IF NOT EXISTS business_oracle_prices (" +
                        "part_number VARCHAR(20) PRIMARY KEY, label VARCHAR(120) NOT NULL, " +
                        "unit_price NUMERIC(14,6) NOT NULL, fetched_at TIMESTAMP NOT NULL)",
                "CREATE TABLE IF NOT EXISTS business_settings (" +
                        "setting_key VARCHAR(60) PRIMARY KEY, setting_value VARCHAR(60) NOT NULL)",

                // ---- starting values: added only when missing, never overwritten ----
                "INSERT INTO business_settings (setting_key, setting_value) VALUES " +
                        "('usd_inr_rate','93'),('target_margin_percent','40'),('oracle_free_ocpu_hours','1500')," +
                        "('oracle_free_gb_hours','9000'),('oracle_free_disk_gb','200'),('schools_per_server','50')," +
                        "('support_cost_per_school_month','0') ON CONFLICT (setting_key) DO NOTHING",
                "INSERT INTO business_oracle_prices (part_number, label, unit_price, fetched_at) VALUES " +
                        "('B93297','OCPU per hour',0.9298,'2026-12-19 00:00:00')," +
                        "('B93298','Memory GB per hour',0.13947,'2026-12-19 00:00:00')," +
                        "('B91961','Block storage GB per month',2.37099,'2026-12-19 00:00:00')," +
                        "('B91962','Storage performance unit per month',0.158066,'2026-12-19 00:00:00') " +
                        "ON CONFLICT (part_number) DO NOTHING",
                "INSERT INTO business_plans (name, min_students, max_students, annual_price, extra_per_student, setup_fee) " +
                        "SELECT v.* FROM (VALUES " +
                        "('Small',0,300,18000,0,3000),('Medium',301,700,32000,0,5000)," +
                        "('Large',701,1200,58000,0,10000),('Very Large',1201,NULL::int,58000,40,10000)" +
                        ") AS v(name, min_students, max_students, annual_price, extra_per_student, setup_fee) " +
                        "WHERE NOT EXISTS (SELECT 1 FROM business_plans)");
    }
}
