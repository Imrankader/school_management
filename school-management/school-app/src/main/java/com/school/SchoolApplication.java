package com.school;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.FullyQualifiedAnnotationBeanNameGenerator;

/**
 * The one runnable application. Scans every {@code com.school.<module>} package.
 *
 * Fully-qualified bean names: several modules deliberately share simple class names
 * (GlobalExceptionHandler, JwtDecoder, SchoolIdBackfillRunner, StudentServiceClient), which would
 * otherwise collide on the default "decapitalised simple name" bean names.
 */
@SpringBootApplication(nameGenerator = FullyQualifiedAnnotationBeanNameGenerator.class)
public class SchoolApplication {

    public static void main(String[] args) {
        SpringApplication.run(SchoolApplication.class, args);
    }
}
