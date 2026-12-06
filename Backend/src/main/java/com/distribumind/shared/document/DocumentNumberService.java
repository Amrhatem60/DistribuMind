package com.distribumind.shared.document;

import java.time.LocalDate;
import java.util.Locale;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class DocumentNumberService {
    private final JdbcTemplate jdbc;

    public DocumentNumberService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public String next(String type, String prefix, LocalDate date) {
        long number = jdbc.queryForObject("""
                INSERT INTO document_sequences (doc_type, year, prefix, next_value)
                VALUES (?, ?, ?, 2)
                ON CONFLICT (doc_type, year)
                DO UPDATE SET next_value = document_sequences.next_value + 1
                RETURNING next_value - 1
                """, Long.class, type, date.getYear(), prefix);
        return String.format(Locale.ROOT, "%s-%04d-%06d", prefix, date.getYear(), number);
    }
}
