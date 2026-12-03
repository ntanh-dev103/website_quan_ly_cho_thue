package com.rentalshop.backend.common.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;

public class FlexibleLocalDateTimeDeserializer extends JsonDeserializer<LocalDateTime> {

    @Override
    public LocalDateTime deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
        String text = p.getText();
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        text = text.trim();

        // 1. Date only: "2026-11-15"
        if (text.length() == 10 && text.charAt(4) == '-' && text.charAt(7) == '-') {
            try {
                return LocalDate.parse(text).atStartOfDay();
            } catch (DateTimeParseException ignored) {}
        }

        // 2. Trailing UTC 'Z': e.g. "2026-11-15T14:30:00.000Z"
        if (text.endsWith("Z") || text.endsWith("z")) {
            try {
                return Instant.parse(text).atZone(ZoneId.systemDefault()).toLocalDateTime();
            } catch (DateTimeParseException ignored) {}
        }

        // 3. Offset timezone: e.g. "2026-11-15T14:30:00+07:00"
        if (text.contains("+") || (text.lastIndexOf('-') > 10)) {
            try {
                return OffsetDateTime.parse(text).toLocalDateTime();
            } catch (DateTimeParseException ignored) {}
        }

        // 4. Standard ISO local date-time: "2026-11-15T14:30:00" or space separated
        try {
            if (text.contains(" ")) {
                text = text.replace(" ", "T");
            }
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Không thể định dạng ngày giờ: " + text, e);
        }
    }
}

