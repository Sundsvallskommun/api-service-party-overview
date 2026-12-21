# 10. Teststrategi

Del av [arkitekturen för party-overview](README.md).

**Regel:** IT-tester täcker happy case för alla vägar och får också täcka felfall ([beslut 102]). Varje felfall testas i
ett JUnit- eller resource-test, och ett IT-test kan dessutom visa felet genom hela stacken, t.ex. statuskoden,
Problem-svaret eller att ett värde inte loggas. De felfall som bara går att visa mot en riktig broker eller en riktig
OpenSearch testas bara i IT: ett ogiltigt meddelande som hamnar i dead letter-kön, en kö som saknas vid start (C11),
och en OpenSearch som inte går att nå (C12). JaCoCo-gränsen i dept44-service-parent gäller.

**Regel:** IT-tester verifierar resultatet genom tjänstens GET-endpoints, och sökningarna, som tar frågan i kroppen.
De verifierar aldrig med SQL. Testdata får läggas in och tömmas med SQL-skript. Det som bara syns i databasen, som
FK-kaskaderna, markeringen för omindexering och att Flyway och entiteterna ger samma schema, testas i JUnit-tester.
Undantaget är relayns utfall mot en riktig OpenSearch, som bara syns i köns `attempts` och i dokumenten: sökindexets
IT-tester läser `search_index_queue` med SQL och dokumenten direkt i OpenSearch.

- **Entitetstester**: `@PrePersist`/`@PreUpdate`, `equals`/`hashCode`/`toString`.
- **`SchemaVerificationTest`**: `schema.sql` stämmer med entiteterna, inklusive `on delete cascade`.
- **Repository-tester** (`@DataJpaTest`, junit-profil): Att en ny rad är låst till transaktionens slut, `FOR UPDATE`,
  synlighetsfrågorna, sortering och paginering, raderingen av "kunder som inte längre är parter", radering av teknisk
  logg med `LIMIT`, urvalet till den nattliga skyddskontrollen och till rensningen av kunder utan innehåll, och den
  rekursiva frågan för SNI-kodernas sökvägar ([§5.5]). Etiketternas unika nyckel: `VIP` och `vip` krockar, också
  globalt, medan `Hög` och `Hog`, och samma namn i olika namespaces, inte gör det. Förslagen med `%` och `_` i texten
  ([§5.7]). Samtidighetstester där två transaktioner skapar samma kund (`NOT_SUPPORTED`, `TransactionTemplate`, latch
  och barriär): läser den andra efter att den första har skapat kunden väntar den och hittar kunden, och har båda läst
  först får den andra en dubblerad nyckel, som `DeadlockRetry` gör om ([beslut 92]). Resultatet blir en kund. Ett där
  två trådar skriver samma nya SNI-noder med `DeadlockRetry` och resultatet blir en rad per nod utan undantag, och ett
  där två trådar skapar samma etikett och båda får samma id.
- **Servicetester** (Mockito): Skyddsnivån: tabelldrivet över alla kombinationer av de tre källorna, Citizens flaggor
  och `UNKNOWN` ([§5.4]), att namn, adresser, kontaktuppgifter och profil sparas och står kvar när kunden blir skyddad,
  att en kontaktpersons nivå räknas fram från källans `protection`, kunden, `registry_person` och den fasta nivån
  ([§5.3]), att kundens nivå räknas fram ur personens rad och `registry_party_unknown`, och `PROTECTION_CHANGED`, också
  när den beror på att personens rad har ändrats ([§5.4]). Uppslag på personnummer.
  Funktionärerna ([§5.5]): att engagemangsanropets poster blir kontaktrader med partyId, att numret aldrig sparas,
  `UNVERIFIED` för ett nummer som inte finns och att raderna står kvar vid en automatisk radering.
  Kontaktinställningarna ([§5.6]): ett annat id för samma partyId avgörs på `sourceModified`, en kanal som finns på
  flera ställen visas en gång, och raden raderas med `CUSTOMER DELETE` och via REST. Ändringskön ([§5.5]): urvalet via
  index, kommunen för första träffen, `PROFILE_NOT_FOUND` och omförsök. Kanalvärden som skiljer sig bara i skiftläge
  eller blanksteg ([§5.3]). `DeadLetterHealthIndicator` (tom kö, kö med meddelanden, kö som saknas) och
  `UnclassifiedRoleHealthIndicator` (inga och några rader med `UNCLASSIFIED`). Hela versionsmatrisen, tabelldrivet med
  alla celler i [§3.4]. Klassningen av parter ([§5.3]), "nyast vinner" för namn och adresser, valet av kontaktpersonens
  adress, historik bara när raden är ny eller `v > s`, att sista engagemanget tar bort kunden men inte när den har
  noteringar eller kontaktpersoner från REST, att en automatisk radering inte tar personens kontaktpersoner från REST
  hos andra kunder, att den nattliga kontrollen raderar en kund som inte har något kvar ([§3.6]), legalId-mappning och
  404, valideringsfel, notering och kontaktperson som skapar kund (PRIVATE, ENTERPRISE, Citizen tom, okänd part),
  synlighetsregler och 404-fall. Valideringen av SNI-kodernas sökvägar, tabelldrivet med ett fall per regel, och att
  bara nya eller ändrade noder skrivs ([§5.5]). Etiketterna: att bara nya etiketter skrivs och loggas, gränsen på 50,
  okänd etikett och etikett i en annan kommun, och att en kund med bara etiketter raderas automatiskt ([§5.7]).
  Noteringarnas deltagare och bilagor ([§6.1]): deduplicering och ersättning av deltagarna, taket på tio bilagor,
  filnamnet utan sökväg, och att minnesbudgeten ger 503 innan kunden låses och släpps också när skrivningen faller.
- **Integrationstester (enhet)**: `CitizenIntegration`, `LegalEntityIntegration`: mappning, `Optional.empty` vid 404,
  att undantag inte sväljs och att legalId inte finns i några meddelanden. `MessageListener`: källan tas ur
  `cloudEvents:source`, och ett meddelande från en källa som inte finns i `integration.sources` ackas utan att
  tillämpas, med en WARN första gången per källa. `RegistryChangeListener`: ett meddelande som inte berör någon kund
  kastas utan anrop.
- **Resource-tester** (`@ResourceTest`, WebTestClient): Happy path per endpoint. `*ResourceFailureTest`: alla
  valideringsfel och Problem-mappningar.
- **IT** (`AbstractAppTest`, WireMock): En klass per resurs, med happy case och felfall enligt regeln ovan. `MessageIT`:
  en `RabbitMQContainer` som deklarerar köerna som topologin gör, och ett meddelande per väg: `UPDATE` och `DELETE` för
  varje objekttyp, `CUSTOMER UPDATE`/`DELETE`, `CONTACT_SETTING UPDATE`/`DELETE` ([§5.6]), legalId stubbat i WireMock,
  en kontaktperson och ett meddelande i ändringskön ([§5.5]).
  Allt ligger i en klass, eftersom `@DynamicPropertySource` ger en egen Spring-context. Mönster: party-assets
  `origin/publish-asset-events` `AssetEventsIT`. IT-databasen har `max_allowed_packet` som driften ([§12]), och
  `NoteAttachmentIT` lägger till och hämtar en fil på 50 MB.
- **Schematester** (JUnit, två databaser i en MariaDB-testcontainer: en som Flyway migrerar och en som skapas från
  `schema.sql`):
  - `SchemaParityTest`: Jämför tabeller, kolumner, index (namn, kolumner, unikhet) och FK (namn, `DELETE_RULE`) i
    `information_schema` mellan databaserna. Visar också att varje tabell har `created`, och `modified` bara där
    [beslut 77] anger, och att Flyways skript går att köra en gång till utan att schemat ändras ([§4.4]).
  - `CascadeTest`: I båda databaserna raderar `DELETE FROM customer` `customer_address`, `engagement`,
    `engagement_history`, `engagement_role`, `contact`, `contact_channel`, `note`, `note_history`, `note_participant`,
    `note_attachment`, `note_attachment_data`, `customer_asserted_protection`, `customer_label` och profilens tabeller
    (`enterprise_*`). `technical_log`, `source_object`, `search_index_queue`, `registry_person`, `contact_setting`,
    `sni_classification`, `label` och personens kontaktrader hos andra kunder (`party_id`) lämnas orörda.
    `DELETE FROM label` raderar etikettens rader i `customer_label` men ingen kund. Varje fall rullas tillbaka.
- **`OpenApiSpecificationIT`**: `openapi.yaml` stämmer med koden.
- **Sök (enhet)**: `CustomerDocumentBinder`: deduplicering, gruppering per namespace, att en skyddad kund
  indexeras med alla fält, telefonnormalisering, taket på 500 värden med kundens egna värden först, etiketter,
  kontaktinställningar, funktionärer, `business` och `workplaces`. `SearchIndexRelay`: kund som finns, kund som
  saknas, fel i batch, fel på enskild rad och `attempts`. `CustomerSearchService`: 503, gränsen för result window,
  taket på ord, när telefon- och referensklausulen tas med, att felen från OpenSearch ger 504, 400, 503 och 500 utan
  dess meddelande och loggas utan frågan, sortering, och att träffarna läses ur databasen i OpenSearchs ordning med
  `protectionLevel` därifrån. Fasaden mot Hibernate Search (`CustomerSearchIndex`) mockas, men inte DSL:en.
  `CustomerSearchIndexTest` visar native-predikatet utan filter och att en ensam `*` escapas.
  `CustomerSearchResourceFailureTest` visar taket på namespaces, kroppens regler och `sort`, utan frågan i svaret
  eller loggen. `ReadServiceDatabaseTest` visar mot MariaDB att `hasProtectedContacts` läses med en fråga, med och utan
  filter.
- **Sök (IT)**: `CustomerSearchIT` med en OpenSearch-testcontainer, som startas av en `EnvironmentPostProcessor` som i
  SM. Happy case: sökning på namn, en av flera adresser och telefon i ett annat format, kontakt i ett namespace och
  globalt, med och utan namespace-filter, en etikett i ett namespace och globalt (C19), ett meddelande som via relayn
  blir sökbart, reindexering, och den största tillåtna frågan utan filter mot ett index med 90 namespaces, där varje
  namespace har värden i alla sina textfält. Med 150 namespaces ger samma fråga 400 och en WARN utan frågan.
  `CustomerSearchFailureIT` har en WireMock i OpenSearchs ställe, eftersom testcontainern inte kan svara långsamt
  eller med ett valt fel: timeout ger 504, 5xx, 429 och `cluster_block_exception` ger 503, och en fråga som OpenSearch
  avvisar ger 400 utan OpenSearchs meddelande. Frågan finns aldrig i svaret eller loggen.
- **Sökindex (IT)**: `SearchIndexIT` mot samma testcontainer: spiken med `writeSync`, hela dokumentet för ett företag,
  relayn efter commit, en kund som saknas, avvisade dokument och `attempts`, normalizers och sortering, versionen,
  reindexeringen med jobbens status, låset och ett index som har försvunnit. `SearchDisabledIT` visar tjänsten med
  sökningen avstängd, och `SearchUnreachableIT` med sökningen påslagen och en OpenSearch som inte går att nå. I båda
  ger en sökning 503.
  `SearchIndexQueuePlanTest` visar med `EXPLAIN` att relayns två frågor läser
  `idx_search_index_queue_prioritized_created_attempts` utan filesort och prövar `attempts` i indexet.

Topologins argument och policyer (single-active-consumer, delivery-limit och DLX) testas inte automatiskt. De granskas i
PR:en mot rabbitmq-topology-repot ([§3.2]).

[§3.4]: 03-meddelanden.md#34-versionsmatrisen
[§5.3]: 05-synlighet-och-kunddata.md#53-kunder-kontaktpersoner-och-kontaktuppgifter
[§5.4]: 05-synlighet-och-kunddata.md#54-skyddad-identitet
[§5.5]: 05-synlighet-och-kunddata.md#55-företagsuppgifter
[§3.6]: 03-meddelanden.md#36-kundradering
[§5.6]: 05-synlighet-och-kunddata.md#56-kontaktinställningar
[§5.7]: 05-synlighet-och-kunddata.md#57-etiketter
[beslut 77]: 00-beslutslogg.md#beslut-77-alla-tabeller-har-tidsstämplar-för-gallring
[§6.1]: 06-rest-api.md#61-endpoints
[§12]: 12-drift.md
[§4.4]: 04-datamodell.md#44-flyway
[beslut 92]: 00-beslutslogg.md#beslut-92-rader-skapas-med-spring-data-och-en-samtidig-dubblett-görs-om
[beslut 102]: 00-beslutslogg.md#beslut-102-it-tester-får-täcka-felfall
[§3.2]: 03-meddelanden.md#32-topologi

