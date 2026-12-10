package se.sundsvall.partyoverview.integration.legalentity.model;

/**
 * An SNI code of a workplace.
 *
 * @param code the code without dots and whitespace, so that {@code 62.010} is {@code 62010}
 * @param name the code's name, or null
 */
public record SniCode(String code, String name) {
}
