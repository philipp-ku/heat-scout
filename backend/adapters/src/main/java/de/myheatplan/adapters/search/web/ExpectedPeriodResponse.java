package de.myheatplan.adapters.search.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Period in which a heat network connection is expected; at least one bound is set, absent bounds are omitted.
 *
 * @param from first year, or {@code null}
 * @param until last year, or {@code null}
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Expected connection period; at least one bound is set, an absent bound is omitted.")
public record ExpectedPeriodResponse(Integer from, Integer until) {}
