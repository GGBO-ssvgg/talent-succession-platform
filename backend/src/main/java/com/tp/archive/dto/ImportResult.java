package com.tp.archive.dto;

import java.util.List;

public record ImportResult(int total, int success, int failed, List<RowError> errors) {

    public record RowError(int row, String message) {
    }
}
