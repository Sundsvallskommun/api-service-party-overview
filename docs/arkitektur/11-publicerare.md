# 11. Publicerarna

Del av [arkitekturen för party-overview](README.md).

## 11.1 Gemensamt för alla publicerare

byggr-integrator avviker från punkt 2–7 enligt [beslut 82], [beslut 87] och [beslut 89], se [§11.7]. invoice-cache
avviker från punkt 2–6 enligt [beslut 107], [beslut 108] och [beslut 110], se [§11.8].

1. **Beroende:** `dept44-starter-rabbitmq` och `Dept44RabbitPublisher`, som finns från dept44 8.2.0.
2. **Outbox ([beslut 20]):**
   - Tabellen `party_overview_outbox` (`id`, `object_type`, `object_id`, `municipality_id`, `activities` som JSON,
     `version`, `created`) skrivs i samma transaktion som ändringen. `version` sätts bara vid en radering, eftersom
     objektet inte finns kvar när relayn körs, och blir versionen i `DELETE`-meddelandet.
   - `id` är `bigint auto_increment`, så att raderna kan läsas i den ordning de skrevs, och tabellen har indexet
     `idx_party_overview_outbox_object_type_object_id`. Relayn väljer objekt bland de äldsta raderna i id-ordning och
     läser sedan objektets rader via indexet, så att ingen fråga går igenom hela tabellen under en grundladdning.
   - Raden skrivs av en `@TransactionalEventListener(phase = BEFORE_COMMIT)`, eftersom Hibernates entity-callbacks inte
     får skriva.
   - Händelsen skickas av servicemetoderna, inte från entity-callbacks. En callback som `@PostPersist` körs när
     Hibernate flushar vid commit, efter BEFORE_COMMIT-lyssnarna, och då skrivs ingen rad.
   - Varje publiceringspunkt körs i en transaktion. Utan transaktion kastas händelsen tyst, eftersom en
     `@TransactionalEventListener` har `fallbackExecution = false` som förval. En publiceringspunkt som saknar
     transaktion får en, t.ex. med `TransactionTemplate` per asset i `PR3Importer` i party-assets. Outbox-raden skrivs
     aldrig i en egen transaktion, eftersom ändringen och raden då kan committas var för sig.
   - Det blir en rad per objekt och transaktion, med transaktionens alla aktiviteter.
3. **Relay:**
   - Körs asynkront direkt efter commit, så att anropet som gjorde ändringen aldrig väntar på brokern, och schemalagt
     varje minut. Intervallet står i konfigurationen. Båda körningarna tar samma ShedLock-lås, och en körning efter
     commit hoppas över när låset är taget ([beslut 115]).
   - Väntande rader grupperas per objekt i den ordning de skrevs. Relayn läser objektets **aktuella** tillstånd, bygger
     ett meddelande med alla väntande aktiviteter och publicerar `UPDATE`. Den publicerar `DELETE` när objektet är borta
     eller inte ska synas: soft-deletat (SM), ett utkast (SM, party-assets och contract, [beslut 67]),
     sekretessmarkerat (Casedata), i ett namespace utan opt-in (SM, Casedata) eller med åtkomstkontroll (SM), eller av
     en asset-typ som inte står på vitlistan (party-assets).
   - Är objektet borta och saknar alla väntande rader version, tar relayn bort raderna utan att publicera, eftersom
     objektets `DELETE` redan har publicerats ([beslut 74]). Det händer när en grundladdning skriver en rad för ett
     objekt som raderas samtidigt.
   - Relayn tar ett delat lås på objektets rad innan den läser raderna och tillståndet, så att de hör ihop. I MariaDB
     heter det `SELECT … LOCK IN SHARE MODE`, eftersom `FOR SHARE` ger syntaxfel i både 10.6 och 11.4. I JPA används
     `@Lock(PESSIMISTIC_READ)`, som Hibernates MariaDB-dialekt skriver om till `lock in share mode`. Utan låset kan en
     ändring committas mellan läsningarna. Tillståndet blir då version N+1 medan bara raden för N är läst, och när raden
     för N+1 publiceras senare har den samma version. party-overview tolkar den som en rättning, och dess aktiviteter
     hamnar aldrig i historiken ([§3.4]). Låset hålls tills brokern har bekräftat, och en skrivning till objektet väntar
     under tiden.
   - Relayn körs med READ COMMITTED, som `MessageWriter` ([§3.3]), och låset är transaktionens första sats. Vilka
     objekt som har väntande rader läses utanför transaktionen. Raderna läses utan lås och tas bort på id. Med
     MariaDB:s förval REPEATABLE READ läser en vanlig fråga ögonblicksbilden från transaktionens första läsning.
     Relayn kan då få den nya versionen genom låset men bara de gamla raderna. Raderna låses inte, eftersom Hibernate
     kan skriva outbox-raden innan objektet uppdateras, och en relay som håller objektet och sedan låser raderna kan
     då hamna i deadlock med en skrivare.
   - Raderna tas bort först när brokern har bekräftat meddelandet. En rad som misslyckas blockerar senare rader för
     samma objekt.
   - Får relayn ett `AmqpException` när den publicerar, avbryter den körningen. Det gäller ett `RabbitPublishException`,
     med orsaken `NACKED`, `RETURNED`, `TIMEOUT`, `BLOCKED` eller `INTERRUPTED`, och ett annat `AmqpException`, t.ex.
     när brokern inte går att nå. Raderna ligger kvar, och nästa körning börjar om från den äldsta ([beslut 115]). Det
     gäller också byggr-integrator och invoice-cache.
   - Efter en avbruten körning hoppar podden över körningarna efter commit i ett schemaläggningsintervall, så att bara
     den schemalagda körningen försöker igen ([beslut 115]).
   - Med `integration.party-overview.outbox-publisher.enabled: false` körs relayn inte, varken efter commit eller
     schemalagt, men outbox-raderna skrivs ändå. Förvalet är `true`. När egenskapen slås på igen publicerar relayn
     raderna i ordning. Så pausas en källa ([§12.2], [beslut 117]). Health-indikatorn för den äldsta raden larmar under
     en lång paus. Det gäller också byggr-integrator och invoice-cache.
   - En health-indikator blir `DOWN` när den äldsta väntande raden är äldre än en konfigurerbar gräns, som
     `ProcessEventRelay.findHealthFault` i SM. Annars märks det inte om publiceringen har stannat, t.ex. för att
     brokern returnerar meddelandena.
   - `message-id` är ett nytt UUID per publicering. En publicering som görs om efter `TIMEOUT` kan ge en dubblett, och
     party-overview tillämpar den som en rättning med samma version ([§3.4]). Har objektet hunnit ändras innan
     publiceringen görs om, får meddelandet den högre versionen och alla väntande aktiviteter, och då skrivs den första
     ändringens aktiviteter en gång till i historiken ([§13.3]).
4. **Version:** objektets `@Version`. Den ska öka vid varje ändring som publiceras.
5. **Vem:** `performedBy` fångas när raden skrivs, från dept44:s `Identifier` (`X-Sent-By`).
6. **Parter:** Varje part skickas med sina roller i källan, och party-overview avgör efter dem vem som blir kund och
   vem som blir kontaktperson ([§5.3]). partyId när publiceraren har det. legalId bara när partyId saknas, och alltid
   med `partyType`. När publiceraren vet att en part har skyddade personuppgifter sätts `protection`, och partens
   uppgifter skickas ändå ([§5.4]). Ingen av publicerarna skickar i dag `protection`, så fältet finns för kommande
   publicerare. invoice-cache vet vilka kunder som har adresskydd, men publicerar inte deras fakturor ([beslut 110]).
   - legalId normaliseras till formatet i [§3.1]: bindestreck tas bort, och ett inledande `16` på ett tolvsiffrigt
     organisationsnummer tas bort. Ett värde som ändå inte följer formatet, kontrollsiffran inräknad, skickas inte, och
     parten skickas utan id. Ett `CUSTOMER`-meddelande med en sådan part ignoreras av party-overview ([§3.5]).
   - En enskild firmas nummer är ägarens personnummer med 10 eller 12 siffror och skickas med `ENTERPRISE`.
   - Källans partytyp mappas till `PRIVATE` eller `ENTERPRISE`. En part vars typ inte går att mappa skickas utan id. Den
     kan då bara bli kontaktperson, och resten av meddelandet tillämpas.
   - Textfälten hålls inom maxlängderna i [§3.1].
   - Modellerna genereras med `initializeCollections=false`, så att en lista som inte är satt inte skickas. `parties`
     får aldrig en tom lista som standardvärde, eftersom en tom lista vid `UPDATE` tar bort alla engagemang i objektet
     ([§3.1]).
   - Kontaktkanalernas typ mappas till `EMAIL` eller `PHONE`. Kanaler med en annan typ skickas inte, eftersom ett okänt
     värde dead-letterar hela meddelandet ([§3.7]). En kanal som förekommer flera gånger skickas en gång.
   - Adressernas typ mappas till `POSTAL_ADDRESS`, `VISITING_ADDRESS` eller `INVOICE_ADDRESS`. En adress utan typ
     skickas som `POSTAL_ADDRESS`, och en adress med en annan typ skickas inte. En adress där alla fält är tomma skickas
     inte, en adress som förekommer flera gånger skickas en gång, och en part får högst 10 adresser.
7. **Grundladdning:**
   - En admin-endpoint eller ett jobb skriver outbox-rader utan aktiviteter för alla objekt i kommunen, i batchar med
     keyset-paginering.
   - Den körs asynkront, med ShedLock så att den inte startar två gånger.
   - Den använder samma outbox som vanliga ändringar och behåller därför ordningen per objekt.
   - Publiceringspunkterna skriver inga outbox-rader för objekt som inte ska synas för att deras namespace saknar
     opt-in (SM, Casedata) eller deras asset-typ inte står på vitlistan (party-assets). Grundladdningen tar ett
     valfritt namespace eller en asset-typ som parameter. Utan parameter går den igenom det som ska synas. Med ett
     namespace som har stängt av opt-in, eller en typ som har tagits bort från vitlistan, skriver den rader för de
     objekten ändå, och relayn publicerar `DELETE` för dem, eftersom de inte ska synas.
   - En radering skriver alltid en outbox-rad med version, också i ett namespace utan opt-in och för en asset-typ som
     inte står på vitlistan ([beslut 74]).
   - Ett objekt som har publicerats som `DELETE` kommer tillbaka först när dess version har ökat, eftersom tombstonen
     har samma version ([§3.4], [§13.3]).
8. **Kontraktet:** party-overview äger formatet ([beslut 76]). Publiceraren kopierar `party-overview-messages.yaml`,
   genererar sina meddelandeklasser från kopian med inställningarna i party-overviews README och exponerar inget eget
   AsyncAPI-dokument. Inställningarna ger klasser utan `toString()`, så att ett meddelande i en loggrad inte visar
   legalId, namn eller adresser.
9. **Publicering:** Meddelandena publiceras på den gemensamma exchangen `api-fabriken.crm-object`, med routing key och
   headrar enligt [§3.1]. `cloudEvents:source` är publicerarens källnamn i tabellen i [§3.2], och headern är det enda
   som visar vilken källa ett meddelande kommer från. AMQP-användaren skapas i rabbitmq-topology, och tjänsten läser
   användarnamn och lösenord ur secreten `api-fabriken-<tjänst>-user-credentials` i sitt namespace ([§3.2]).
10. **Namn ([beslut 120]):** Klasserna och inställningarna för outboxen heter lika hos alla publicerare. En publicerare
    som avviker enligt [§11.7] eller [§11.8] använder namnen för de delar den har.
    - `PartyOverviewOutboxWriter` skriver raden (punkt 2).
    - `PartyOverviewOutboxPublisher` är relayn (punkt 3). Den publicerar de väntande raderna med `publishWaiting()`.
    - `PartyOverviewOutboxPublisherRunner` startar relayn efter commit och schemalagt. Den finns bara när både
      `dept44.rabbitmq.enabled` och `integration.party-overview.outbox-publisher.enabled` är på, med
      `@ConditionalOnProperty`.
    - `PartyOverviewOutboxEntity` och `PartyOverviewOutboxRepository` hör till tabellen, och
      `PartyOverviewOutboxHealthIndicator` larmar när den äldsta raden är för gammal.
    - Relayns inställningar ligger under `integration.party-overview.outbox-publisher`, och schemat och låset under
      `scheduler.party-overview-outbox-publisher`. Låset heter `party_overview_outbox_publisher`.

## 11.2 SupportManagement (`ERRAND`)

- **Opt-in:** En ny egenskap i `namespace_config` slår på publiceringen per namespace. En ändring i ett namespace utan
  den ger ingen outbox-rad, utom en radering ([§11.1]). Ett namespace med åtkomstkontroll (`accessControl = true`) kan
  inte slå på publiceringen ([beslut 51]). Slås åtkomstkontrollen på för ett namespace som publicerar, behandlas det
  som att opt-in stängs av ([§13.3]).
- **Publiceringspunkter:** De ställen där ärendet självt ändras: när det skapas, ändras (även parter, status och
  klassning), raderas eller återställs. Det är de anrop till `publishToProcess` i `service/EventService.java` som
  följer en sådan ändring. Kommunikation till och från ärendet publiceras inte, om den inte också ändrar ärendet
  ([beslut 55]). Det gäller e-post, sms och webbmeddelanden via REST, `EmailReaderWorker`, `WebMessageCollectorWorker`
  och `MessageExchangeSyncService`. Ett anrop ger flera events, men det blir en outbox-rad per ärende och transaktion.
  Mönster: `ProcessEventPublisher` och `ProcessEventRelay`.
- **Radering:** Soft delete publiceras som `DELETE`. Restore publiceras som `UPDATE` med högre version och väcker
  objektet till liv ([§3.4]). Hård radering och purge publiceras som `DELETE`.
- **Version:** `ErrandEntity.version`. Det måste verifieras att en ändring som bara rör stakeholders ökar versionen. Gör
  den inte det tvingas en ökning fram (`OPTIMISTIC_FORCE_INCREMENT`).
- **Envelope:** `objectId` = `ErrandEntity.id`, som SM:s `GET …/errands/{errandId}` tar, `reference` =
  `errandNumber`, `title`, `category` = classification category/type, `status`, `sourceCreated` = `created`,
  `sourceModified` = `modified` (annars `created`, eftersom `modified` sätts först vid den första ändringen),
  `namespace`. Frontend hämtar detaljerna från källan med `source` och `objectId`.
- **Parter:** Stakeholders: `externalId` som partyId om det är ett UUID, och `externalIdType` som partytyp.
  `externalIdType` är fritext per namespace, med värden som `PRIVATE`, `ENTERPRISE`, `EMPLOYEE` och `ADMINISTRATOR`.
  Bara `PRIVATE` och `ENTERPRISE` mappas, utan hänsyn till skiftläge. Stakeholders med `EMPLOYEE` eller `ADMINISTRATOR`
  skickas inte, som handläggarna i Casedata. De kan ändå aldrig bli kunder, och deras uppgifter ska inte gå över kön.
  Andra typer skickas utan id ([§11.1]). `role` följer med som partens enda roll, trimmad, och en tom roll ger en part
  utan roller ([§5.3]). Namn, adress och `contactChannels` följer också med. Adressen skickas som
  `POSTAL_ADDRESS`, med `address` som `street` och `zipCode` som `postalCode`. Kanaltypen är fritext i SM och mappas
  utan hänsyn till skiftläge: `EMAIL` blir `EMAIL`, och `PHONE` och `SMS` blir `PHONE` ([§11.1]). Stakeholders utan
  partyId skickas med, eftersom de kan vara kontaktpersoner. `parameters` skickas aldrig.
- **Utkast:** Ärenden med `lifecycle = DRAFT` ger ingen outbox-rad. Når grundladdningen ett utkast publicerar relayn
  `DELETE` ([beslut 26]). När ett utkast skickas in publiceras det som `UPDATE`.
- **Begränsad åtkomst ([beslut 124]):** Ett ärende är begränsat när dess lista med behöriga användare inte är tom. Det
  publiceras som ett maskerat `UPDATE`, och begränsningen ger aldrig i sig ett `DELETE`:
  - Reglerna för `DELETE` i [§11.1] prövas först. Är ärendet raderat, ett utkast, i ett namespace utan opt-in eller i
    ett med åtkomstkontroll publiceras `DELETE`, också när det är begränsat. Annars publiceras det maskerat.
  - `object` har `restricted = true`, `reference`, `status` och titeln `Begränsad åtkomst`, och meddelandet har
    `namespace`. `category`, `sourceCreated`, `sensitive` och allt annat om ärendet utelämnas.
  - Parterna är ärendeägarna: stakeholders vars `role` innehåller `PRIMARY`, oavsett skiftläge. De skickas bara med id,
    partytyp och roll, enligt reglerna under **Parter**. Namn, adresser och kanaler skickas inte. Meddelandet är en egen
    projektion, smalare än SM:s maskerade vy, som visar ägarnas namn. Har ärendet ingen ägare är `parties` en tom lista.
  - Outbox-raden skrivs bara när det som meddelandet visar ändras: begränsningen, statusen eller ägarna. En radering,
    en restore och ett utkast som skickas in ger alltid en rad. Aktiviteterna är bara begränsningen och statusändringar,
    utan `performedBy`.
  - Relayn avgör efter ärendets aktuella tillstånd om meddelandet är maskerat. Är det maskerat tar den bort andra
    aktiviteter, och `performedBy` på dem som är kvar, också ur rader som skrevs innan ärendet begränsades.
  - `version` och `sourceModified` är som för andra ärenden. party-overview döljer det de skulle visa ([§3.5], [§8.1]).
  - Att begränsa ett ärende och att häva begränsningen är publiceringspunkter. När begränsningen hävs publiceras hela
    ärendet med högre version, `restricted = false` och en aktivitet för hävningen.
  - Soft delete publiceras som `DELETE` också för ett begränsat ärende. Restore och grundladdningen publicerar det
    maskerat.
  - party-overview med C22 måste vara driftsatt i miljön innan SM publicerar där ([§13.2]). En version som inte känner
    till `restricted` ignorerar fältet och visar historiken.
- **Känsligt ärende:** `object.sensitive` är `true` när ärendet är markerat som känsligt, i varje meddelande om ett
  ärende utan begränsad åtkomst. En ändring av markeringen är en publiceringspunkt. Ett maskerat meddelande
  har aldrig fältet ([beslut 124]).
- **Skyddad identitet:** SM har i dag ingen uppgift om skyddade personuppgifter på stakeholders och skickar därför inte
  `protection`. Skyddet för SM:s kunder kommer från folkbokföringen ([§5.4]).
- **Grundladdning:** En ny `JobType` som går igenom ett namespace med keyset, med `ErrandsRepository.findIdsAfter`, som
  `ErrandPurgeRunner` använder. SM:s jobbvakt tillåter ett aktivt jobb per typ och namespace, och en andra start
  ger 409. Vakten är en unik genererad kolumn (`V1_78__add_active_job_guard.sql`), inte ShedLock. Jobbet tar alltid ett
  namespace, eftersom `JobEntity.namespace` är `NOT NULL`. En grundladdning av alla namespaces med opt-in startar ett
  jobb per namespace ([§11.1]).

## 11.3 party-assets (`ASSET`)

Grenen `publish-asset-events` publicerar redan events med en entity-listener och `@TransactionalEventListener` efter
commit. Den har också en republish-endpoint och ett eget AsyncAPI-dokument, som tas bort ([§11.1]). Den byggs om
enligt [§11.1]:

- **Asset-typer:** bara typer som står på en vitlista i party-assets konfiguration
  (`integration.party-overview.asset-types`) publiceras ([beslut 50]). Parkeringstillstånd för rörelsehindrade
  (`PARKINGPERMIT` och `PARKING_PERMIT`) står inte på listan förrän dataskyddsombudet har svarat ([§13.1]), som för
  Casedatas parkeringsärenden ([beslut 37]). En ändring ger en outbox-rad om assetens typ står på listan före eller
  efter ändringen, och en radering ger alltid en ([§11.1]). Tas en typ bort från listan körs grundladdningen för
  typen, och dess assets publiceras som `DELETE`. Läggs en typ till körs grundladdningen, och dess assets publiceras
  som `UPDATE`. En typ som tidigare har tagits bort kommer tillbaka per asset först när versionen har ökat ([§11.1]).
- **Outbox:** Servicemetoderna och `PR3Importer` skickar en Spring-händelse, och en `BEFORE_COMMIT`-lyssnare skriver
  outbox-raden. `PR3Importer` saknar i dag transaktion och får en `TransactionTemplate` per asset ([§11.1]).
  `AssetEntityListener` kan inte skicka händelsen, eftersom dess callbacks körs efter BEFORE_COMMIT ([§11.1]). Det
  täcker `createAsset`, `updateAsset` (även originalet som blir `REPLACED`), `deleteAsset`, `AssetExpirationWorker` och
  `PR3Importer`, som sparar direkt i repositoryt.
- **Version:** `AssetEntity.version`, JPA-versionen, som ökar vid varje ändring, också av ett utkast.
- **Vem:** `Identifier` sparas med typ, även vid delete.
- **Envelope:** `objectId` = `id`, UUID:t som `GET /{municipalityId}/assets/{id}` tar, `reference` = `assetId`,
  `title`, `category` = `type`, `status`, `validFrom` = `issued`, `validTo`, `sourceModified` = `updated`, annars
  `created`. Äldre rader saknar båda och får en fast tidpunkt, `1970-01-01T00:00:00Z`, så att de aldrig räknas som
  nyast. Inget namespace, så engagemangen blir globala ([beslut 23]).
- **Utkast:** En asset med status `DRAFT` publiceras som `DELETE`. När den aktiveras har versionen ökat, och den
  publiceras som `UPDATE` ([beslut 67]).
- **Parter:** Exakt ett: `partyId`, `partyType` och rollen `OWNER`, utan kontaktuppgifter. party-assets har ingen roll
  på ägaren, så publiceraren sätter den, och party-overview klassar den som kundroll ([beslut 33]).
- **Grundladdning:** `POST /{municipalityId}/asset-events/republish` skriver outbox-rader i batchar i stället för att
  publicera direkt. Den tar en valfri asset-typ som parameter ([§11.1]).

## 11.4 contract (`CONTRACT`)

- **Tidsstämplar:** Nya, nullbara kolumner `created` och `modified` på kontraktet. Det är en additiv migrering, och
  befintliga rader behåller null. `created` och `modified` sätts när ett kontrakt skapas, och `modified` vid varje
  ändring. Saknar ett kontrakt `modified` publiceras `sourceModified` som den fasta tidpunkten `1970-01-01T00:00:00Z`,
  som i party-assets. Ett gammalt kontrakt räknas då aldrig som nyast, så contracts namn och adresser skriver inte över
  de andra källornas efter grundladdningen ([§5.2]).
- **Vem:** `Identifier` fångas när `X-Sent-By` finns, och blir `performedBy`. Utan headern saknas `performedBy`, så att
  contracts befintliga klienter inte behöver ändras.
- **Outbox:** En egen outbox enligt [§11.1], vid sidan av den befintliga för billing, som fortsätter som i dag.
  Publiceringspunkter: `ContractService` (create, patch, update, delete), `ContractTerminationWorker` och
  `ContractAutoExtensionWorker`, även vid vanlig periodförlängning, som saknar outbox-rad idag.
- **Version:** `lockVersion`.
- **Envelope:** `objectId` = `contractId`, som `GET /{municipalityId}/contracts/{contractId}` tar, och inte det
  interna `id`. `reference` = `contractId`, `category` = `type`, `status`, `validFrom`/`validTo` =
  `startDate`/`endDate`, `sourceCreated` = `created`, `sourceModified` = `modified`. Ingen titel. Inget namespace, så
  engagemangen blir globala ([beslut 23]).
- **Utkast:** Ett kontrakt med status `DRAFT` publiceras som `DELETE`. När det lämnar `DRAFT` har versionen ökat, och
  det publiceras som `UPDATE` ([beslut 67]).
- **Parter:** Stakeholders med `roles`, namn, adress och kontaktkanaler, där `phoneNumber` blir `PHONE` och
  `emailAddress` blir `EMAIL` ([beslut 49]). Adressen skickas med sin typ, där `BILLING_ADDRESS` blir
  `INVOICE_ADDRESS`, och med `streetAddress` som `street` och `town` som `city`.
  - Bara stakeholders med minst en partsroll skickas: `LESSEE`, `LESSOR`, `BUYER`, `SELLER`, `LEASEHOLDER`, `GRANTOR`,
    `LAND_RIGHT_OWNER`, `PROPERTY_OWNER`, `PRIMARY_BILLING_PARTY` eller `CONTACT_PERSON`. Den som bara är `SIGNATORY`
    eller har en `POWER_OF_ATTORNEY_*`-roll skickas inte. En skickad stakeholder har alla sina roller med sig.
  - Stakeholders av typen `MUNICIPALITY` skickas aldrig, eftersom det är kommunen själv.
  - `type` blir partytyp: `PERSON` blir `PRIVATE`, och `ORGANIZATION`, `ASSOCIATION` och `REGION` blir `ENTERPRISE`.
    `OTHER` och null skickas utan id ([§11.1]).
  - partyId om det finns, annars `organizationNumber` som legalId med `ENTERPRISE`. `CONTACT_PERSON` skickas som en
    vanlig part, och party-overview gör den till kontaktperson i kontraktet ([§5.3]).
- **Grundladdning:** Sidvis intern genomgång utan bilagor, som skriver outbox-rader.

## 11.5 Casedata (`ERRAND`, källan `CASE_DATA`)

Casedata har ungefär 5 000 ärenden. Tjänsten har dept44 8.2.0, där dept44-starter-rabbitmq finns, men ingen outbox
och ingen RabbitMQ idag. Analysen är gjord på `origin/main` (2026-10-19).

- **Opt-in:** Egenskapen `integration.party-overview.namespaces` i `application.yml`, eftersom Casedata saknar
  `namespace_config`. Namespaces utan opt-in skriver inga outbox-rader. Bara `SBK_MEX` slås på tills vidare
  ([beslut 37], [§13.1]).
- **Sekretess:** Ett ärende med `confidential = true` publiceras som `DELETE`. När flaggan tas bort publiceras `UPDATE`
  med högre version, och ärendet kommer tillbaka ([§3.4]).
- **Publiceringspunkter:** `ErrandService` (`create`, `update`, `delete`), `StatusService.addToErrand` och
  `StakeholderService` (`update`, båda `replaceOnErrand`, `addToErrand`, `delete`). Servicemetoderna skickar en egen
  Spring-händelse. Den befintliga `ErrandEntity`-händelsen, som triggar Camunda, ska inte återanvändas, eftersom den
  saknas på flera ställen och Camundas anrop inte får ändras. Camunda skriver via REST-API:t och täcks därför.
  Schedulers, noteringar, beslut, fastigheter och bilagor publiceras inte.
- **Vem:** `Identifier`: `AD_ACCOUNT` eller `PARTY_ID`. Annars `SYSTEM`.
- **Aktiviteter:** `CREATED` när ärendet skapas, `DELETED` när det raderas och `UPDATED` vid varje annan
  publiceringspunkt, också när bara status eller en part ändras.
- **Radering:** Bara hård radering finns, och den publiceras som `DELETE`. Ärendet finns inte kvar när relayn körs, så
  versionen sparas på outbox-raden ([§11.1]). Det finns ingen restore.
- **Version:** `ErrandEntity.version` (`@Version int`, skickas som long). Publiceringspunkten sätter `updated` på
  ärendet, så att både versionen och `sourceModified` ändras även när bara en part ändras. Det verifieras med ett IT.
- **Envelope:** `objectId` = `ErrandEntity.id`, ett `Long` som skickas som sträng och som Casedatas
  `GET …/errands/{errandId}` tar, `reference` = `errandNumber`, `title` = `case_type.display_name` och
  `caseTitleAddition` med ett mellanslag emellan, `category` = `caseType`, `status` = `status.statusType`,
  `sourceCreated` = `created`, `sourceModified` = `updated` (annars `created`), `namespace`. `externalCaseId`,
  `description` och `phase` skickas inte.
- **Parter:** `errand.stakeholders`, där `PERSON` blir `PRIVATE` och `ORGANIZATION` blir `ENTERPRISE`. `personId`
  skickas som partyId bara om det är ett UUID. `organizationNumber` skickas som legalId bara när partyId saknas.
  `roles`, namn, alla adresser och `contactChannels` följer med, där `CELLPHONE` och `PHONE` blir `PHONE`. Adresserna
  skickas med sin `addressCategory` som typ, och `street` och `houseNumber` blir `street` med mellanslag emellan. Parter
  med rollen `ADMINISTRATOR` eller med `adAccount` (handläggare) skickas inte. Parter utan id skickas med, eftersom de
  kan vara kontaktpersoner. `extraParameters` och `authorizedSignatory` skickas aldrig.
- **Loggning:** `StakeholderEntity.toString` skriver ut personId och organisationsnummer, och `ErrandEntity` är `@Data`.
  Publiceraren får aldrig logga entiteter.
- **Grundladdning:** En admin-endpoint startar ett asynkront jobb med ShedLock, enligt mönstret i
  `MessageExchangeScheduler`. Jobbet går igenom ärendena per namespace med opt-in, med keyset på `id`, eller bara det
  namespace som anges som parameter ([§11.1]). Det läser bara id:n, 500 per batch med en transaktion per batch, och
  skriver outbox-rader utan aktiviteter.

## 11.6 ContactSettings (`CONTACT_SETTING`)

ContactSettings publicerar kontaktinställningarna, så att kundens e-postadresser och telefonnummer hamnar bland
kundens kontaktuppgifter i party-overview ([§5.6], [beslut 71]). ContactSettings följer [§11.1] med följande:

- **Version:** en ny kolumn `version` på `contact_setting`, med `@Version`. Migreringen är additiv, och befintliga
  rader får 0.
- **En inställning per kommun och partyId:** `ContactSettingsService` kontrollerar det i dag bara i koden, och
  `contact_setting` har bara ett vanligt index på `party_id`. En migrering lägger till en unik nyckel på
  `(municipality_id, party_id)`, efter att dubbletterna i produktion har räknats och rättats ([§5.6]). Virtuella
  inställningar saknar partyId, och MariaDB räknar varje null som ett eget värde, så de påverkas inte.
- **Publiceringspunkter:** `ContactSettingsService` (create, update och delete). Bara inställningar med partyId
  publiceras. Virtuella inställningar, som saknar partyId, och ombuden (`Delegate`, `DelegateFilter`) publiceras inte.
  `ContactSettingsService` saknar i dag `@Transactional`, så publiceringspunkterna får en transaktion ([§11.1]).
- **ShedLock:** ContactSettings saknar `dept44-starter-scheduler`, som relayn och grundladdningen behöver. Den läggs
  till.
- **Envelope:** `objectId` = inställningens `id`, `sourceModified` = `modified`, annars `created`. Inget namespace,
  inga `object`-fält och inga aktiviteter.
- **Part:** exakt en, inställningens `partyId`, utan partytyp och roller. ContactSettings känner inte partytypen, och
  party-overview behöver den inte här ([§3.1]).
- **Kanaler:** `EMAIL` skickas som `EMAIL` och `SMS` som `PHONE`, med `destination` som värde. En kanal med
  `disabled = true` skickas inte, och `alias` skickas inte.
- **Radering:** en raderad inställning publiceras som `DELETE` med versionen från outbox-raden. Raderas en inställning
  med partyId raderar ContactSettings också dess virtuella inställningar, och de publiceras inte.
- **Grundladdning:** en admin-endpoint som startar ett asynkront jobb med ShedLock och skriver outbox-rader för alla
  inställningar med partyId i kommunen ([§11.1]).

## 11.7 ByggR via byggr-integrator (`ERRAND`, källan `BYGGR`)

ByggR är bygglovsverksamhetens ärendesystem, ett leverantörssystem utan händelser. byggr-integrator, som redan anropar
ByggR, hämtar ändrade ärenden, sparar en egen kopia av dem och publicerar ur kopian på den gemensamma exchangen
`api-fabriken.crm-object` ([beslut 81], [§3.2]). Den följer [§11.1] med avvikelserna i [beslut 82], [beslut 87] och
[beslut 89].

- **Kommun:** byggr-integrator publicerar för ett `municipalityId` i sin konfiguration. Jobbet, meddelandena och
  anropen till Party använder det, och sync och republish svarar 404 för ett annat.
- **Hämtning:** Ett schemalagt jobb med ShedLock hämtar ändrade ärenden med `GetUpdatedArenden`. Cron står i
  konfigurationen, var 15:e minut som förval och aldrig glesare än var 30:e. Jobbet finns bara när
  `dept44.rabbitmq.enabled` är på.
  - Jobbet sparar en undre gräns som en UTC-tidpunkt. ByggR:s tider är UTC utan zon. Finns ingen sparad gräns sparar
    jobbet aktuell tid minus två minuter och läser ingen historik.
  - En körning sätter den övre gränsen till aktuell tid i UTC, en gång. Den anropar `GetUpdatedArenden` med
    `(undre, övre]` tills en batch är tom. Efter varje batch med ärenden är `BatchEnd` nästa undre gräns, och den
    sparas. När en batch är tom sparas den övre gränsen minus två minuter. Ett ärende som läses två gånger publiceras
    inte igen, eftersom hashen är densamma.
  - En batch har 55–59 ärenden, och ärenden med samma tidsstämpel delas aldrig mellan två batchar.
  - ByggR tar med ett ärende i `GetUpdatedArenden`, och flyttar dess `uppdateradDatum`, vid varje ändring av ärendet,
    också av intressenterna och statusen. Integratorn har ingen egen kontroll av det ([§13.3]).
  - En körning har ett tak för antalet anrop och en tidsgräns som är kortare än intervallet. Nästa körning fortsätter
    från den sparade gränsen.
  - En anomali, t.ex. ett svar utan batch eller ett `BatchEnd` som inte flyttar sig, stoppar körningen utan att flytta
    den undre gränsen. Jobbets health är då `RESTRICTED` tills nästa lyckade körning.
  - Varje ärende behandlas i en egen transaktion. Statusen läses först, så ett gallrat eller makulerat ärende behöver
    bara `arendeId`.
- **Ärendetyper:** En vitlista i konfigurationen har koden och det svenska namnet för varje `arendetyp` som publiceras
  ([beslut 84]). Startlistan är `BL` (Bygglov), `RL` (Rivningslov), `MARK` (Marklov), `FÖRF` (Förhandsbesked), `ATTANM`
  (Anmälan attefall), `ANM` (Anmälan), `TIDS` (Tidsbegränsat bygglov) och `DI` (Strandskyddsdispens). Ett ärende av en
  annan typ slås inte upp och sparas bara när det är gallrat eller makulerat, som en tombstone. Ett ärende som redan
  finns i kopian behandlas alltid. Har det fått en typ som inte står på listan blir det en tombstone och publiceras som
  `DELETE`.
- **Kopian:** Integratorn sparar varje publicerat ärende: envelope-fälten, parterna med partyId, partstyp, roller, namn,
  adresser och kanaler, versionen, hashen och om ärendet är en tombstone. En tombstone har inga parter. Kopian har
  aldrig personnummer eller organisationsnummer. Hashen beräknas över kopians fält för ärendet och parterna, utom
  versionen. Parterna, deras adresser och kanaler sorteras på sitt innehåll innan hashen beräknas, så att ordningen från
  ByggR eller kopian inte ger en ny hash. Bara en ändrad hash ger en ny version och en outbox-rad.
- **Version och outbox:** `version` är epoch-millisekunder när ändringen sparas, `max(nu, sparad version + 1)`.
  Integratorn skriver ärendet och outbox-raden i samma transaktion. Relayn körs varje minut och bara schemalagt.
  Outboxen har ingen kolumn `version`, och ett ärende i kopian raderas aldrig, utan blir en tombstone. Meddelandet har
  ingen `performedBy` ([beslut 87]).
- **Envelope:** `objectId` = `arendeId`, `reference` = `dnr`, `category` = `arendetyp`, `status` = `Pågående` eller
  `Avslutat`, `sourceCreated` = `ankomstDatum` som midnatt svensk tid och `sourceModified` enligt [beslut 86].
  Namespace är `SBK_BUILDING_PERMIT` ([beslut 85]). Ingen `validFrom` eller `validTo`. Titeln är `beskrivning`,
  trimmad och kortad till 512 tecken, och typens namn från vitlistan när den är tom ([beslut 84]).
- **Aktiviteter:** Jobbet och en sync tar fram högst en aktivitet när de sparar en ändring, med `occurredAt` =
  `sourceModified` ([beslut 89]):
  - en ändrad status: `STATUS_CHANGED`, t.ex. "Status ändrad från Pågående till Avslutat"
  - ett nytt ärende i kopian vars `ankomstDatum` är högst 31 dagar gammalt: `CREATED`
  - ett nytt ärende i kopian som är äldre: ingen aktivitet
  - en annan ändring: `UPDATED`

  Republish och en sync med `activities=false` skriver outbox-rader utan aktiviteter.

- **Parter:** Ärendets intressenter med minst en roll på vitlistan i konfigurationen, med bara de rollerna, i
  bokstavsordning ([beslut 83]).

  - Startlistan är `SOK`, `MSOK`, `BH`, `KPER` och `OMB`. Övriga roller står i [beslut 83].
  - En intressent med kommunens organisationsnummer skickas inte. Numret står i integratorns konfiguration.
  - Partstypen är `ENTERPRISE` när `arForetag` är sant och annars `PRIVATE`.
  - Numret normaliseras enligt [§11.1] punkt 6. Personnumren i ByggR har tolv siffror. Ett nummer som ändå inte följer
    formatet i [§3.1] slås inte upp, och parten skickas utan id. Det gäller också en enskild firmas personnummer med tio
    siffror, som Party inte tar emot.
  - Personer slås upp med `POST /{municipalityId}/PRIVATE/partyIds`, ett anrop per batch från ByggR med numren i
    kroppen. Ett nummer som saknas i svaret finns inte, och varje felsvar stoppar körningen.
  - Företag slås upp med `GET /{municipalityId}/ENTERPRISE/{legalId}/partyId`, ett i taget. 404 och 400 betyder att
    numret inte finns. Party svarar 404 när LegalEntity inte känner till numret och 400 när det inte följer Party:s
    format. LegalEntitys 400 blir 502 i Party, och därför slås bara nummer med rätt kontrollsiffra upp ([beslut 82]).
    Andra fel, t.ex. 401 eller 5xx, stoppar körningen.
  - Ett fel betyder att Party, Citizen eller LegalEntity inte svarar som de ska. En körning som stoppas flyttar inte
    den undre gränsen, och jobbets health är `RESTRICTED` tills nästa lyckade körning, som försöker igen.
  - En intressent utan nummer, med ett nummer som inte följer formatet eller som Party inte hittar, skickas utan id och
    kan då bara bli kontaktperson ([§5.3]).
  - Anropen till Party undantas från dept44:s payload-logg med `logbook.excluded.paths`, eftersom numren står i kroppen
    och i URL:en. Ett IO-fel kastas om utan URL, med felet som orsak, som i [§7.1]. Feigns `RetryableException` har
    URL:en i sitt meddelande, och PII-maskningen gäller inte stacktraces. Ett felsvar från Party kastas om med bara
    statusen, utan svarets title och detail och utan det ursprungliga undantaget som orsak, eftersom Party kan ha numret
    i detail. Inget nummer hamnar i en loggrad eller ett undantag. PII-maskningen är påslagen med alla kategorier.
  - Namnet är `fornamn` och `efternamn`, annars `namn`. `adress`, `coAdress`, `postNr`, `ort` och `land` skickas som
    `POSTAL_ADDRESS`, `besokAdress` som `street` i en `VISITING_ADDRESS` och `fakturaAdress` som `INVOICE_ADDRESS`.
    Kanalerna kommer från `intressentKommunikationLista`, med `beskrivning` som värde. En kanal som inte är aktiv
    (`arAktiv`) skickas inte. `komtyp` mappas utan hänsyn till skiftläge: `Epost` blir `EMAIL`, och `ARB`, `HEM`,
    `MOB` och `BIL` blir `PHONE`. Andra värden skickas inte. Reglerna för adresser och kanaler i [§11.1] gäller.
  - ByggR har ingen uppgift om skyddade personuppgifter, så `protection` skickas inte ([§5.4]).
- **Radering:** Ett gallrat eller makulerat ärende blir en tombstone och publiceras som `DELETE`, oavsett typ och också
  när det inte finns i kopian ([beslut 87]). En tombstone som redan finns ger ingen ny version. Ett ärende utan parter
  publiceras som `UPDATE` med tom lista ([§3.1]).
- **Loggning:** Varje körning skriver en rad på INFO med de rollkoder och ärendetyper den har hoppat över och hur många
  gånger. En ny eller ändrad kod larmar inte ([beslut 83]). Ett ärende med okänd status, eller som inte går att mappa,
  loggas på WARN med `arendeId` och hoppas över. Ingen loggrad innehåller nummer, namn eller partyId ([§2]).
- **Grundladdning:** `POST /{municipalityId}/errand-events/sync?from=&to=&activities=` behandlar en period ur ByggR som
  jobbet gör, asynkront, och svarar 202. `activities` är valfri, med `true` som förval. Grundladdningen tar hela
  historiken ([§11.1]).
  - Perioden kan vara hur lång som helst. Tjänsten delar upp den i fönster om en månad och loggar hur långt den har
    kommit. En avbruten körning startas om med `from` från loggen, och hashen gör det ofarligt att läsa om.
  - `to` är valfri, med jobbets undre gräns som förval. Finns ingen sparad gräns sparar synken först aktuell tid minus
    två minuter som jobbets undre gräns, som jobbet annars gör vid sin första körning. Inga ändringar hamnar då mellan
    synken och jobbet, och grundladdningen kan startas före jobbets första körning.
  - `POST /{municipalityId}/errand-events/republish` skriver outbox-rader för alla ärenden i kopian, också tombstones,
    och tillämpar vitlistorna på kopian. Ett ärende vars typ har tagits bort blir en tombstone, och en part vars roller
    inte längre står på listan tas bort.
  - Läggs en roll eller typ till körs en sync över historiken med `activities=false`, eftersom kopian saknar de
    intressenterna och ärendena. Ändringen kommer från konfigurationen och inte från ärendena, så synken skriver inga
    aktiviteter ([beslut 89]).
  - Sync, republish och jobbet delar ett ShedLock-lås. En sync eller republish medan låset hålls ger 409. Låset förlängs
    med `KeepAliveLockProvider` så länge en sync eller republish pågår, som vid ombyggnaden av sökindexet ([§6.2]).
    Jobbet hoppar över sina körningar medan en sync pågår. Dess undre gräns står still, så det hämtar ikapp efteråt.
  - Med RabbitMQ avslaget svarar sync och republish 503.
- **Detaljer:** byggr-integrator har ingen endpoint för ett enskilt ärende, och kundvyn visar ByggR-ärenden utan
  detaljer ([beslut 88]).
- **Dataskydd:** Inget publiceras i produktion innan dataskyddsombudet har svarat om ärendetyperna och rollen `ANM`
  ([§13.2]).

## 11.8 invoice-cache (`INVOICE`)

Raindance är kommunens ekonomisystem, och kundfakturorna finns i dess kundreskontror. invoice-cache läser dem varje
natt till en egen cache, som dess REST-API och api-service-invoices läser. Raindance har ingen uppgift om när en
faktura ändrades, så invoice-cache hittar ändringarna själv och publicerar dem ur cachen på den gemensamma exchangen
`api-fabriken.crm-object` ([beslut 104], [§3.2]). Den följer [§11.1] med avvikelserna i [beslut 107],
[beslut 108] och [beslut 110].

- **Kommun:** invoice-cache publicerar för ett `municipalityId` i sin konfiguration. Meddelandena använder det, och
  republish svarar 404 för ett annat.
- **Hämtning:** Ett schemalagt jobb med ShedLock läser varje natt, på en fast tid i konfigurationen, alla fakturor i
  Raindance med förfallodag de senaste 18 månaderna ([beslut 105]).
  - SQL:en läser två kundreskontror, den gamla RK och den nya R2, med R2 översatt till RK:s format. Bara en del av
    fakturorna flyttades till R2 vid bytet, så båda läses i minst 18 månader efter bytet. En faktura som finns i båda
    läses bara från R2, men behåller RK:s filnamn, eftersom dess PDF ligger på Samba med RK:s `KUNDID` i namnet
    ([beslut 111]).
  - SQL:en hämtar också kundtypen, reskontran och R2:s tolvsiffriga nummer ([beslut 108]).
  - SQL:en filtrerar bort fakturor till kunder med adresskydd: kunder vars namn börjar med `Adresskydd`, och i R2
    fakturor med kundreskontratypen `A6` eller `A7` ([beslut 110]). Som i dag filtrerar den också bort dödsbon och
    nummer som är tomma, börjar med en bokstav, innehåller `TF`, inte har tio tecken eller har `00` på tredje och
    fjärde platsen. Filtren `____00%`, `____90%` och `%00` tas bort, eftersom de också tar bort giltiga nummer, och
    invoice-caches API lämnar då ut de fakturorna också. Formatet i [§3.1], kontrollsiffran inräknad, kontrolleras
    först vid uppslaget av partyId ([beslut 108]).
- **Cachen och jämförelsen:**
  - Steg 1 tömmer `invoice_staging` och skriver nattens fakturor dit, mappade som i cachen och med en SHA-256 över
    varje faktura. Hashen tas över alla fält som cachen sparar, utom id, hash, version och tidsstämplar.
  - Steg 2 körs bara när steg 1 har lyckats och spärren håller. Spärren stoppar steg 2 när staging har färre olika
    fakturanummer än en konfigurerbar andel av de olika fakturanumren i cachen vars förfallodag ligger inom fönstret,
    98 % som förval. Dubbletter i cachen och fakturor som har lämnat fönstret räknas alltså inte ([beslut 105]).
    Jobbets health är då `RESTRICTED` till nästa lyckade körning, och ingenting ändras.
  - Steg 2 jämför staging med cachen på fakturanumret ([beslut 111]). En ny faktura läggs till. En faktura
    med ändrad hash kopieras till `invoice_history` och uppdateras ([beslut 106]). En faktura som saknas i staging
    raderas med sin historik, också när den har blivit äldre än 18 månader eller när SQL:en har filtrerat bort kunden.
  - Cachen har en rad per fakturanummer.
  - Kunddimensionerna har en rad per kund. Joinen mot `RKZBEARB21` ger flera rader för en del fakturor, men cachen
    sparar inget av dess fält utom statusen "Gått till inkasso", som blir densamma. Raderna blir därför en.
  - Joinen mot `RKZBEARB11` ger beloppet och OCR-numret för en KA-faktura. I produktion ger den aldrig olika värden
    för samma faktura, så också de raderna blir en.
  - Den första körningen ger varje faktura i cachen en hash och en version, utan historik och utan outbox-rad. Den
    sparar fakturadatumet, som midnatt Europe/Stockholm, som fakturans `sourceModified` ([beslut 109]).
  - Cachen töms aldrig, så invoice-cache har ingen backuptabell och inget återställningsjobb.
- **Skrivskydd mot Raindance:** Raindance-kontot har bara läsrättigheter i databasen, och det är det som stoppar en
  skrivning. `read-only` på datasourcen gör det inte, eftersom MSSQL-drivrutinens `setReadOnly` inte gör något. Spring
  Batch jobbmetadata ligger i invoice-caches egen databas, och Raindance-datasourcen används bara av läsaren.
- **Version och outbox:** `version` är epoch-millisekunder när ändringen sparas, `max(nu, sparad version + 1)`.
  Steg 2 skriver fakturan och outbox-raden i samma transaktion. Varje ändrad hash ger en rad, också när ändringen inte
  syns i meddelandet, utom för partstyper som inte publiceras (se Parter) ([beslut 107]).
  - Outbox-rader för nya och ändrade fakturor skrivs bara när `dept44.rabbitmq.enabled` är på. En radering skriver
    alltid en rad, med sin version.
  - Relayn och dess health-indikator finns bara när `dept44.rabbitmq.enabled` är på. Raderingarna från tiden innan
    publiceras när den slås på.
  - Relayn körs bara schemalagt, inte direkt efter commit. Meddelandet har ingen `performedBy`.
- **Envelope:** `objectId` är fakturanumret ([beslut 111]). `sourceModified` är tidpunkten då ändringen sparades,
  och fakturadatumet för fakturorna från den första körningen ([beslut 109]). Meddelandet har inget namespace
  ([beslut 104]). Vad `object` och aktiviteterna innehåller står i fråga 9 ([§13.1]).
- **Parter:** Kunden är den enda parten, med partyId, partstyp och rollen `DEBTOR`, utan namn och adress
  ([beslut 108]).
  - Relayn slår upp partyId i api-service-party innan den publicerar och sparar varje funnet partyId med numret och
    partstypen som nyckel, eftersom ett personnummer ger olika partyId som privatperson och som enskild firma. Steg 2
    raderar de sparade partyId som ingen faktura i cachen längre har. Personer slås upp med
    `POST /{municipalityId}/PRIVATE/partyIds`, i batchar med en konfigurerbar storlek, och företag med
    `GET /{municipalityId}/ENTERPRISE/{legalId}/partyId`, ett i taget.
  - Ett nummer som saknas i batchsvaret finns inte, och 404 och 400 på uppslaget av ett företag betyder att numret
    inte finns. Kunden skickas då utan id. Den kan inte bli kund, och fakturan får inget engagemang. Varje annat fel,
    också 400 på batchanropet, stoppar relayn, och raderna ligger kvar till nästa körning ([beslut 82]).
  - Numret normaliseras enligt [§11.1] punkt 6. Ett nummer som ändå inte följer formatet i [§3.1], kontrollsiffran
    inräknad, slås inte upp, och kunden skickas utan id.
  - R2:s nummer har oftast tolv siffror: ett personnummer med sekel, eller ett organisationsnummer med `16` först, som
    normaliseringen tar bort. RK:s nummer har tio siffror, och ett personnummer där får det århundrade som gör
    personen yngre än 100 år ([beslut 54]).
  - Kundtypen är `KUND_TAB_MOT` i RK och `KUNDTYP` i R2. Ett organisationsnummer ger `ENTERPRISE`. Ett personnummer
    ger `PRIVATE` med 860 i RK och `K2` i R2, och `ENTERPRISE`, som en enskild firma, med 850 eller 870 i RK och `K1`
    eller `K3` i R2. Ett personnummer med en annan kundtyp, eller utan kundtyp, ger en part utan id. Fakturan har då
    ingen partstyp och publiceras oavsett konfigurationen. Relayn skriver en rad på INFO per körning med de kundtyper
    som har gett en part utan id och hur många gånger, utan nummer ([beslut 108]).
  - Partstyperna som publiceras står i konfigurationen, med `PRIVATE` och `ENTERPRISE` som förval ([beslut 104]). De
    följer [§11.1] punkt 7, som asset-typerna hos party-assets. Jämförelsen skriver en outbox-rad för en ny eller
    ändrad faktura bara när kundens partstyp står i konfigurationen före eller efter ändringen, och relayn publicerar
    `DELETE` för en faktura vars partstyp inte står där. En radering skriver alltid en rad.
  - Tas en typ bort körs republish för typen, och dess fakturor publiceras som `DELETE`. Läggs en typ till körs
    republish, och dess fakturor publiceras som `UPDATE`. En typ som tidigare har tagits bort kommer tillbaka per
    faktura först när versionen har ökat ([§3.4]).
  - Anropen till Party undantas från dept44:s payload-logg, eftersom numren står i kroppen och i URL:en. Ett IO-fel
    kastas om utan URL, med felet som orsak. Ett felsvar från Party kastas om med bara statusen, utan svarets title
    och detail och utan det ursprungliga undantaget, eftersom Party kan ha numret i detail. Inget nummer hamnar i en
    loggrad eller ett undantag, och ingen loggrad innehåller ett partyId ([§2]). PII-maskningen är påslagen med alla
    kategorier.
- **Radering:** En faktura som försvinner ur Raindance raderas ur cachen och publiceras som `DELETE` med outbox-radens
  version. Det gäller också en faktura vars kund har fått adresskydd ([beslut 110]) eller har blivit ett dödsbo.
- **Grundladdning:** `POST /{municipalityId}/invoice-events/republish` skriver outbox-rader utan aktiviteter för
  fakturorna i cachen, asynkront med 202. Den läser cachen, inte Raindance.
  - Utan parameter tar den med alla fakturor utom de vars partstyp inte står i konfigurationen. Med en partstyp som
    parameter, `partyType`, tar den bara med fakturorna med den typen, också när typen inte står i konfigurationen, och
    relayn publicerar dem då som `DELETE`.
  - Republish och den nattliga körningen delar ett ShedLock-lås, som förlängs med `KeepAliveLockProvider` så länge
    republish pågår. Republish medan låset hålls ger 409, och med RabbitMQ avslaget svarar den 503.
  - Driftsättningen sker i två steg. Först körs jämförelsen med publiceringen avslagen, så att antalet ändringar per
    natt kan mätas. Sedan slås publiceringen på, och republish körs en gång.
- **Detaljer:** PDF:erna skickas aldrig och finns kvar i invoice-cache. invoice-cache lämnar ut en enskild faktura med
  `GET /{municipalityId}/invoices?invoiceNumbers={objectId}`, med belopp, datum, status och OCR-nummer, och frontend
  hämtar detaljerna där.
- **Dataskydd:** Inget publiceras i produktion innan dataskyddsombudet har svarat om fakturor till privatpersoner och
  enskilda firmor ([§13.1] fråga 10, [§13.2]).

[§3.1]: 03-meddelanden.md#31-krav-på-det-gemensamma-formatet
[§3.4]: 03-meddelanden.md#34-versionsmatrisen
[§3.7]: 03-meddelanden.md#37-felhantering
[§5.2]: 05-synlighet-och-kunddata.md#52-namn-och-adress
[§5.3]: 05-synlighet-och-kunddata.md#53-kunder-kontaktpersoner-och-kontaktuppgifter
[§5.4]: 05-synlighet-och-kunddata.md#54-skyddad-identitet
[§11.1]: #111-gemensamt-för-alla-publicerare
[§13.1]: 13-risker-och-oppna-fragor.md#131-öppna-frågor
[beslut 20]: 00-beslutslogg.md#beslut-20-transaktionell-outbox-hos-varje-publicerare
[beslut 23]: 00-beslutslogg.md#beslut-23-contract-och-party-assets-publicerar-utan-namespace
[beslut 26]: 00-beslutslogg.md#beslut-26-supportmanagement-publicerar-inte-utkast
[beslut 37]: 00-beslutslogg.md#beslut-37-casedata-publicerar-bara-sbk_mex-tills-vidare
[beslut 49]: 00-beslutslogg.md#beslut-49-contract-publicerar-bara-avtalsparter
[§13.3]: 13-risker-och-oppna-fragor.md#133-risker
[beslut 50]: 00-beslutslogg.md#beslut-50-party-assets-publicerar-bara-asset-typer-på-en-vitlista
[beslut 51]: 00-beslutslogg.md#beslut-51-namespaces-med-åtkomstkontroll-i-sm-publiceras-inte
[beslut 55]: 00-beslutslogg.md#beslut-55-kommunikation-i-sm-publiceras-inte
[§3.3]: 03-meddelanden.md#33-flödet-genom-tjänsten
[beslut 67]: 00-beslutslogg.md#beslut-67-utkast-publiceras-inte-i-party-assets-och-contract
[beslut 33]: 00-beslutslogg.md#beslut-33-partsrollerna-sätts-via-rest-vid-driftsättning
[§5.6]: 05-synlighet-och-kunddata.md#56-kontaktinställningar
[beslut 71]: 00-beslutslogg.md#beslut-71-kontaktinställningarna-sparas-för-alla-med-partyid
[beslut 74]: 00-beslutslogg.md#beslut-74-en-radering-publiceras-alltid
[beslut 76]: 00-beslutslogg.md#beslut-76-meddelandeformatet-definieras-i-ett-asyncapi-dokument
[§3.5]: 03-meddelanden.md#35-tillämpning
[§2]: 02-principer.md
[§11.7]: #117-byggr-via-byggr-integrator-errand-källan-byggr
[§13.2]: 13-risker-och-oppna-fragor.md#132-förutsättningar-före-driftsättning
[beslut 81]: 00-beslutslogg.md#beslut-81-byggr-integrator-publicerar-byggrs-ärenden
[beslut 82]: 00-beslutslogg.md#beslut-82-byggr-integrator-slår-upp-partyid-via-api-service-party
[beslut 83]: 00-beslutslogg.md#beslut-83-byggr-integrator-skickar-bara-intressenter-med-roller-på-en-vitlista
[beslut 84]: 00-beslutslogg.md#beslut-84-byggr-integrator-publicerar-bara-ärendetyper-på-en-vitlista
[beslut 85]: 00-beslutslogg.md#beslut-85-byggr-publicerar-med-namespacet-sbk_building_permit
[beslut 86]: 00-beslutslogg.md#beslut-86-byggrs-sourcemodified-är-ärendets-datum
[beslut 87]: 00-beslutslogg.md#beslut-87-byggr-integrators-outbox-avviker-från-111
[beslut 88]: 00-beslutslogg.md#beslut-88-byggr-ärenden-visas-utan-detaljer-tills-vidare
[§3.2]: 03-meddelanden.md#32-topologi
[§7.1]: 07-integrationer.md#71-uppslag-av-partyid
[beslut 89]: 00-beslutslogg.md#beslut-89-byggr-integrators-sync-tar-fram-aktiviteter-som-det-schemalagda-jobbet
[§6.2]: 06-rest-api.md#62-kundsökning-opensearch
[§11.8]: #118-invoice-cache-invoice
[beslut 54]: 00-beslutslogg.md#beslut-54-enskilda-firmor-kontrolleras-mot-folkbokföringen
[beslut 104]: 00-beslutslogg.md#beslut-104-invoice-cache-publicerar-raindances-kundfakturor
[beslut 105]: 00-beslutslogg.md#beslut-105-invoice-cache-hittar-ändringarna-med-en-hash-över-hela-fönstret
[beslut 106]: 00-beslutslogg.md#beslut-106-fakturornas-historik-sparas-i-invoice-cache
[beslut 107]: 00-beslutslogg.md#beslut-107-invoice-caches-outbox-avviker-från-111
[beslut 108]: 00-beslutslogg.md#beslut-108-invoice-cache-slår-upp-partyid-och-skickar-kunden-utan-namn-och-adress
[beslut 109]: 00-beslutslogg.md#beslut-109-invoice-caches-sourcemodified-är-tidpunkten-då-ändringen-upptäcks
[beslut 110]: 00-beslutslogg.md#beslut-110-fakturor-till-kunder-med-adresskydd-publiceras-inte
[beslut 111]: 00-beslutslogg.md#beslut-111-fakturanumret-är-fakturans-nyckel-och-r2-går-före-rk
[beslut 115]: 00-beslutslogg.md#beslut-115-relayn-avbryter-körningen-vid-första-misslyckade-publicering
[§12.2]: 12-drift.md#122-larm-för-oklassade-partsroller
[beslut 117]: 00-beslutslogg.md#beslut-117-en-källa-pausas-med-en-brytare-för-relayn
[beslut 120]: 00-beslutslogg.md#beslut-120-outboxens-klasser-och-inställningar-heter-lika-hos-alla-publicerare
[§8.1]: 08-teknisk-logg.md#81-utfall-i-den-tekniska-loggen
[beslut 124]: 00-beslutslogg.md#beslut-124-begränsade-ärenden-i-sm-publiceras-maskerade

