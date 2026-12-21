package se.sundsvall.partyoverview.api;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import se.sundsvall.partyoverview.Application;
import se.sundsvall.partyoverview.service.CustomerLookupService;
import se.sundsvall.partyoverview.service.CustomerService;
import se.sundsvall.partyoverview.service.EngagementService;
import se.sundsvall.partyoverview.service.NoteService;
import se.sundsvall.partyoverview.service.PartyRoleService;
import se.sundsvall.partyoverview.service.TechnicalLogService;
import se.sundsvall.partyoverview.service.search.CustomerSearchService;
import se.sundsvall.partyoverview.service.search.SearchReindexService;

import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

/**
 * A test of the API layer alone: the application on a random port, a WebTestClient, and every service that a resource
 * calls replaced by a mock, which is reset after each test. A test reaches a mock by autowiring its type.
 * <p>
 * All classes with the annotation share one application context. A service that a new resource calls is added here.
 */
@Target(TYPE)
@Retention(RUNTIME)
@SpringBootTest(classes = Application.class, webEnvironment = RANDOM_PORT)
@AutoConfigureWebTestClient
@ActiveProfiles("junit")
@MockitoBean(types = {
	PartyRoleService.class, CustomerService.class, CustomerLookupService.class, EngagementService.class, NoteService.class, TechnicalLogService.class,
	SearchReindexService.class, CustomerSearchService.class
})
@interface ResourceTest {
}
