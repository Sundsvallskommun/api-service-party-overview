# 9. Kodstruktur och konventioner

Del av [arkitekturen för party-overview](README.md).

```
se.sundsvall.partyoverview
├─ api/                         CustomerResource, CustomerSearchResource, EngagementResource,
│  │                            NoteResource, NoteAttachmentResource, ContactPersonResource, TechnicalLogResource,
│  │                            PartyRoleResource, SearchIndexResource, WorkplaceResource, LabelResource,
│  │                            CustomerLabelResource, AsyncApiResource
│  ├─ model/                    Customer, CustomerLookup, CustomerSearch, CustomerSearchHit,
│  │                            ContactPerson, EnterpriseProfile, Workplace, Engagement,
│  │                            HistoryEntry, Note, NoteAttachment, Label, …
│  ├─ util/                     SentByUtil (anroparen ur X-Sent-By, §6), PagingUtil (de tillåtna sorteringsfälten och id
│  │                            sist, §6), NamespaceFilterUtil (namespace-filtret i anropet, §6), ETagUtil (ETag och
│  │                            If-Match, beslut 61)
│  └─ validation/               MessageValidationConfiguration, ValidObjectMessage: reglerna som de genererade
│                               meddelandeklasserna saknar (§3.1), ValidLegalId (numret i uppslaget, §3.1)
├─ service/
│  ├─ customer/                 CustomerService, CustomerLookupService (ingen tx, mappar numret till partyId och
│  │                            läser kunden), ContactPersonService, ContactReader (kontaktraderna och
│  │                            kontaktpersonernas nivå, §5.3), ProtectionService (räknar om kundens skyddsnivå och
│  │                            skriver personer i registry_person), CustomerLocker (låser flera kunder i LockKeys
│  │                            ordning, §3.3), CustomerCreator (skapar kundens rad), RestCustomerPreparer
│  │                            (uppslagen innan ett anrop skapar kunden, ingen tx, §7.2), RestCustomerWriter (låser
│  │                            eller skapar kunden i anropets tx), RegistryNameAddressWriter (namn och adresser från
│  │                            Citizen och LegalEntity, §5.2), CustomerDeletion (vad som håller kvar en kund och
│  │                            raderingen av den, §3.6)
│  ├─ engagement/               EngagementService
│  ├─ note/                     NoteService, NotePatcher (en noterings JSON Merge Patch, §6.1), NoteAttachmentService
│  │                            (med minnesbudgeten för filer)
│  ├─ label/                    LabelService (katalogen och kundens etiketter)
│  ├─ party/                    PartyRoleService, PartyResolver (avgör partytypen för ett partyId med Citizen
│  │                            och LegalEntity, §7.2), PartyLookup (Citizens och LegalEntitys svar för en ny kund,
│  │                            i meddelandeflödet, via REST och i den nattliga kontrollen)
│  ├─ technicallog/             TechnicalLogService (läser och raderar loggen, §8), TechnicalLogWriter (skriver den
│  │                            och markerar kunden för indexering)
│  ├─ message/                  MessageService (ingen tx), LegalIdMapper (legalId till partyId), MessagePartyLookup
│  │                            (uppslagen för nya kunder och kontaktpersoner), MessageWriter (tx via DeadlockRetry),
│  │                            ObjectMessageWriter och CustomerMessageWriter (ett objekts och en kunds meddelande),
│  │                            EngagementWriter (engagemangen med roller, historik och kontaktrader),
│  │                            MessageCustomers (kunderna som meddelandet berör), SourceObjects (raderna i
│  │                            source_object), WriteState (vad skrivningen har låst och skapat), PartyClassifier och
│  │                            RoleClassifications (klassar parterna, §5.3), PreparedMessage (meddelandet med svaren
│  │                            från Citizen och LegalEntity), VersionDecision (versionsmatrisen, §3.4)
│  ├─ protection/               ProtectionRefreshService (den nattliga kontrollens pass, ingen tx, §5.4), RefreshRun
│  │                            (körningens batchar och fel), RefreshLookup (uppslagen i Citizen och LegalEntity),
│  │                            UnansweredLookups (räknar uteblivna svar), ProtectionRefreshWriter (batcharnas
│  │                            transaktioner, med kunderna låsta först), CompanyAnswer och PersonAnswer
│  │                            (LegalEntitys och Citizens svar i en batch)
│  ├─ enterprise/               EnterpriseProfileService (skriver profilen), EnterpriseProfileReader (läser profilen
│  │                            och arbetsställena), SniClassificationService (skriver och läser SNI-trädet)
│  ├─ search/                   CustomerSearchService (frågans gränser och felen, §6.2), CustomerSearchHitReader
│  │  │                         (träffarna ur databasen), SearchIndexMarker, SearchIndexRelay,
│  │  │                         SearchIndexRelayTrigger (relayn efter commit), SearchIndexWriter (skriver en omgång
│  │  │                         kunder med writeSync), SearchReindexService, ReindexJobStore (jobbets rad),
│  │  │                         ReindexFailureHandler (MassIndexers fel per kund), SearchAvailability,
│  │  │                         SearchSchemaInitializer
│  │  └─ exception/             SearchIndexOutageException, SearchIndexRejectedException
│  ├─ configuration/            ProtectionProperties, SearchProperties och TechnicalLogProperties (protection.*,
│  │                            search.* och technical-log.* i §12)
│  ├─ mapper/
│  ├─ model/                    ObjectChange, PartyChange, Activity, ResolvedParty, LogContext, ContactProtection,
│  │                            FetchedProfile, OfficerContact, RegistryAnswer, ContactLevel, Contacts, NewCustomer,
│  │                            PreparedCustomer (kunden med svaren från Citizen och LegalEntity), IfMatch,
│  │                            LockKey (en kund att låsa, i den ordning som alla skrivningar låser kunder)
│  └─ util/                     ColumnValueUtil (anpassar värden från Citizen och LegalEntity till kolumnerna, §5.5),
│                               CustomerUtil (kunden i sökvägen, eller 404), RegistryPersonUtil (personer per partyId),
│                               EmbeddableCopyUtil (kopior av adresser och kanaler), MergePatchUtil (JSON Merge Patch
│                               enligt RFC 7396, beslut 100), LogValueUtil (värden ur meddelanden utan radbrytningar i
│                               loggen), SearchFailureUtil (avgör avbrott, timeout, avvisat dokument eller avvisad
│                               fråga och beskriver felet utan meddelanden), InterruptUtil (väntan och arbete när
│                               tråden avbryts)
├─ integration/
│  ├─ exception/                IntegrationOutageException (avbrott utan URL, §7.1), AccessRefusedProblem (nekad),
?  ?                            BadRequestProblem (400)
│  ├─ util/                     LegalIdUtil (legalId:s format, §3.1), UuidUtil (ett UUID med 36 tecken, §3.1),
│  │                            IntegrationFailureUtil (Citizens och LegalEntitys fel utan svarets detail),
│  │                            IntegrationUrlUtil (URL:er som Logbook skriver dem, beslut 94), PhoneNumberUtil
│  │                            (normaliserar telefonnummer som i §6.2), EmployeeSizeUtil (storleksklassen för ett
│  │                            arbetsställes anställda som tal, §5.5)
│  ├─ db/                       repositories
│  │  ├─ model/                 entiteter, AbstractHistoryEntity, AbstractAssignedIdEntity, inbäddade typer, enums
│  │  ├─ health/                UnclassifiedRoleHealthIndicator (§12.2), ProtectionRefreshHealthIndicator (§12.3)
│  │  ├─ transaction/           DeadlockRetry (§3.6)
│  │  ├─ util/                  EnterpriseSniCodeUtil (räknar fram företagets SNI-koder ur arbetsställenas)
│  │  └─ search/                CustomerDocument (dokumentets fält som en ren funktion av raderna), CustomerRows,
│  │                            CustomerDocumentReader (läser raderna med projektioner), CustomerDocumentBinder,
│  │                            SearchAnalysisConfigurer, OpenSearchHealthIndicator, SearchMappingState (om
│  │                            mappningen inte gick att uppdatera), OpenSearchClient (Hibernate Searchs REST-klient
│  │                            och indexets skrivnamn), CustomerSearchIndex (frågan mot OpenSearch, som ger
│  │                            kundernas id, beslut 120), CustomerQuery (frågans värden)
│  ├─ rabbitmq/                 MessageListener, MessageBodyReader (den strikta läsningen av kroppen),
│  │  │                         RegistryChangeListener, DeadLetterHealthIndicator
│  │  └─ configuration/         SourceProperties (kön, källorna och dead letter-suffixet),
│  │                            TransientFailuresConfiguration
│  ├─ citizen/                  CitizenClient, CitizenIntegration, CitizenMapper, model/, configuration/
│  └─ legalentity/              LegalEntityClient, LegalEntityIntegration, LegalEntityMapper, model/, configuration/
│                               Mapparna ger egna modeller, med adresserna som AddressEmbeddable, så att de
│                               genererade typerna stannar i integrationen
└─ scheduler/                   ProtectionRefreshScheduler, SearchIndexRelayScheduler,
                                TechnicalLogRetentionScheduler
```

- **Paket:** ett områdes klasser ligger i ett eget paket under `service`. Statiska hjälpmetoder ligger i `util` i sitt
  lager, `@ConfigurationProperties` i `configuration` och undantag i `exception`. `api` har bara resurser.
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

