package se.sundsvall.partyoverview.service.protection;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Period;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.partyoverview.service.protection.ProtectionRefreshService.isInNotFoundBackoff;
import static se.sundsvall.partyoverview.service.protection.ProtectionRefreshService.isRefetchNight;

/**
 * The nights that the profiles are fetched again on, and the nights of the backoff after 404 from LegalEntity. The
 * nightly check itself is tested against the database in {@code ProtectionRefresh*FlowTest}.
 */
class ProtectionRefreshServiceTest {

	private static final LocalDate FIRST_NIGHT = LocalDate.of(2026, 12, 17);
	private static final int DAYS = 30;
	private static final ZoneId STOCKHOLM = ZoneId.of("Europe/Stockholm");

	/**
	 * 3,000 companies whose profiles were all fetched the same day are spread over the 30 nights, on average 100 a night.
	 */
	@Test
	void theProfilesAreSpreadOverTheNightsOfTheInterval() {
		final var random = new Random(4711);
		final var customerIds = IntStream.range(0, 3000).mapToObj(_ -> new UUID(random.nextLong(), random.nextLong()).toString()).toList();

		final var perNight = IntStream.range(0, DAYS)
			.mapToObj(FIRST_NIGHT::plusDays)
			.map(night -> customerIds.stream().filter(customerId -> isRefetchNight(customerId, night, DAYS)).count())
			.toList();

		assertThat(perNight).hasSize(DAYS).allSatisfy(count -> assertThat(count).isBetween(1L, 150L));
		assertThat(perNight.stream().mapToLong(Long::longValue).sum()).isEqualTo(3000);
	}

	@Test
	void aCompanyHasOneNightInEachInterval() {
		final var customerId = UUID.randomUUID().toString();

		final var nights = IntStream.range(0, DAYS * 3)
			.mapToObj(FIRST_NIGHT::plusDays)
			.filter(night -> isRefetchNight(customerId, night, DAYS))
			.toList();

		assertThat(nights).hasSize(3);
		assertThat(List.of(nights.get(1), nights.get(2))).containsExactly(nights.get(0).plusDays(DAYS), nights.get(0).plusDays(DAYS * 2L));
	}

	@Test
	void anIntervalOfOneDayFetchesEveryNight() {
		final var customerId = UUID.randomUUID().toString();

		assertThat(IntStream.range(0, 10).mapToObj(FIRST_NIGHT::plusDays)).allMatch(night -> isRefetchNight(customerId, night, 1));
	}

	/**
	 * The night is counted from the epoch, so a night before 1970 works as well.
	 */
	@Test
	void aNightBeforeTheEpochHasADayNumberInTheInterval() {
		final var customerId = UUID.randomUUID().toString();

		assertThat(IntStream.range(0, DAYS).mapToObj(day -> LocalDate.of(1969, 12, 1).plusDays(day)).filter(night -> isRefetchNight(customerId, night, DAYS)))
			.hasSize(1);
	}

	/**
	 * A 404 a few minutes into the run that started at 01:00 is in the backoff that night and the six nights after it,
	 * and not on the seventh, also though the seventh night's run starts a few minutes less than seven days after the 404.
	 */
	@Test
	void theBackoffOfSevenDaysEndsOnTheSeventhNightAfterThe404() {
		final var notFound = FIRST_NIGHT.atTime(LocalTime.of(1, 5)).atZone(STOCKHOLM).toOffsetDateTime();

		final var inBackoff = IntStream.rangeClosed(0, 8)
			.mapToObj(FIRST_NIGHT::plusDays)
			.filter(night -> isInNotFoundBackoff(notFound, night, Period.ofDays(7), STOCKHOLM))
			.toList();

		assertThat(inBackoff).containsExactlyElementsOf(IntStream.range(0, 7).mapToObj(FIRST_NIGHT::plusDays).toList());
	}

	/**
	 * The date of the 404 is taken in the clock's zone: 23:30 in UTC on the night before is 00:30 in Stockholm on the
	 * first night.
	 */
	@Test
	void theNightOfThe404IsItsDateInTheClocksZone() {
		final var notFound = FIRST_NIGHT.minusDays(1).atTime(LocalTime.of(23, 30)).atOffset(ZoneOffset.UTC);

		assertThat(isInNotFoundBackoff(notFound, FIRST_NIGHT.plusDays(1), Period.ofDays(1), STOCKHOLM)).isFalse();
		assertThat(isInNotFoundBackoff(notFound, FIRST_NIGHT, Period.ofDays(1), STOCKHOLM)).isTrue();
		assertThat(isInNotFoundBackoff(notFound, FIRST_NIGHT, Period.ofDays(1), ZoneId.of("UTC"))).isFalse();
	}

	@Test
	void neitherACompanyWithout404NorABackoffOfZeroIsInTheBackoff() {
		final var notFound = FIRST_NIGHT.atTime(LocalTime.of(1, 5)).atZone(STOCKHOLM).toOffsetDateTime();

		assertThat(isInNotFoundBackoff(null, FIRST_NIGHT, Period.ofDays(7), STOCKHOLM)).isFalse();
		assertThat(isInNotFoundBackoff(notFound, FIRST_NIGHT, Period.ZERO, STOCKHOLM)).isFalse();
	}
}
