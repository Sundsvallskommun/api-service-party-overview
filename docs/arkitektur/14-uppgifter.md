# 14. Uppgifter att bygga

Del av [arkitekturen för party-overview](README.md).

Varje uppgift går att slå ihop för sig. Acceptanskriterierna kan klistras in i en Jira-subtask. **C** är party-overview,
**T** är infrastrukturen (RabbitMQ, OpenSearch och driftsättningens förutsättningar) och **SM**, **PA**, **CT**, **CD**,
**CS**, **BY** och **IC** är publicerarna. **BY** är ByggR, som byggr-integrator publicerar, och **IC** är
invoice-cache, som publicerar Raindances fakturor. Formatet (**F1**) ägs av beställaren, definieras i ett
AsyncAPI-dokument i party-overview ([§3.1]) och byggs som uppgiften F1. Ändringskön för företag och personer (**F2**)
ägs av sin förvaltare, och SNI-kodernas sökväg i LegalEntity (**F3**) ägs av LegalEntitys förvaltare. **SMR1**, **SMR2**
och **SMR5** ägs av SupportManagement och byggs utanför den här planen: de behöriga användarna på ärendet (SMR1), den
maskerade vyn med regeln för vem som är ärendeägare (SMR2) och markeringen för känsligt ärende (SMR5). Det som återstår
att ta reda på står i [§13.1].

**Gäller alla uppgifter (Definition of Done):**

- För uppgifter med kod: `mvn clean verify` är grönt och JaCoCo-gränsen uppfylld.
- `openapi.yaml` är regenererad och WireMock-stubbarna uppdaterade när API:t ändras.
- Javadoc och kommentarer beskriver vad koden gör.
- Inga TODO:s.
- README är uppdaterad när konfiguration eller drift påverkas.
- De inställningar i [§12] som uppgiften använder ligger i `application.yml`. C1 lägger bara in de inställningar som
  gäller hela tjänsten.
- Varje endpoint i party-overview som ändrar något deklarerar `X-Sent-By` som obligatorisk header, så att den står i
  `openapi.yaml` ([§6]).

| Steg | Id  |                                        Uppgift                                        |           Beror på            |
|------|-----|---------------------------------------------------------------------------------------|-------------------------------|
| 1    | C1  | Projektgrund                                                                          | —                             |
| 1    | T4  | Behörighet och klienter för Citizen och LegalEntity                                   | —                             |
| 1    | F1  | Meddelandeformatet och AsyncAPI-dokumentet                                            | —                             |
| 2    | C2  | Datamodell, Flyway och schemaverifiering                                              | C1                            |
| 3    | C3  | Integrationer mot Citizen och LegalEntity                                             | C1, C2, T4                    |
| 4    | C4  | Partsroller via REST                                                                  | C2                            |
| 5    | C5  | Meddelandekärnan                                                                      | C2, C3, C4, F1                |
| 6    | C6  | Kundmeddelanden (`CUSTOMER`)                                                          | C5                            |
| 7    | C7  | Läs-API för kund, kontakter, engagemang och historik                                  | C2, C3, C4                    |
| 8    | C8  | Noteringar                                                                            | C3, C5                        |
| 9    | C9  | Kundradering via REST och API för teknisk logg                                        | C5, C6                        |
| 10   | C10 | Skyddad identitet: nattlig kontroll                                                   | C3, C5, C7, C9                |
| 11   | T2  | Egen OpenSearch-container per miljö                                                   | —                             |
| 12   | C12 | Sökindex: Hibernate Search, kö och relay                                              | C2, C3, C5, T2                |
| 13   | C13 | Sök-endpoint                                                                          | C5, C7, C12                   |
| 14   | T1  | Exchangen och kön i rabbitmq-topology                                                 | —                             |
| 15   | C11 | RabbitMQ-lyssnare och `MessageIT`                                                     | C5, C6, C7, T1                |
| 16   | C22 | Begränsade ärenden och känslighetsmarkeringen i meddelandeformatet och party-overview | C5, C7, C11, C12, C13, F1     |
| 17   | SM1 | SupportManagement: outbox, relay och publicering                                      | T1, F1, C22, SMR1, SMR2, SMR5 |
| 18   | SM2 | SupportManagement: grundladdning                                                      | SM1, C22, SMR1, SMR2, SMR5    |
| 19   | CD1 | Casedata: outbox, relay och publicering                                               | T1, F1                        |
| 20   | CD2 | Casedata: grundladdning                                                               | CD1                           |
| 21   | PA1 | party-assets: outbox, relay och publicering                                           | T1, F1                        |
| 22   | PA2 | party-assets: grundladdning via outbox                                                | PA1                           |
| 23   | CT1 | contract: tidsstämplar                                                                | —                             |
| 24   | CT2 | contract: outbox, relay och publicering                                               | CT1, T1, F1                   |
| 25   | CT3 | contract: grundladdning                                                               | CT2                           |
| 26   | T3  | Ändringskön i rabbitmq-topology                                                       | F2, T1                        |
| 27   | C14 | Företagsprofilen från ändringskön                                                     | C3, C5, C7, C11, T3, F2       |
| 28   | C15 | Skyddskontroll från ändringskön                                                       | C7, C10, C14, F2              |
| 29   | C16 | Kontaktpersoner via REST                                                              | C6, C7, C8, C9, C10, C13      |
| 30   | CS1 | ContactSettings: outbox, relay och publicering                                        | T1, F1                        |
| 31   | CS2 | ContactSettings: grundladdning                                                        | CS1                           |
| 32   | C17 | Kontaktinställningar från ContactSettings                                             | C5, C6, C7, C9, C11, C12      |
| 33   | C18 | SNI-kodernas sökväg                                                                   | C2, C3, C5, C7, F3            |
| 34   | C19 | Etiketter                                                                             | C2, C5, C7, C9, C12, C13      |
| 35   | T5  | Klassning av partsrollerna                                                            | —                             |
| 36   | C20 | Bilagor på noteringar                                                                 | C2, C8                        |
| 37   | BY1 | ByggR: verifiering i testmiljön                                                       | —                             |
| 38   | T6  | Behörighet och klient för Party i byggr-integrator                                    | —                             |
| 39   | BY2 | ByggR: hämtning, mappning och kopia                                                   | BY1, C3, T6                   |
| 40   | BY3 | ByggR: outbox, relay och publicering                                                  | BY2, T1, F1                   |
| 41   | BY4 | ByggR: grundladdning och vitlistor                                                    | BY2, BY3, T5                  |
| 42   | IC1 | invoice-cache: jämförelse, spärr och historik                                         | —                             |
| 43   | T7  | invoice-cache som publicerare i rabbitmq-topology                                     | T1                            |
| 44   | C21 | Fakturor i meddelandeformatet och party-overview                                      | C5, C11, F1                   |
| 45   | IC2 | invoice-cache: partyId, outbox, relay och publicering                                 | IC1, T7, C21                  |
| 46   | IC3 | invoice-cache: grundladdning                                                          | IC1, IC2, C11, C21            |

## C1 — Projektgrund

**Bygg:**

- Ta bort POC-koden (`integration/source`, `EventService`, `PartyOverviewService`, POC-entiteter och tester,
  `PartyOverviewIT`).
- I `pom.xml`: byt `spring-boot-starter-amqp` mot `dept44-starter-rabbitmq`, och lägg till `dept44-starter-feign` och
  `dept44-starter-scheduler`. `dept44-service-parent` 8.2.0 och `dept44-common-validators` finns redan.
- Lägg in de inställningar i [§12] som gäller hela tjänsten i `application.yml`: `dept44.rabbitmq.enabled`,
  PII-maskningen, `integration.sources` utom källorna `CONTACT_SETTINGS` och `INVOICE_CACHE`, som C17 och C21 lägger
  till, och storleken på trådpoolen för schemalagda jobb och på databaspoolen. Övriga inställningar läggs in av den
  uppgift som använder dem.
- `SourceProperties` (`integration.sources`, `@Validated`), som C4 och C11 använder.
- `SentByUtil`, som hämtar anroparen ur dept44:s `Identifier` och ger 400 enligt [§6] när `X-Sent-By` saknas, inte går
  att tolka eller har ett värde över 255 tecken. C4, C8, C9, C12, C16, C19 och C20 använder den.
- README skrivs om efter detta dokument.

**Acceptans:**

- Tjänsten startar med `dept44.rabbitmq.enabled=false` utan någon anslutning till RabbitMQ.
- Tjänsten startar inte om `integration.sources` är tom eller om en källa saknar kö. Den startar inte heller om en
  källas namn har annat än versaler A till Z, siffror och understreck, inte börjar med en bokstav eller har mer än 64
  tecken, eller om en källa sätts med en miljövariabel ([§12]). Den startar inte om en källa heter `LEGAL_ENTITY` eller
  `REST`, som är reserverade för kontaktraderna ([§4.3]), eller om två källor har samma kö, oavsett skiftläge.
- `management.health.rabbit.enabled` är borttagen ur `application.yml`.
- dept44:s PII-maskning är påslagen med alla kategorier.
- `spring.task.scheduling.pool.size` är minst antalet schemalagda jobb ([§12]). Ett test med två schemalagda metoder
  visar att den ena körs medan den andra pågår.
- Ingen POC-kod finns kvar, och `openapi.yaml` är regenererad utan POC:ens endpoint.
- `SentByUtil` ger värdet för `joe01doe; type=adAccount` och ger 400 för en saknad header, för `joe01doe` utan `type=`
  och för ett värde på 256 tecken. `Anna Berg; type=custom` ger `AnnaBerg` med typen `CUSTOM`, och `type=adaccount` ger
  typen `CUSTOM` ([§6]). Enhetstest.

## C2 — Datamodell, Flyway och schemaverifiering

**Bygg:**

- En ny `V1_0__create_tables.sql` med alla tabeller i [§4.3], inklusive `shedlock`.
- Entiteter för alla tabeller i [§4.3], med mappning, index och FK, så att `schema.sql` kan genereras från dem. Det
  gäller också kolumnerna i `contact` som bara kontaktpersonerna från REST använder, och `contact_setting`,
  `sni_classification`, `label`, `customer_label`, `note_attachment` och `note_attachment_data`, vars frågor och
  flöden läggs till i C16, C17, C18, C19 och C20. Dessutom `AbstractHistoryEntity`, `AbstractAssignedIdEntity` för
  entiteterna vars id sätts av anroparen ([§9]), adressens `@Embeddable` och enums.
- Repositories med grundfrågorna som Spring Data-metoder utan SQL ([§9], [beslut 92]): låsningen av `source_object`
  och `customer`, och markeringen i `search_index_queue` ([§6.2]). Frågorna för ett visst flöde läggs till i uppgiften
  som bygger flödet.
- Kanaltabellerna som `@ElementCollection` av en `@Embeddable`, med primärnycklarna `(contact_id, type, value)` och
  `(contact_setting_id, type, value)` ([§4.2]).
- Tidszonen för tidsstämplarna i `application.yml` ([§12], [beslut 91]) och kolumnordningen i junit-profilen
  ([§4.4]).
- `DeadlockRetry`, som gör om en hel transaktion vid `PessimisticLockingFailureException` och vid en dubblerad nyckel
  ([beslut 92]), så att den körs högst tre gånger, utanför transaktionen ([§3.6]). C4, C5, C8, C9, C10, C14, C15, C16,
  C17, C18, C19 och C20 använder den.
- `schema.sql`, `CascadeTest` och `SchemaParityTest` ([§10]).

**Acceptans:**

- Namn, kolumner, index och FK stämmer exakt med [§4.3]. Varje FK under `customer` har `on delete cascade`, både i
  Flyway och i `schema.sql`.
- `SchemaVerificationTest` och `SchemaParityTest` är gröna. Om ett index tas bort i bara den ena källan blir
  `SchemaParityTest` röd. Det provas manuellt en gång.
- `SchemaParityTest` kör Flyways skript en gång till efter migreringen, utan fel och utan att schemat ändras ([§4.4]).
- `CascadeTest`, både mot Flyway och mot `schema.sql`: `DELETE FROM customer WHERE id = ?` lämnar noll rader i
  `customer_address`, `engagement`, `engagement_history`, `engagement_role`, `contact`, `contact_channel`, `note`,
  `note_history`, `note_attachment`, `note_attachment_data`, `customer_asserted_protection`,
  `enterprise_profile`, `enterprise_workplace`, `enterprise_workplace_address`, `enterprise_workplace_sni_code`,
  `enterprise_proceeding` och `customer_label` för kunden. Raderna i `technical_log`, `source_object`,
  `search_index_queue`, `registry_person`, `contact_setting`, `sni_classification` och `label` finns kvar, och likaså
  kundens kontaktrader hos andra kunder (`party_id`).
- `CascadeTest`: `DELETE FROM label WHERE id = ?` lämnar noll rader i `customer_label` för etiketten, och kunderna
  finns kvar.
- Varje tabell utom kanaltabellerna, `shedlock` och `flyway_schema_history` har `created` som
  `datetime(6) not null`.
  Tabellerna som [§4.2] räknar upp har också `modified` som `datetime(6)` som får vara null, och övriga har ingen
  `modified` ([beslut 77]). `SchemaParityTest` läser det i `information_schema` och blir röd för en tabell som saknar en
  kolumn den ska ha, har en `modified` den inte ska ha eller har fel typ eller nullbarhet.
- `created` och `modified` sätts av `@PrePersist`/`@PreUpdate`, trunkeras till millisekunder och testas per entitet. En
  ny rad har `modified` null. En ändrad rad får `modified` och behåller `created`.
- Tidsstämplarna lagras i UTC, både från entiteterna och från parametrarna i native satser. Ett repository-test läser
  kolumnen direkt för en tid i timmen som upprepas när sommartiden slutar ([beslut 91]).
- Repository-tester: en ny rad i `source_object` och `customer` skapas med `saveAndFlush`, får `created` och är låst
  till transaktionens slut. En andra rad med samma unika nyckel ger en dubblerad nyckel.
- Samtidighetstester med två transaktioner som skapar samma kund: läser den andra efter att den första har skapat
  kunden väntar den och hittar kunden. Har båda läst innan någon skapade kunden får den andra en dubblerad nyckel, och
  med `DeadlockRetry` hittar den kunden i andra försöket. Det blir en kund i båda fallen ([beslut 92]).
- Markeringen i `search_index_queue` ger en kund som inte är markerad en rad med version 0. En kund som redan är
  markerad får högre version och noll försök och behåller `created`, och en prioriterad markering tas aldrig bort av en
  senare. Raden är låst till transaktionens slut, och markeringen kräver en transaktion ([§6.2]). En ny rad för en kund
  som redan är markerad ger en dubblerad nyckel och lämnar markeringen orörd, och detsamma gäller en ny SNI-nod med en
  kod som redan finns. En rad som har lästs eller sparats och sparas igen uppdateras. Ett test kontrollerar att varje
  entitet vars id sätts av anroparen, utom de med `@MapsId`, ärver `AbstractAssignedIdEntity` ([§9]).
- `DeadlockRetry` gör om en transaktion som faller på deadlock eller en dubblerad nyckel och kastar felet efter tre
  misslyckade försök. Det testas med en `CannotAcquireLockException` och en dubblerad nyckel i första försöket. Ett
  annat brott mot en constraint, t.ex. `not null`, kastas direkt. En dubblerad nyckel i sista försöket kastas som
  `ConcurrencyFailureException` om ett tidigare försök föll på ett lås, och som den är om alla tre föll på en dubblerad
  nyckel ([§3.6]).
- Adressens `@Embeddable` har nullbara kolumner, och `address_type` är `not null` i `customer_address` och
  `enterprise_workplace_address` via `@AttributeOverride`. `text`-kolumnerna har `columnDefinition = "text"` ([§4.2]).
- `value` i de två kanaltabellerna, och `role` i `engagement_role`, har kollationen
  `utf8mb4_bin`, både i Flyway och i `schema.sql`. Ett repository-test sparar `Anna@x.se` och `anna@x.se` som två
  kanaler på samma kontaktrad, och `Applicant` och `APPLICANT` som två roller på samma engagemang, utan undantag
  ([§4.2]).
- `data` i `note_attachment_data` är `longblob`, både i Flyway och i `schema.sql` ([§4.3]).

## C3 — Integrationer mot Citizen och LegalEntity

**Bygg:**

- Kodgenereringen för `citizen.yaml` och `legalentity.yaml` med openapi-generator ([§9]).
- `CitizenClient`/`CitizenIntegration` med:
  - `getPartyIds` (batch, `POST /{municipalityId}/guid/batch`) för personnummer → partyId ([§7.1])
  - `getCitizen` och `getCitizens` (batch), som båda returnerar skyddsnivå, Citizens värden för `classified` och
    `protectedNR`, namn och folkbokföringsadress ([§5.4], [§7.2])
- `LegalEntityClient`/`LegalEntityIntegration` med:
  - `getPartyId` (`GET /{municipalityId}/{organizationNumber}/guid`) för organisationsnummer → partyId ([§7.1])
  - `getLegalEntity` (`GET /{municipalityId}/{legalEntityId}`), som returnerar namn, postadress, besöksadress och
    organisationsnummer, och företagsprofilen med arbetsställen och förfaranden, mappad av `LegalEntityMapper`
    ([§5.5], [§7.2])
  - `getOfficers` (`GET /{municipalityId}/engagements/organization/{organizationNumber}`), som returnerar
    funktionärerna med namn, funktion och nummer ([§5.5], [§7.2])
- `EnterpriseSniCodeUtil`, en ren funktion som räknar fram företagets SNI-koder ur arbetsställenas sparade rader
  ([§5.5]). C7 och C12 använder den.
- Partytypen för ett partyId avgörs med `getCitizen` och `getLegalEntity` ([§7.2]). En enskild firma känns igen på att
  organisationsnumret är ett personnummer ([§5.4]). Numret sparas aldrig. `LegalEntity.kind()` skiljer en enskild
  firma, ett annat företag och ett nummer som saknas eller har fel format eller kontrollsiffra, så att det okända
  fallet inte tas för ett företag.
- legalId valideras mot formatet i [§3.1], per partytyp och med kontrollsiffran, innan det skickas ([§7.1]).
- Ett eget undantag utan URL för IO-fel ([§7.1]).
- `logbook.excluded.paths` för alla anrop till Citizen och LegalEntity ([§12], [beslut 94]).
- Konfiguration med OAuth2 och circuit breaker, där `ClientProblem` inte räknas som fel ([§12]). Instansnamnen är
  klienternas `CLIENT_ID`.
- Svaret för SCA Forest Products, med påhittade personuppgifter, som testdata i `src/test/resources/legalentity/`.
  Ett IT som anropar Citizen eller LegalEntity lägger sina WireMock-stubbar i sin egen katalog, eftersom dept44 laddar
  stubbarna per IT-klass och testfall ([§10]).

**Acceptans:**

- En serie 400 från LegalEntity eller Citizen öppnar inte circuit breakern, men en serie 5xx eller timeouts gör det
  ([§12]).
- 404 på ett enskilt anrop ger `Optional.empty`, och 5xx ger `ServerProblem` som inte sväljs. 400 från LegalEntitys
  uppslag ger också `Optional.empty`. Ett element utan `success` i Citizens batchsvar ger ingen mappning, och ett
  legalId med fel format eller fel kontrollsiffra skickas inte.
- Ett `ENTERPRISE`-nummer slås upp mot LegalEntity och aldrig mot Citizen, också en enskild firmas nummer med 10 eller
  12 siffror. Ett `PRIVATE`-nummer slås upp mot Citizen.
- `LegalEntity.kind()` ger `SOLE_TRADER` för ett personnummer med 10 eller 12 siffror, `COMPANY` för ett annat
  organisationsnummer, och `UNKNOWN` när numret saknas eller har fel format eller kontrollsiffra, t.ex. `121212-1212`
  ([§5.4]). Enhetstest.
- Ett tiosiffrigt personnummer får århundradet enligt [§5.4]. Det testas med gränsfallen: dagens datum ger innevarande
  sekel, och morgondagens datum ger förra seklet.
- En timeout mot LegalEntitys uppslag ger ett undantag vars meddelande och stacktrace saknar organisationsnumret, och
  startern klassar det som ett avbrott (`TransientFailures.isOutage`). Testet stubbar en fördröjning som är längre än
  read timeout.
- Ett svar från LegalEntity som bryts av efter statusen är ett serverfel, som startern gör om men inte räknar som ett
  avbrott (`TransientFailures.isTransient` men inte `isOutage`). Testet stubbar ett svar som bryts av ([§3.7]).
- 429 och 408 görs om till ett avbrott när partyId slås upp. När skyddsstatus hämtas ger de samma resultat som när
  Citizen inte svarar ([§3.7]).
- Inga legalId i några loggrader eller undantagsmeddelanden. Testet stubbar ett fel vars detail innehåller ett legalId
  och kontrollerar att det inte syns i undantaget.
- LegalEntitys uppslag och engagemangsanrop, med organisationsnumret i URL:en, finns inte i loggern
  `se.sundsvall.dept44.payload`, och inget `PRIVATE`-personnummer skickas i en URL. Det verifieras med ett test. En
  enskild firmas nummer står i LegalEntitys URL ([beslut 32]).
- Partytypen: en person som Citizen känner ger `PRIVATE`, ett företag som bara LegalEntity känner ger `ENTERPRISE`,
  ett partyId som ingen av dem känner ger `Optional.empty`, och 5xx från någon av dem ger ett fel och aldrig
  `Optional.empty`.
- Utan behörighet i Metakatalogen svarar Citizen 401 och inte ett filtrerat svar. Det verifieras i testmiljön ([§5.4]).
- I testmiljön verifieras också:
  - att `guid/batch` ger `personId` även för personer med skyddade personuppgifter
  - att Citizen svarar 5xx på hela `guid/batch`-anropet, och inte per element, när felet är tillfälligt ([§7.1]).
    Resultatet gäller också byggr-integrators uppslag via api-service-party ([beslut 82])
  - vilken version av LegalEntity som har `…/{organizationNumber}/guid`
  - i vilket format LegalEntity ger en enskild firmas organisationsnummer, och vilket format `…/guid` tar emot för det
  - vilka värden Citizen har i `addressType`, och att folkbokföringsadressen har `POPULATION_REGISTRATION_ADDRESS`
  - vad engagemangsanropets `identity.code`, `identity.type` och `relations[]` innehåller för ett aktiebolag med
    styrelse och revisor, och vad anropet svarar för ett företag utan funktionärer ([§13.1])

  Resultaten dokumenteras i README. Är `identity.code` inte funktionärens personnummer eller organisationsnummer
  stoppas uppgiften, och [beslut 70] tas upp igen.

- Citizen anropas med `ShowClassified=true` i alla anrop, också `guid/batch` ([beslut 93]). Flaggorna tolkas enligt
  tabellen i [§5.4], med ett testfall per rad. Ett annat värde än `J` och `N` loggas på WARN utan värdet.
  Integrationen returnerar också Citizens värden för `classified` och `protectedNR`, trimmade och med ett tomt värde
  som null, och namn och adress även för en skyddad person.

- Citizens folkbokföringsadress blir en adress av typen `POPULATION_REGISTRATION_ADDRESS`, och andra adresser i svaret
  tas inte med. LegalEntitys `postAddress` och `address` blir `POSTAL_ADDRESS` och `VISITING_ADDRESS` enligt [§7.2].
  En adress där alla fält är tomma tas inte med.

- Företagsprofilen mappas enligt [§5.5], utom att ett värde som är längre än kolumnen kortas först när profilen
  skrivs i C5. Testet använder svaret för SCA Forest Products (organisationsnummer 5563793586) som stub och
  kontrollerar:

  - tio arbetsställen, där huvudarbetsstället har CFAR-nummer 31107162, och arbetsställenas SNI-koder utan de tomma
    elementen
  - storleksklassen `8` "200–499 anställda", juridisk form `49` och kommunen för företagets säte `2281`
  - besöksadressen "SKEPPARPLATSEN 1" och en postadress med bara postnummer och ort
  - att tomma strängar blir null
- `EnterpriseSniCodeUtil` ger 70100, 72190, 86212 och 91012, i den ordningen, för arbetsställena i SCA-stubben.
  Enhetstester täcker ett företag utan huvudarbetsställe, ett med två, och ett arbetsställe utan storleksklass eller med
  en som inte är ett tal, som räknas som minst.
- En SNI-kod sparas utan punkter och blanksteg, så att `62.010` blir `62010` ([§5.5]). Enhetstest.
- `fullSignatureDescription` och `officers` finns inte i integrationens modell, och ingenting ur LegalEntitys svar
  loggas. Engagemangsanropets funktionärer mappas med namn, funktion och nummer, och numret finns bara i minnet, aldrig
  i en entitet eller loggrad ([§5.5]). Funktionen är beskrivningarna i `relations[]` med kommatecken emellan, och 404
  ger en tom lista. Profilen har inget organisationsnummer.
- Tolkningen av `classified` och `protectedNR` ([beslut 41]) verifieras i testmiljön mot en sekretessmarkerad testperson
  och en testperson med skyddad folkbokföring. Resultatet dokumenteras i README.
- 401 från Citizen ger en `ClientProblem` vars detail säger att behörigheten i Metakatalogen saknas.
- Ingenting ur Citizens svar loggas.

## C4 — Partsroller via REST

**Bygg:**

- `PartyRoleResource`, `PartyRoleService` och repository för `party_role`, enligt [§4.3] och [§6.1].
- `truncate.sql`, som tömmer alla tabeller utom `flyway_schema_history` och `shedlock` före varje IT-test som skriver
  data.
- `UnclassifiedRoleHealthIndicator` ([§12.2]).

**Acceptans:**

- `PUT` ersätter källans roller som en helhet, också de med `UNCLASSIFIED`: källans rader raderas och listan skrivs,
  så `created` och `created_by` visar den senaste ändringen. En tom lista tar bort alla.
- Ett `PUT` som faller på deadlock görs om med `DeadlockRetry` från C2.
- En källa som saknas i `integration.sources` ger 400, utom med en tom lista, som tar bort källans rader ([§12.2]). En
  lista med fler än 10 000 roller ger 400. En roll över 64 tecken ger 400. Rollerna trimmas, och en tom eller blank roll
  sparas som den tomma rollen `""`, som klassar parter utan roller ([§5.3]). En post utan `role`, eller med `role` null,
  ger 400 ([beslut 95]).
- `namespace` är valfritt och valideras med `@ValidNamespace(nullable = true)`. En roll utan namespace gäller källans
  alla namespaces.
- Varje roll har `classification` `CUSTOMER`, `CONTACT_PERSON` eller `IGNORED`. `UNCLASSIFIED`, ett annat värde och ett
  saknat värde ger 400. Samma roll två gånger i listan med samma namespace ger 400, också när rollerna eller namespacena
  bara skiljer sig i skiftläge.
- `GET` returnerar alla roller i kommunen utan sidindelning, med `source` och `roles[]` per källa ([§6.1]). En roll har
  namespace och klassning, och de med `UNCLASSIFIED` är med.
- `created_by` sätts från `X-Sent-By`, och ett anrop utan den headern ger 400.
- `UnclassifiedRoleHealthIndicator` är `UP` utan rader med `UNCLASSIFIED` och `RESTRICTED` med dem, med antalet per
  kommun och källa i detaljerna men utan rollkoderna. Den ingår inte i grupperna `liveness` och `readiness`, och ett
  `PUT` utan rollen gör den `UP` igen ([§12.2]).
- Resource-test, failure-test och IT enligt [§10].

## C5 — Meddelandekärnan

**Bygg:**

- Valideringen av meddelandet med `@Valid` på parametern `ObjectMessage` i en `@Validated`-böna ([§3.3]). Utan `@Valid`
  gäller varken schemats regler eller `@ValidObjectMessage`, som kontrollerar reglerna i [§3.1] som beror på ett annat
  fält.
- `ObjectChange` och mappningen från `ObjectMessage` ([§3.1]).
- `TechnicalLogWriter`, som markerar kunden i `search_index_queue` för varje rad utom `STALE_MESSAGE_IGNORED` ([§6.2]).
- `MessageService` utan transaktion, som kör `MessageWriter` och sparandet av roller som saknas med `DeadlockRetry`
  från C2, enligt [§3.3]–[§3.6] för `ERRAND`, `ASSET` och `CONTRACT`.
- `EnterpriseProfileService`, som skriver företagsprofilen under kundens lås och kortar ett värde som är längre än
  kolumnen ([§5.5]).
- Klassningen av parter, med roller som saknas sparade som `UNCLASSIFIED`, och kontaktuppgifterna ([§5.3]), "nyast
  vinner" ([§5.2]) och skrivningen av den tekniska loggen ([§8.1]).
- Valet av privatkundens adress från Citizen, där den särskilda postadressen går före folkbokföringsadressen
  ([§7.2]), och att ett meddelande inte raderar den ([§5.2]).
- Ännu ingen lyssnare.

**Acceptans:**

- Versionsmatrisen i [§3.4] testas tabelldrivet, och varje cell har ett eget fall.
- Om samma meddelande tillämpas två gånger blir det ingen dubblerad historik, och den andra loggraden blir
  `ENGAGEMENT_UPDATED`.
- En part som försvinner ur objektet ger `ENGAGEMENT_REMOVED`. Var det kundens sista engagemang och har kunden inga
  noteringar ger det dessutom `CUSTOMER_DELETED`. En kund med en notering finns kvar.
- Parterna klassas enligt tabellen i [§5.3], tabelldrivet med ett fall per rad:
  - En part med en kundroll och partyId blir kund, också när den har en kontaktroll.
  - En part med en kontaktroll ger en `CONTACT_PERSON`-rad på objektets engagemang hos varje kund, både privatkunder
    och företag, och aldrig en egen kund. Ett objekt utan kund ger ingen kontaktrad.
  - En part med bara `IGNORED`-roller ignoreras utan WARN, och dess legalId mappas inte. En part med en roll som
    saknas i `party_role` ignoreras och ger en WARN med källan och rollkoden, utan partyId.
  - En roll som saknas sparas med `UNCLASSIFIED` och objektets namespace, efter klassningen och i en egen
    transaktion. Samma meddelande två gånger ger en rad. En roll som har en klassning för objektets namespace eller
    utan namespace sparas inte.
  - En klassning för objektets namespace går före samma roll utan namespace, och en klassning utan namespace gäller i
    alla namespaces. `Applicant` matchar `APPLICANT`, och namespacet `my_ns` matchar `MY_NS`. En rad med `UNCLASSIFIED`
    räknas som att rollen saknas.
  - Rollerna trimmas före klassningen. ` Applicant ` matchar `APPLICANT`, en blank roll klassas som den tomma rollen,
    och en roll som saknas sparas trimmad.
  - En part utan roller klassas med den tomma rollen `""`. Utan en sådan rad hanteras den som en roll som saknas.
  - En kund som redan har ett engagemang i objektet, och nu bara har roller som saknas i `party_role` eller inga
    roller alls, behåller engagemanget och dess historik oförändrade. Med rollen klassad som `IGNORED` tas engagemanget
    bort.
  - En part med bara legalId och en roll som saknas i `party_role`, som redan har ett engagemang i objektet, behåller
    engagemanget, eftersom legalId mappas innan parterna klassas.
  - Samma partyId två gånger, med en kundroll och en kontaktroll, ger en kund och ingen kontaktrad för personen. Det
    gäller också när personen förekommer en gång med partyId och en gång med bara legalId.
  - En kontaktperson vars legalId inte går att mappa hoppas över.
  - I ett `CUSTOMER`-meddelande blir parten kund oavsett roller.
- En kontaktperson får partens första postadress, annars den första besöksadressen och annars den första
  fakturaadressen ([§5.3]). En part utan adress ger en kontaktrad utan adress, och kundens egen kontaktrad
  (`contact_type = CUSTOMER`) har aldrig någon adress.
- En kontaktpersons legalId mappas till partyId, och partyId sparas på kontaktraden. En kontaktperson sparas oavsett
  skydd ([§5.3]). En person får sig själv som `registry_party_id`. En kontaktperson med `ENTERPRISE` kontrolleras som
  en företagskund och frågas inte i Citizens batch. En enskild firma får ägaren som `registry_party_id`, och ett annat
  företag får `fallback_protection = NONE` utan `registry_party_id`. Partens `protection` sparas som
  `party_protection`.
- En `ENTERPRISE`-kontaktperson som finns som kund i kommunen, utan `registry_party_unknown`, slås inte upp mot
  LegalEntity. Raden får kundens `registry_party_id`, eller `fallback_protection = NONE` när kunden är ett företag som
  inte är en enskild firma, och aldrig båda. Har kunden `registry_party_unknown` slås kontaktpersonen upp som en ny
  företagskund ([§5.3]).
- Kanalernas värden trimmas, och ett tomt värde sparas inte. `Anna@x.se` och `anna@x.se` i samma meddelande ger två
  kanaler utan fel, och `x` och `x ` ger en ([§5.3]).
- En kontaktperson som saknar både partyId och legalId, eller där det inte gick att avgöra om den är en enskild firma,
  får `fallback_protection = UNVERIFIED` utan `registry_party_id` ([§5.3]).
- Varje `registry_party_id` på en kund eller en kontaktrad har en rad i `registry_person` efter commit. Citizen anropas
  bara för de personer som saknar rad eller har `UNKNOWN`, också när en ny kund skapas. Svarar Citizen inte, eller
  saknar post, skapas raden med `UNKNOWN` ([beslut 90]).
- Ett svar som ändrar en persons rad räknar om nivån för alla kunder som pekar på personen, också i andra kommuner,
  i samma transaktion. Kunderna låses före personens rad, och en ändrad nivå loggas som `PROTECTION_CHANGED` ([§5.4]).
- En kund som meddelandet inte gäller, men vars nivå ändras av svaret, t.ex. personens kund i en annan kommun, får
  `PROTECTION_CHANGED` med kanalen `MESSAGE` och meddelandets id, men utan källa, objekttyp, objekt-id, operation,
  version och `performed_by` ([§8.1]).
- Två meddelanden som hämtar Citizen för samma person och skriver i omvänd ordning ger svaret från det anrop som
  startade senast. Det äldre svaret ändrar varken nivå eller Citizens värden i `registry_person` ([§5.4]).
- Ingen kontaktrad uppdateras när en kunds eller en persons nivå ändras. Kontaktraderna ersätts bara som helhet av
  meddelandena ([§5.3]).
- En automatisk radering av kunden raderar partens kontaktrader från källornas objekt hos andra kunder i kommunen, men
  inte partens kontaktpersoner från REST, rader som funktionär eller raderna som meddelandet just har skrivit på
  objektets engagemang. Varje kund som förlorar rader loggas som `CONTACT_REMOVED`, med en rad per källa, och markeras
  för omindexering ([§3.6]). När objektet sedan ändras i källan och fortfarande anger personen som kontaktperson kommer
  raden tillbaka.
- En ny `ENTERPRISE`-kund vars organisationsnummer är ett personnummer, med 10 eller 12 siffror, får ägarens partyId
  som `registry_party_id` och ägarens skydd från Citizen. Firman och ägaren blir två olika kunder. Ett vanligt
  organisationsnummer ger `registry_party_id = null` ([§5.4]).
- Svarar LegalEntity eller Citizen inte när en ny företagskunds organisationsnummer eller ägare hämtas, får kunden
  `registry_party_unknown` och `UNKNOWN`, utan `registry_party_id`, och meddelandet tillämpas utan omförsök ([§3.7]).
  Det gäller också när `LegalEntity.kind()` är `UNKNOWN` ([§5.4]).
- En ny företagskund får sin profil från LegalEntity, också när organisationsnumret finns i meddelandet. Svarar
  LegalEntity inte skapas kunden utan profil, och organisationsnumret från meddelandet avgör ändå om det är en enskild
  firma. En skyddad företagskund får sin profil, och en kund som blir skyddad behåller sin ([§5.5]).
- Funktionärerna från engagemangsanropet blir rader i `contact` på företaget, utan `engagement_id`, med
  `source = LEGAL_ENTITY`, namn, funktion och partyId ([§5.5]). C7 visar dem i kundens `contactPersons[]`. Ett
  personnummer slås upp via Citizen och ett organisationsnummer via LegalEntity, och inget nummer finns i någon tabell
  eller loggrad. Ett nummer som inte finns, och ett okänt `identity.type`, ger en kontaktperson med `UNVERIFIED`. En
  ändrad funktionär ger ny `content_hash`, och funktionärerna ersätts med profilen. En enskild firma får inga
  funktionärer, och engagemangsanropet görs inte för den.
- Ett värde ur LegalEntity som är längre än kolumnen kortas, också en funktionärs funktioner, som kan vara längre än
  de 64 tecknen i `contact.role`. Ingenting ur svaret loggas ([§5.5]).
- Svarar Citizen eller LegalEntity inte, eller med 5xx, när funktionärerna hämtas eller deras nummer slås upp för en ny
  företagskund, skapas kunden utan profil, och meddelandet tillämpas utan omförsök ([§3.7]).
- Svarar Citizen eller LegalEntity inte när skyddsstatus, organisationsnummer, ägare eller funktionärer hämtas, loggas
  en WARN per integration och meddelande med källan och antalet berörda kunder och kontaktpersoner, utan partyId
  ([§7.2]).
- En profil vars `fetched` är äldre än den sparade skriver inte över den. Det testas med två hämtningar som skrivs i
  omvänd ordning.
- En profil med 2 000 arbetsställen, vart och ett med två adresser och tre SNI-koder, skrivs och läses tillbaka
  komplett, och testet visar att raderna skrivs i JDBC-batchar ([§13.3]).
- En part med legalId mappas och tillämpas. Finns legalId inte hos Citizen eller LegalEntity, eller har det fel format,
  hoppas parten över medan övriga parter tillämpas, och engagemang raderas ändå för kunder som inte längre är parter
  ([beslut 16]). legalId finns inte i någon entitet.
- Ett blankt legalId räknas som att legalId saknas. Det slås inte upp, och parten hanteras som en part utan id
  ([§3.1]).
- En kund som förekommer två gånger blir en rad, och rollerna slås ihop. Med rollerna `Applicant`, `APPLICANT ` och
  `APPLICANT` får engagemanget raderna `Applicant` och `APPLICANT` i `engagement_role`, utan fel ([§3.5]).
- Ett nyare `sourceModified` ersätter namn och adresser som helhet, men ett äldre gör det inte. Ett nyare meddelande
  med färre adresser tar bort de övriga, och ett med namn men utan adresser tömmer adresserna. En adress från
  Citizen, av typen `POPULATION_REGISTRATION_ADDRESS` eller `SEPARATE_ADDRESS`, står kvar i båda fallen ([§5.2]).
- Identiska adresser i ett meddelande sparas en gång, och en adress där alla fält utom typen är tomma sparas inte.
- En person från Citizen får den första särskilda postadressen som inte är tom, med typen `SEPARATE_ADDRESS`, och
  annars den första folkbokföringsadressen som inte är tom. Andra adresser i svaret tas inte med ([§7.2]).
- En part med en tom postadress följd av en besöksadress ger en kontaktperson med besöksadressen ([§5.3]).
- En kund som blir skyddad i samma meddelande som den har adresser får nivån och behåller namn och adresser från
  meddelandet efter commit. Barnraderna ersätts utan att kunden kopplas loss ([§4.2]).
- En ny privatkund vars person saknas i `registry_person` eller har `UNKNOWN` får sin skyddsstatus från Citizen innan
  den skapas, och Citizens värden för `classified` och `protectedNR` sparas i personens rad. Om Citizen inte svarar,
  svarar 5xx, 429 eller 408, har en öppen circuit breaker eller saknar en post för personen, skapas kunden med `UNKNOWN`
  och med namn, adresser och egna kontaktuppgifter från meddelandet. Meddelandet tillämpas då utan omförsök. 401 från
  Citizen kastas som `ClientProblem` ([§5.4]).
- `UNKNOWN` från folkbokföringen ger den effektiva nivån `UNKNOWN`, men en källas `SECRECY_MARKING` eller
  `PROTECTED_REGISTRATION` går före.
- README och javadoc för `ProtectionLevel` beskriver alla fem värden, också `UNVERIFIED`, som bara gäller
  kontaktpersoner och också funktionärer vars nummer inte finns eller vars `identity.type` är okänt. För `UNKNOWN` står
  när värdet uppstår, att kunden hanteras som skyddad och att den nattliga kontrollen ersätter det. Det står att en nivå
  som inte är `NONE` betyder att uppgifterna inte får lämnas ut utan prövning ([§5.4]).
- En part med `protection` ger `engagement.party_protection`, och kunden räknas som skyddad. Namn, adresser och egna
  kontaktuppgifter sparas, och befintliga står kvar. Skyddet upphör när varken något engagemang eller folkbokföringen
  längre anger det.
- En ändrad skyddsnivå loggas som `PROTECTION_CHANGED`. En ny kund vars första nivå inte är `NONE` får också
  `PROTECTION_CHANGED` med nivån, och en ny kund med `NONE` får ingen ([§5.4]).
- Varje kund som får en rad i den tekniska loggen, utom `STALE_MESSAGE_IGNORED`, markeras i `search_index_queue` i samma
  transaktion, och markeringarna skrivs i `customer_id`-ordning ([§6.2]).
- Varje loggrad från ett meddelande har meddelandets `message-id` och request-id, och `PROTECTION_CHANGED` har den nya
  nivån ([§4.3]).
- Ett ogiltigt meddelande ger `ConstraintViolationException`, som startern dead-letterar (verifieras i C11). Ett test
  per obligatoriskt fält i [§3.1].
- Feign-anropen görs utanför transaktionen. Ett test med ett meddelande som når varje anrop till Citizen och
  LegalEntity visar att ingen transaktion är aktiv i något av dem, också i de tjänster som `MessageWriter` anropar.
- En dubblerad nyckel i `MessageWriter`, från en kund som ett annat meddelande skapade samtidigt, görs om, och
  meddelandet tillämpas i andra försöket ([beslut 92]).
- Samtidighetstest: ett objekt raderas medan ett meddelande från en annan källa ger samma kund ett nytt engagemang.
  Kunden och det nya engagemanget finns kvar, oavsett vilken transaktion som får låset först ([§3.3]).
- Samtidighetstest: kunden raderas i en annan transaktion, med samma bulk-delete som den automatiska raderingen, medan
  ett meddelande om ett objekt som kunden har lämnat tillämpas. Kunden skapas inte på nytt ([§3.3]).
- En `DELETE` där den första av två kunder raderas automatiskt markerar ändå `source_object` som raderat, och den andra
  kundens skyddsnivå räknas om ([§3.6]).
- En part utan id behöver ingen `partyType`. En part med id men utan `partyType`, ett textfält över maxlängden, ett
  blankt `objectId` eller `activities[].type`, en adress utan typ och en part med fler än 10 adresser ger
  valideringsfel ([§3.1]).

## C6 — Kundmeddelanden (`CUSTOMER`)

**Bygg:**

- `CUSTOMER UPDATE` och `CUSTOMER DELETE` enligt [§3.5] och [§3.6].

**Acceptans:**

- `UPDATE` skapar eller uppdaterar kunden och ersätter bara den här källans kontaktuppgifter på kundnivå. Andra källors
  uppgifter och engagemangens kontakter lämnas orörda.
- `DELETE` raderar kunden med allt den äger och skriver `CUSTOMER_DELETED` med kanalen `MESSAGE` och objekttypen
  `CUSTOMER`.
- Versionsvakten fungerar som för andra objekt, nycklad på partyId.
- `DELETE` raderar kunden även när källan aldrig har skickat `CUSTOMER UPDATE` för den, och när kunden har raderats och
  skapats på nytt av ett engagemang, om versionen inte är lägre än källans rad, också när raden är en tombstone som en
  annan källas `DELETE` har gjort ([§3.4]). Ett `DELETE` utan part ger valideringsfel.
- `DELETE` gör alla källors rader i `source_object` för `CUSTOMER` med partyId:t till tombstones, källans egen med
  meddelandets version, och skapar källans rad som en tombstone när den saknas, också när kunden saknades. Ett äldre
  `CUSTOMER UPDATE` som hanteras efter raderingen skapar inte kunden igen, och en tombstone håller inte kvar en kund
  vars sista engagemang försvinner ([beslut 101]).
- `DELETE` raderar personens kontaktrader hos andra kunder, också kontaktpersonerna från REST, och loggar
  `CONTACT_REMOVED` för de kunderna, med en rad per källa ([§5.3]). De enskilda firmor som personen äger raderas inte
  ([§3.6]).
- En kund som har fått ett `CUSTOMER UPDATE` raderas inte automatiskt när dess sista engagemang försvinner, och dess
  kontaktuppgifter och skydd från källan finns kvar ([§3.6]).
- Partens `protection` sparas som källans rad i `customer_asserted_protection`, och skyddsnivån räknas om. En skyddad
  kund får namn, adresser och kontaktuppgifter från meddelandet som andra kunder. `UPDATE` loggas som
  `CUSTOMER_UPDATED`.
- Ett `UPDATE` utan `protection` från källa B tar bort B:s rad men lämnar källa A:s skydd orört, och kunden förblir
  skyddad ([§4.3]).
- Kundens kontaktrader från meddelandet får meddelandets namespace, eller blir globala om det saknas.
- Parten i ett `CUSTOMER`-meddelande är alltid kunden och klassas inte på roller. Ett `UPDATE` eller `DELETE` vars part
  varken har partyId eller ett legalId som går att mappa ignoreras med WARN, och ingenting ändras ([§3.7]). WARN-raden
  har källa och `message-id` men inte legalId. Fallen utan id, med blankt legalId och med ett legalId som inte går att
  mappa har var sitt testfall, för både `UPDATE` och `DELETE`.

## C7 — Läs-API för kund, kontakter, engagemang och historik

**Bygg:**

- `CustomerResource` (GET och lookup) och `EngagementResource` med service och API-modeller, enligt [§5.1] och [§6.1].
- Endpointen för ett företags arbetsställen ([§6.1]).
- `GET /{municipalityId}/party-roles/{source}`, och mönstret för källnamn på partsrollernas sökväg ([§6.1],
  [beslut 95]).
- Låsväntan på högst 10 s för varje anslutning ([§12]), och indexet `idx_engagement_customer_id_party_protection` i
  `V1_0` och i entiteten ([§4.3], [§4.4]).

**Acceptans:**

- Ingen sökväg har namespace ([§6]). Utan filter visas kundens alla egna kontaktuppgifter. Med `namespace=A` visas A:s
  och de globala, men aldrig B:s, och med `namespace=A&namespace=B` visas A:s, B:s och de globala. Ett ogiltigt
  namespace i filtret ger 400.
- Kunden returneras med alla sina adresser, i ordningen i [§5.2]. Kundens `contactChannels[]` innehåller uppgifterna
  från `CUSTOMER`-meddelanden och inga från engagemangen, och en kanal med samma typ och värde visas en gång, också
  `070-123 45 67` och `0701234567`. Kundens `contactPersons[]` innehåller funktionärerna och aldrig kontaktpersoner
  från engagemangen ([§5.3]).
- Kanalerna sorteras på typ och värde, och av två kanaler som räknas som samma visas den som kommer först.
  Kontaktpersonerna sorteras på namn, med de utan namn sist, och sedan på id. Det gäller både kunden och engagemangen
  ([§5.3]).
- Varje engagemang returneras med kundens kontaktuppgifter och kontaktpersonerna i sitt objekt, både hos en privatkund
  och hos ett företag. Varje kontaktperson har sin adress, sin `protectionLevel` och Citizens värden ([§5.3]).
  Uppgifterna i ett engagemang syns varken på kunden eller på kundens andra engagemang. Kontaktuppgifterna för en sida
  engagemang läses med en fråga.
- En kontaktpersons nivå räknas fram enligt [§5.3], tabelldrivet med ett fall per gren: kontaktpersonen är kund i
  kommunen, är kund bara i en annan kommun, har en rad i `registry_person`, har bara `fallback_protection`, och har
  `party_protection` som är högre respektive lägre än övriga. En enskild firma som är kontaktperson och vars ägare är
  kund i kommunen, men inte firman, får ägarens nivå från `registry_person`. Citizens värden kommer alltid från
  personens rad i `registry_person`. En kund som är kontaktperson och har ett högre skydd från en källa än personens
  rad visas med kundens nivå.
- När `registry_person` ändras visar nästa läsning den nya nivån på alla personens kontaktrader i alla kommuner, utan
  att någon kontaktrad har skrivits om.
- En företagskund returneras med `enterpriseProfile` och SNI-koderna i ordning, också när den är skyddad. En
  privatkund och ett företag utan profil returneras utan den ([§6.1]).
- Företagets SNI-koder räknas fram ur arbetsställenas enligt [§5.5]. Med stubben för SCA Forest Products från C3 blir
  de 70100, 72190, 86212 och 91012, i den ordningen.
- Arbetsställena returneras sidvis, med huvudarbetsstället först och sedan efter namn, var och en med sina adresser och
  SNI-koder. Ett arbetsställe utan namn kommer sist. En privatkund och ett företag utan profil ger en tom sida, och en
  okänd kund ger 404. En sortering i anropet ger 400 ([§6.1]).
- En skyddad kund, också en med `UNKNOWN`, returneras med `protectionLevel`, `classified`, `protectedNr`, namn,
  adresser och kontaktkanaler.
- Varje engagemang, i listan och ensamt, och varje arbetsställe har kundens `protectionLevel` ([§6.1], [beslut 103]).
- `protectionLevel` i OpenAPI-specen beskriver alla fem värden, också `UNVERIFIED` för kontaktpersoner. Där står att
  `UNKNOWN` betyder okänd skyddsstatus som ska hanteras som skyddad, och att en nivå som inte är `NONE` betyder att
  uppgifterna inte får lämnas ut utan prövning. `classified` och `protectedNr` beskrivs som Citizens värden ([§5.4]).
- Uppslaget tar `legalId` och `partyType` i kroppen och ger samma svar som `GET` på kunden. Finns inte numret eller
  kunden blir svaret 404. Svarar Citizen eller LegalEntity inte, eller med 5xx, blir svaret 503. Avvisar Citizen eller
  LegalEntity anropet med 4xx blir svaret 502, och Problem-detail säger bara vilken integration som avvisade det
  ([§6.1]). Numret finns aldrig i svar, loggrader eller Problem-detail. En enskild firma slås upp med `ENTERPRISE` och
  ägarens personnummer, med 10 eller 12 siffror, och ger firman och inte ägaren ([§3.1]).
- Historiken för ett engagemang sorteras förvalt på `occurred,desc` och pagineras ([§6.1]).
- Engagemang från alla namespaces visas utan filter. `namespace`, som kan anges flera gånger, och `objectType`
  filtrerar. Med ett namespace-filter kommer engagemang utan namespace också med ([§5.1]). Förvald sortering är
  `sourceModified,desc`, och paginering med `size > 100` begränsas till 100.
- Ett engagemang som tillhör en annan kund ger 404.
- Ett sorteringsfält som inte är tillåtet ger 400, och sidorna är stabila när sorteringsnyckeln är lika ([§6.1]).
- Testerna för profilen och arbetsställena lägger in sina rader direkt i databasen, med värdena från SCA-stubben i C3.
- Frågorna använder indexen i [§4.3]. Det verifieras med `EXPLAIN` i ett repository-test för engagemangslistan med båda
  sorteringsfälten, kundens kontaktfråga och engagemangens kontaktfråga. Kundens kontaktfråga läser bara rader utan
  `engagement_id`, också för en kund med tusentals engagemang, vilket syns i `rows`.
- `GET /party-roles/{source}` ger källans roller i samma form som kroppen till `PUT`, sorterade på namespace med
  rollerna utan namespace först och sedan på roll utan hänsyn till skiftläge. En konfigurerad källa utan roller ger en
  tom lista. En källa som inte är konfigurerad ger 404, utom när en borttagen källa har lämnat roller, som då
  returneras.
- En anslutning ur poolen har `innodb_lock_wait_timeout` 10. `EXPLAIN` visar att omräkningen läser engagemangens
  `party_protection` ur `idx_engagement_customer_id_party_protection` (`Using index`).
- SNI-koderna för ett företag med tusentals arbetsställen läses med en fråga, och omräkningen av en kunds nivå ställer
  högst en fråga per tabell.
- En källa i sökvägen som inte följer mönstret för källnamn, t.ex. `case_data`, ger 400 för både `GET` och `PUT`,
  också med en tom lista, och inga roller raderas ([§6.1]).

## C8 — Noteringar

**Bygg:**

- `NoteResource`, `NoteService` och `note_history`.
- Att en notering skapar kunden enligt [§7.2].
- Varje skrivning av en notering låser kunden först och körs med READ COMMITTED ([§3.6]), med `DeadlockRetry` från C2.

**Acceptans:**

- En notering skapas med eller utan `namespace` i kroppen, och utan blir den global. Listan ger kundens alla noteringar
  utan filter, och med `namespace=A` A:s och de globala, men aldrig B:s ([§5.1]). En notering hämtas, ändras och
  raderas med sitt id oavsett namespace, och en notering som inte tillhör kunden i sökvägen ger 404. `PATCH` ändrar
  aldrig namespace. Noteringen returneras med sitt `namespace`, som saknas för en global notering ([§6.1]).
- `POST` sätter `created_by` till värdet i `X-Sent-By`, och `PATCH` sätter `modified_by` men ändrar aldrig
  `created_by`. Båda returneras som `createdBy` och `modifiedBy` ([§4.3]).
- `CREATED` och `UPDATED` skrivs till historiken med `performed_by` och `performed_by_type` från `X-Sent-By`.
- `GET`, `POST` och `PATCH` returnerar noteringens version som en stark `ETag`, t.ex. `"3"`, och `PATCH` returnerar
  den nya versionen ([§6.1]).
- `PATCH` och `DELETE` utan `If-Match`, eller med `If-Match: *`, ger 428. Med en annan version än den sparade, eller
  ett värde som inte går att tolka, ger de 412, och ingenting ändras ([beslut 61]). `W/"3"` godtas som `"3"`, och en
  lista med flera ETags godtas om en av dem stämmer.
- Samtidighetstest: två `PATCH` med samma version ger en lyckad ändring och en 412, aldrig 500.
- `PATCH` tar en JSON Merge Patch med `Content-Type: application/merge-patch+json`, och `application/json` ger 415
  ([beslut 100]). Utan `subject` lämnas ämnet orört, och `subject: null` tömmer det. Utan `body` lämnas texten
  orörd, och `body: null` eller en tom `body` ger 400. `namespace`, `id` och `version` i kroppen ignoreras.
- En `PATCH` som ändrar något ger en ny version, sätter `modified` och `modified_by` och skriver `UPDATED` till
  historiken.
- Noteringens historik sorteras förvalt på `occurred,desc` ([§6.1]).
- `EXPLAIN` i ett repository-test visar att listan sorterad på `created` läser `idx_note_customer_id_created` i ordning
  utan filesort, med och utan filter på namespace ([§4.3]).
- `POST`, `PATCH` och `DELETE` utan `X-Sent-By`, med en header utan `type=` och med ett värde över 255 tecken ger 400,
  och ingenting sparas ([§6]).
- En notering på en okänd kund skapar kunden:
  - en `PRIVATE`-kund när Citizen känner partyId:t, med skyddsstatus, Citizens värden för `classified` och
    `protectedNR`, namn och adress från Citizen, också när personen är skyddad
  - en `ENTERPRISE`-kund när bara LegalEntity känner det, med namn, postadress, besöksadress och företagsprofil från
    LegalEntity, och för en enskild firma med ägarens skydd och värden från Citizen, också när ägaren är skyddad

  Kunden loggas som `CUSTOMER_CREATED` med kanalen `REST`, och en första nivå som inte är `NONE` också som
  `PROTECTION_CHANGED` ([§5.4]). En kund som anropet inte gäller, men vars nivå ändras av svaret från Citizen, t.ex.
  personens kund i en annan kommun, får `PROTECTION_CHANGED` med kanalen `REST` och anropets request-id, men utan
  `performed_by`, källa och objekt ([§8.1]).

- En part som varken Citizen eller LegalEntity känner ger 404, och ingen kund skapas. Svarar Citizen eller LegalEntity
  inte, eller med 5xx, när partytypen avgörs, blir svaret 503, och varken notering eller kund skapas. Avvisar de
  anropet med 4xx blir svaret 502, och problem-detail säger bara vilken integration som avvisade det. Ett tillfälligt
  fel ger aldrig 404. Svarar de inte när en ny företagskunds funktionärer slås upp, skapas kunden utan profil och
  noteringen sparas ([§7.2]).

- En saknad eller tom `body`, `subject` över 255 tecken och `body` över 10 000 tecken ger 400.

- Att skapa, ändra eller radera en notering loggas som `NOTE_CREATED`, `NOTE_UPDATED` eller `NOTE_DELETED`, med
  noteringens id i `object_id` och anroparen i `performed_by`, och markerar kunden i `search_index_queue`. Ämnet
  och texten finns aldrig i loggen ([§8.1]).

- Om ett meddelande skapar kunden samtidigt blir det en kund och inget fel. Om ett meddelande raderar kunden medan en
  notering skapas blir det inget FK-fel, eftersom kunden är låst.

- `PATCH` och `DELETE` på en notering vars kund har raderats ger 404 och skapar inte kunden ([§3.6]).

- När den sista noteringen raderas och kunden saknar engagemang och `CUSTOMER`-data raderas kunden, och
  `CUSTOMER_DELETED` loggas med kanalen `REST` ([§3.6]). Personens kontaktrader från källornas objekt hos andra kunder
  raderas också, men inte personens rader som funktionär (`source = LEGAL_ENTITY`) eller kontaktpersoner från REST
  (`source = REST`).

- En skrivning som faller på deadlock görs om med `DeadlockRetry` från C2 ([§3.6]).

## C9 — Kundradering via REST och API för teknisk logg

**Bygg:**

- `DELETE /{municipalityId}/customers/{partyId}`.
- `TechnicalLogResource`: `GET` och `DELETE` på kundens tekniska logg, och `DELETE` på kommunens logg med
  `createdBefore` ([§6.1], [§8.2]).
- `TechnicalLogRetentionScheduler`, som gallrar loggen efter `technical-log.retention` ([§8.2], [§12]).
- Indexet `idx_technical_log_municipality_id_created` i `V1_0` och i entiteten ([§4.3], [§4.4]).

**Acceptans:**

- `DELETE` på kund raderar kunden med allt den äger, gör dess rader i `source_object` för `CUSTOMER` till tombstones
  med sina versioner ([beslut 101]) och skriver `CUSTOMER_DELETED` med kanalen `REST` och `performed_by`. Ett
  `CUSTOMER UPDATE` med tombstonens version eller en äldre ger sedan `STALE_MESSAGE_IGNORED` och skapar inte kunden.
- `DELETE` på kund raderar också personens kontaktrader hos andra kunder i kommunen (`contact.party_id`), med alla
  källor, även `LEGAL_ENTITY` och `REST`, och även när personen bara är kontaktperson. De kunderna loggas som
  `CONTACT_REMOVED`, med en rad per källa, och markeras för omindexering. Kontaktrader i en annan kommun lämnas orörda.
  Svaret blir 404 bara när varken kund eller kontaktrader finns, och då ändras ingenting.
- `DELETE` på en person raderar inte de enskilda firmor som personen äger ([§3.6]). En enskild firma raderas med sitt
  eget partyId, och ägaren står kvar.
- README beskriver hur en kund raderas direkt i databasen ([§2]): `DELETE FROM customer`, och sedan personens rader i
  den tekniska loggen, i `source_object` för `CUSTOMER` och som kontaktrad hos andra kunder, alla på partyId. README
  beskriver också hur personens enskilda firmor hittas utan tjänsten, och att personens rad i `registry_person` står
  kvar.
- `DELETE` på kund låser kundens rader i `source_object` för `CUSTOMER` före kunden ([§3.6]). Samtidighetstest: ett
  `CUSTOMER UPDATE` för samma kund tillämpas samtidigt, och båda lyckas.
- En radering som faller på deadlock görs om med `DeadlockRetry` från C2. Testet låter det första försöket falla efter
  att kontaktraderna har raderats och loggats, och visar att varje loggrad och markering finns en gång.
- Alla tre `DELETE`-anropen kräver `X-Sent-By`, och ett anrop utan den ger 400.
- Den tekniska loggen kan läsas efter raderingen, sorteras förvalt på `created,desc` och pagineras.
- `DELETE` på kundens tekniska logg raderar partens rader, och med `createdBefore` bara de som är äldre. Det fungerar
  också när kunden är raderad. `DELETE` på kommunens logg raderar rader som är äldre än `createdBefore` och ger 400
  utan den. `createdBefore` i framtiden ger 400. Andra parters rader, nyare rader och rader i andra kommuner lämnas
  orörda.
- Varje radering av den tekniska loggen via REST ger en INFO-rad i applikationsloggen med anroparen, `createdBefore`,
  om raderingen gällde en part och antalet raderade rader. partyId:t finns inte i raden ([§8.2]). En radering som
  stoppas av ett fel ger en WARN-rad med samma uppgifter och antalet rader som hann raderas, och så gör gallringen.
- Raderingen görs i batchar med `LIMIT`, med en transaktion per batch. Det testas med fler rader än en batch.
- Kommunens radering använder `idx_technical_log_municipality_id_created`, vilket verifieras med `EXPLAIN`, också när
  de flesta av kommunens rader är äldre än `createdBefore`.
- Gallringen raderar rader vars `created` är äldre än lagringstiden och lämnar yngre rader orörda ([§8.2]).
  `technical-log.retention` binds som `Period`, förvalet är `P5Y`, och ett annat värde i konfigurationen gäller.
  Gränsen räknas från en injicerad `Clock`, och testet flyttar klockan över gränsen.
- Gallringen använder `idx_technical_log_created`, vilket verifieras med `EXPLAIN`, och ShedLock förhindrar att två
  körningar pågår samtidigt.
- `createdBefore` tar en tidpunkt med zon enligt ISO 8601, och ett annat format ger 400. Raderingen sker i batchar om
  `technical-log.delete-batch-size`, och testet sätter den lägre än antalet rader.

## C10 — Skyddad identitet: nattlig kontroll

**Bygg:**

- Rensningen av kunder som inte har något kvar, först i körningen, med samma låsning som raderingen via REST i C9
  ([§3.6], [§5.4], [beslut 69]).
- `ProtectionRefreshScheduler` enligt [§5.4]: urval på `registry_party_unknown`, profilen, namnet och
  `legal_entity_not_found_checked`, keyset på `id`, uppslaget av ägaren för företag med `registry_party_unknown`,
  uppehållet efter 404 från LegalEntity, en transaktion per batch, omräkning av skyddsnivån, `PROTECTION_CHANGED`,
  ifyllnaden av namn och adresser för företagskunder som saknar dem, omhämtningen av varje profil en gång per
  `protection.profile-refresh-interval` så länge ändringskön inte är konfigurerad ([beslut 59]), och markering av
  ändrade kunder för omindexering.
- Rensningen av rader i `registry_person` som varken någon kund eller någon kontaktrad pekar på, och återskapandet av
  rader som saknas, efter kundernas pass och före passet över `registry_person` ([§5.4]).
- Passet över `registry_person`, med keyset på `id`: Citizen batch, låsningen av de kunder som pekar på personerna,
  omräkning av deras nivå, också när svaret inte ändrar raden, ifyllnaden av namn och adress för privatkunder som
  saknar dem, och bytet av en privatkunds adress från Citizen när svarets adress skiljer sig från den
  (`CITIZEN_ADDRESS_UPDATED`) ([§5.4], [beslut 21], [beslut 90]).
- Gallringen av tombstonerna för `CUSTOMER` i `source_object` efter 30 dagar ([§5.4], [beslut 101]).
- `ProtectionRefreshHealthIndicator` ([§12.3], [beslut 97]) och indexen `idx_registry_person_checked_created` och
  `idx_source_object_object_type_deleted`, i `V1_0` och i entiteterna ([§4.3], [§4.4]).

**Acceptans:**

- En kund utan engagemang, noteringar, kontaktpersoner från REST och `CUSTOMER`-data raderas och loggas som
  `CUSTOMER_DELETED` med kanalen `SCHEDULER`. Personens kontaktrader från källornas objekt hos andra kunder raderas och
  loggas som `CONTACT_REMOVED`, och personens rader som funktionär (`source = LEGAL_ENTITY`) och kontaktpersoner från
  REST (`source = REST`) står kvar ([§3.6]). Testet har en rad av varje slag hos en annan kund. En kund som har något
  av de fyra står kvar, med ett testfall per slag.
- Samtidighetstest: ett meddelande ger en tom kund ett engagemang medan rensningen kör. Antingen står kunden kvar med
  engagemanget, eller så raderas kunden först och skapas på nytt av meddelandet. Engagemanget finns i båda fallen, och
  inget FK-fel uppstår.
- En kund som rensningen raderar tas inte med i resten av körningen.
- En tombstone för `CUSTOMER` som har varit tombstone i mer än 30 dagar raderas, räknat från `modified` och från
  `created` när raden saknar `modified`. En yngre tombstone, en aktiv rad och en tombstone för ett annat objekt står
  kvar. `EXPLAIN` visar att gallringen använder `idx_source_object_object_type_deleted`.
- `EXPLAIN` i ett repository-test visar att rensningens urval använder indexen som börjar med `customer_id` i
  `engagement`, `note` och `contact`, och nyckeln i `source_object` ([§4.3]).
- Alla företag med `registry_party_unknown` tas med, utom under uppehållet efter 404 från LegalEntity. Ett företag
  utan `registry_party_unknown`, med namn och en profil, tas bara med när profilen ska hämtas om. En privatkund tas
  inte med i kundernas urval, eftersom dess status kontrolleras i passet över `registry_person` ([§5.4]).
- Två kontroller av samma person som skrivs i omvänd ordning ger nivån från det anrop som startade senast. Det äldre
  svaret ändrar varken personens rad eller kundernas nivå ([§5.4]).
- Urvalet går i primärnyckelns ordning. `EXPLAIN` i ett repository-test visar en range-läsning på `PRIMARY` utan
  filesort.
- En batch som misslyckas väljs inte igen i samma körning.
- En kund vars person har `UNKNOWN` får folkbokföringens nivå när Citizen svarar, och Citizens värden sparas i
  personens rad. Svarar Citizen inte förblir kunden `UNKNOWN`, och personens rad tas med nästa natt.
- En privatkund vars `name_address_source_modified` är null får namn och adress från Citizens svar och
  `name_address_source_modified` satt till nuvarande tid, också när den är skyddad. En privatkund som redan har namn
  eller adresser från ett meddelande eller en notering får inte namnet från Citizen och ingen `NAME_ADDRESS_FILLED`,
  och en enskild firma får aldrig ägarens namn eller adress ([§5.4]). Ifyllnaden loggas som `NAME_ADDRESS_FILLED` med
  kanalen `SCHEDULER`, och kunden markeras för omindexering, också när nivån inte ändrades.
- En privatkund vars adress från Citizen skiljer sig från svarets får svarets adress, också när den har namn och
  adresser från meddelanden, som står kvar. En ny särskild postadress ersätter folkbokföringsadressen, en borttagen
  ger folkbokföringsadressen tillbaka, och en person utan adress i svaret ger en kund utan adress från Citizen. Bytet
  loggas som `CITIZEN_ADDRESS_UPDATED` med kanalen `SCHEDULER`, kunden markeras för omindexering och
  `name_address_source_modified` ändras inte. En kund vars adress inte skiljer sig ger ingen rad, och en person som
  Citizen saknar post för ändrar ingen adress ([§5.4]).
- En företagskund vars `name_address_source_modified` är null tas med och får namn, postadress och besöksadress från
  LegalEntitys svar, loggat som `NAME_ADDRESS_FILLED`. En enskild firma får sina egna uppgifter från LegalEntity och
  aldrig ägarens från Citizen. En företagskund som har namn från ett meddelande ändras inte.
- Utan konfigurerad ändringskö tas en företagskund med på sin natt för omhämtning, och profilen hämtas igen. Med
  konfigurerad ändringskö tas den inte med. Testet sätter klockan på kundens natt och natten före, och en oförändrad
  profil flyttar bara `fetched` ([§5.5]).
- 3 000 företagskunder vars profiler hämtades samma dag fördelas på de 30 nätterna, högst 150 på någon natt.
- Tjänsten startar inte om `protection.profile-refresh-interval` inte är ett helt antal dagar, minst en ([§12]).
- Ett företag med `registry_party_unknown` slås upp i LegalEntity igen. En enskild firma får ägaren som
  `registry_party_id` och `registry_party_unknown` satt till falskt, ägarens rad i `registry_person` skapas med
  `UNKNOWN` om den saknas, och samma körning ger firman ägarens nivå i passet över `registry_person`. Firman tas inte
  längre med i urvalet av företag med `registry_party_unknown`. Ett annat företag får `registry_party_unknown` satt till
  falskt och sin profil från samma svar, och tas inte med igen. Det har inget `registry_party_id`.
- En företagskund utan profil tas med och får sin profil, loggad som `PROFILE_UPDATED`, också när den är skyddad
  ([§5.5]). Svarar LegalEntity inte när funktionärerna hämtas, eller Citizen inte när deras nummer slås upp, får kunden
  ingen profil, och den tas med nästa natt.
- Svarar LegalEntity 404 får kunden `legal_entity_not_found_checked`. Ett företag med `registry_party_unknown`, och ett
  företag utan profil, tas då inte med förrän `protection.legal-entity-not-found-backoff` har gått. Testet har en kund
  vars `legal_entity_not_found_checked` ligger inom intervallet och en vars värde ligger utanför. En enskild firma med
  `registry_party_id` inom intervallet får ingen profil, men ägarens rad i `registry_person` kontrolleras. 5xx
  från LegalEntity ändrar inte `legal_entity_not_found_checked`, och ett svar med företaget sätter den till null
  ([§5.4]). Uppehållet räknas i nätter: med `P7D` tas ett företag vars 404 kom fem minuter in i körningen för sju
  nätter sedan med igen.
- När en kund blir skyddad står namn, adresser, egna kontaktuppgifter och profil kvar, och kunden markeras för
  omindexering. Ingen kontaktrad skrivs om ([§5.3]).
- Alla rader i `registry_person` vars `checked` saknas eller är äldre än körningens start tas med och får
  folkbokföringens nivå och Citizens värden, med ordningsvakten. Citizen anropas en gång per kommun i batchen, med
  radernas `municipality_id`. Svarar Citizen inte lämnas raderna orörda.
- Kunderna som pekar på batchens personer låses före personernas rader, i partyId-ordning, och deras nivå räknas om i
  samma transaktion. En privatkund i en annan kommun och en enskild firma som personen äger får den nya nivån, loggas
  med `PROTECTION_CHANGED` och markeras för omindexering ([§5.4]).
- En kund vars nivå inte stämmer med personens rad får rätt nivå i nästa körning, också när Citizens svar inte ändrar
  raden ([§5.4]).
- En rad i `registry_person` som varken någon kund eller någon kontaktrad pekar på raderas. En rad som en kund eller en
  kontaktrad pekar på står kvar, också när det bara är en kontaktperson från REST. En kund eller kontaktrad vars
  `registry_party_id` saknar rad får en rad med `UNKNOWN`, och en kontaktrad läses fram till dess som `UNKNOWN`.
  Kunderna som pekar på en sådan person låses innan raden skapas, och deras nivå räknas om. Rensningen och
  återskapandet görs före passet över `registry_person`, så en rad som skapas på nytt får folkbokföringens nivå i
  samma körning ([§5.4]). `EXPLAIN` i ett repository-test visar att kontrollerna använder
  `idx_contact_registry_party_id` och `idx_customer_registry_party_id`.
- En person vars sista kund raderades under dagen, eller av rensningen av kunder först i körningen, slås inte upp i
  Citizen, och personens rad raderas ([§5.4]).
- Citizens värden som är längre än kolumnen kortas och loggas på WARN med längden, utan att batchen faller ([§5.4]).
- En batch som faller på deadlock efter sina skrivningar görs om med `DeadlockRetry` från C2, och omkörningen ser inte
  det första försökets ändringar.
- En batch där Citizen svarar 5xx lämnar personernas `checked` och kundernas nivå orörda, och övriga batchar körs ändå.
- Nekad åtkomst (401, 403 eller nekad token) från Citizen eller LegalEntity avslutar passet efter det första anropet,
  med en rad på ERROR, och de senare passen körs. Testet har företagen och personerna i två batchar var. Vid ett annat
  4xx från LegalEntity hoppas bara det företaget över. Svarar Citizen 400 för en person i en batch kontrolleras övriga
  personer, och jobbets health-indikator och loggen har personens partyId ([beslut 122]). En person av 100 kostar högst
  14 extra anrop, och en körning delar högst 100 anrop. Vid ett annat 4xx från Citizen hoppas personerna i anropet över.
  En kund som inte går att radera i passet över kunder utan innehåll räknas som ett fel, och de andra kunderna raderas
  ([§5.4]).
- `ProtectionRefreshHealthIndicator` är `UP` när alla personer har kontrollerats inom `protection.unhealthy-after` och
  `DOWN` när någon inte har det, med antalet i detaljerna men utan partyId. En person utan `checked` räknas från
  `created`. Testet har en person på var sida om gränsen av båda slagen. En person som Citizen saknar post för räknas
  som kontrollerad. Indikatorn ingår inte i grupperna `liveness` och `readiness` ([§12.3]).
- När Citizen svarar 401 eller 5xx på alla batchar ändras inte `checked`, och indikatorn blir `DOWN` när gränsen har
  passerats, också när en partsroll är oklassad. Tjänstens samlade status är då `DOWN`. När en senare körning lyckas
  blir indikatorn `UP`.
- `EXPLAIN` i ett repository-test visar att indikatorns fråga gör en range-läsning på
  `idx_registry_person_checked_created`.
- Med jobbets cron-uttryck i `application.yml` och tidszonen Europe/Stockholm går det högst 25 timmar mellan två
  starter, också nätterna då sommartiden börjar och slutar ([§12.3]). Enhetstest.
- ShedLock förhindrar att två körningar pågår samtidigt.
- Ett test med fler kunder än `batch-size` visar att alla behandlas.
- Batchens kunder låses i partyId-ordning, och transaktionen körs med READ COMMITTED.

## C12 — Sökindex: Hibernate Search, kö och relay

**Bygg:** enligt [§6.2].

- Beroenden och konfiguration.
- `SearchAnalysisConfigurer`, `CustomerDocumentBinder` och `@Indexed` på `CustomerEntity`.
- `SearchSchemaInitializer`, `SearchAvailability` och `OpenSearchHealthIndicator`.
- `SearchIndexRelay` med schemaläggning.
- `SearchIndexResource` med `POST` och `GET` på `/search/reindex-jobs` och `GET` på ett jobb, en egen
  `MassIndexingFailureHandler`, och tabellen `search_reindex_job` i `V1_0__create_tables.sql` ([§4.3], [§4.4]).
- Testcontainern för OpenSearch, med `indices.query.bool.max_clause_count: 4096` och `action.auto_create_index: false`
  som i T2.

**Acceptans:**

- **Spike först:** verifiera att en explicit indexeringsplan med `writeSync` kastar ett fel när OpenSearch avvisar
  dokumentet. Resultatet dokumenteras i README.
- Hibernate Searchs automatiska lyssnare är avstängda (`indexing.listeners.enabled: false`).
- En skyddad kunds dokument, också en kund med `UNKNOWN`, innehåller samma fält som en oskyddad kunds, och
  `protectionLevel` ([§6.2]).
- Kontakter, med kontaktpersonernas namn, adresser och kanaler, hamnar i `contacts_ns_<namespace>` respektive
  `contacts_global`.
- Arbetsställenas namn och adresser hamnar i `workplaces`, med högst 500 värden, och telefonnumren i `phones_global`.
- Företagsprofilens SNI-namn och verksamhetsbeskrivning hamnar i `business`. En kund utan profil har inget `business`.
- Telefonnummer i formaten `+46 70-123 45 67`, `0046701234567` och `070-1234567` ger samma värde. Ett telefonvärde
  utan siffror, t.ex. `-`, indexeras inte.
- Taket på 500 värden i `contacts_*` och `phones_global` tar kundens egna värden först, alltså kontaktraderna utan
  `engagement_id` och profilens telefonnummer, sedan funktionärerna och sist engagemangens kontaktrader och
  arbetsställena. Ett företag med 800 arbetsställen har profilens telefonnummer i `phones_global`. C16 och C17 lägger
  till sina värden i samma ordning.
- Testcontainern kör samma version som T2:s container och `backend.version` i [§12], OpenSearch 3.6.
- `id` är sorterbart, och `name_sort` sorterar `Anna` och `anna` lika, `Åberg` före `Ängel` och `Ängel` före
  `Östlund`, alla efter `Zorn`.
- Engagemangens titel och kategori hamnar i `engagements_ns_<namespace>` och referensen i `references_ns_<namespace>`,
  och för ett engagemang utan namespace i `engagements_global` och `references_global`. Noteringar hamnar i
  `notes_ns_<namespace>`, och noteringar utan namespace i `notes_global`.
- Relayn:
  - körs direkt efter en commit som har markerat kunder, och hoppar över körningen om den redan kör
  - indexerar kunder som finns och tar bort kunder som saknas
  - låter en markering som kom in under indexeringen ligga kvar
  - ökar `attempts` bara på en rad vars dokument avvisas ensamt
  - avbryter körningen utan att ändra `attempts` när OpenSearch inte går att nå, svarar med timeout, 5xx, 429,
    `cluster_block_exception` eller `index_not_found_exception`, eller när databasen inte går att använda. Tre
    schemalagda körningar i rad som avbryts så gör jobbets health-indikator `search-index-relay` `RESTRICTED`
  - hoppar efter ett sådant avbrott över körningarna efter commit i `search.relay.pause-after-outage`
  - skriver ingenting när indexets skrivnamn saknas som alias
  - ökar `attempts` på en rad vars dokument inte går att bygga, och fortsätter med de andra raderna
  - avslutar körningen efter `search.relay.maximum-run-time`
- `OpenSearchHealthIndicator` blir `RESTRICTED` ([beslut 119]) när OpenSearch inte svarar eller indexet saknas, när
  någon rad har `attempts ≥ 5`, när en rad har väntat längre än `search.relay.unhealthy-after` sedan den senaste
  reindexeringen slutade och när den senaste reindexeringen har `FAILED` eller `INTERRUPTED`. Den blir `DOWN` när kön
  inte går att läsa, och ingår inte i `readiness`.
- `SearchSchemaInitializer` uppdaterar mappningen för ett befintligt index och skapar inget index som saknas. När
  uppdateringen misslyckas blir `OpenSearchHealthIndicator` `RESTRICTED` med detaljen `mapping`.
- En markering från `CONTACT_REMOVED` eller `CUSTOMER_DELETED` sätter `prioritized`, och relayn tar de prioriterade
  raderna före äldre rader utan prioritet ([§6.2]). En senare markering utan prioritet tar inte bort den. `EXPLAIN` i
  ett repository-test visar att relayns två frågor läser `idx_search_index_queue_prioritized_created_attempts` utan
  filesort och prövar `attempts` i indexet.
- En ny markering av en kund som redan står i kön lämnar `created` orörd, så att kunden behåller sin plats i kön
  ([§6.2]).
- `POST /search/reindex-jobs` utan `X-Sent-By` ger 400.
- `POST /search/reindex-jobs` svarar 202 med jobbet och `Location` till det, 409 om låset redan är taget och 503 om
  sökningen är avstängd. Reindexeringen pausar relayn medan den pågår, och låset förlängs med `KeepAliveLockProvider`.
- Jobbet har `RUNNING` medan det pågår och `COMPLETED` när MassIndexer är klar, också när en kund inte kunde
  indexeras. Ett fel som avbryter MassIndexer ger `FAILED`. `createdBy` är anroparen från `X-Sent-By`.
- Jobbet raderar och skapar indexet, tömmer kön och kör MassIndexer, i den ordningen, vilket ett enhetstest visar med
  `inOrder`. Går indexet inte att radera och skapa får jobbet `FAILED` med kön orörd. När OpenSearch eller databasen
  inte går att använda stoppar det första felet MassIndexer, och jobbet sparas utan att tråden är avbruten.
- Ett jobb med `RUNNING` vars `heartbeat` är äldre än `search.reindex.lock-at-most-for` returneras med `INTERRUPTED`,
  och nästa jobb sparar `INTERRUPTED` på det. Det testas i ett databastest med ett jobb vars `heartbeat` är gammal.
- När ett jobb startar raderas de avslutade jobben utom de tio senaste. `GET /search/reindex-jobs` ger jobben med det
  senaste först, `GET` på ett jobb ger det, och ett okänt id ger 404. Jobben går att läsa när sökningen är avstängd.
- Reindexeringen tar bort köns rader som lades till före starten, även de med `attempts ≥ 5`, och
  `OpenSearchHealthIndicator` blir `UP` igen. En kund vars dokument inte går att bygga hamnar i kön igen med
  `attempts = 5`, och indikatorn blir `RESTRICTED`.
- När OpenSearch-containern har startats om utan sitt index bygger `POST /search/reindex-jobs` upp det igen.
- Sökningen är avstängd som standard. Tjänsten startar och fungerar utan OpenSearch, både med sökningen avstängd och med
  den påslagen när OpenSearch inte går att nå ([§6.2]).

## C13 — Sök-endpoint

**Bygg:**

- `CustomerSearchResource` och `CustomerSearchService` enligt [§6.2].

**Acceptans:**

- Sökningen träffar på:

  - namn och var och en av kundens adresser
  - kontaktuppgifter och kontaktpersoner, med kontaktpersonens adress, också en kontaktperson i en privatkunds ärende
  - engagemangens referens, titel och kategori
  - noteringar
  - företagets bransch och verksamhetsbeskrivning, t.ex. "skogsbruk" för SCA Forest Products
  - arbetsställenas namn och adresser, t.ex. "Bollsta sågverk" för SCA Forest Products

  Utan filter träffar den kontaktuppgifter, engagemang och noteringar i alla namespaces, också i ett namespace som
  tillkom efter att indexet byggdes. Med `namespace=A` träffar den A:s och de globala, men aldrig B:s, inte heller
  titeln eller referensen på ett engagemang i B ([§6.2]).

- En skyddad kund hittas på ärendenummer, namn, adresser, kontaktuppgifter, titel och notering, som andra kunder.
  Träffen har kundens `protectionLevel`, `classified` och `protectedNr` från databasen, också när dokumentet är
  inaktuellt ([§6.2]).

- En sökning på namnet på en skyddad kontaktperson hos ett oskyddat företag ger företaget med
  `hasProtectedContacts = true`. En kontaktperson med `UNVERIFIED` ger inte `true`, men en med `UNKNOWN` gör det. En
  kontaktperson som filtret utesluter påverkar inte värdet, och en ändrad nivå i `registry_person` syns i nästa sökning
  utan omindexering. Nivåerna läses med en fråga per sida.

- Ett telefonnummer hittas oavsett format, också när det bara finns i en kontaktperson i ett namespace och sökningen
  saknar filter. Telefonfälten tas bara med när frågan består av siffror, blanksteg, `+`, `-`, `(` och `)`, med och utan
  filter. "Anna 070-123 45 67" träffar inte en kund som har numret men inte Anna. `KC-23020004`, `PRH-2022-000001` och
  `BYGG 2026-000123` hittar ärendets kunder, med och utan filter ([§6.2]).

- `-zzz` söker på `zzz`, och `*` och `~` ensamma ger en tom sida, inte alla kunder i kommunen ([beslut 25b]).

- AND gäller över alla fält med och utan filter: "Anna Sundsvall" träffar en kund där Anna finns i en kontaktperson i
  namespace X och Sundsvall i kundens adress, både utan filter och med `namespace=X`.

- En kund som inte matchar frågan finns inte bland träffarna, även när filtret på kommun och partytyp matchar.

- Följande ger 400:

  - en `query` som är tom, längre än 255 tecken eller har fler än 10 ord
  - fler än 10 värden i `namespace`
  - en sida bortom 10 000 träffar
  - ett okänt `sort`
- `size` över 100 begränsas till 100, som för andra listor.
- Timeout ger 504, och avstängd eller otillgänglig sökning, 5xx, 429 och `cluster_block` från OpenSearch ger 503. För
  många delfrågor ger 400 med en fast text utan OpenSearchs meddelande, och en WARN-rad utan frågan.
- Den största tillåtna frågan, 10 ord utan filter, ger ett svar och inte 400 mot ett index med 90 namespaces där varje
  namespace har värden i `contacts_ns_`, `engagements_ns_` och `notes_ns_`. C19 lägger till `labels_ns_` i samma
  test.
- Två kunder med samma namn och poäng ordnas på `id`, så att sidorna är stabila.
- Frågan tas emot i kroppen och finns aldrig i URL:en eller i loggrader.
- `CustomerSearchIT` enligt [§10], utom etiketterna, som C19 lägger till, där ett meddelande som tillämpas via
  `MessageService` blir sökbart via relayn.

## T2 — Egen OpenSearch-container per miljö

**Bygg:**

- En OpenSearch-container för party-overview i test och produktion, uppsatt som SupportManagements med
  `opensearch-chart`, tills ett riktigt kluster finns ([beslut 38]). Den kör OpenSearch 3.6 och har
  `indices.query.bool.max_clause_count: 4096` ([beslut 25b]).
- Chartet och dess bild hämtas från quay.
- Ingen inloggning och ingen Route, som SM:s. Nätverkspolicyerna släpper bara in poddar i party-overviews namespace
  ([beslut 38]).

**Acceptans:**

- party-overview når containern i varje miljö.
- Bara poddar i party-overviews namespace når port 9200, och en pod i ett annat namespace gör det inte. Drift når
  containern med `oc port-forward`.
- Containern kör OpenSearch 3.6, samma version som `backend.version` i [§12].
- `GET _cluster/settings?include_defaults=true` visar `indices.query.bool.max_clause_count` 4096.

## T1 — Exchangen och kön i rabbitmq-topology

**Bygg:**

- Kontraktet `contracts/crm-object.yaml` i rabbitmq-topology-repot, med `kind: events` ([beslut 114]) och exchangen
  `api-fabriken.crm-object` av typen `topic`, publicerarna i [§3.2] utom invoice-cache, som T7 lägger till, och
  party-overview som konsument. Det ger party-overviews quorum-kö med `x-single-active-consumer: true` som argument,
  dess dead letter-kö, bindningen med `#` och en policy för kön med `dead-letter-exchange`, `dead-letter-routing-key`,
  `delivery-limit: 5`, `dead-letter-strategy: at-least-once`, `overflow: reject-publish`, `max-length: 1000000` och
  `max-length-bytes: 2147483648`.
- `max-length: 1000000` och `max-length-bytes: 2147483648` i rabbitmq-topologys förval för alla köer, `queuePolicy` i
  `values.yaml` ([beslut 113]).
- Publicerarna och party-overview i `services.yaml` med sina namespace, och en Argo CD-applikation per kluster som
  driftsätter repot.
- AMQP-användare: publicerarna får write på exchangen, och party-overview får read på sin kö och sin dead letter-kö.
  Ingen får configure.

**Acceptans:**

- Kön skapas med `x-queue-type: quorum` och `x-single-active-consumer: true` och har inga andra argument.
- Kön har sin policy som effektiv policy, med `max-length: 1000000` och `max-length-bytes: 2147483648`, och dead
  letter-kön har den inte. Det syns i `rabbitmqctl list_queues name policy effective_policy_definition` i testmiljön.
- En ändrad `delivery-limit` i policyn gäller för den befintliga kön utan att den skapas om. Det provas en gång i
  testmiljön.
- Dead letter-kön har ingen TTL. Utöver party-overviews AMQP-användare har bara drift och utvecklare åtkomst
  ([beslut 31]).
- party-overviews AMQP-användare kan göra en passiv deklaration av sin kö och sin dead letter-kö ([§12.1]).
- Exchangen är av typen `topic`. Meddelanden från två olika publicerare, publicerade på exchangen i testmiljön, hamnar i
  party-overviews kö.
- En AMQP-användare som inte är publicerare i kontraktet kan inte publicera på exchangen.
- Exchangen har alternate exchange `api-fabriken.unroutable`. Det syns i `rabbitmqctl list_exchanges name policy` i
  testmiljön.

## C11 — RabbitMQ-lyssnare och `MessageIT`

**Bygg:**

- `MessageListener` med en direct-container för kön i `integration.queue` ([beslut 68]), registrerad som en
  `SimpleRabbitListenerEndpoint` med `RabbitListenerConfigurer`, och källan från `cloudEvents:source` ([beslut 17],
  [§9]).
- `SourceProperties` enligt [§12]: `integration.queue` är källornas kö, och `integration.sources` blir en mängd (`Set`)
  med källornas namn, så att en källa som står två gånger räknas en gång. `PartyRoleService` slår upp källan i mängden.
  C1:s regler om källornas köer och om miljövariabler tas bort, med sina tester i `SourcePropertiesTest`.
- En strikt `JsonMapper` som lyssnaren läser kroppen med efter headrarna, utan typomvandling och med egna
  deserialiserare för `OffsetDateTime`, `LocalDate` och `UUID` ([§9]).
- `DeadLetterHealthIndicator` enligt [§12.1].
- `spring.rabbitmq.listener` (`type: direct`, `direct.missing-queues-fatal: false`, `direct.consumers-per-queue: 1` och
  `direct.de-batching-enabled: false`) och `integration.dead-letter-suffix` i `application.yml`, enligt [§12].
- `MessageIT` enligt [§10], utom fallen med ändringskön, ContactSettings och fakturorna, som C14, C17 och C21 lägger
  till.

**Acceptans:**

- Ett meddelande per väg (alla objekttyper och operationer utom `CONTACT_SETTING` och `INVOICE`, som C17 och C21
  bygger) går hela vägen från kön, och resultatet syns i läs-API:t från C7 ([§10]).
- Ett ogiltigt meddelande hamnar i sin dead letter-kö, och likaså ett meddelande utan `message-id` ([§3.1]).
- Ett meddelande som saknar `cloudEvents:specversion`, `cloudEvents:id`, `cloudEvents:source` eller `cloudEvents:type`
  hamnar i sin dead letter-kö, och likaså ett med ett blankt `cloudEvents:source` ([§3.1]).
- Headrarna kontrolleras mot [§3.1], och ett meddelande som bryter mot dem dead-letteras: `message-id` är ett UUID,
  `cloudEvents:id` är samma värde, `cloudEvents:specversion` är `1.0` och `cloudEvents:type` är `objectType` och
  `operation` från kroppen, med gemener och punkt emellan. Varje regel har ett eget testfall.
- Ett meddelande vars `cloudEvents:source` inte är en källa i `integration.sources` ackas utan att tillämpas, också när
  resten bryter mot [§3.1]: utan `cloudEvents:type`, med en kropp som inte är JSON och med ett värde av fel typ i
  kroppen. Varje fall har ett eget testfall. Källans namn loggas på WARN för det första meddelandet efter start, men
  inte för nästa från samma källa ([beslut 116]).
- Ett okänt källnamn med radbrytningar loggas på en rad, och ett med fler än 64 tecken loggas kortat till 64. Efter 100
  olika okända namn loggas en WARN om att gränsen är nådd, och ett 101:a namn loggas inte. Varje fall har ett eget
  testfall ([beslut 116]).
- Ett meddelande som flyttas tillbaka från dead letter-kön till kön, med könamnet som routing key, tillämpas
  ([beslut 80]).
- Kroppen läses utan att Jackson omvandlar typer, och ett värde av fel typ dead-letteras ([§3.7]): `version` som sträng
  eller med decimaler, ett tal i ett datum- eller tidpunktsfält, en sträng med bara siffror i ett tidpunktsfält, ett
  datum som array eller med klockslag, ett tal där kontraktet har en sträng och ett partyId som inte är ett UUID med 36
  tecken och bindestreck, t.ex. `1-2-3-4-5` eller en tom sträng. Jacksons standardläsning tar emot ett UUID i base64 med
  24 tecken och i URL-säker base64 med 22 tecken, så de två fallen ingår. Varje fall har ett eget testfall. Skälet anger
  fältets sökväg och vilken typ det ska ha, men inte värdet ([§9]).
- Ett okänt fält i kroppen ignoreras, och meddelandet tillämpas ([§3.1]).
- Ett meddelande med headern `springBatchFormat` läses som ett meddelande. Från en källa i `integration.sources`
  tillämpas det, och från en annan källa ackas det ([§12]).
- Varje meddelande får starterns loggrad och request-id, även med containrar som registreras via
  `RabbitListenerConfigurer`.
- Det finns ingen `@ConditionalOnProperty` på lyssnaren och ingen `@EnableRabbit`.
- `DeadLetterHealthIndicator` finns i `/actuator/health` när RabbitMQ är påslaget. Den är `DOWN` med köns namn och antal
  i detaljerna när en dead letter-kö har meddelanden, med köns namn och `missing` när en kö saknas, med felkoden när
  brokern vägrar kontrollen av en kö av ett annat skäl, och `UP` annars. Den ingår inte i `liveness` eller `readiness`.
- Saknas en kö när tjänsten startar, startar den ändå. REST-API:t svarar, liveness blir aldrig `BROKEN`, och
  `DeadLetterHealthIndicator` är `DOWN` med köns namn. När kön skapas börjar lyssnaren konsumera utan omstart. Samma
  sak gäller när AMQP-användaren saknas, men då är `DeadLetterHealthIndicator` `DOWN` med brokerns fel, eftersom den
  inte kan ansluta ([§12]).
- Med `dept44.rabbitmq.enabled=false` finns ingen `DeadLetterHealthIndicator`, och tjänsten startar.
- Tjänsten startar inte om `integration.queue` saknas eller om `integration.sources` är tom. Den startar inte heller om
  en källas namn har annat än versaler A till Z, siffror och understreck, inte börjar med en bokstav eller har mer än 64
  tecken, eller om en källa heter `LEGAL_ENTITY` eller `REST` ([§12]).
- En källa som sätts med en miljövariabel godtas.
- En källa som står två gånger i `integration.sources` räknas en gång, och tjänsten startar.
- README beskriver hur dead letters hanteras, också hur en källas meddelanden raderas ur dead letter-kön utan
  `basic.reject` ([§12.1]), och att partsrollerna sätts innan lyssnarna slås på ([§12]).

## SM1 — SupportManagement: outbox, relay och publicering

**Bygg:** enligt [§11.1] och [§11.2]. I [§11.2] ingår:

- Den maskerade projektionen för ett ärende med begränsad åtkomst, med ägarregeln från SMR2, och relayns val av den
  efter ärendets aktuella tillstånd ([beslut 124]).
- `object.sensitive` från markeringen i SMR5.
- Publiceringspunkterna för begränsningen, hävningen och markeringen för känsligt ärende.

**Acceptans:**

- `objectId` är `ErrandEntity.id`, och `reference` är `errandNumber` ([§11.2]).
- En ändring i ett namespace utan opt-in ger ingen outbox-rad, men en hård radering och purge ger en med version
  ([§11.1]).
- Hittar relayn ett raderat ärende där ingen väntande rad har version tar den bort raderna utan att publicera
  ([§11.1]).
- Outbox-tabellen har kolumnerna och indexet i [§11.1].
- Ett API-anrop som ger flera events blir ett meddelande med alla aktiviteter.
- Soft delete publiceras som `DELETE`, och restore som `UPDATE` med högre version.
- En ändring som bara rör stakeholders ökar versionen.
- `parameters` finns aldrig i meddelandet.
- Kanaltyperna mappas enligt [§11.2], och kanaler med en annan typ skickas inte. Mappningen täcker de typvärden som
  finns i SM:s `contact_channel` i produktion. En kanal som förekommer flera gånger på en stakeholder skickas en gång.
- Bara `externalIdType` `PRIVATE` och `ENTERPRISE` skickas som partytyp. Stakeholders med `EMPLOYEE` eller
  `ADMINISTRATOR` skickas inte, och andra skickas utan id.
- En stakeholders adress skickas som `POSTAL_ADDRESS` ([§11.2]). En stakeholder vars adressfält alla är tomma skickas
  utan adress.
- Ett nytt ärende, som saknar `modified`, publiceras med `sourceModified = created`.
- Relayn låser objektraden som första sats, med READ COMMITTED, innan den läser raderna och tillståndet ([§11.1]). En
  relay som startar medan en ändring är ocommittad skickar inget förrän ändringen är committad. Sedan skickas ett
  meddelande med den nya versionen och båda ändringarnas aktiviteter. En ändring som committas medan relayn
  publicerar hamnar i nästa meddelande, med sin egen version.
- E-post, sms och webbmeddelanden till och från ett ärende ger ingen outbox-rad, så länge ärendet självt inte ändras
  ([beslut 55]).
- Ett namespace med `accessControl = true` kan inte slå på publiceringen. Slås åtkomstkontrollen på för ett namespace
  som publicerar, stängs publiceringen av ([beslut 51]).
- Ett utkast ger ingen outbox-rad, och ett inskickat utkast publiceras som `UPDATE` ([beslut 26]). Hård radering och
  purge publiceras som `DELETE` med versionen från outbox-raden.
- En health-indikator blir `DOWN` när den äldsta väntande outbox-raden är för gammal ([§11.1]).
- SM genererar sina meddelandeklasser från en kopia av `party-overview-messages.yaml` med inställningarna i
  party-overviews README och exponerar inget eget AsyncAPI-dokument ([§11.1]).
- Meddelandet publiceras på `api-fabriken.crm-object` med `cloudEvents:source` `SUPPORT_MANAGEMENT`, och ett meddelande
  som publiceras i testmiljön hamnar i `api-fabriken.party-overview.crm-object` ([§11.1]).
- En ändring som rullas tillbaka publiceras inte. En publicering som misslyckas ligger kvar i outboxen och skickas vid
  nästa körning. Ett `AmqpException` från publiceringen avbryter körningen ([§11.1]).
- Relayn körs asynkront direkt efter commit och schemalagt varje minut, och anropet som ändrade objektet väntar inte på
  brokern ([§11.1]).
- Båda körningarna tar samma ShedLock-lås, och en körning efter commit hoppas över när låset är taget. Efter en avbruten
  körning gör podden inga körningar efter commit förrän ett schemaläggningsintervall har gått ([beslut 115]).
- Med `integration.party-overview.outbox-publisher.enabled: false` publicerar relayn inget, och outbox-raderna skrivs
  ändå. När egenskapen är `true` igen publiceras raderna i ordning ([§11.1], [beslut 117]).
- Ett ärende med begränsad åtkomst publiceras som `UPDATE` med `restricted = true`, `reference`, `status`, `namespace`
  och titeln `Begränsad åtkomst`, och begränsningen ger aldrig i sig ett `DELETE`. Meddelandet har
  inte `category`, `sourceCreated` eller `sensitive` ([§11.2], [beslut 124]).
- Det maskerade meddelandets parter är bara stakeholders vars `role` innehåller `PRIMARY`, oavsett skiftläge, med id,
  partytyp och roll. Namn, adresser och kanaler finns inte. Ett ärende utan ägare publiceras med en tom lista.
- Medan ärendet är begränsat ger en ändring av begränsningen, statusen eller ägarna en outbox-rad, och ingen annan
  ändring gör det, utom en radering, en restore och ett utkast som skickas in. Meddelandets
  aktiviteter är bara begränsningen och statusändringar, utan `performedBy`.
- Begränsas ärendet medan en äldre outbox-rad väntar blir meddelandet maskerat, utan den radens övriga aktiviteter och
  utan `performedBy`.
- När begränsningen hävs publiceras hela ärendet med högre version, `restricted = false` och en aktivitet för
  hävningen.
- Soft delete av ett begränsat ärende publiceras som `DELETE`, och restore som ett maskerat `UPDATE`.
- Ett begränsat ärende som är ett utkast, eller som ligger i ett namespace utan opt-in eller med åtkomstkontroll,
  publiceras som `DELETE` när relayn når det, inte maskerat ([§11.2]).
- Ett begränsat utkast som skickas in ger en outbox-rad och publiceras som ett maskerat `UPDATE`, också när statusen och
  ägarna är desamma.
- Ett ärende som är markerat som känsligt publiceras med `sensitive = true` i varje meddelande så länge det inte är
  begränsat. Både att sätta och att ta bort markeringen ger en outbox-rad.

## SM2 — SupportManagement: grundladdning

**Bygg:**

- En `JobType` som går igenom ett namespace med keyset och SM:s jobbvakt, enligt [§11.2].

**Acceptans:**

- Alla ärenden i namespaces med opt-in publiceras utan aktiviteter.
- Körs jobbet med ett namespace utan opt-in som parameter publiceras namespacets ärenden som `DELETE` ([§11.1]).
- Jobbet startas per namespace, med namespacet i SM:s sökväg för jobb. En andra start för samma namespace medan
  jobbet är aktivt ger 409.
- Når jobbet ett utkast publiceras det som `DELETE` ([beslut 26]).
- Pågående ändringar publiceras i rätt ordning per ärende.
- Ärenden med begränsad åtkomst publiceras maskerade, som `UPDATE` med `restricted = true`, och känsliga ärenden utan
  begränsning med `sensitive = true` ([§11.2], [beslut 124]).
- Körs jobbet med ett namespace utan opt-in publiceras också namespacets begränsade ärenden som `DELETE`, och detsamma
  gäller ett begränsat utkast ([§11.2]).

## CD1 — Casedata: outbox, relay och publicering

**Bygg:** enligt [§11.1] och [§11.5].

**Acceptans:**

- `objectId` är `ErrandEntity.id` som sträng, och `reference` är `errandNumber` ([§11.5]).
- En ändring i ett namespace utan opt-in ger ingen outbox-rad, men en radering ger en med version ([§11.1]).
- Når ett ärende i ett namespace utan opt-in relayn, t.ex. via grundladdningen, publiceras det som `DELETE` ([§11.1]).
- Hittar relayn ett raderat ärende där ingen väntande rad har version tar den bort raderna utan att publicera
  ([§11.1]).
- Outbox-tabellen har kolumnerna och indexet i [§11.1].
- Varje publiceringspunkt i [§11.5] ger en outbox-rad. Schedulers, noteringar och beslut ger ingen.
- En PATCH av en enskild part ökar ärendets version och `updated`. Det verifieras med ett IT.
- Ett API-anrop blir ett meddelande med alla aktiviteter.
- Ett nytt ärende ger aktiviteten `CREATED`, en radering `DELETED` och varje annan ändring `UPDATED`, också en
  ändring av bara status eller en part ([§11.5]).
- En radering publiceras som `DELETE` med versionen från outbox-raden.
- `confidential = true` publiceras som `DELETE`. När flaggan tas bort publiceras `UPDATE` med högre version.
- Meddelandet innehåller aldrig `personId` som inte är ett UUID, `extraParameters`, `authorizedSignatory` eller
  handläggare. `organizationNumber` skickas bara som `legalId` när partyId saknas.
- `CELLPHONE` och `PHONE` skickas som kanaltypen `PHONE`, och `EMAIL` som `EMAIL`.
- En kanal som förekommer flera gånger på en part skickas en gång ([§11.1]).
- En parts alla adresser skickas med sin `addressCategory` som typ, och `street` och `houseNumber` blir `street`
  ([§11.5]). En adress utan kategori skickas som `POSTAL_ADDRESS`, och en part får högst 10 adresser.
- Titeln, `display_name` och `caseTitleAddition` med ett mellanslag emellan, ryms inom 512 tecken ([§3.1]).
- `organizationNumber` skickas utan bindestreck och utan ett inledande `16` ([§3.1]). En enskild firmas nummer, med 10
  eller 12 siffror, skickas med `ENTERPRISE`. Ett värde som inte följer formatet, kontrollsiffran inräknad, skickas
  inte.
- Relayn låser objektraden som första sats, med READ COMMITTED, innan den läser raderna och tillståndet ([§11.1]). En
  relay som startar medan en ändring är ocommittad skickar inget förrän ändringen är committad. Sedan skickas ett
  meddelande med den nya versionen och båda ändringarnas aktiviteter.
- En health-indikator blir `DOWN` när den äldsta väntande outbox-raden är för gammal ([§11.1]).
- Casedata genererar sina meddelandeklasser från en kopia av `party-overview-messages.yaml` med inställningarna i
  party-overviews README och exponerar inget eget AsyncAPI-dokument ([§11.1]).
- `ProcessService.updateProcess` anropas i exakt samma fall som tidigare.
- Meddelandet publiceras på `api-fabriken.crm-object` med `cloudEvents:source` `CASE_DATA`, och ett meddelande som
  publiceras i testmiljön hamnar i `api-fabriken.party-overview.crm-object` ([§11.1]).
- En ändring som rullas tillbaka, t.ex. en misslyckad processtart, publiceras inte. En publicering som misslyckas ligger
  kvar i outboxen och skickas vid nästa körning. Ett `AmqpException` från publiceringen avbryter körningen ([§11.1]).
- Relayn körs asynkront direkt efter commit och schemalagt varje minut, och anropet som ändrade objektet väntar inte på
  brokern ([§11.1]).
- Båda körningarna tar samma ShedLock-lås, och en körning efter commit hoppas över när låset är taget. Efter en avbruten
  körning gör podden inga körningar efter commit förrän ett schemaläggningsintervall har gått ([beslut 115]).
- Med `integration.party-overview.outbox-publisher.enabled: false` publicerar relayn inget, och outbox-raderna skrivs
  ändå. När egenskapen är `true` igen publiceras raderna i ordning ([§11.1], [beslut 117]).

## CD2 — Casedata: grundladdning

**Bygg:**

- En admin-endpoint och ett asynkront jobb med keyset och ShedLock, enligt [§11.5].

**Acceptans:**

- Endpointen returnerar utan att vänta på brokern.
- Alla ärenden i namespaces med opt-in publiceras utan aktiviteter.
- Körs jobbet med ett namespace utan opt-in som parameter publiceras namespacets ärenden som `DELETE` ([§11.1]).
- Två samtidiga starter ger en körning.
- Pågående ändringar publiceras i rätt ordning per ärende.

## PA1 — party-assets: outbox, relay och publicering

**Bygg:** enligt [§11.1] och [§11.3], med grenen `publish-asset-events` som grund.

**Acceptans:**

- `objectId` är assetens `id`, och `reference` är `assetId` ([§11.3]).
- Ägaren skickas som enda part, med rollen `OWNER` ([§11.3]).
- En asset med status `DRAFT` publiceras som `DELETE`, och när den aktiveras som `UPDATE` med högre version
  ([beslut 67]).
- Alla ändringspunkter i [§11.3] ger en outbox-rad, även PR3-importen och originalet som blir `REPLACED`.
- Outbox-tabellen har kolumnerna och indexet i [§11.1].
- En ändring ger en outbox-rad bara om assetens typ står på vitlistan före eller efter ändringen. En asset vars typ byts
  till en som inte står på listan publiceras som `DELETE`. Parkeringstillstånd (`PARKINGPERMIT`, `PARKING_PERMIT`)
  står inte på listan, och en ändring av dem ger ingen outbox-rad ([beslut 50]). En radering ger alltid en outbox-rad
  med version, också för en typ som inte står på listan ([§11.1]).
- Hittar relayn en raderad asset där ingen väntande rad har version tar den bort raderna utan att publicera
  ([§11.1]).
- Versionen är `AssetEntity.version`.
- `performedBy` sätts även vid delete.
- Händelsen skickas av servicemetoderna och `PR3Importer`, inte av `AssetEntityListener`. Ett IT visar att
  `createAsset`, `deleteAsset` och PR3-importen ger en outbox-rad.
- En ny asset publiceras med `sourceModified = created`.
- `PR3Importer` sparar varje asset och skickar händelsen i en `TransactionTemplate`, så att asseten och outbox-raden
  committas tillsammans ([§11.1]).
- En radering publiceras som `DELETE` med versionen från outbox-raden.
- Relayn låser objektraden som första sats, med READ COMMITTED, innan den läser raderna och tillståndet ([§11.1]). En
  relay som startar medan en ändring är ocommittad skickar inget förrän ändringen är committad. Sedan skickas ett
  meddelande med den nya versionen och båda ändringarnas aktiviteter.
- En health-indikator blir `DOWN` när den äldsta väntande outbox-raden är för gammal ([§11.1]).
- party-assets genererar sina meddelandeklasser från en kopia av `party-overview-messages.yaml` med inställningarna i
  party-overviews README och exponerar inget eget AsyncAPI-dokument ([§11.1]).
- Meddelandet publiceras på `api-fabriken.crm-object` med `cloudEvents:source` `PARTY_ASSETS`, och ett meddelande som
  publiceras i testmiljön hamnar i `api-fabriken.party-overview.crm-object` ([§11.1]).
- En ändring som rullas tillbaka publiceras inte. En publicering som misslyckas ligger kvar i outboxen och skickas vid
  nästa körning. Ett `AmqpException` från publiceringen avbryter körningen ([§11.1]).
- Relayn körs asynkront direkt efter commit och schemalagt varje minut, och anropet som ändrade objektet väntar inte på
  brokern ([§11.1]).
- Båda körningarna tar samma ShedLock-lås, och en körning efter commit hoppas över när låset är taget. Efter en avbruten
  körning gör podden inga körningar efter commit förrän ett schemaläggningsintervall har gått ([beslut 115]).
- Med `integration.party-overview.outbox-publisher.enabled: false` publicerar relayn inget, och outbox-raderna skrivs
  ändå. När egenskapen är `true` igen publiceras raderna i ordning ([§11.1], [beslut 117]).

## PA2 — party-assets: grundladdning via outbox

**Bygg:**

- republish skriver outbox-rader i batchar, enligt [§11.3].

**Acceptans:**

- republish returnerar utan att vänta på brokern. Jobbet körs asynkront med ShedLock, och två samtidiga starter ger en
  körning.
- Utan parameter publiceras alla assets av typerna på vitlistan utan aktiviteter. Körs jobbet för en typ som inte står
  på listan publiceras dess assets som `DELETE` ([§11.1]).

## CT1 — contract: tidsstämplar

**Bygg:**

- De nullbara kolumnerna `created` och `modified`, enligt [§11.4].

**Acceptans:**

- Migreringen är additiv och bakåtkompatibel vid rullande deploy.
- Befintliga rader behåller null.
- `created` och `modified` sätts när kontraktet skapas, och `modified` ändras vid varje skrivning.

## CT2 — contract: outbox, relay och publicering

**Bygg:** enligt [§11.1] och [§11.4].

**Acceptans:**

- `objectId` är `contractId`, som contracts `GET` tar, och inte det interna `id` ([§11.4]).
- Ett kontrakt med status `DRAFT` publiceras som `DELETE`, och när det lämnar `DRAFT` som `UPDATE` med högre version
  ([beslut 67]).
- Alla publiceringspunkter i [§11.4] ger en outbox-rad, även en vanlig periodförlängning.
- Billing-outboxen påverkas inte.
- Outbox-tabellen har kolumnerna och indexet i [§11.1].
- `organizationNumber` skickas bara som `legalId` när partyId saknas.
- `phoneNumber` och `emailAddress` skickas som kanaler av typen `PHONE` respektive `EMAIL`, och bara när de har ett
  värde.
- Adressen skickas med sin typ, där `BILLING_ADDRESS` blir `INVOICE_ADDRESS` och en adress utan typ blir
  `POSTAL_ADDRESS` ([§11.4]).
- `type` mappas till partytyp enligt [§11.4]. En stakeholder med `OTHER` eller utan typ skickas utan id.
- En stakeholder av typen `MUNICIPALITY`, och en som bara är `SIGNATORY` eller har en `POWER_OF_ATTORNEY_*`-roll,
  skickas inte. En stakeholder med en partsroll skickas med alla sina roller.
- `organizationNumber` skickas utan bindestreck och utan ett inledande `16` ([§3.1]). En enskild firmas nummer, med 10
  eller 12 siffror, skickas med `ENTERPRISE`. Ett värde som inte följer formatet, kontrollsiffran inräknad, skickas
  inte.
- Ett kontrakt utan `modified` publiceras med `sourceModified` = `1970-01-01T00:00:00Z` ([§11.4]).
- `Identifier` fångas när `X-Sent-By` finns och blir `performedBy`. Ett anrop utan headern fungerar som tidigare.
- En radering publiceras som `DELETE` med versionen från outbox-raden. Hittar relayn ett raderat kontrakt där ingen
  väntande rad har version tar den bort raderna utan att publicera ([§11.1]).
- Relayn låser objektraden som första sats, med READ COMMITTED, innan den läser raderna och tillståndet ([§11.1]). En
  relay som startar medan en ändring är ocommittad skickar inget förrän ändringen är committad. Sedan skickas ett
  meddelande med den nya versionen och båda ändringarnas aktiviteter.
- En health-indikator blir `DOWN` när den äldsta väntande outbox-raden är för gammal ([§11.1]).
- contract genererar sina meddelandeklasser från en kopia av `party-overview-messages.yaml` med inställningarna i
  party-overviews README och exponerar inget eget AsyncAPI-dokument ([§11.1]).
- Meddelandet publiceras på `api-fabriken.crm-object` med `cloudEvents:source` `CONTRACT`, och ett meddelande som
  publiceras i testmiljön hamnar i `api-fabriken.party-overview.crm-object` ([§11.1]).
- En ändring som rullas tillbaka publiceras inte. En publicering som misslyckas ligger kvar i outboxen och skickas vid
  nästa körning. Ett `AmqpException` från publiceringen avbryter körningen ([§11.1]).
- Relayn körs asynkront direkt efter commit och schemalagt varje minut, och anropet som ändrade objektet väntar inte på
  brokern ([§11.1]).
- Båda körningarna tar samma ShedLock-lås, och en körning efter commit hoppas över när låset är taget. Efter en avbruten
  körning gör podden inga körningar efter commit förrän ett schemaläggningsintervall har gått ([beslut 115]).
- Med `integration.party-overview.outbox-publisher.enabled: false` publicerar relayn inget, och outbox-raderna skrivs
  ändå. När egenskapen är `true` igen publiceras raderna i ordning ([§11.1], [beslut 117]).

## CT3 — contract: grundladdning

**Bygg:**

- En admin-endpoint som startar en asynkron, sidvis genomgång utan bilagor med ShedLock, och som skriver outbox-rader.

**Acceptans:**

- Endpointen returnerar utan att vänta på brokern, och två samtidiga starter ger en körning.
- Alla kontrakt i kommunen publiceras utan aktiviteter.
- Inga bilagor läses.

## T3 — Ändringskön i rabbitmq-topology

**Bygg:**

- Ett kontrakt i rabbitmq-topology med `kind: events` ([beslut 118]), förvaltarens tjänst som publicerare och
  party-overview som konsument utan `singleActiveConsumer` ([§3.2], F2). Förvaltarens tjänst står i `services.yaml` med
  sitt namespace. Det ger party-overviews kö för ändringar av företag och personer, en quorum-kö med DLQ och en egen
  policy som för källornas kö ([§3.2]).
- party-overview får read på kön och dess dead letter-kö ([§12.1]).

**Acceptans:**

- Kön skapas med `x-queue-type: quorum` som enda argument, har sin policy som effektiv policy och tar emot
  förvaltarens meddelanden i testmiljön.
- Dead letter-kön har ingen TTL, och party-overviews AMQP-användare kan göra en passiv deklaration av den ([§12.1]).

## C14 — Företagsprofilen från ändringskön

**Bygg:**

- `RegistryChangeListener` med en egen listener-container för `integration.registry-changes.queue` ([§9], [§12]).
- Mappningen från köns format (F2) till partyId, partens typ och händelsetyp ([§5.5]).
- Ändringskön i `DeadLetterHealthIndicator`. Lyssnaren och kontrollen av dead letter-kön finns bara när
  `integration.registry-changes.queue` har ett värde ([§12.1]).
- Transaktionen per kund körs med `DeadlockRetry` från C2 ([§3.6]).

**Acceptans:**

- Ett meddelande om ett företag som inte är kund i någon kommun ger inget anrop till LegalEntity.
- Ett meddelande om ett företag som är kund i två kommuner ger ett anrop till LegalEntity och en profil per kommun,
  skriven i en transaktion per kund och loggad som `PROFILE_UPDATED` med kanalen `MESSAGE` ([§5.5]).
- Ett företag som är skyddat i en kommun får sin profil där, som i andra kommuner.
- Två meddelanden om samma företag i omvänd ordning, och samma meddelande två gånger, ger samma profil som det
  senaste anropet till LegalEntity.
- 404 från LegalEntity lämnar profilen orörd, skriver `PROFILE_NOT_FOUND` i den tekniska loggen och loggar WARN utan
  id ([§8.1]).
- Profilen får företagets funktionärer som kontaktpersoner ([§5.5]). Svarar Citizen inte när deras nummer slås upp
  görs meddelandet om, och profilen lämnas orörd.
- När LegalEntity inte svarar, svarar 429 eller 408, eller har öppen circuit breaker, är det ett avbrott: meddelandet
  läggs tillbaka i kön och hamnar efter `delivery-limit` i dead letter-kön. 429 och 408 görs om till ett avbrott, som
  när partyId slås upp. 5xx görs om i lyssnaren och dead-letteras sedan direkt ([§3.7]).
- Ett meddelande som ligger i omförsök på källornas kö hindrar inte att ett meddelande på ändringskön tillämpas
  ([§3.7]).
- Ett meddelande om en person ger inget anrop till LegalEntity (C15 kontrollerar personen).
- Ett meddelande utan partyId eller partens typ, eller vars id inte är ett UUID, dead-letteras direkt ([§5.5]).
- En profil med samma `content_hash` som den sparade flyttar bara fram `fetched`, utan loggrad och utan omindexering.
- Anropet till LegalEntity görs med kommunen för den första träffen i id-ordning.
- Tjänsten startar, och `DeadLetterHealthIndicator` är `UP`, när `integration.registry-changes.queue` saknar värde.
- `DeadLetterHealthIndicator` blir `DOWN` när ändringsköns dead letter-kö inte är tom.
- En ändrad profil markerar kunden för omindexering ([§6.2]).
- `MessageIT` ([§10]) får ett fall med LegalEntity stubbad med svaret för SCA Forest Products: ett meddelande om
  företaget ger profilen enligt C3, med arbetsställena och funktionärerna, och den syns i läs-API:t från C7.

## C15 — Skyddskontroll från ändringskön

**Bygg:**

- Hanteringen av meddelanden om personer i `RegistryChangeListener` enligt [§5.5], med samma skrivning av personens
  rad, låsning av kunderna och byte av privatkundernas adress från Citizen (`CITIZEN_ADDRESS_UPDATED`) som passet över
  `registry_person` i `ProtectionRefreshScheduler` ([§5.4], [beslut 21]). Transaktionen körs med `DeadlockRetry` från
  C2 ([§3.6]).

**Acceptans:**

- Ett meddelande om en person som varken är kund, äger en enskild firma som är kund eller finns i `registry_person`
  ger inget anrop till Citizen.
- En privatkund som har fått skyddad folkbokföring får `PROTECTION_CHANGED` med kanalen `MESSAGE` och den nya nivån,
  och Citizens värden sparas i personens rad. Namn, källornas adresser och egna kontaktuppgifter står kvar, och kunden
  markeras för omindexering.
- En privatkund vars adress från Citizen har ändrats får den nya, loggat som `CITIZEN_ADDRESS_UPDATED` med kanalen
  `MESSAGE`, som i den nattliga kontrollen ([§5.4]).
- En enskild firma vars ägare har fått skydd får ägarens nivå och behåller sin företagsprofil.
- Personen som kund i två kommuner och firman som personen äger får den nya nivån i samma transaktion som personens
  rad, och kunderna låses före raden ([§5.4]).
- En person i `registry_person` som har fått skydd får den nya nivån och Citizens värden där, och nästa läsning visar
  nivån på personens kontaktrader i alla kommuner, också där firman som personen äger är kontaktperson ([§5.3]).
- Ett svar från Citizen som är äldre än det som redan har skrivits ändrar ingenting, varken på kunden eller i
  `registry_person` ([§5.4]).
- När Citizen inte svarar, eller svarar 5xx, 429 eller 408, görs meddelandet om och hamnar till sist i dead letter-kön.
  401 dead-letteras direkt, som i [§3.7].

## C16 — Kontaktpersoner via REST

**Bygg:**

- `ContactPersonResource` och `ContactPersonService` med listan, `POST`, `GET`, `PATCH` och `DELETE` enligt [§6.1],
  och frågorna för kontaktpersonerna från REST, raderna i `contact` med `source = REST`, enligt [§4.3] och [§5.3].
  Kolumnerna finns redan från C2.
- Mappningen av kontaktpersonens partyId eller legalId till `registry_party_id`, och skrivningen i `registry_person`
  ([§5.3]).
- Kontaktpersonerna i kundens `contactPersons[]` enligt namespace-filtret, i sökindexet och i kontrollen av
  automatisk radering ([§3.6], [§6.2]).

**Acceptans:**

- En kontaktperson med namespace A finns i kundens `contactPersons[]` utan filter och med `namespace=A`, men inte med
  `namespace=B` och inte i en annan kommun. En kontaktperson utan namespace finns med i alla fall. Kundens
  `contactPersons[]` innehåller kontaktpersonerna från REST och ett företags funktionärer, och ingen kontaktperson från
  REST syns på kundens engagemang.
- Listan utan filter ger kundens alla kontaktpersoner från REST. Med `namespace=A&namespace=B` ger den A:s, B:s och de
  globala, men inte C:s. Ett ogiltigt namespace i filtret ger 400, och en okänd kund ger 404. Varje kontaktperson har
  sitt `namespace`, eller inget för en global.
- `PATCH` med ett `namespace` i kroppen ändrar inte kontaktpersonens namespace.
- Listan och `GET`, `PATCH` och `DELETE` på ett id ser bara raderna med `source = REST`. Ett id för en kontaktrad från
  en källa eller för en funktionär ger 404.
- Ett meddelande som ersätter kundens egna rader eller ett engagemangs rader, och en ny hämtning av ett företags
  funktionärer, lämnar kontaktpersonerna från REST orörda ([§4.3]).
- `POST` utan `name`, med `name` över 255 tecken, `role` över 64 tecken, fler än 10 kanaler, en kanal med okänd typ,
  en kanal utan värde eller med ett värde över 255 tecken, ett adressfält över sin längd (`postalCode` 16, övriga 255),
  ett ogiltigt `partyId` eller ett `legalId` med fel format ger 400. `partyId` eller `legalId` utan `partyType`, eller
  båda samtidigt, ger 400. `PATCH` validerar resultatet på samma sätt, och `name: null` eller ett tomt `name` ger 400.
  `role: null` tömmer rollen, och `contactChannels` ersätts som en hel lista ([§6.1]).
- `PATCH` tar en JSON Merge Patch med `Content-Type: application/merge-patch+json`, och `application/json` ger 415
  ([beslut 100]). `address` slås ihop med den sparade adressen: `{"address": {"street": null}}` tömmer bara gatan,
  `{"address": {"city": "Sundsvall"}}` ändrar bara orten, och `address: null` tar bort adressen. En adress vars
  alla fält blir tomma tas bort. En kontaktperson utan adress får en ny adress av ett objekt.
- Ett `legalId` mappas till partyId och finns aldrig i någon tabell, loggrad, svar eller Problem-detail. Finns numret
  inte blir svaret 400. Känner LegalEntity inte ett angivet partyId med `ENTERPRISE` blir svaret också 400.
- En person får sig själv som `registry_party_id`, en enskild firma ägaren, ett annat företag
  `fallback_protection = NONE` och en kontaktperson utan id `UNVERIFIED`. Varje `registry_party_id` har en rad i
  `registry_person` efter commit. Citizen anropas bara när raden saknas eller har `UNKNOWN`, och svarar Citizen inte
  skapas raden med `UNKNOWN`. En kund som anropet inte gäller, men vars nivå ändras av svaret, t.ex. personens kund i
  en annan kommun, får `PROTECTION_CHANGED` med kanalen `REST` och anropets request-id, men utan `performed_by`, källa
  och objekt ([§8.1]).
- En `ENTERPRISE`-kontaktperson som finns som kund i kommunen, utan `registry_party_unknown`, får kundens
  `registry_party_id`, eller `fallback_protection = NONE`, utan nytt uppslag ([§5.3]). Svarar LegalEntity inte när
  det ska avgöras om ett företag är en enskild firma, eller Citizen inte när en enskild firmas ägare slås upp, blir
  svaret 503, och ingen kontaktperson får `UNVERIFIED` av det skälet ([beslut 48]).
- En kontaktperson som pekar på en skyddad person returneras med den skyddade nivån och Citizens värden, och kunden får
  `hasProtectedContacts = true` i en sökning utan filter och med kontaktpersonens namespace ([§6.2]).
- En kontaktperson på en okänd kund skapar kunden som en notering gör ([§7.2]). Svarar Citizen eller LegalEntity inte
  när kundens eller kontaktpersonens partyId eller partytyp avgörs blir svaret 503, och ingenting sparas. Svarar de
  inte när en ny företagskunds funktionärer slås upp skapas kunden utan profil, och kontaktpersonen sparas.
- `CONTACT_PERSON_CREATED`, `CONTACT_PERSON_UPDATED` och `CONTACT_PERSON_DELETED` loggas med kanalen `REST` och
  `performed_by`, och kunden markeras för omindexering ([§8.1]).
- `PATCH` och `DELETE` kräver `If-Match` och ger 428, 412 och 404 som för en notering ([§6.1]). `PATCH` ändrar bara
  fälten som finns i kroppen och ändrar aldrig vem kontaktpersonen är. `created_by` ändras aldrig, och
  `modified_by` sätts vid varje ändring.
- En kund som bara har kontaktpersoner från REST raderas inte när dess sista engagemang försvinner, och inte när dess
  sista notering raderas. När den sista kontaktpersonen från REST raderas och kunden inget annat har kvar raderas
  kunden ([§3.6]).
- `DELETE` på en kund och `CUSTOMER DELETE` raderar personens kontaktpersoner från REST hos andra kunder i kommunen, i
  alla namespaces, och loggar `CONTACT_REMOVED` med källan `REST` för de kunderna ([§3.6]). En automatisk radering av
  personen som kund lämnar dem orörda.
- En kund som på det sättet förlorar sin sista kontaktperson från REST, och inget annat har kvar, står kvar tills den
  nattliga kontrollen raderar den med `CUSTOMER_DELETED` och kanalen `SCHEDULER` ([beslut 69]).
- `DELETE` på en kund som bara finns som kontaktperson från REST hos en annan kund raderar raden och ger 204.
- En kontaktperson med namespace hamnar i `contacts_ns_<namespace>`, med telefonnumren i `phones_ns_<namespace>`, och
  en utan namespace i `contacts_global` och `phones_global` ([§6.2]). Inom taket på 500 värden kommer
  kontaktpersonerna från REST efter kundens egna värden och före engagemangens kontaktrader.
- Om ett meddelande raderar kunden medan en kontaktperson skapas blir det inget FK-fel, eftersom kunden är låst
  ([§3.6]).
- Varje skrivning av en kontaktperson låser kunden först och körs med READ COMMITTED ([§3.6]). En skrivning som faller
  på deadlock görs om med `DeadlockRetry` från C2.

## CS1 — ContactSettings: outbox, relay och publicering

**Bygg:** enligt [§11.1] och [§11.6].

**Acceptans:**

- Migreringen lägger till `version` additivt, befintliga rader får 0, och `@Version` ökar vid varje ändring.
- Dubbletterna av kommun och partyId i produktion är räknade och rättade, och en migrering lägger till en unik nyckel på
  `(municipality_id, party_id)` i `contact_setting`. Två samtidiga `create` för samma kommun och partyId ger en
  inställning, och det andra anropet får samma fel som när inställningen redan finns. Virtuella inställningar utan
  partyId påverkas inte ([§11.6]).
- `dept44-starter-scheduler` finns, och relayn och grundladdningen tar ShedLock-lås.
- Hittar relayn en raderad inställning där ingen väntande rad har version tar den bort raderna utan att publicera
  ([§11.1]).
- `create`, `update` och `delete` i `ContactSettingsService` ger en outbox-rad i samma transaktion. En virtuell
  inställning, utan partyId, och en ändring av ombud ger ingen.
- Meddelandet har `objectType` `CONTACT_SETTING`, inställningens `id` som `objectId`, `partyId` som enda part utan
  partytyp och roller, och inga aktiviteter ([§11.6]).
- `EMAIL` skickas som `EMAIL` och `SMS` som `PHONE`, med `destination` som värde. En kanal med `disabled = true`
  skickas inte, och `alias` skickas inte.
- En radering publiceras som `DELETE` med versionen från outbox-raden.
- Outbox-tabellen har kolumnerna och indexet i [§11.1].
- Relayn låser objektraden som första sats, med READ COMMITTED, innan den läser raderna och tillståndet ([§11.1]).
- En health-indikator blir `DOWN` när den äldsta väntande outbox-raden är för gammal ([§11.1]).
- ContactSettings genererar sina meddelandeklasser från en kopia av `party-overview-messages.yaml` med
  inställningarna i party-overviews README och exponerar inget eget AsyncAPI-dokument ([§11.1]).
- Meddelandet publiceras på `api-fabriken.crm-object` med `cloudEvents:source` `CONTACT_SETTINGS` ([§11.1]).
- En ändring som rullas tillbaka publiceras inte. En publicering som misslyckas ligger kvar i outboxen och skickas vid
  nästa körning. Ett `AmqpException` från publiceringen avbryter körningen ([§11.1]).
- Relayn körs asynkront direkt efter commit och schemalagt varje minut, och anropet som ändrade objektet väntar inte på
  brokern ([§11.1]).
- Båda körningarna tar samma ShedLock-lås, och en körning efter commit hoppas över när låset är taget. Efter en avbruten
  körning gör podden inga körningar efter commit förrän ett schemaläggningsintervall har gått ([beslut 115]).
- Med `integration.party-overview.outbox-publisher.enabled: false` publicerar relayn inget, och outbox-raderna skrivs
  ändå. När egenskapen är `true` igen publiceras raderna i ordning ([§11.1], [beslut 117]).

## CS2 — ContactSettings: grundladdning

**Bygg:**

- En admin-endpoint som startar ett asynkront jobb med ShedLock och skriver outbox-rader ([§11.6]).

**Acceptans:**

- Endpointen returnerar utan att vänta på brokern, och två samtidiga starter ger en körning.
- Alla inställningar med partyId i kommunen publiceras utan aktiviteter, och inga virtuella inställningar.

## C17 — Kontaktinställningar från ContactSettings

**Bygg:**

- Tillämpningen av `CONTACT_SETTING` i `MessageWriter`, frågorna för `contact_setting` och `contact_setting_channel`,
  och källan `CONTACT_SETTINGS` i `integration.sources` ([§4.3], [§5.6], [§12]). Entiteterna och tabellerna finns
  redan från C2.
- Markeringen efter commit av en kund som inte fanns när inställningen tillämpades, i en egen transaktion med
  `DeadlockRetry` från C2 ([§5.6]).
- Kanalerna i kundens `contactChannels[]` och i sökindexet ([§6.1], [§6.2]).

**Acceptans:**

- En inställning med partyId sparas i `contact_setting`, också när personen inte är kund, och skapar ingen kund.
- När personen är kund i kommunen visas inställningens kanaler i kundens `contactChannels[]`, med och utan
  namespace-filter. En kanal som också finns i ett `CUSTOMER`-meddelande visas en gång. Kanalerna hamnar i
  `contacts_global` och `phones_global`, och kunden markeras för omindexering. De räknas som kundens egna värden inom
  taket på 500, så ett företag med 800 arbetsställen har inställningens mobilnummer i `phones_global` ([§6.2]).
- En person som blir kund efter att inställningen sparades får dess kanaler direkt, utan nytt meddelande.
- `UPDATE` ersätter kanalerna. `DELETE` tar bort raden med inställningens id, och ett `DELETE` för ett annat id än
  radens lämnar raden orörd. Ett `UPDATE` med ett nytt id för samma partyId ersätter den gamla raden när dess
  `sourceModified` är nyare, men inte när den är äldre. Ett äldre `UPDATE` för samma id efter ett nyare ändrar
  ingenting ([§3.4]).
- Finns kunden loggas `CONTACT_SETTING_UPDATED` eller `CONTACT_SETTING_DELETED` med kanalen `MESSAGE` och källan
  `CONTACT_SETTINGS`. Finns den inte skrivs ingen loggrad.
- Ett inaktuellt meddelande ger `STALE_MESSAGE_IGNORED` för kunden när personen är kund, och ingen loggrad annars
  ([§8.1]).
- Samtidighetstest: en kund skapas medan en inställning för samma partyId tillämpas. Efter relayn innehåller kundens
  sökdokument inställningens kanaler.
- Meddelandet klassas inte med partsrollerna, ger ingen WARN och anropar varken Citizen eller LegalEntity.
- En kund som bara har en kontaktinställning och förlorar sitt sista engagemang raderas automatiskt, och raden i
  `contact_setting` står kvar.
- `DELETE` på kund och `CUSTOMER DELETE` raderar personens rad i `contact_setting`. `DELETE` på kund ger 204 när
  personen bara har en kontaktinställning.
- README:s beskrivning av en radering direkt i databasen tar med personens rad i `contact_setting` ([§2]).
- `MessageIT` ([§10]) får fallen `CONTACT_SETTING UPDATE` och `DELETE`.

## C18 — SNI-kodernas sökväg

**Bygg:**

- Mappningen av sökvägen för varje SNI-kod i LegalEntitys svar, med valideringen i [§5.5]. Vilka fält som ger sökvägen
  verifieras mot LegalEntitys specifikation när F3 är klar och dokumenteras i [§5.5].
- `SniClassificationService`, som skriver noderna i `sni_classification` i samma transaktion som
  `EnterpriseProfileService` skriver profilen, och som läser sökvägarna för ett svar med en rekursiv fråga ([§4.3],
  [§5.5]). Entiteten och tabellen finns redan från C2.
- `SniCode` med `path[]` och enumen `SniLevel` i API-modellen, för företagets och arbetsställenas `sniCodes[]`
  ([§6.1]).
- WireMock-stubbarna för LegalEntity får sökvägar.

**Acceptans:**

- En kod 56300 med sökvägen `I`, `56`, `563`, `5630` och `56300` från LegalEntity returneras med fem noder i `path[]`,
  i den ordningen, med `level` `SECTION`, `DIVISION`, `GROUP`, `CLASS` och `SUBCLASS` och med namnen från LegalEntity.
  Det gäller både i `enterpriseProfile.sniCodes[]` och i arbetsställets `sniCodes[]`.
- En sökväg som inte börjar med en bokstav, som hoppar över en nivå, där en nod inte börjar med förälderns kod eller
  som inte slutar med koden själv sparas inte. En WARN skrivs, utan kod och namn. Koden sparas ändå på arbetsstället.
  Det testas tabelldrivet, med ett fall per regel.
- En kod som saknar nod returneras med `code`, `name` och en tom `path[]`.
- En andra hämtning med samma sökvägar skriver ingen nod, och `modified` är oförändrad på alla noder. Ett ändrat namn
  eller en ändrad förälder skrivs, och nästa läsning visar den nya sökvägen för alla kunder med koden, utan att deras
  profiler har skrivits om.
- En profil som hämtas först utan sökvägar och sedan med dem får noderna, fast profilen bara får ny `fetched`.
- Samtidighetstest: två transaktioner, var och en med `DeadlockRetry`, skriver profiler för två företag med samma nya
  noder. Resultatet blir en rad per nod och inget undantag ([beslut 92]).
- Sökvägarna för ett svar läses med en fråga, både för kunden och för en sida arbetsställen. Det verifieras med
  Hibernates statistik.
- `openapi.yaml` beskriver de fem värdena för `level`, och att `path[]` är tom när koden saknas i trädet.

## C19 — Etiketter

**Bygg:**

- `LabelResource` med listan, förslagen (`POST /labels/search`), `POST`, `GET` och `DELETE` under
  `/{municipalityId}/labels`, och `CustomerLabelResource` med `GET` på kundens etiketter och `GET`, `PUT` och `DELETE`
  på en av dem, enligt [§6.1].
- `LabelService` med skapandet ([beslut 92]), förslagen, kundens etiketter under kundens lås och raderingen av en
  etikett för alla kunder, enligt [§5.7]. Entiteterna `LabelEntity` och `CustomerLabelEntity` och tabellerna finns redan
  från C2 ([§4.2], [§4.3]).
- Kundens `labels[]` i `Customer`, både för kunden och för uppslaget ([§6.1]).
- Utfallen `LABEL_ADDED` och `LABEL_REMOVED` i den tekniska loggen ([§8.1]).
- Fälten `labels_global` och `labels_ns_<namespace>` i `CustomerDocumentBinder` och i sökfrågan ([§6.2]).

**Acceptans:**

- `POST /labels` med `VIP` ger 201 med Location. Med `vip` i samma kommun och namespace ger den 303 med `Location`
  till samma etikett, och `GET` på den ger namnet `VIP`. `vip` i ett annat namespace, globalt och i en annan kommun
  ger en ny etikett. `Hög` och `Hog` blir två etiketter. Det gäller både mot `schema.sql` i repository-testet och
  mot Flyway i `LabelIT`.
- Två trådar som skapar samma etikett samtidigt får `Location` till samma etikett, den ena med 201 och den andra med
  303, och ingen av dem får ett fel.
- Ett namn som är tomt efter trimning, som är längre än 64 tecken eller som har ett kontrolltecken ger 400. ` VIP `
  sparas som `VIP`.
- `POST /labels/search` med `query` `ip` i kroppen ger `VIP`. Med `namespace=A` ger förslagen och listan A:s och de
  globala etiketterna, men inte B:s. En `query` med `%` eller `_` ger bara namn som innehåller just det tecknet. En tom
  `query`, eller en över 64 tecken, ger 400 ([beslut 46]).
- `GET` och `DELETE` på en etikett i en annan kommun ger 404, och etiketten och dess kopplingar finns kvar ([§6.1]).
- Ett `labelId` i sökvägen till kundens etiketter som inte är ett UUID ger 400.
- I kundens `labels[]` och under `/customers/{partyId}/labels` är `created` och `createdBy` när och av vem etiketten
  lades på kunden, och i katalogen när och av vem den skapades ([§6.1]).
- `PUT` på tre av kundens etiketter ger 201 med `Location` för var och en, kunden tre etiketter och tre rader
  `LABEL_ADDED` med `performed_by`. Ett nytt `PUT` på en av dem ger 204, och varken `customer_label` eller loggen
  får en ny rad.
- Ett okänt id och en etikett i en annan kommun ger 404, och en 51:a etikett ger 409. Ingen etikett läggs på, och
  Problem-detail säger vilket fel det är. En okänd kund ger 404, och ingen kund skapas.
- `DELETE` på en etikett som kunden har tar bort den från kunden och loggar `LABEL_REMOVED`. `GET` och `DELETE` på en
  etikett som kunden inte har ger 404.
- Kundens etiketter är sorterade på namn och följer namespace-filtret, i kundens `labels[]`, för uppslaget och under
  `/customers/{partyId}/labels`.
- `DELETE /{municipalityId}/labels/{labelId}` tar bort etiketten från alla kunder. Varje kund får en rad
  `LABEL_REMOVED` och en markering för omindexering, och ingen kund raderas.
- En kund som bara har etiketter raderas när dess sista engagemang försvinner. Dess rader i `customer_label` raderas,
  och etiketterna finns kvar i katalogen ([§3.6]).
- En etikett som läggs på en kund medan etiketten raderas ger 404, och ingen etikett läggs på. Det testas med två
  transaktioner och en latch.
- En sökning på `VIP` hittar kunden när etiketten är global. När etiketten ligger i namespace A hittas kunden utan
  filter och med `namespace=A`, men inte med `namespace=B` ([§6.2]). `CustomerSearchIT` får fallet med en etikett i
  ett namespace och globalt, och testet med den största frågan får värden i `labels_ns_` för alla 90 namespaces
  ([§10]).
- Inget etikettnamn finns i någon rad i applikationsloggen.
- `POST` och `DELETE` på etiketter, och `PUT` och `DELETE` på kundens etiketter, utan `X-Sent-By` ger 400.
- Varje skrivning som faller på deadlock görs om med `DeadlockRetry` från C2.
- `openapi.yaml` beskriver `Label`, kundens `labels[]`, `POST /labels/search`, svaren 201 och 303 för `POST /labels`
  och svaren 201, 204, 404 och 409 för `PUT` på kundens etikett.
- I testmiljön leder `Location` från 201 och 303 genom WSO2 till rätt etikett ([§13.3]).

## T4 — Behörighet och klienter för Citizen och LegalEntity

**Bygg:** för test och produktion, enligt [§12] och [§13.2]:

- party-overviews applikation i WSO2 registreras som behörig för `ShowClassified=true` i Metakatalogens tabell
  ([§5.4]).
- OAuth2-klienter och prenumerationer i WSO2 för Citizen och LegalEntity, och deras URL:er och inloggning som sealed
  secrets i party-overviews driftkonfiguration.

**Acceptans:**

- Ett anrop till Citizen med party-overviews klient och `ShowClassified=true` i test ger 200, och en skyddad
  testperson returneras med sina flaggor. Anropet görs direkt mot WSO2, utan party-overview.
- Ett anrop till LegalEntity med party-overviews klient ger 200 i test.
- Klientens id och hemlighet finns för test och produktion bara som sealed secrets.

## T5 — Klassning av partsrollerna

**Bygg:**

- Klassningen av SupportManagements roller och Casedatas övriga roller i `SBK_MEX`, utifrån produktionens data och
  tillsammans med verksamheterna ([beslut 33], [§12]). Rollerna för `CONTRACT` och `PARTY_ASSETS` och Casedatas
  kända roller står redan i beslutet.
- SM:s roller är fritext i namespaces utan rollvalidering, så de tas fram ur rollerna på stakeholders i produktionen,
  per namespace, och inte bara ur metadatan ([§5.3]).
- Tillsammans med bygglovsverksamheten: vilka av ByggR:s ägar-, nyttjar-, betalar- och yrkesroller som läggs till på
  byggr-integrators vitlista, och klassningen av alla roller på listan för `BYGGR` ([§11.7]). Uppgiften väntar inte på
  dataskyddsombudets svar om `ANM`.

**Acceptans:**

- En lista med varje roll på stakeholders i SM:s produktion, per namespace och med den tomma rollen för stakeholders
  utan roll, och varje roll i Casedatas `SBK_MEX` i produktion, med sin klassning (`CUSTOMER`, `CONTACT_PERSON` eller
  `IGNORED`), finns i uppgiften och är godkänd av verksamheterna. En SM-roll som klassas lika i alla namespaces står
  utan namespace.
- Listan har för varje källa den kropp som skickas till `PUT /{municipalityId}/party-roles/{source}` vid
  driftsättningen ([§6.1]).
- Listan har varje roll på byggr-integrators vitlista med sin klassning för `BYGGR`, godkänd av
  bygglovsverksamheten.

## C20 — Bilagor på noteringar

**Bygg:**

- `NoteAttachmentResource` med `POST`, `GET` och `DELETE` under
  `/{municipalityId}/customers/{partyId}/notes/{noteId}/attachments`, och `NoteAttachmentService`, enligt [§6.1] och
  [beslut 79]. Entiteterna och tabellerna finns redan från C2 ([§4.3]).
- `attachments[]` i `Note` och modellen `NoteAttachment` ([§6.1]).
- Minnesbudgeten för filer, `note-attachment` och `spring.servlet.multipart` i `application.yml` och bilagornas
  sökvägar i `logbook.excluded.paths`, enligt [§12].
- Utfallen `NOTE_ATTACHMENT_ADDED` och `NOTE_ATTACHMENT_DELETED` i den tekniska loggen ([§8.1]), och
  `ATTACHMENT_ADDED` och `ATTACHMENT_DELETED` i noteringens historik ([§4.3]).
- Varje skrivning låser kunden först och körs med READ COMMITTED ([§3.6]), med `DeadlockRetry` från C2.
- IT-databasen startas med samma `max_allowed_packet` som driften, 128 MB ([§12]).

**Acceptans:**

- `POST` med en fil ger 201 med Location och sparar filnamnet, typen, storleken, `created` och `created_by`. `GET` på
  Location ger samma byte, med den sparade typen som `Content-Type`, med `Content-Length`, med
  `Content-Disposition: attachment` och filnamnet och med `X-Content-Type-Options: nosniff`. Ett filnamn med å, ä och ö
  kommer tillbaka oförändrat via `filename*` ([§6.1]).
- Noteringen, både för sig och i listan, har `attachments[]` med `id`, `fileName`, `mimeType`, `fileSize`, `created`
  och `createdBy`, sorterad på `created`. Bilagorna för en sida noteringar läses med en fråga, och ingen av dem läser
  `note_attachment_data`, vilket syns i Hibernates statistik.
- I `NoteAttachmentIT`, mot Flyway och MariaDB, går en fil på 50 MB som bara består av nollbyte att lägga till och
  hämta oförändrad. En fil på 50 MB och en byte ger 413, och ingenting sparas.
- En del utan `Content-Type` sparas som `application/octet-stream`. Filnamnen `C:\temp\a.pdf` och `../a.pdf` sparas som
  `a.pdf`. En tom fil, en del utan filnamn, ett namn över 255 tecken och ett namn med ett kontrolltecken ger 400.
- Den elfte bilagan på en notering ger 400, och ingenting sparas. Två samtidiga uppladdningar till en notering med nio
  bilagor ger en bilaga och en 400. Det testas med två transaktioner och en latch.
- Att lägga till eller radera en bilaga kräver ingen `If-Match` och ändrar inte noteringens `version`, `modified` eller
  `modified_by` ([beslut 79]).
- Historiken får `ATTACHMENT_ADDED` och `ATTACHMENT_DELETED` med filnamnet som `description` och `performed_by` från
  `X-Sent-By`. Den tekniska loggen får `NOTE_ATTACHMENT_ADDED` och `NOTE_ATTACHMENT_DELETED` med bilagans id i
  `object_id`, men aldrig filnamnet ([§8.1]). Kunden markeras inte i `search_index_queue`.
- `GET` och `DELETE` på en bilaga som inte tillhör noteringen i sökvägen, eller på en notering som inte tillhör kunden,
  ger 404. `POST` på en notering eller kund som inte finns ger 404, och varken kund, notering eller bilaga skapas.
- `DELETE` på bilagan tar bort dess rader i `note_attachment` och `note_attachment_data`. `DELETE` på noteringen och en
  kundradering tar bort noteringens bilagor med innehåll, utan egna rader i den tekniska loggen.
- När minnesbudgeten inte räcker inom `note-attachment.memory-wait` ger `POST` och `GET` 503 med `Retry-After`, och
  kunden har inte låsts. Budgeten släpps också när skrivningen eller läsningen faller. Enhetstest med en budget som är
  mindre än filen.
- `POST` och `DELETE` utan `X-Sent-By` ger 400, och ingenting sparas ([§6]).
- Inget filnamn och inget innehåll finns i någon rad i applikationsloggen, varken från Logbook eller från tjänsten.
- `openapi.yaml` beskriver `multipart/form-data` med delen `file`, svaret från `GET` med `Content-Disposition`,
  `NoteAttachment` och `attachments[]`.

## F1 — Meddelandeformatet och AsyncAPI-dokumentet

**Bygg:**

- AsyncAPI-dokumentet `src/main/resources/api/party-overview-messages.yaml`, med `ObjectMessage` som meddelandets kropp
  ([beslut 76]). Fälten, typerna, enum-värdena, vilka fält som krävs, maxlängderna och högst 10 adresser per part följer
  [§3.1].
- AMQP-egenskaperna och CloudEvents-headrarna enligt [§3.1] och [beslut 62]. Varje routing key, alltså varje objekttyp
  och operation, har en egen kanal med en mottagande operation.
- Formatets egen version i `info.version`, skild från tjänstens version ([beslut 76]).
- Modellerna i `generated.se.sundsvall.partyoverview`, som genereras från dokumentet med ZenWave SDK och samma
  inställningar som publicerarna använder ([§9]). En lista som inte är satt skickas inte, och `parties` får aldrig en
  tom lista som standardvärde ([§11.1]).
- `MessageValidationConfiguration`, som lägger till de regler som de genererade klasserna saknar, och
  `@ValidObjectMessage`, som kontrollerar reglerna i [§3.1] som beror på ett annat fält ([§9]). C5 kopplar in
  valideringen i flödet.
- `AsyncApiResource`, som publicerar dokumentet på `/api-docs/asyncapi.yaml` när `openapi.enabled` är på, som
  OpenAPI-dokumentet.
- README beskriver kontraktet, hur en källa publicerar i det och hur formatet versioneras.

**Acceptans:**

- Varje `$ref` i dokumentet går att lösa upp. Varje routing key har en kanal, och varje kanal har en mottagande
  operation.
- Meddelandet i dokumentet har CloudEvents-headrarna och kroppen `ObjectMessage`, och `info.version` är en sträng.
- Ett meddelande med alla fält satta går oförändrat genom de genererade klasserna och godtas av valideringen.
- En modell som genereras med publicerarnas inställningar skickar inte `parties` när listan inte är satt.
- Varje regel i [§3.1] har ett eget testfall. Ett obligatoriskt fält som saknas, ett värde över maxlängden, ett
  `null`-element i en lista, fler än 10 adresser och varje regel som beror på ett annat fält ger valideringsfel. Ett
  värde precis på gränsen godtas.
- Testerna för maxlängden i `roles[]` läser gränsen ur dokumentet, så att de faller om dokumentet och
  `MessageValidationConfiguration` skiljer sig.
- Varje exempel i dokumentet är giltigt mot sitt schema. Datum och tidpunkter är strängar.
- `/api-docs/asyncapi.yaml` ger dokumentet. Med `openapi.enabled=false` finns ingen `AsyncApiResource`.

## BY1 — ByggR: verifiering i testmiljön

**Bygg:** svar på följande i ByggR:s testmiljö ([§11.7]):

- Vilka fält finns kvar på ett gallrat och på ett makulerat ärende? Har de alltid `arendeId` och status?
- Står kanalens adress eller nummer i `beskrivning` i `intressentKommunikationLista`? Finns det fler värden i `komtyp`
  än `ARB`, `Epost`, `HEM`, `MOB` och `BIL`?
- Vilka fält har `fakturaAdress`, och vad står i `besokAdress`?
- Kan en intressent med `arForetag` ha ett personnummer med tio siffror?

**Acceptans:**

- Varje fråga har ett svar i uppgiften, med det anrop eller ärende som visar det. Svaren innehåller inga
  personuppgifter.
- Ett svar som ändrar något i [§11.7], t.ex. mappningen av `komtyp` eller av adresserna, är infört där.

## T6 — Behörighet och klient för Party i byggr-integrator

**Bygg:** för test och produktion, enligt [§11.7] och [§13.2]:

- En OAuth2-klient och en prenumeration i WSO2 för api-service-party, och dess URL och inloggning som sealed secrets i
  byggr-integrators driftkonfiguration.

**Acceptans:**

- Ett anrop till `POST /{municipalityId}/PRIVATE/partyIds` med byggr-integrators klient ger 200 i test, och svaret har
  de skickade tolvsiffriga numren som nycklar. Anropet görs direkt mot WSO2, utan byggr-integrator.
- Ett anrop till `GET /{municipalityId}/ENTERPRISE/{legalId}/partyId` med klienten ger 200 i test, både för ett
  organisationsnummer och för en enskild firmas personnummer med tolv siffror. Ger det andra fallet inte 200 tas
  [beslut 82] upp igen innan BY2 byggs ([§13.3]).
- Ett organisationsnummer med rätt format och kontrollsiffra som LegalEntity inte känner till, t.ex. `5561234567`, ger
  404 från Party i test.
- Svaret på `POST /{municipalityId}/PRIVATE/partyIds` har ett partyId för en testperson med skyddade personuppgifter.
  Saknas det tas [beslut 82] upp igen innan BY2 byggs.
- Klientens id och hemlighet finns för test och produktion bara som sealed secrets.

## BY2 — ByggR: hämtning, mappning och kopia

**Bygg:** enligt [§11.7]:

- Det schemalagda jobbet med ShedLock, den undre gränsen och sidningen i `GetUpdatedArenden`.
- Mappningen av ett ärende och dess intressenter, med kommunens `municipalityId` och organisationsnummer och
  vitlistorna för roller och ärendetyper i konfigurationen.
- Integrationen mot api-service-party, med Feign, undantagen från dept44:s payload-logg och med IO-fel utan URL.
- Kopian med hash, version och tombstones ([beslut 87]).

**Acceptans:**

- Utan sparad undre gräns sparar jobbet aktuell tid minus två minuter och läser ingen historik.
- Ett tomt fönster ger ett anrop och sparar den övre gränsen minus två minuter som undre gräns.
- Flera batchar läses i ordning. Efter varje batch med ärenden är `BatchEnd` nästa undre gräns, och den sparas.
- Ett svar utan batch, eller ett `BatchEnd` som inte flyttar sig, stoppar körningen utan att flytta den undre gränsen,
  och jobbets health är `RESTRICTED` tills nästa lyckade körning.
- Taket för anrop och tidsgränsen stoppar körningen, och nästa körning fortsätter från den sparade gränsen.
  Tidsgränsen är kortare än intervallet, och cron är som förval var 15:e minut.
- Jobbet finns inte när `dept44.rabbitmq.enabled` är av.
- Ett pågående eller avslutat ärende av en typ som inte står på vitlistan sparas inte, och dess intressenter slås inte
  upp. Ett ärende i kopian som har fått en sådan typ blir en tombstone utan parter.
- Ett gallrat eller makulerat ärende i kopian blir en tombstone utan parter och med högre version, oavsett typ, också
  när ärendet bara har `arendeId`. Ett gallrat eller makulerat ärende som inte finns i kopian sparas som en tombstone,
  och en tombstone som redan finns ger ingen ny version.
- En intressent sparas bara med sina roller på vitlistan, i bokstavsordning, och en intressent utan någon sådan roll
  sparas inte.
- En intressent med kommunens organisationsnummer sparas inte.
- Ett nummer som inte följer formatet i [§3.1], t.ex. ett personnummer med tio siffror, slås inte upp, och parten
  sparas utan id. Det gäller också en enskild firmas personnummer med tio siffror.
- Personerna i en batch från ByggR slås upp i ett anrop till `POST /{municipalityId}/PRIVATE/partyIds`. Ett nummer som
  saknas i svaret ger en part utan id. Ett felsvar, också 400, stoppar körningen utan att flytta den undre gränsen.
- 404 och 400 på `GET /{municipalityId}/ENTERPRISE/{legalId}/partyId` ger en part utan id. 401 och 5xx stoppar
  körningen utan att flytta den undre gränsen, och jobbets health är `RESTRICTED` tills nästa lyckade körning.
- Anropen till Party finns inte i payload-loggen. En timeout på uppslaget av ett företag, eller en 404 eller 5xx från
  Party med numret i svarets detail, lämnar numret i varken en loggrad eller en stacktrace. Ingen loggrad innehåller ett
  nummer, ett namn eller ett partyId, och PII-maskningen är påslagen.
- Ingen tabell innehåller ett personnummer eller organisationsnummer. Testet söker efter testdatans nummer i varje
  tabell.
- `sourceModified` är det senaste av `uppdateradDatum`, `slutDatum` och `ankomstDatum` som midnatt Europe/Stockholm,
  också när datumet ligger i framtiden.
- Samma ärende läst två gånger ger ingen ny version, inte heller med intressenterna, adresserna eller kanalerna i en
  annan ordning. Ett nytt `uppdateradDatum` ger en ny version, också när inget annat har ändrats.
- Versionen är högre än den sparade också när klockan har gått bakåt.
- Titeln är `beskrivning`, trimmad och kortad till 512 tecken, och typens namn när `beskrivning` är tom.
- `komtyp` mappas enligt [§11.7] utan hänsyn till skiftläge, ett annat värde sparas inte, och en kanal som inte är
  aktiv sparas inte.
- Varje körning loggar på INFO de rollkoder och ärendetyper den har hoppat över, med antal. Ett ärende med okänd status,
  eller som inte går att mappa, loggas på WARN med `arendeId` och hoppas över.

## BY3 — ByggR: outbox, relay och publicering

**Bygg:** enligt [§11.1] och [§11.7], med avvikelserna i [beslut 87]:

- `dept44-starter-rabbitmq` och publicering på den gemensamma exchangen `api-fabriken.crm-object` ([§3.2]).
- Outboxen, som skrivs i samma transaktion som kopian, med aktiviteten från jobbet eller en sync.
- Relayn, schemalagd varje minut med ShedLock, och health-indikatorn för den äldsta raden.
- Meddelandeklasserna, som genereras från en kopia av `party-overview-messages.yaml` med inställningarna i
  party-overviews README ([§11.1]).

**Acceptans:**

- En sparad ändring ger en outbox-rad i samma transaktion. En ändring som rullas tillbaka ger ingen rad.
- Relayn publicerar `UPDATE` med kopians aktuella tillstånd och alla väntande aktiviteter, med routing key
  `errand.update`. En tombstone publiceras som `DELETE` med tombstonens version och routing key `errand.delete`.
- Meddelandet har fälten i [§11.7], namespace `SBK_BUILDING_PERMIT` och `cloudEvents:source` `BYGGR`, och saknar
  `validFrom`, `validTo` och `performedBy`. Headrarna följer [§3.1].
- En statusändring ger `STATUS_CHANGED`. Ett nytt ärende vars `ankomstDatum` är högst 31 dagar gammalt ger `CREATED`,
  och ett äldre ger ingen aktivitet. Andra ändringar ger `UPDATED`. `occurredAt` är meddelandets `sourceModified`.
- Ett ärende utan parter publiceras som `UPDATE` med tom lista.
- Relayn låser ärendets rad som första sats, med READ COMMITTED, innan den läser raderna och tillståndet ([§11.1]).
- Relayn körs varje minut och inte direkt efter commit.
- En publicering som misslyckas ligger kvar i outboxen och skickas vid nästa körning. Ett `AmqpException` från
  publiceringen avbryter körningen ([§11.1]). Health-indikatorn blir `DOWN` när den äldsta väntande raden är äldre än
  gränsen i konfigurationen.
- Med `integration.party-overview.outbox-publisher.enabled: false` publicerar relayn inget, och outbox-raderna skrivs
  ändå. När egenskapen är `true` igen publiceras raderna i ordning ([§11.1], [beslut 117]).
- Ett meddelande som publiceras i testmiljön hamnar i `api-fabriken.party-overview.crm-object`.

## BY4 — ByggR: grundladdning och vitlistor

**Bygg:** sync och republish enligt [§11.7].

**Acceptans:**

- En sync över en period längre än en månad läser den i fönster om en månad och loggar hur långt den har kommit.
- Utan `to` läser en sync fram till jobbets undre gräns. Utan sparad undre gräns sparar en sync först aktuell tid
  minus två minuter som jobbets undre gräns, och jobbet fortsätter sedan därifrån.
- En sync tar fram aktiviteter som jobbet. En grundladdning av historiken ger inga aktiviteter för ärenden som är äldre
  än 31 dagar, och ett ärende som redan är publicerat med samma hash ger ingen rad.
- En sync eller republish medan låset hålls ger 409. Jobbet hoppar över sina körningar under en sync och hämtar sedan
  ikapp, utan att något ärende som ändrades under synken missas.
- En sync med `activities=false` efter att en roll har lagts till på vitlistan sparar ärendena med de nya parterna och
  skriver outbox-rader utan aktiviteter.
- En sync som pågår längre än låsets `lock-at-most-for` behåller låset, och jobbet kör inte förrän synken är klar.
- Sync och republish svarar 404 för ett annat `municipalityId` än det i konfigurationen, och 503 med RabbitMQ
  avslaget.
- Republish skriver en outbox-rad för varje ärende i kopian, och en tombstone publiceras som `DELETE`.
- Republish efter att en typ har tagits bort från vitlistan publicerar typens ärenden som `DELETE`. Efter att en roll
  har tagits bort publiceras ärendena utan de parter som bara hade den rollen.
- En sync efter att en typ har lagts till på vitlistan publicerar typens ärenden.
- Rollvitlistan i byggr-integrators konfiguration har rollerna från T5.
- En grundladdning med hela historiken är gjord i testmiljön. Antalet ärenden per typ i kopian, utom tombstones, stämmer
  med antalet i ByggR:s testmiljö för samma period, utom gallrade och makulerade ärenden och de som har loggats på WARN.

## IC1 — invoice-cache: jämförelse, spärr och historik

Uppgiften bygger på läsningen av R2 i invoice-cache, som HYDRAN-3415 lägger till.

**Bygg:** i invoice-cache, enligt [§11.8], [beslut 105], [beslut 106], [beslut 109], [beslut 110] och [beslut 111]:

- `KUND_TAB_MOT` för RK, `KUNDTYP` för R2 och R2:s tolvsiffriga personnummer i SQL:en, och R2:s rad med RK:s filnamn
  för en faktura som finns i båda reskontrorna.
- En fast tid på natten i konfigurationen, i stället för varje timme med en spärr på 24 timmar.
- `invoice_staging`, hashen och spärren, med andelen i konfigurationen.
- Jämförelsen, som lägger till, uppdaterar och raderar fakturor i cachen, med version, tidpunkten för `sourceModified`
  och `invoice_history`.
- Spring Batch jobbmetadata i invoice-caches egen databas, konfigurerat på ett ställe. `raindanceJdbcTemplate` tas
  bort.
- Backupen och återställningen tas bort: `backupinvoice`, backupjobbet, återställningsjobbet och deras
  actuator-endpoints.
- `municipalityId` i konfigurationen, i stället för den hårdkodade `2281` i `RaindanceToInvoiceMapper` och
  `RaindanceSambaIntegration`.
- Filtren `____00%`, `____90%` och `%00` tas bort ur SQL:en ([beslut 108]).

**Acceptans:**

- En faktura som läses två gånger utan ändring får ingen ny version och ingen historikrad.
- En faktura som finns i både RK och R2 blir en faktura i cachen, med R2:s uppgifter och RK:s filnamn. Dess PDF går att
  hämta med invoice-caches API.
- Jobbet startar på tiden i konfigurationen, oavsett när den förra körningen slutade.
- En ändrad betalstatus, ett ändrat belopp, en ny kravnivå och en ändrad adress ger var för sig en ny hash, en ny
  version och en historikrad med det gamla tillståndet.
- En ny faktura läggs till med en version. En faktura som saknas i nattens resultat raderas med sin historik, också när
  den har passerat 18 månader.
- Två helt identiska rader i resultatet blir en faktura i cachen. invoice-caches befintliga API-tester går igenom
  oförändrade, utom att `InvoiceCacheBackupIT` tas bort och `test1_findByOrganizationNumber` svarar med faktura 504013
  en gång.
- Versionen är högre än den sparade också när klockan har gått bakåt.
- Versionen är epoch-millisekunder när ändringen sparas. En faktura som har raderats och kommer tillbaka får en högre
  version än raderingens.
- Har staging färre olika fakturanummer än andelen av cachens fakturanummer inom fönstret, också noll, ändras
  ingenting, och jobbets health är `RESTRICTED` till nästa lyckade körning. Andelen är 98 % som förval.
- Fakturor som har lämnat fönstret och dubbletter i cachen räknas inte i spärren.
- Misslyckas läsningen från Raindance ändras ingenting i cachen.
- Den första körningen efter driftsättningen ger varje faktura en hash och en version, utan historikrad. Fakturans
  tidpunkt för `sourceModified` är då fakturadatumet som midnatt Europe/Stockholm. En faktura som läggs till eller
  ändras senare får tidpunkten då ändringen sparades.
- En faktura till en kund vars namn börjar med `Adresskydd`, och en faktura i R2 med kundreskontratypen `A6` eller
  `A7`, finns inte i cachen. Byter en kund namn till `Adresskydd`, raderas kundens fakturor ur cachen nästa natt.
- Har cachen flera rader för samma fakturanummer före den första körningen, har den en rad per fakturanummer efter den,
  och spärren stoppar inte körningen.
- Varje körning loggar på INFO hur många fakturor som lades till, ändrades och raderades.
- Jobbmetadatan hamnar i invoice-caches databas, och ingen bean utom läsaren använder Raindance-datasourcen.
- `backupinvoice`, backupjobbet, återställningsjobbet och deras actuator-endpoints finns inte.
- Fakturorna i cachen får `municipalityId` från konfigurationen.
- Fakturor till organisationsnumren `5566001011`, `5567901011` och `5566010400`, som har giltig kontrollsiffra, finns i
  cachen.

## T7 — invoice-cache som publicerare i rabbitmq-topology

**Bygg:** enligt [§3.2]:

- invoice-cache som publicerare i `contracts/crm-object.yaml` och med sitt namespace i `services.yaml`, i
  rabbitmq-topology-repot.
- AMQP-användare: invoice-cache får write på exchangen `api-fabriken.crm-object`. Den får inte configure.
- IC2 kontrollerar att meddelandena kommer fram, eftersom party-overview hoppar över källan `INVOICE_CACHE` tills C21
  har lagt till den ([§3.1]).

**Acceptans:**

- invoice-caches AMQP-användare har write på exchangen men inte configure. Det syns i
  `rabbitmqctl -p api-fabriken list_permissions` i testmiljön.

## C21 — Fakturor i meddelandeformatet och party-overview

Uppgiften påbörjas inte innan fråga 9 i [§13.1] är besvarad. Fakturainnehållet läggs då till i Bygg och Acceptans.

**Bygg:**

- `INVOICE` i `objectType` i AsyncAPI-dokumentet, med kanalerna `invoice.update` och `invoice.delete` och deras
  mottagande operationer ([§3.1]).
- `INVOICE_CACHE` under `integration.sources` ([§12]).
- party-overview tillämpar `INVOICE` som `ERRAND`, `ASSET` och `CONTRACT` ([§3.5]).
- `INVOICE` bland objekttyperna i REST-API:t, i filtret `objectType` och i `Engagement.objectType` ([§6]).

**Acceptans:**

- Ett `UPDATE` för `INVOICE` ger kunden ett engagemang i fakturan när rollen `DEBTOR` är klassad som `CUSTOMER` för
  `INVOICE_CACHE`.
- Ett `DELETE` för `INVOICE` tar bort engagemanget och sparar en tombstone, som för `ERRAND` ([§3.4]).
- AsyncAPI-dokumentet har kanalerna `invoice.update` och `invoice.delete`, var och en med en mottagande operation, och
  dess `info.version` är höjd.
- `MessageIT` ([§10]) får fallen `INVOICE UPDATE` och `DELETE`.
- `?objectType=INVOICE` ger kundens fakturor, och `openapi.yaml` har `INVOICE` bland objekttyperna.

## IC2 — invoice-cache: partyId, outbox, relay och publicering

Uppgiften påbörjas inte innan fråga 9 i [§13.1] är besvarad. Fakturainnehållet läggs då till i Bygg och Acceptans.

**Bygg:** enligt [§11.1] och [§11.8], med avvikelserna i [beslut 107], [beslut 108] och [beslut 110]:

- `dept44-starter-rabbitmq` och publicering på den gemensamma exchangen `api-fabriken.crm-object` ([§3.2]).
- Outboxen `party_overview_outbox`, som jämförelsen från IC1 skriver i samma transaktion som cachen.
- Uppslaget av partyId, med `POST /{municipalityId}/PRIVATE/partyIds` och
  `GET /{municipalityId}/ENTERPRISE/{legalId}/partyId` i invoice-caches kopia av Party:s kontrakt, och tabellen med
  funna partyId, med numret och partstypen som nyckel. Jämförelsen från IC1 raderar de funna partyId som ingen faktura
  längre har.
- Listan med partstyper som publiceras, i konfigurationen ([beslut 104]).
- Relayn, schemalagd med ShedLock, och health-indikatorn för den äldsta raden.
- Meddelandeklasserna, som genereras från en kopia av `party-overview-messages.yaml` med inställningarna i
  party-overviews README ([§11.1]).

**Acceptans:**

- En sparad ändring ger en outbox-rad i samma transaktion. En ändring som rullas tillbaka ger ingen rad.
- Med `dept44.rabbitmq.enabled` avslaget ger en ny eller ändrad faktura ingen outbox-rad, men en radering ger en rad
  med version ([beslut 107]). Relayn och dess health-indikator finns inte, och raderingarna publiceras när
  publiceringen slås på.
- Relayn publicerar `UPDATE` med cachens aktuella tillstånd och routing key `invoice.update`. En raderad faktura
  publiceras som `DELETE` med outbox-radens version och routing key `invoice.delete`.
- Meddelandet har `objectType` `INVOICE`, fakturanumret som `objectId`, inget namespace och `cloudEvents:source`
  `INVOICE_CACHE`. `sourceModified` är fakturans tidpunkt från IC1, och `performedBy` saknas. Headrarna följer
  [§3.1].
- Kunden är den enda parten, med partyId, partstyp och rollen `DEBTOR`, utan legalId, namn och adress.
- Ett tiosiffrigt personnummer från RK slås upp med det århundrade som gör personen yngre än 100 år. Ett tolvsiffrigt
  personnummer från R2 slås upp som det är, och ett tolvsiffrigt organisationsnummer slås upp utan `16` först.
- Ett nummer som inte följer formatet i [§3.1], t.ex. med fel kontrollsiffra, slås inte upp, och kunden skickas utan
  id.
- Personerna slås upp i batchar med storleken i konfigurationen. Ett nummer som saknas i batchsvaret ger en part utan
  id, och varje felsvar på batchanropet, också 400, stoppar relayn ([beslut 82]).
- 404 och 400 på uppslaget av ett företag ger en part utan id. 401 och 5xx stoppar relayn, och raderna ligger kvar
  till nästa körning.
- Ett organisationsnummer ger `ENTERPRISE`, oavsett kundtyp. Ett personnummer ger `PRIVATE` med `KUND_TAB_MOT` 860 i
  RK och `KUNDTYP` `K2` i R2, och `ENTERPRISE` med 850 eller 870 i RK och `K1` eller `K3` i R2.
- Ett personnummer med en annan kundtyp, t.ex. 823 eller `K5`, eller utan kundtyp, ger en part utan id, också när
  `PRIVATE` inte står i konfigurationen. Relayn skriver en rad på INFO per körning med kundtyperna och antalen, utan
  nummer.
- Ett partyId som redan har hittats slås inte upp igen. En kund som inte hittades slås upp igen nästa gång fakturan
  publiceras.
- Ett personnummer med en faktura med `K2` och en med `K1` slås upp både som `PRIVATE` och som `ENTERPRISE`, och
  fakturorna får var sitt partyId.
- När den sista fakturan med ett nummer och en partstyp raderas ur cachen, raderas också det sparade partyId:t.
- Konfigurationen har `PRIVATE` och `ENTERPRISE` som förval. En ny eller ändrad faktura vars partstyp inte står där,
  varken före eller efter ändringen, ger ingen outbox-rad. En ändring som tar fakturans partstyp ut ur konfigurationen
  publiceras som `DELETE`. En radering ger alltid en rad ([§11.1]).
- Anropen till Party finns inte i payload-loggen. En timeout på uppslaget av ett företag, och en 400, 404 eller 5xx
  från Party med numret i svarets detail, också på batchanropet, lämnar numret varken i en loggrad eller i en
  stacktrace. Ingen loggrad innehåller ett nummer eller ett partyId, och PII-maskningen är påslagen.
- Relayn låser fakturans rad som första sats, med READ COMMITTED, innan den läser raderna och tillståndet ([§11.1]).
- Relayn körs bara schemalagt och inte direkt efter commit.
- Ett anrop till vart och ett av uppslagen med invoice-caches klient ger 200 i testmiljön, också uppslaget med
  `ENTERPRISE` av en enskild firmas personnummer med tolv siffror.
- En publicering som misslyckas ligger kvar i outboxen och skickas vid nästa körning. Ett `AmqpException` från
  publiceringen avbryter körningen ([§11.1]). Health-indikatorn blir `DOWN` när den äldsta väntande raden är äldre än
  gränsen i konfigurationen.
- Med `integration.party-overview.outbox-publisher.enabled: false` publicerar relayn inget, och outbox-raderna skrivs
  ändå. När egenskapen är `true` igen publiceras raderna i ordning ([§11.1], [beslut 117]).
- Ett meddelande som publiceras i testmiljön hamnar i `api-fabriken.party-overview.crm-object`.

## IC3 — invoice-cache: grundladdning

Uppgiften påbörjas inte innan fråga 9 i [§13.1] är besvarad.

**Bygg:** `POST /{municipalityId}/invoice-events/republish` med en valfri partstyp som parameter, `partyType`, enligt
[§11.8], med en ny minor-version av invoice-caches API och uppdaterad OpenAPI-baslinje.

**Acceptans:**

- Republish svarar 202 och skriver en outbox-rad utan aktiviteter för varje faktura i cachen, utom de vars partstyp
  inte står i konfigurationen, utan att läsa Raindance.
- Republish med en partstyp som inte står i konfigurationen publicerar typens fakturor som `DELETE`. En typ som aldrig
  har publicerats kommer in direkt när den läggs till och republish körs ([§11.1]).
- Republish medan den nattliga körningen eller en annan republish håller låset ger 409. Den nattliga körningen håller
  låset tills den är klar, också när den startas med actuator-endpointen `fetchinvoices`.
- En republish som pågår längre än låsets `lock-at-most-for` behåller låset, och den nattliga körningen startar inte
  förrän republish är klar.
- Republish svarar 404 för ett annat `municipalityId` än det i konfigurationen, och 503 med RabbitMQ avslaget.
- En grundladdning är gjord i testmiljön. Antalet rader för `INVOICE` i `source_object` som inte är raderade stämmer
  med antalet fakturor i cachen, och tiden den tog står i uppgiften ([§13.3]).

## C22 — Begränsade ärenden och känslighetsmarkeringen i meddelandeformatet och party-overview

**Bygg:** enligt [beslut 124].

- `restricted` och `sensitive`, valfria booleska fält i `object`, i AsyncAPI-dokumentet, med regenererade
  meddelandeklasser ([§3.1]).
- `restricted` och `sensitive` på `source_object` och `restricted` på `technical_log`, i Flyway och i entiteterna
  ([§4.3], [§4.4]).
- Tillämpningen av ett maskerat meddelande enligt [§3.5]: hela objektet maskeras, kontaktraderna töms ([§5.3]), namn och
  adresser ändras inte ([§5.2]), `source_modified` behålls och steg 5 och 7 görs inte.
- Omindexering av alla objektets kunder när det begränsas, maskeras på nytt eller hävs ([§6.2]).
- `Engagement.restricted` och `Engagement.sensitive`, och en tom historik för ett engagemang i ett begränsat objekt
  ([§6], [§6.1]).
- `TechnicalLogEntry.sourceVersion` utelämnas på rader från ett maskerat meddelande ([§8.1]).
- Ett `UPDATE` med högre version utan begränsning återställer engagemangen, visar historiken igen och stämmer av
  parterna ([§3.5]).

**Acceptans:**

- Ett begränsat ärende syns hos ägaren som ett engagemang med `restricted = true`, referensen, statusen, namespacet och
  titeln `Begränsad åtkomst`, utan kategori, utan datum från källan, utan `sensitive` och utan historik.
- Engagemanget för en medsökande som inte finns i det maskerade meddelandet finns kvar medan ärendet är begränsat, med
  de maskerade uppgifterna och sina egna roller, utan kontaktkanaler, kontaktpersoner och historik.
- Historik som sparades före begränsningen returneras inte medan ärendet är begränsat, och returneras igen när
  begränsningen har hävts.
- En sökning på ärendets gamla titel, eller på en av dess kontaktpersoners namn eller telefonnummer, hittar inte
  ärendets kunder genom ärendet medan det är begränsat. När begränsningen har hävts gör den det (`CustomerSearchIT`).
- Kundens namn och adresser från alla källor är oförändrade efter ett maskerat meddelande, också när meddelandet har ett
  namn. Ett maskerat meddelande utan parter tar inte bort något engagemang.
- En kund vars skyddsnivå kommer från källans `protection` behåller nivån när objektet begränsas.
- Ett engagemang vars part har en roll utan klassning maskeras också ([§5.3]).
- När begränsningen hävs får en part som lades till under tiden sitt engagemang, och en part som togs bort förlorar
  sitt.
- Ett `UPDATE` med `sensitive = true` ger `Engagement.sensitive = true` på varje engagemang i objektet. Ett senare
  `UPDATE` utan fältet, eller med `false`, tar bort det.
- Ett maskerat meddelande ändrar inte `sourceModified` på engagemangen som finns, och ett nytt engagemang får tidpunkten
  då meddelandet tillämpades. När begränsningen har hävts följer `sourceModified` meddelandena igen.
- Raderna i den tekniska loggen från ett maskerat meddelande har ingen `sourceVersion` i API:t, inte heller
  `STALE_MESSAGE_IGNORED` och inte heller när begränsningen har hävts. Värdet finns i databasen.
- Ett meddelande utan `restricted` och `sensitive` hanteras precis som förut.
- AsyncAPI-dokumentet har de två fälten, och dess `info.version` är höjd.
- `MessageIT` ([§10]) får fallen: begränsning, ett maskerat meddelande till, ett maskerat meddelande utan parter, en
  medsökandes engagemang, hävning och känslighetsmarkeringen.

[§3.1]: 03-meddelanden.md#31-krav-på-det-gemensamma-formatet
[§3.2]: 03-meddelanden.md#32-topologi
[§3.3]: 03-meddelanden.md#33-flödet-genom-tjänsten
[§3.4]: 03-meddelanden.md#34-versionsmatrisen
[§3.5]: 03-meddelanden.md#35-tillämpning
[§3.6]: 03-meddelanden.md#36-kundradering
[§4.3]: 04-datamodell.md#43-tabellerna
[§5.1]: 05-synlighet-och-kunddata.md#51-synlighet-per-namespace
[§5.2]: 05-synlighet-och-kunddata.md#52-namn-och-adress
[§5.3]: 05-synlighet-och-kunddata.md#53-kunder-kontaktpersoner-och-kontaktuppgifter
[§5.4]: 05-synlighet-och-kunddata.md#54-skyddad-identitet
[§6]: 06-rest-api.md
[§6.1]: 06-rest-api.md#61-endpoints
[§6.2]: 06-rest-api.md#62-kundsökning-opensearch
[§7.1]: 07-integrationer.md#71-uppslag-av-partyid
[§7.2]: 07-integrationer.md#72-citizen-och-legalentity
[§8.1]: 08-teknisk-logg.md#81-utfall-i-den-tekniska-loggen
[§8.2]: 08-teknisk-logg.md#82-radering-av-den-tekniska-loggen
[§10]: 10-teststrategi.md
[§11.1]: 11-publicerare.md#111-gemensamt-för-alla-publicerare
[§11.2]: 11-publicerare.md#112-supportmanagement-errand
[§11.3]: 11-publicerare.md#113-party-assets-asset
[§11.4]: 11-publicerare.md#114-contract-contract
[§11.5]: 11-publicerare.md#115-casedata-errand-källan-case_data
[§12]: 12-drift.md
[§12.1]: 12-drift.md#121-larm-för-dead-letter-köer
[beslut 31]: 00-beslutslogg.md#beslut-31-dead-letter-köer-utan-ttl-med-larm
[beslut 38]: 00-beslutslogg.md#beslut-38-egen-opensearch-container-per-miljö
[beslut 41]: 00-beslutslogg.md#beslut-41-tolkningen-av-citizens-skyddsflaggor
[§9]: 09-kodstruktur.md
[§3.7]: 03-meddelanden.md#37-felhantering
[§4.2]: 04-datamodell.md#42-gemensamt-för-alla-tabeller
[beslut 26]: 00-beslutslogg.md#beslut-26-supportmanagement-publicerar-inte-utkast
[§13.3]: 13-risker-och-oppna-fragor.md#133-risker
[beslut 50]: 00-beslutslogg.md#beslut-50-party-assets-publicerar-bara-asset-typer-på-en-vitlista
[beslut 51]: 00-beslutslogg.md#beslut-51-namespaces-med-åtkomstkontroll-i-sm-publiceras-inte
[beslut 55]: 00-beslutslogg.md#beslut-55-kommunikation-i-sm-publiceras-inte
[beslut 16]: 00-beslutslogg.md#beslut-16-personnummer-och-organisationsnummer-mappas-till-partyid
[beslut 21]: 00-beslutslogg.md#beslut-21-namn-och-adress-nyast-vinner
[beslut 32]: 00-beslutslogg.md#beslut-32-organisationsnummer-slås-upp-direkt-mot-legalentity
[§5.5]: 05-synlighet-och-kunddata.md#55-företagsuppgifter
[§13.1]: 13-risker-och-oppna-fragor.md#131-öppna-frågor
[beslut 61]: 00-beslutslogg.md#beslut-61-noteringar-ändras-med-optimistisk-låsning
[beslut 68]: 00-beslutslogg.md#beslut-68-lyssnarna-använder-direct-containern
[beslut 67]: 00-beslutslogg.md#beslut-67-utkast-publiceras-inte-i-party-assets-och-contract
[beslut 69]: 00-beslutslogg.md#beslut-69-den-nattliga-kontrollen-raderar-kunder-utan-innehåll
[§11.6]: 11-publicerare.md#116-contactsettings-contact_setting
[§5.6]: 05-synlighet-och-kunddata.md#56-kontaktinställningar
[§5.7]: 05-synlighet-och-kunddata.md#57-etiketter
[beslut 25b]: 00-beslutslogg.md#beslut-25b-begränsad-frågesyntax-och-kontaktfält-per-namespace
[§13.2]: 13-risker-och-oppna-fragor.md#132-förutsättningar-före-driftsättning
[beslut 33]: 00-beslutslogg.md#beslut-33-partsrollerna-sätts-via-rest-vid-driftsättning
[beslut 46]: 00-beslutslogg.md#beslut-46-sökfrågan-skickas-i-kroppen
[beslut 48]: 00-beslutslogg.md#beslut-48-okänd-skyddsstatus-när-citizen-inte-svarar
[beslut 59]: 00-beslutslogg.md#beslut-59-ändringskön-uppdaterar-företagsprofilen-och-kontrollerar-personers-skydd
[beslut 77]: 00-beslutslogg.md#beslut-77-alla-tabeller-har-tidsstämplar-för-gallring
[§12.2]: 12-drift.md#122-larm-för-oklassade-partsroller
[§2]: 02-principer.md
[beslut 70]: 00-beslutslogg.md#beslut-70-ett-företags-funktionärer-blir-kontaktpersoner
[beslut 79]: 00-beslutslogg.md#beslut-79-noteringarnas-bilagor-lagras-i-databasen
[beslut 62]: 00-beslutslogg.md#beslut-62-meddelandeformaten-följer-cloudevents
[beslut 76]: 00-beslutslogg.md#beslut-76-meddelandeformatet-definieras-i-ett-asyncapi-dokument
[beslut 80]: 00-beslutslogg.md#beslut-80-lyssnaren-kontrollerar-inte-routing-key
[§11.7]: 11-publicerare.md#117-byggr-via-byggr-integrator-errand-källan-byggr
[beslut 87]: 00-beslutslogg.md#beslut-87-byggr-integrators-outbox-avviker-från-111
[beslut 82]: 00-beslutslogg.md#beslut-82-byggr-integrator-slår-upp-partyid-via-api-service-party
[beslut 90]: 00-beslutslogg.md#beslut-90-folkbokföringens-status-lagras-en-gång-per-person
[§4.4]: 04-datamodell.md#44-flyway
[beslut 91]: 00-beslutslogg.md#beslut-91-tidsstämplar-lagras-i-utc
[beslut 92]: 00-beslutslogg.md#beslut-92-rader-skapas-med-spring-data-och-en-samtidig-dubblett-görs-om
[beslut 93]: 00-beslutslogg.md#beslut-93-citizen-anropas-med-showclassifiedtrue-i-alla-anrop
[beslut 94]: 00-beslutslogg.md#beslut-94-alla-anrop-till-citizen-och-legalentity-undantas-från-payload-loggen
[beslut 95]: 00-beslutslogg.md#beslut-95-partsrollerna-läses-och-ersätts-som-hela-listor
[beslut 100]: 00-beslutslogg.md#beslut-100-patch-följer-json-merge-patch
[§12.3]: 12-drift.md#123-larm-för-den-nattliga-kontrollen
[beslut 97]: 00-beslutslogg.md#beslut-97-den-nattliga-kontrollen-har-ett-eget-larm
[beslut 101]: 00-beslutslogg.md#beslut-101-en-raderad-kund-får-en-tombstone-i-30-dagar
[beslut 103]: 00-beslutslogg.md#beslut-103-engagemang-och-arbetsställen-har-kundens-skyddsnivå
[§11.8]: 11-publicerare.md#118-invoice-cache-invoice
[beslut 104]: 00-beslutslogg.md#beslut-104-invoice-cache-publicerar-raindances-kundfakturor
[beslut 105]: 00-beslutslogg.md#beslut-105-invoice-cache-hittar-ändringarna-med-en-hash-över-hela-fönstret
[beslut 106]: 00-beslutslogg.md#beslut-106-fakturornas-historik-sparas-i-invoice-cache
[beslut 107]: 00-beslutslogg.md#beslut-107-invoice-caches-outbox-avviker-från-111
[beslut 108]: 00-beslutslogg.md#beslut-108-invoice-cache-slår-upp-partyid-och-skickar-kunden-utan-namn-och-adress
[beslut 110]: 00-beslutslogg.md#beslut-110-fakturor-till-kunder-med-adresskydd-publiceras-inte
[beslut 111]: 00-beslutslogg.md#beslut-111-fakturanumret-är-fakturans-nyckel-och-r2-går-före-rk
[beslut 109]: 00-beslutslogg.md#beslut-109-invoice-caches-sourcemodified-är-tidpunkten-då-ändringen-upptäcks
[beslut 17]: 00-beslutslogg.md#beslut-17-en-lyssnare-och-en-mappning-för-alla-källor
[beslut 113]: 00-beslutslogg.md#beslut-113-källornas-kö-rymmer-en-grundladdning
[beslut 114]: 00-beslutslogg.md#beslut-114-crm-object-behåller-alternate-exchange
[beslut 115]: 00-beslutslogg.md#beslut-115-relayn-avbryter-körningen-vid-första-misslyckade-publicering
[beslut 116]: 00-beslutslogg.md#beslut-116-lyssnaren-hoppar-över-en-källa-den-inte-känner
[beslut 117]: 00-beslutslogg.md#beslut-117-en-källa-pausas-med-en-brytare-för-relayn
[beslut 118]: 00-beslutslogg.md#beslut-118-ändringskön-får-ett-eget-kontrakt-med-kind-events
[beslut 119]: 00-beslutslogg.md#beslut-119-sökindexets-larm-ger-restricted
[beslut 122]: 00-beslutslogg.md#beslut-122-den-nattliga-kontrollen-namnger-den-kund-eller-person-som-ger-ett-fel
[beslut 124]: 00-beslutslogg.md#beslut-124-begränsade-ärenden-i-sm-publiceras-maskerade

