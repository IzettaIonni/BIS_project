package kz.gymbooking.repository;

/** Aggregate of a metric window; avg, max and sum are null when count is 0. */
public record MetricStats(Double avg, Double max, Double sum, long count) {
}
