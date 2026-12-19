package com.distribumind.modules.assistant;

import java.math.BigDecimal;
import java.util.List;

public record AssistantAnalysis(String type, String status, String path, List<String> notes,
                                List<Point> series, List<Row> rows) {
    public record Point(String date, BigDecimal history, BigDecimal forecast) {}
    public record Row(String name, String value, String detail) {}
}
