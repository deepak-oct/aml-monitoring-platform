package com.deepak.aml.batch;

public record JobResult(String status, int alertsCreated, int customersScored, long durationMs, String error) {
}
