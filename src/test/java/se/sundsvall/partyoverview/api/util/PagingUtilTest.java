package se.sundsvall.partyoverview.api.util;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Order;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpStatus.BAD_REQUEST;

class PagingUtilTest {

	private static final Set<String> ALLOWED = Set.of("sourceModified", "sourceCreated");

	@Test
	void sortedByEndsWithIdInTheDirectionOfTheLastProperty() {
		final var pageable = PageRequest.of(2, 30, Sort.by(Order.asc("sourceCreated"), Order.desc("sourceModified").ignoreCase().nullsFirst()));

		final var result = PagingUtil.sortedBy(pageable, ALLOWED);

		assertThat(result.getPageNumber()).isEqualTo(2);
		assertThat(result.getPageSize()).isEqualTo(30);
		assertThat(result.getSort()).containsExactly(Order.asc("sourceCreated"), Order.desc("sourceModified"), Order.desc("id"));
	}

	@Test
	void sortedByWithoutOrder() {
		assertThat(PagingUtil.sortedBy(PageRequest.of(0, 20), ALLOWED).getSort()).containsExactly(Order.asc("id"));
	}

	@Test
	void sortedByAPropertyThatIsNotAllowed() {
		final var pageable = PageRequest.of(0, 20, Sort.by("sourceModified", "title"));

		assertThatThrownBy(() -> PagingUtil.sortedBy(pageable, ALLOWED))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(BAD_REQUEST);
				assertThat(problem.getDetail()).isEqualTo("The list can only be sorted by sourceCreated, sourceModified");
			});
	}

	@Test
	void sortedByWithTheLargestOffset() {
		// 2147483647 = 7 × 306783378 + 1, so page 306783378 of size 7 starts at offset 2147483646
		final var pageable = PageRequest.of(306_783_378, 7);

		assertThat(PagingUtil.sortedBy(pageable, ALLOWED).getOffset()).isEqualTo(2_147_483_646L);
	}

	@Test
	void pageBeyondTheLargestOffset() {
		final var pageable = PageRequest.of(107_374_183, 20);

		assertThatThrownBy(() -> PagingUtil.sortedBy(pageable, ALLOWED))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(BAD_REQUEST);
				assertThat(problem.getDetail()).isEqualTo("The page number times the page size must be at most 2147483647");
			});
		assertThatThrownBy(() -> PagingUtil.unsorted(pageable))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(BAD_REQUEST));
	}

	@Test
	void unsorted() {
		final var pageable = PageRequest.of(1, 10);

		assertThat(PagingUtil.unsorted(pageable)).isSameAs(pageable);
	}

	@Test
	void unsortedWithAnOrder() {
		final var pageable = PageRequest.of(0, 20, Sort.by("name"));

		assertThatThrownBy(() -> PagingUtil.unsorted(pageable))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(BAD_REQUEST);
				assertThat(problem.getDetail()).isEqualTo("The list has a fixed order and cannot be sorted");
			});
	}
}
