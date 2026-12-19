package com.school.common.module;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns stored records into plain rows for the school backup: one entry per simple field
 * (text, number, yes/no, enum, date), with a readable column name ("studentName" becomes "Student Name").
 * Collections and nested objects are skipped, and callers name the fields that must never leave the
 * database (password hashes, photos).
 */
public final class SchoolDataRows {

    private SchoolDataRows() {
    }

    public static List<Map<String, Object>> toRows(Collection<?> records, String... excludedFields) {
        List<String> excluded = List.of(excludedFields);
        List<Map<String, Object>> rows = new ArrayList<>(records.size());
        for (Object record : records) {
            Map<String, Object> row = new LinkedHashMap<>();
            for (Field field : record.getClass().getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.isSynthetic()
                        || excluded.contains(field.getName()) || !isSimple(field.getType())) {
                    continue;
                }
                field.setAccessible(true);
                try {
                    row.put(readable(field.getName()), simpleValue(field.get(record)));
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException("Cannot read " + field.getName(), e);
                }
            }
            rows.add(row);
        }
        return rows;
    }

    private static boolean isSimple(Class<?> type) {
        return type.isPrimitive() || type.isEnum() || CharSequence.class.isAssignableFrom(type)
                || Number.class.isAssignableFrom(type) || Boolean.class == type || Character.class == type
                || TemporalAccessor.class.isAssignableFrom(type) || Date.class.isAssignableFrom(type);
    }

    private static Object simpleValue(Object value) {
        if (value == null || value instanceof Number || value instanceof Boolean) return value;
        if (value instanceof Enum<?> e) return e.name();
        return value.toString();
    }

    /** "studentName" to "Student Name". */
    private static String readable(String fieldName) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < fieldName.length(); i++) {
            char c = fieldName.charAt(i);
            if (i == 0) {
                out.append(Character.toUpperCase(c));
            } else {
                if (Character.isUpperCase(c)) out.append(' ');
                out.append(c);
            }
        }
        return out.toString();
    }
}
