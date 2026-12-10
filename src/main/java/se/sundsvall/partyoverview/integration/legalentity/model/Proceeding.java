package se.sundsvall.partyoverview.integration.legalentity.model;

import java.time.LocalDate;

/**
 * An ongoing liquidation, bankruptcy or reconstruction, from LegalEntity's {@code liquidationOrRestructuring[]}.
 *
 * @param code    the code
 * @param name    the name
 * @param started the day it started, {@code fromDate}
 */
public record Proceeding(String code, String name, LocalDate started) {
}
