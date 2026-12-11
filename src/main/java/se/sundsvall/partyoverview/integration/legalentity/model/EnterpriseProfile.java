package se.sundsvall.partyoverview.integration.legalentity.model;

import java.time.LocalDate;
import java.util.List;

/**
 * A company's profile from LegalEntity. It has no organization number, and none of LegalEntity's free texts with names
 * and personal identity numbers ({@code officers} and {@code fullSignatureDescription}).
 *
 * @param legalFormCode                    the legal form by Statistics Sweden, e.g. {@code 49}
 * @param legalFormName                    the legal form's name, e.g. "Övriga aktiebolag"
 * @param companyForm                      the company form by the Swedish Companies Registration Office, e.g.
 *                                         "Aktiebolag"
 * @param registeredOfficeMunicipalityCode the municipality of the registered office, e.g. {@code 2281}
 * @param registeredOfficeMunicipalityName the municipality's name, e.g. "Sundsvall kommun"
 * @param registered                       the day the company was registered
 * @param deregistered                     the day the company was deregistered
 * @param deregistrationReasonCode         the reason for the deregistration
 * @param deregistrationReasonName         the reason's name
 * @param employeeSizeCode                 the size class for the number of employees, e.g. {@code 8}
 * @param employeeSizeName                 the size class's name, e.g. "200–499 anställda"
 * @param revenueSizeCode                  the size class for the revenue
 * @param revenueSizeName                  the size class's name
 * @param revenueYear                      the year the revenue is for
 * @param workplaceCount                   the number of workplaces
 * @param businessDescription              the description of the business
 * @param email                            the registered email address
 * @param phoneNumber                      the registered phone number
 * @param proceedings                      the ongoing liquidations, bankruptcies and reconstructions
 * @param workplaces                       the workplaces, in LegalEntity's order
 */
public record EnterpriseProfile(String legalFormCode, String legalFormName, String companyForm, String registeredOfficeMunicipalityCode,
	String registeredOfficeMunicipalityName, LocalDate registered, LocalDate deregistered, String deregistrationReasonCode,
	String deregistrationReasonName, String employeeSizeCode, String employeeSizeName, String revenueSizeCode, String revenueSizeName,
	Integer revenueYear, Integer workplaceCount, String businessDescription, String email, String phoneNumber, List<Proceeding> proceedings,
	List<Workplace> workplaces) {

	public EnterpriseProfile {
		proceedings = List.copyOf(proceedings);
		workplaces = List.copyOf(workplaces);
	}
}
