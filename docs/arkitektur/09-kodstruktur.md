# 9. Kodstruktur och konventioner

Del av [arkitekturen för party-overview](README.md).

```
se.sundsvall.partyoverview
├─ api/                         CustomerResource, CustomerSearchResource, EngagementResource,
│  │                            NoteResource, NoteAttachmentResource, ContactPersonResource, TechnicalLogResource,
│  │                            PartyRoleResource, SearchIndexResource, WorkplaceResource, LabelResource,
│  │                            CustomerLabelResource, AsyncApiResource, SentBy (anroparen ur X-Sent-By, §6),
│  │                            Paging (de tillåtna sorteringsfälten och id sist, §6), NamespaceFilter
│  │                            (namespace-filtret i anropet, §6), ETags (ETag och If-Match, beslut 61)
│  ├─ validation/               MessageValidationConfiguration, ValidObjectMessage: reglerna som de genererade
│  │                            meddelandeklasserna saknar (§3.1), ValidLegalId (numret i uppslaget, §3.1),
│  │                            ValidParticipant (en noterings deltagare, beslut 78)
│  └─ model/                    Customer, CustomerLookup, ContactPerson, EnterpriseProfile, Workplace, Engagement,
│                               HistoryEntry, Note, NoteAttachment, Participant, Label, …
├─ service/                     CustomerService, CustomerLookupService (ingen tx, mappar numret till partyId och
│  │                            läser kunden), EngagementService, ContactReader (kontaktraderna och kontaktpersonernas
│  │                            nivå, §5.3), NoteService, NoteAttachmentService (med minnesbudgeten för filer),
│  │                            ContactPersonService, TechnicalLogService, PartyRoleService, LabelService (katalogen
│  │                            och kundens etiketter), PartyResolver (avgör partytypen för ett partyId med Citizen
│  │                            och LegalEntity, §7.2), PartyLookup (Citizens och LegalEntitys svar för en ny kund,
│  │                            i meddelandeflödet, via REST och i den nattliga kontrollen), RestCustomerWriter
│  │                            (låser eller skapar kunden när ett anrop skapar den, och raderar den när den inte har
│  │                            något kvar, §7.2), CustomerDeletion (vad som håller kvar en kund och raderingen av den,
│  │                            §3.6), TechnicalLogProperties (lagringstiden och batchstorleken i technical-log, §8.2)
│  ├─ message/                  MessageService (ingen tx), MessageWriter (tx via DeadlockRetry), PartyClassifier och
│  │                            RoleClassifications (klassar parterna, §5.3), PreparedMessage (meddelandet med svaren
│  │                            från Citizen och LegalEntity), VersionDecision (versionsmatrisen, §3.4)
│  ├─ protection/               ProtectionService (räknar om kundens skyddsnivå och skriver personer i registry_person),
│  │                            ProtectionRefreshService (den nattliga kontrollens pass, ingen tx, §5.4),
│  │                            ProtectionRefreshWriter (batcharnas transaktioner, med kunderna låsta först),
│  │                            CompanyAnswer och PersonAnswer (LegalEntitys och Citizens svar i en batch),
│  │                            ProtectionProperties (protection.* i §12)
│  ├─ enterprise/               EnterpriseProfileService (skriver profilen), EnterpriseProfileReader (läser profilen
│  │                            och arbetsställena), EnterpriseSniCodes (räknar fram företagets SNI-koder ur
│  │                            arbetsställenas), SniClassificationService (skriver och läser SNI-trädet)
│  ├─ search/                   CustomerSearchService, SearchIndexMarker, SearchIndexRelay, SearchIndexRelayTrigger
│  │                            (relayn efter commit), SearchIndexWriter (skriver en omgång kunder med writeSync),
│  │                            SearchFailures (avgör avbrott eller avvisat dokument och beskriver felet utan
│  │                            meddelanden), SearchIndexOutageException, SearchIndexRejectedException,
│  │                            SearchReindexService, ReindexFailureHandler (MassIndexers fel per kund),
│  │                            SearchAvailability, SearchSchemaInitializer, SearchProperties (search.* i §12)
│  ├─ mapper/
│  ├─ model/                    ObjectChange, PartyChange, Activity, ResolvedParty, LogContext, ContactProtection,
│  │                            FetchedProfile, OfficerContact, RegistryAnswer, ContactLevel, Contacts, NewCustomer,
│  │                            PreparedCustomer (kunden med svaren från Citizen och LegalEntity), IfMatch,
│  │                            LockKey (en kund att låsa, i den ordning som alla skrivningar låser kunder)
│  └─ util/                     ColumnValueUtil (anpassar värden från Citizen och LegalEntity till kolumnerna, §5.5),
│                               PhoneNumberUtil (normaliserar telefonnummer som i §6.2), MergePatchUtil
│                               (JSON Merge Patch enligt RFC 7396, beslut 100), EmployeeSizeUtil (storleksklassen
│                               för ett arbetsställes anställda som tal, §5.5)
├─ integration/                 IntegrationOutageException (avbrott utan URL, §7.1)
│  ├─ util/                     LegalIdUtil (legalId:s format, §3.1), UuidUtil (ett UUID med 36 tecken, §3.1),
│  │                            IntegrationFailureUtil (Citizens och LegalEntitys fel utan svarets detail),
│  │                            IntegrationUrlUtil (URL:er som Logbook skriver dem, beslut 94)
│  ├─ db/                       repositories, DeadlockRetry (§3.6), UnclassifiedRoleHealthIndicator (§12.2),
│  │  │                         ProtectionRefreshHealthIndicator (§12.3)
│  │  ├─ model/                 entiteter, AbstractHistoryEntity, AbstractAssignedIdEntity, inbäddade typer, enums
│  │  └─ search/                CustomerDocument (dokumentets fält som en ren funktion av raderna),
│  │                            CustomerDocumentReader (läser raderna med projektioner), CustomerDocumentBinder,
│  │                            SearchAnalysisConfigurer, OpenSearchHealthIndicator, OpenSearchClient (Hibernate
│  │                            Searchs REST-klient och indexets skrivnamn)
│  ├─ rabbitmq/                 MessageListener, MessageBodyReader (den strikta läsningen av kroppen),
│  │                            RegistryChangeListener, SourceProperties (kön, källorna och dead letter-suffixet),
│  │                            DeadLetterHealthIndicator, TransientFailuresConfiguration,
│  │                            SentByConfiguration (tar bort producentens X-Sent-By)
│  ├─ citizen/                  CitizenClient, CitizenIntegration, CitizenMapper, model/, configuration/
│  └─ legalentity/              LegalEntityClient, LegalEntityIntegration, LegalEntityMapper, model/, configuration/
│                               Mapparna ger egna modeller, med adresserna som AddressEmbeddable, så att de
│                               genererade typerna stannar i integrationen
└─ scheduler/                   ProtectionRefreshScheduler, SearchIndexRelayScheduler,
                                TechnicalLogRetentionScheduler
```

- **Beroenden:** `dept44-starter-jpa`, `dept44-starter-feign`, `dept44-starter-rabbitmq`, `dept44-starter-scheduler`,
  `dept44-common-validators`, `hibernate-search-mapper-orm` och `hibernate-search-backend-elasticsearch`. För test:
  `dept44-starter-test`, `dept44-starter-jpa-test`, Testcontainers RabbitMQ och `opensearch-testcontainers`.
- **Genererade modeller:**
  - `citizen.yaml` och `legalentity.yaml` genereras med openapi-generator till `generated.se.sundsvall.*`, med
    generatorn `spring` och `interfaceOnly`, `useSpringBoot4`, `useJackson3` och `dateLibrary` `java8`, men utan API:er,
    stödfiler, bean validation, Swagger-annotationer och `openApiNullable`. Citizens tidpunkter genereras som `String`
    (`typeMappings` `DateTime=String`). Tjänsten använder dem inte, och en tidpunkt utan tidszon i t.ex.
    `addresses[].nrDate` skulle annars göra hela Citizens svar oläsbart.
  - Meddelandemodellen genereras från `party-overview-messages.yaml` till `generated.se.sundsvall.partyoverview` med
    ZenWave SDK (`zenwave-sdk-maven-plugin` med `asyncapi-jsonschema2pojo` i samma version), med samma inställningar
    som publicerarna ([§3.1]). Versionen står i `pom.xml` och hålls aktuell av Dependabot, och publicerarna håller sin
    egen version aktuell. `MessageValidationConfiguration` lägger till de regler som de genererade klasserna saknar.
    `MessageModelTest` kontrollerar att ett meddelande med alla fält går oförändrat genom klasserna, och att klasserna
    saknar `toString()` och `@JsonAnySetter` och utelämnar en lista som inte är satt.
- **Entiteter:** ingen Lombok. Varje entitet har en statisk `create()`, en `withX()` per fält som returnerar `this` och
  egna `equals`, `hashCode` och `toString`. En referens till en annan entitet jämförs och skrivs ut med sitt id, så att
  den inte laddas, och entitetens egna `@ElementCollection` är inte med, eftersom de är lata.
- **Repositories:** Spring Data-metoder. En rad som en annan transaktion kan skapa samtidigt läses först, med
  `FOR UPDATE` om den ska låsas, och skapas med `saveAndFlush`, aldrig `save`, så att den skrivs och låses direkt.
  Transaktionen körs med `DeadlockRetry`, som gör om den vid en dubblerad nyckel ([beslut 92]). Spring översätter
  Hibernates dubblerade nyckel till `DataIntegrityViolationException` med en `ConstraintViolationException` av typen
  `UNIQUE` som orsak, och det är den `DeadlockRetry` känner igen. En entitet vars id sätts av anroparen, som
  `SearchIndexQueueEntity` och `SniClassificationEntity`, ärver `AbstractAssignedIdEntity`, som implementerar
  `Persistable`, så att en ny rad sparas med `persist`. Annars gör Spring Data `merge`, som läser raden som en annan
  transaktion just har skapat och försöker skriva över den. Det ger inget dubblerat nyckelfel, så `DeadlockRetry` gör
  inte om transaktionen. Ett test kontrollerar att varje sådan entitet ärver klassen. Undantaget är en entitet med
  `@MapsId`, vars id kommer från en förälder som anroparen redan har låst.
- **Lyssnaren:** en klass, `MessageListener`, med en direct-container för källornas kö ([beslut 17], [beslut 68]).
  Endpointen registreras med `RabbitListenerConfigurer` för kön i `integration.queue`, så att den ligger i Springs
  listener-register och får dept44-starterns loggning och request-id. Ingen `@ConditionalOnProperty` på lyssnaren,
  eftersom startern inte startar lyssnare när RabbitMQ är avstängt. Ingen `@EnableRabbit`, och ingen
  `MessageConverter`-böna. Ändringskön har ett annat format och en egen klass, `RegistryChangeListener`, med en egen
  container ([§5.5]). Den finns bara när `integration.registry-changes.queue` har ett värde, så att tjänsten startar
  innan kön finns.
- **Läsningen av kroppen:** endpointen i `MessageListener` är en `SimpleRabbitListenerEndpoint`, vars lyssnare får hela
  `org.springframework.amqp.core.Message` utan att kroppen har konverterats. En `MethodRabbitListenerEndpoint`
  konverterar kroppen innan metoden anropas, och ett fel där dead-letteras innan källan är kontrollerad ([beslut 116]).
  Lyssnaren tar inte emot `Channel`. Med en kanal backar containern med `basic.nack`, som inte räknas mot
  `delivery-limit`, och ett meddelande som fastnar i ett avbrott skulle aldrig dead-letteras ([§3.7]).
  Lyssnaren kontrollerar headrarna i ordningen i [§3.1] och läser sedan kroppen med `MessageBodyReader`, som har en egen
  strikt `JsonMapper`. Den bygger på tjänstens `JsonMapper` med `rebuild()`, så att den har tjänstens moduler och
  inställningar, men stänger av typomvandlingen, så att ett värde av fel typ dead-letteras ([§3.7]). Jackson 3 läser ett
  tal eller en sträng med bara siffror i ett tidpunktsfält, ett datum från en array och ett UUID i base64, oavsett
  inställningar, och som förval ett datum från en sträng med klockslag eller från ett tal som dagnummer.
  `OffsetDateTime`, `LocalDate` och `UUID` läses därför med egna deserialiserare: en tidpunkt bara från en sträng i
  ISO 8601-format med zon, ett datum bara från en sträng `ÅÅÅÅ-MM-DD` och ett UUID bara i formen med 36 tecken och
  bindestreck (`UuidUtil`). Ett okänt fält ignoreras ([§3.1]). En kropp som inte går att läsa ger
  `AmqpRejectAndDontRequeueException` med fältets sökväg och vilken typ det ska ha, men utan värdet och utan Jacksons
  undantag. Jacksons meddelanden citerar värdet, som kan vara ett personnummer, och en stacktrace maskeras inte ([§12]).
  Tjänstens `JsonMapper` ändras inte, så REST-API:t läser som förut, och `RegistryChangeListener` använder starterns
  konverterare.
- **`DeadLetterHealthIndicator`:** villkorad med `@ConditionalOnBooleanProperty("dept44.rabbitmq.enabled")`, samma
  tolkning som startern. `@ConditionalOnBean(ConnectionFactory.class)` fungerar inte på en komponent som tjänsten själv
  skannar in, eftersom villkoret utvärderas innan auto-konfigurationens `ConnectionFactory` finns. Då skulle
  indikatorn aldrig skapas.
- **Producentens `X-Sent-By`:** dept44-starterns advice lägger ett meddelandes `X-Sent-By` i MDC-fältet `sent_by`, som
  PII-maskningen inte rör ([§12]), och dept44:s Feign-klienter skickar den vidare till Citizen och LegalEntity.
  Källornas kö får alla ändringar på `api-fabriken.crm-object`, också från källor som hoppas över, och värdet kan vara
  en persons partyId. Meddelandeflödet använder den aldrig, så `SentByConfiguration` tar bort headern med en
  after-receive post-processor, som containern kör före advice-kedjan. Den läggs på med en
  `ContainerCustomizer<DirectMessageListenerContainer>`-böna, som Spring Boot bara använder när den är ensam.
- **Schemaläggningen:** `Application` har `@EnableScheduling`, så att Spring Boot skapar trådpoolen för schemalagda
  jobb med storleken i `spring.task.scheduling.pool.size`. `dept44-starter-scheduler` slår på schemaläggningen först
  efter att Spring Boot har bestämt att inte skapa poolen ([§12]).
- **Tiden:** `Application` har en `Clock`-bean. Gallringen av den tekniska loggen och kontrollen att `createdBefore`
  inte ligger i framtiden läser tiden från den, så att ett test kan flytta klockan ([§8.2]).
- **Kommentarer och javadoc** beskriver vad koden gör, inte hur den kom till. Kontrakt som anroparen behöver känna till,
  som transaktionsgränser och felvägar, står med.
- **Inga TODO:s** och ingen bortkommenterad kod.

[§5.5]: 05-synlighet-och-kunddata.md#55-företagsuppgifter
[beslut 17]: 00-beslutslogg.md#beslut-17-en-lyssnare-och-en-mappning-för-alla-källor
[beslut 68]: 00-beslutslogg.md#beslut-68-lyssnarna-använder-direct-containern
[§3.1]: 03-meddelanden.md#31-krav-på-det-gemensamma-formatet
[§3.7]: 03-meddelanden.md#37-felhantering
[§8.2]: 08-teknisk-logg.md#82-radering-av-den-tekniska-loggen
[§12]: 12-drift.md
[beslut 92]: 00-beslutslogg.md#beslut-92-rader-skapas-med-spring-data-och-en-samtidig-dubblett-görs-om
[beslut 116]: 00-beslutslogg.md#beslut-116-lyssnaren-hoppar-över-en-källa-den-inte-känner

