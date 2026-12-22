# 6. REST-API

Del av [arkitekturen för party-overview](README.md).

Alla sökvägar validerar med `@ValidMunicipalityId` och `@ValidUuid`. Ingen sökväg har namespace ([§5.1]):

- Vid läsning är `namespace` en valfri query-parameter som kan anges flera gånger, t.ex. `?namespace=A&namespace=B`.
  Utan den returneras allt. Med den returneras de angivna namespacena och det som saknar namespace. Det gäller
  kunden, uppslaget, sökningen, engagemangen, noteringarna, kontaktpersonerna och etiketterna. `?namespace=` utan
  värde räknas som inget filter.
- När en notering, kontaktperson eller etikett skapas är `namespace` ett valfritt fält i kroppen. Saknas det blir den
  global. Namespace går inte att ändra efteråt.
- Fältet i kroppen valideras med `@ValidNamespace(nullable = true)` och varje värde i filtret med `@ValidNamespace`.
  Filtret tar högst 10 värden ([beslut 25b]). Ett ogiltigt värde, eller fler än 10, ger 400.

Listor returneras som `Page<T>` med `@ParameterObject Pageable`, och sidstorleken är högst 100. En sida skrivs ut som
Spring Datas `PagedModel`: `content` med posterna och `page` med `size`, `number`, `totalElements` och `totalPages`
([beslut 98]). Varje lista sorteras till sist på `id`, så att sidorna är stabila när sorteringsnyckeln är lika.
Partsrollerna, kundens etiketter och reindexeringsjobben är undantagen och returneras alltid som hela listor
([beslut 95]). Fel returneras som Problem. `@ValidUuid` sätts inte på id-fält som är READ_ONLY.

API-designen följer REST på nivå 2 i Richardsons modell ([beslut 99]):

- En resurs heter som ett substantiv i plural och nås på en egen URI. En resurs som går att ersätta eller radera går
  också att läsa på samma URI.
- `GET` läser, `POST` skapar en ny resurs i en samling och svarar 201 med `Location`, `PUT` ersätter eller lägger till
  resursen på URI:n och är idempotent, `PATCH` ändrar delar av den och `DELETE` raderar den. Ett jobb som körs
  asynkront är en egen resurs, och `POST` svarar 202 med `Location` till jobbet.
- Undantagen är uppslaget och sökningarna, som är `POST` med frågan i kroppen och svarar 200 ([beslut 46]), och
  kommunens `DELETE /{municipalityId}/technical-log?createdBefore=`. Den gallrar kommunens logg efter ålder och har
  ingen `GET`, eftersom loggen läses per kund ([beslut 99]).
- Svaren har inga länkar till andra resurser.

Varje fält i en kropp valideras mot sin kolumn i [§4.3]: ett obligatoriskt fält med `@NotBlank` eller `@NotNull`, och
en sträng med `@Size` efter kolumnens längd, t.ex. 16 tecken för `postalCode` och 255 för adressens övriga fält och för
en kanals värde. Ett saknat eller för långt värde ger därför 400 och aldrig ett databasfel.

`PATCH` tar en JSON Merge Patch enligt RFC 7396, med `Content-Type: application/merge-patch+json` ([beslut 100]). En
annan typ ger 415. Ett fält som saknas i kroppen lämnas orört, `null` tömmer fältet, ett objekt slås ihop fält för fält
med det sparade och en lista ersätter den sparade. Fält som inte går att ändra, som `namespace`, ignoreras. Resultatet
valideras som en kropp till `POST`, så `null` på ett obligatoriskt fält ger 400.

`X-Sent-By` krävs för alla anrop som ändrar något: noteringar och kontaktpersoner (`POST`, `PATCH`, `DELETE`),
noteringarnas bilagor, etiketter (`POST`, `DELETE`), kundens etiketter (`PUT`, `DELETE`), kundradering, radering av
den tekniska loggen, partsrollerna och nya reindexeringsjobb. Läsningar kräver den inte, inte heller uppslaget,
sökningen och etikettförslagen, som är `POST` bara för att hålla numret och texten borta från URL:en ([beslut 46]).

Headern läses med dept44:s `Identifier`, och formatet är `<värde>; type=<typ>`, t.ex. `joe01doe; type=adAccount`. Ett
ändrande anrop ger 400 om headern saknas, om den inte går att tolka, t.ex. för att `type=` saknas, eller om värdet är
längre än 255 tecken. Det tolkade värdet, `Identifier.getValue()`, sparas som `created_by` och `modified_by` på
noteringar och kontaktpersoner från REST, som `created_by` på noteringarnas bilagor, partsroller, etiketter och kundens
etiketter, och som `performed_by` i historiken och den tekniska loggen ([§4.3]). Vid radering av den tekniska loggen
skrivs det till applikationsloggen ([§8.2]). `parse` tar bort alla blanksteg, så `Anna Berg; type=custom` sparas som
`AnnaBerg`, och en okänd typ, också en med fel skiftläge, blir `CUSTOM`.

Headern är en del av API:t. Varje ändrande endpoint tar emot den med `@RequestHeader` och ett exempel i `@Parameter`,
så att OpenAPI-dokumentet visar att den krävs. Resursen hämtar sedan det tolkade värdet med `SentByUtil` ([§9]).

## 6.1 Endpoints

|                                     Metod och sökväg                                     |                                                                                                                                                                                         Beskrivning                                                                                                                                                                                          |                                                                                                                         Svar                                                                                                                         |
|------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `GET /{municipalityId}/customers/{partyId}?namespace=`                                   | Kunden, med sina egna kontaktuppgifter, kontaktpersoner och etiketter enligt filtret, men inget från engagemangen ([§5.1], [§5.3], [§5.7])                                                                                                                                                                                                                                                   | 200, 400, 404                                                                                                                                                                                                                                        |
| `POST /{municipalityId}/customers/lookup?namespace=`                                     | Slår upp en kund på personnummer eller organisationsnummer. Kropp: `legalId` och `partyType`. Numret mappas till partyId via Citizen eller LegalEntity ([§7.1]) och kastas sedan. Svaret är detsamma som för `GET` på kunden.                                                                                                                                                                | 200, 400, 404, 502, 503                                                                                                                                                                                                                              |
| `POST /{municipalityId}/customers/search?namespace=`                                     | Fritextsökning bland kunderna, i kontaktuppgifter och noteringar enligt filtret. Kropp: `query` och `partyType` ([§6.2]).                                                                                                                                                                                                                                                                    | 200, 400, 503, 504                                                                                                                                                                                                                                   |
| `POST /search/reindex-jobs`                                                              | Startar ett jobb som bygger om sökindexet från databasen, asynkront ([§6.2]). Ingen kropp. `createdBy` sätts från `X-Sent-By`.                                                                                                                                                                                                                                                               | 202 med Location och jobbet, 400, 409 när en ombyggnad redan pågår, 503                                                                                                                                                                              |
| `GET /search/reindex-jobs`                                                               | De sparade jobben, det senaste först ([§6.2])                                                                                                                                                                                                                                                                                                                                                | 200                                                                                                                                                                                                                                                  |
| `GET /search/reindex-jobs/{jobId}`                                                       | Ett jobb, med `status`, `created`, `createdBy` och `finished` ([§6.2])                                                                                                                                                                                                                                                                                                                       | 200, 400, 404                                                                                                                                                                                                                                        |
| `GET /{municipalityId}/customers/{partyId}/engagements?namespace=&objectType=`           | Engagemang, vart och ett med kundens kontaktuppgifter och kontaktpersonerna i sitt objekt ([§5.3]). Filter `namespace` och `objectType`, där `?objectType=` utan värde räknas som inget filter. Sorteras förvalt på `sourceModified,desc`.                                                                                                                                                   | 200, 400, 404                                                                                                                                                                                                                                        |
| `GET /{municipalityId}/customers/{partyId}/workplaces`                                   | Företagets arbetsställen, med huvudarbetsstället först och sedan efter namn ([§5.5]). En kund utan profil ger en tom sida.                                                                                                                                                                                                                                                                   | 200, 400, 404                                                                                                                                                                                                                                        |
| `GET /{municipalityId}/customers/{partyId}/engagements/{engagementId}`                   | Ett engagemang, med kundens kontaktuppgifter och kontaktpersonerna i sitt objekt                                                                                                                                                                                                                                                                                                             | 200, 400, 404                                                                                                                                                                                                                                        |
| `GET /{municipalityId}/customers/{partyId}/engagements/{engagementId}/history`           | Historik, förvalt `occurred,desc`. Ett engagemang med `restricted = true` ger en tom sida ([beslut 124]).                                                                                                                                                                                                                                                                                    | 200, 400, 404                                                                                                                                                                                                                                        |
| `GET /{municipalityId}/customers/{partyId}/notes?namespace=`                             | Kundens noteringar enligt filtret, förvalt `created,desc`                                                                                                                                                                                                                                                                                                                                    | 200, 400, 404                                                                                                                                                                                                                                        |
| `POST /{municipalityId}/customers/{partyId}/notes`                                       | Skapar en notering och vid behov kunden ([§7.2]). Kropp: `namespace` (valfritt, saknas det blir noteringen global), `subject` högst 255 tecken och `body` (krav) högst 10 000 ([beslut 78]). `createdBy` sätts från `X-Sent-By`.                                                                                                                                                             | 201 med Location, 400, 404 om parten är okänd, 502 om Citizen eller LegalEntity avvisar anropet, 503 om partytypen inte går att avgöra                                                                                                               |
| `GET /{municipalityId}/customers/{partyId}/notes/{noteId}`                               | En notering, med versionen som `ETag`                                                                                                                                                                                                                                                                                                                                                        | 200, 400, 404                                                                                                                                                                                                                                        |
| `PATCH /{municipalityId}/customers/{partyId}/notes/{noteId}`                             | Ändrar `subject` eller `body` med en JSON Merge Patch ([§6]). Namespace går inte att ändra. `modifiedBy` sätts från `X-Sent-By`. Kräver `If-Match` ([beslut 61]).                                                                                                                                                                                                                            | 200, 400, 404, 412, 415, 428                                                                                                                                                                                                                         |
| `DELETE /{municipalityId}/customers/{partyId}/notes/{noteId}`                            | Raderar noteringen med dess bilagor och historik. Har kunden sedan inget annat kvar raderas kunden och personens kontaktrader hos andra kunder ([§3.6]). Kräver `If-Match`.                                                                                                                                                                                                                  | 204, 400, 404, 412, 428                                                                                                                                                                                                                              |
| `GET /{municipalityId}/customers/{partyId}/notes/{noteId}/history`                       | Noteringens historik, förvalt `occurred,desc`                                                                                                                                                                                                                                                                                                                                                | 200, 400, 404                                                                                                                                                                                                                                        |
| `POST /{municipalityId}/customers/{partyId}/notes/{noteId}/attachments`                  | Lägger till en bilaga på noteringen ([beslut 79]). Kroppen är `multipart/form-data` med filen i delen `file`. `createdBy` sätts från `X-Sent-By`. Skapar aldrig kunden.                                                                                                                                                                                                                      | 201 med Location, 400, 404, 413 när filen är större än 50 MB, 503 när minnet för filer inte räcker                                                                                                                                                   |
| `GET /{municipalityId}/customers/{partyId}/notes/{noteId}/attachments/{attachmentId}`    | Bilagans innehåll, som nedladdning                                                                                                                                                                                                                                                                                                                                                           | 200, 400, 404, 503 när minnet för filer inte räcker                                                                                                                                                                                                  |
| `DELETE /{municipalityId}/customers/{partyId}/notes/{noteId}/attachments/{attachmentId}` | Raderar bilagan                                                                                                                                                                                                                                                                                                                                                                              | 204, 400, 404                                                                                                                                                                                                                                        |
| `GET /{municipalityId}/customers/{partyId}/contact-persons?namespace=`                   | Kundens kontaktpersoner som har lagts till via REST, enligt filtret ([§5.3]). Sorteras förvalt på `name,asc`.                                                                                                                                                                                                                                                                                | 200, 400, 404                                                                                                                                                                                                                                        |
| `POST /{municipalityId}/customers/{partyId}/contact-persons`                             | Lägger till en kontaktperson, och vid behov kunden ([§5.3], [§7.2]). Kropp: `namespace` (valfritt, saknas det blir kontaktpersonen global), `name` (krav, högst 255 tecken), `role` (högst 64), `contactChannels[]` (högst 10, varje värde krav och högst 255 tecken), `address`, och `partyId` eller `legalId`, med `partyType` när något av dem anges. `createdBy` sätts från `X-Sent-By`. | 201 med Location, 400, också när LegalEntity inte känner ett angivet partyId med `ENTERPRISE`, 404 om kundens part är okänd, 503 om partytypen, kontaktpersonens partyId, om ett företag är en enskild firma eller firmans ägare inte går att avgöra |
| `GET /{municipalityId}/customers/{partyId}/contact-persons/{contactPersonId}`            | En kontaktperson som har lagts till via REST, med versionen som `ETag`                                                                                                                                                                                                                                                                                                                       | 200, 400, 404                                                                                                                                                                                                                                        |
| `PATCH /{municipalityId}/customers/{partyId}/contact-persons/{contactPersonId}`          | Ändrar `name`, `role`, `contactChannels[]` eller `address` med en JSON Merge Patch ([§6]). Namespace och vem kontaktpersonen är går inte att ändra. `modifiedBy` sätts från `X-Sent-By`. Kräver `If-Match`.                                                                                                                                                                                  | 200, 400, 404, 412, 415, 428                                                                                                                                                                                                                         |
| `DELETE /{municipalityId}/customers/{partyId}/contact-persons/{contactPersonId}`         | Raderar kontaktpersonen. Har kunden sedan inget annat kvar raderas den ([§3.6]). Kräver `If-Match`.                                                                                                                                                                                                                                                                                          | 204, 400, 404, 412, 428                                                                                                                                                                                                                              |
| `GET /{municipalityId}/customers/{partyId}/labels?namespace=`                            | Kundens etiketter enligt filtret, sorterade på namn ([§5.7])                                                                                                                                                                                                                                                                                                                                 | 200, 400, 404                                                                                                                                                                                                                                        |
| `GET /{municipalityId}/customers/{partyId}/labels/{labelId}`                             | En etikett som kunden har, med när och av vem den lades på kunden                                                                                                                                                                                                                                                                                                                            | 200, 400, 404                                                                                                                                                                                                                                        |
| `PUT /{municipalityId}/customers/{partyId}/labels/{labelId}`                             | Lägger etiketten på kunden ([§5.7]). Ingen kropp. Har kunden redan etiketten ändras ingenting. `createdBy` sätts från `X-Sent-By`. Skapar aldrig kunden.                                                                                                                                                                                                                                     | 201 med Location, 204 när kunden redan har etiketten, 400, 404 när kunden eller etiketten saknas, 409 när kunden redan har 50 etiketter                                                                                                              |
| `DELETE /{municipalityId}/customers/{partyId}/labels/{labelId}`                          | Tar bort etiketten från kunden. Etiketten finns kvar i katalogen.                                                                                                                                                                                                                                                                                                                            | 204, 400, 404                                                                                                                                                                                                                                        |
| `DELETE /{municipalityId}/customers/{partyId}`                                           | Raderar kunden med allt den äger och loggar `CUSTOMER_DELETED`. Raderar också personens kontaktrader hos andra kunder, även de som har lagts till via REST och även när personen bara är kontaktperson, och loggar `CONTACT_REMOVED` för de kunderna ([§5.3]). Raderar personens kontaktinställning ([§5.6]), men inte de enskilda firmor som personen äger ([§3.6]).                        | 204, 400, 404 när varken kund, kontaktrader eller kontaktinställning finns                                                                                                                                                                           |
| `GET /{municipalityId}/customers/{partyId}/technical-log`                                | Den tekniska loggen, förvalt `created,desc`. Fungerar även efter radering.                                                                                                                                                                                                                                                                                                                   | 200, 400                                                                                                                                                                                                                                             |
| `DELETE /{municipalityId}/customers/{partyId}/technical-log?createdBefore=`              | Raderar partens rader i den tekniska loggen, med `createdBefore` bara de som är äldre. `createdBefore` är valfri, men får inte vara tom eller ligga i framtiden. Fungerar även efter radering. Raderingen loggas i applikationsloggen ([§8.2]).                                                                                                                                              | 204, 400                                                                                                                                                                                                                                             |
| `DELETE /{municipalityId}/technical-log?createdBefore=`                                  | Raderar kommunens rader i den tekniska loggen som är äldre än `createdBefore`, som krävs och inte får ligga i framtiden. Raderingen loggas i applikationsloggen ([§8.2]).                                                                                                                                                                                                                    | 204, 400                                                                                                                                                                                                                                             |
| `GET /{municipalityId}/party-roles`                                                      | Alla partsroller i kommunen, som en lista med `source` och `roles[]` för varje källa som har roller ([beslut 95]). En roll som har förekommit i ett meddelande utan att vara klassad har `UNCLASSIFIED` ([§5.3]).                                                                                                                                                                            | 200, 400                                                                                                                                                                                                                                             |
| `GET /{municipalityId}/party-roles/{source}`                                             | Källans roller, i samma form som kroppen till `PUT` och i samma ordning som i listan ([beslut 95]). En källa i `integration.sources` utan roller ger en tom lista.                                                                                                                                                                                                                           | 200, 400, 404 när källan varken finns i `integration.sources` eller har roller                                                                                                                                                                       |
| `PUT /{municipalityId}/party-roles/{source}`                                             | Ersätter källans roller, också de med `UNCLASSIFIED`. Kropp: högst 10 000 roller med `namespace` (valfritt, saknas det gäller rollen källans alla namespaces), `role` (krav, högst 64 tecken, trimmas, och `""` klassar parter utan roller) och `classification` (krav, `CUSTOMER`, `CONTACT_PERSON` eller `IGNORED`). En okänd källa ger 400, utom med en tom lista ([§12.2]).              | 204, 400                                                                                                                                                                                                                                             |
| `GET /{municipalityId}/labels?namespace=`                                                | Kommunens etiketter enligt filtret ([§5.7]). Sorteras förvalt på `name,asc`.                                                                                                                                                                                                                                                                                                                 | 200, 400                                                                                                                                                                                                                                             |
| `POST /{municipalityId}/labels/search?namespace=`                                        | Förslag medan användaren skriver ([§5.7]). Kropp: `query` (krav, högst 64 tecken). Ger etiketterna enligt filtret vars namn innehåller texten, utan hänsyn till stora och små bokstäver, sorterade på `name,asc`.                                                                                                                                                                            | 200, 400                                                                                                                                                                                                                                             |
| `POST /{municipalityId}/labels`                                                          | Skapar en etikett. Kropp: `namespace` (valfritt, saknas det blir etiketten global) och `name`. Finns en etikett med samma namn i samma namespace blir svaret 303 See Other till den. `createdBy` sätts från `X-Sent-By`.                                                                                                                                                                     | 201 med Location, 303 med Location till den befintliga, 400                                                                                                                                                                                          |
| `GET /{municipalityId}/labels/{labelId}`                                                 | En etikett                                                                                                                                                                                                                                                                                                                                                                                   | 200, 400, 404                                                                                                                                                                                                                                        |
| `DELETE /{municipalityId}/labels/{labelId}`                                              | Raderar etiketten och tar bort den från alla kunder ([§5.7])                                                                                                                                                                                                                                                                                                                                 | 204, 400, 404                                                                                                                                                                                                                                        |

- En notering, kontaktperson eller ett engagemang som inte tillhör kunden i sökvägen ger 404. De hämtas med sitt id
  oavsett namespace. Bara kontaktpersoner som har lagts till via REST har ett id. En bilaga som inte tillhör noteringen
  i sökvägen ger också 404.
- Bilagor ([beslut 79]):
  - Filen tas emot som `multipart/form-data` i delen `file`. Bara den sista delen av filnamnets sökväg sparas. En tom
    fil, en fil utan namn och ett namn som är längre än 255 tecken eller har ett kontrolltecken ger 400.
  - En fil som är större än 50 MB ger 413 ([§12]). En notering som redan har tio bilagor ger 400.
  - `mimeType` är delens `Content-Type`, eller `application/octet-stream` när den saknas. Alla filtyper tas emot.
  - `GET` på bilagan svarar med den sparade typen som `Content-Type`, med `Content-Length`, med
    `Content-Disposition: attachment` och filnamnet kodat enligt RFC 6266 (`filename*`), och med
    `X-Content-Type-Options: nosniff`. Webbläsaren laddar då alltid ned filen och visar den aldrig.
  - Filen ligger i minnet medan den skrivs till och läses från databasen. Minnet för alla filer som hanteras samtidigt
    begränsas av `note-attachment.memory-budget` ([§12]). Minnet reserveras innan kunden låses, och räcker det inte inom
    `note-attachment.memory-wait` blir svaret 503 med `Retry-After`.
  - `POST` och `DELETE` låser kunden med `FOR UPDATE` och läser sedan noteringen, som när noteringen ändras ([§3.6]).
    Saknas kunden eller noteringen blir svaret 404. En bilaga ändrar inte noteringens version, så `If-Match` behövs
    inte.
  - Noteringens historik får `ATTACHMENT_ADDED` eller `ATTACHMENT_DELETED`, med filnamnet som `description`.
- En etikett som inte finns i kommunen i sökvägen ger 404 för `GET` och `DELETE`, också när den finns i en annan
  kommun.
- `PUT` på en av kundens etiketter ger 404 när etiketten inte finns i kommunen, och 409 när kunden redan har 50 andra
  etiketter. Problem-detail säger vilket fel det är. `GET` och `DELETE` på en etikett som kunden inte har ger 404
  ([§5.7]).
- Namnet på en ny etikett trimmas och ska sedan vara 1–64 tecken utan kontrolltecken. Annars blir svaret 400.
- Ett `legalId` för en kontaktperson tas bara i kroppen, mappas till partyId och sparas aldrig ([§7.1]). Finns numret
  inte blir svaret 400, och Problem-detail innehåller aldrig numret.
- `PATCH` och `DELETE` på en notering eller en kontaktperson kräver `If-Match` med dess `ETag` ([beslut 61]):
  - `ETag` är versionen som en stark ETag inom citattecken, t.ex. `"3"`. `GET`, `POST` och `PATCH` returnerar den, och
    `PATCH` returnerar versionen efter ändringen, så servicen flushar innan svaret byggs.
  - `If-Match` kan ha flera ETags, och det räcker att en stämmer. Värdet jämförs också när det kommer som svag ETag
    (`W/"3"`), eftersom en proxy kan göra om en stark ETag till svag.
  - Headern deklareras som valfri i controllern. Saknas den, eller är den `*`, blir svaret 428. Stämmer ingen ETag med
    den sparade versionen, eller går värdet inte att tolka, blir svaret 412.
  - Kunden låses först och noteringen eller kontaktpersonen läses sedan ([§3.6]), så av två samtidiga ändringar med
    samma version lyckas bara den ena. Ett versionsvillkor som ändå inte håller vid flush ger 412, både som JPA:s
    `OptimisticLockException` och som Springs `OptimisticLockingFailureException`.
  - OpenAPI-specen beskriver `If-Match` och `ETag`.
- `PATCH` följer [§6]:
  - Ett valfritt fält, som en noterings `subject` eller en kontaktpersons `role`, töms med `null`.
  - Ett obligatoriskt fält, som `name` och `body`, kan inte tömmas, och både `null` och en tom sträng ger 400.
  - En `PATCH` på en notering som inte ändrar något ger ingen ny version, ingen historik och ingen rad i den tekniska
    loggen. Svaret är 200 med samma `ETag`.
  - `address` slås ihop med kontaktpersonens sparade adress, så `{"address": {"street": null}}` tömmer bara gatan.
    `"address": null` tar bort adressen, och en adress där alla fält blir tomma tas också bort.
  - `contactChannels` ersätts som en hel lista.
- `PUT` på partsrollerna ger 400 för en post utan `role` ([beslut 95]) och när samma roll står två gånger med samma
  namespace, också när rollerna eller namespacena bara skiljer sig i skiftläge ([§5.3]).
- Källan i sökvägen till partsrollerna följer samma mönster som namnen i `integration.sources` ([§12]): versaler A–Z,
  siffror och understreck, högst 64 tecken och en versal först. Ett annat namn ger 400 för både `GET` och `PUT`, också
  med en tom lista.
- `DELETE` på kund, på kommunens tekniska logg och på en etikett, och `PUT` på partsrollerna, gäller hela kommunen. De
  finns i samma interna API som resten ([beslut 30]).
- Tillåtna sorteringsfält är `sourceModified` och `sourceCreated` för engagemang, `occurred` för historik, `created` och
  `modified` för noteringar, `name`, `created` och `modified` för kontaktpersoner, `name` och `created` för etiketter
  och `created` för den tekniska loggen. Ett annat fält ger 400. Arbetsställena har en fast ordning: huvudarbetsstället
  först, sedan efter namn, där ett arbetsställe utan namn kommer sist, och sist efter `id`. En sortering i anropet
  ger 400.
- Uppslaget på personnummer tar numret i kroppen och aldrig i URL:en. Om numret inte finns, eller om kunden inte
  finns i party-overview, blir svaret 404. Svarar Citizen eller LegalEntity inte, eller med 5xx, blir svaret 503.
  Avvisar Citizen eller LegalEntity anropet med 4xx, t.ex. för att behörigheten saknas, blir svaret 502. Skälet loggas
  för driften, och problem-detail säger bara vilken integration som avvisade anropet. Problem-detail innehåller aldrig
  numret.
- Responsmodeller:
  - `Customer`: `partyId`, `partyType`, `protectionLevel`, `classified`, `protectedNr`, `name`, `addresses[]`,
    `contactChannels[]`, `contactPersons[]` och `labels[]`, och för ett företag `enterpriseProfile`. `classified` och
    `protectedNr` är Citizens värden ([§5.4]). `contactChannels[]` är kundens egna kontaktuppgifter utanför
    engagemangen, från `CUSTOMER`-meddelanden och ContactSettings ([§5.6]), och `contactPersons[]` är ett företags
    funktionärer och kontaktpersonerna som har lagts till via REST ([§5.3]). `labels[]` är kundens etiketter enligt
    filtret, sorterade på namn ([§5.7]).
  - `Label`: `id`, `namespace`, `name`, `created` och `createdBy`, både i katalogen och för kundens etiketter.
    `namespace` saknas för en global etikett. I katalogen är `created` och `createdBy` när och av vem etiketten
    skapades. I kundens `labels[]` och under `/customers/{partyId}/labels` är de när och av vem den lades på kunden
    (`customer_label`).
  - `Engagement`: `id`, `namespace`, `objectType`, `source`, `objectId`, `reference`, `category`, `title`, `status`,
    `roles[]`, `validFrom`, `validTo`, `sourceCreated`, `sourceModified`, `restricted`, `sensitive`, `protectionLevel`,
    `contactChannels[]` med kundens kontaktuppgifter i objektet och `contactPersons[]` med objektets
    kontaktpersoner, utan `id` och `version` ([§5.3]). `namespace` saknas för ett globalt engagemang.
    `protectionLevel` är kundens nivå, som också gäller kundens uppgifter i engagemanget ([§5.4], [beslut 103]).
    `restricted` och `sensitive` gäller hela objektet ([§4.3]). Är `restricted` sant har engagemanget
    `reference`, `status`, `namespace`, `roles[]` och titeln `Begränsad åtkomst`, men inte `category`, `validFrom`,
    `validTo`, `sourceCreated` eller `sensitive`, och båda kontaktlistorna är tomma. `sourceModified`
    är då inte tidpunkten när objektet senast ändrades i källan ([§3.5], [beslut 124]).
  - `HistoryEntry`: `type`, `description`, `performedBy` (`type` och `value`, som i meddelandet, [§3.1]) och
    `occurred`, för både engagemangets och noteringens historik
  - `TechnicalLogEntry`: `outcome`, `channel`, `source`, `objectType`, `objectId`, `operation`, `sourceVersion`,
    `messageId`, `requestId`, `performedBy`, `protectionLevel` och `created` ([§8.1]). `sourceVersion` saknas på rader
    från ett meddelande med `object.restricted = true`.
  - `Address`: `type`, `careOf`, `street`, `postalCode`, `city` och `country` ([§5.2])
  - `ContactPerson`: `id`, `version`, `namespace`, `name`, `role`, `contactChannels[]`, `address`, `protectionLevel`,
    `classified` och `protectedNr` ([§5.3]). `namespace` saknas för en global kontaktperson. `id` och `version` finns
    bara för en kontaktperson som har lagts till via REST. Den har också `created`, `createdBy`, `modified` och
    `modifiedBy`.
  - `Note`: `id`, `namespace`, `subject`, `body`, `attachments[]`, `version`,
    `created`, `createdBy`, `modified` och `modifiedBy`. `namespace` saknas för en global notering. `attachments[]` är
    sorterad på `created` och sedan `id`.
  - `NoteAttachment`: `id`, `fileName`, `mimeType`, `fileSize` (byte), `created` och `createdBy`
  - `Workplace`: `cfarNumber`, `name`, `mainWorkplace`, `addresses[]`, `phoneNumber`, `protectionLevel`,
    `employeeSize` (`code` och `name`) och `sniCodes[]` ([§5.5]). `protectionLevel` är kundens nivå, som också gäller
    arbetsställets uppgifter. En enskild firmas arbetsställen kan ha ägarens adresser ([§5.4], [beslut 103]).
  - `SniCode`: `code`, `name` och `path[]` ([§5.5]). `path[]` har en nod per nivå, från avdelningen till koden själv,
    med `level`, `code` och `name`. `level` är `SECTION`, `DIVISION`, `GROUP`, `CLASS` eller `SUBCLASS`. `path[]` är
    tom när koden saknas i SNI-trädet. Arbetsställets och företagets `sniCodes[]` har båda formen `SniCode`.
  - `EnterpriseProfile`: `legalForm`, `companyForm`, `registeredOfficeMunicipality`, `registered`, `deregistered`,
    `deregistrationReason`, `proceedings[]`, `employeeSize`, `revenueSize`, `revenueYear`, `workplaceCount`,
    `businessDescription`, `email`, `phoneNumber`, `sniCodes[]` och `fetched` ([§5.5]). Koder med namn, som
    `legalForm` och `employeeSize`, är objekt med `code` och `name`. `sniCodes[]` är företagets framräknade koder i
    ordning, och `proceedings[]` har `code`, `name` och `started`. Profilen saknas för en privatkund och för ett
    företag som ännu inte har någon profil.
  - `SourcePartyRoles`: `source` och `roles[]`, med en `PartyRole` per roll. Källorna är sorterade på namn, och
    `roles[]` på namespace, med rollerna utan namespace först, och sedan på roll.
  - `PartyRole`: `namespace`, `role` och `classification`, både i svaret och i kroppen till `PUT`. `namespace` saknas
    för en roll som gäller källans alla namespaces.
  - `CustomerSearchHit` ([§6.2])
  - `ReindexJob`: `id`, `status`, `created`, `createdBy` och `finished` ([§6.2]). `finished` saknas medan jobbet pågår.

  `openapi.yaml` regenereras och verifieras av `OpenApiSpecificationIT`.

## 6.2 Kundsökning (OpenSearch)

Lösningen följer SupportManagement med två skillnader: indexeringen går via en kö ([beslut 25]), och frågespråket är
begränsat ([beslut 25b]). Förebilder i SM finns i `integration/db/search/` och `service/search/` på `origin/main`.

**Beroenden och konfiguration**

- `hibernate-search-mapper-orm` och `hibernate-search-backend-elasticsearch` (8.4.2.Final) mot OpenSearch.
  Testberoendet är `opensearch-testcontainers`. dept44 har inget eget stöd för OpenSearch.
- Konfigurationen ligger under `spring.jpa.properties.hibernate.search` som i SM, med två undantag:
  - `indexing.listeners.enabled: false`
  - `schema_management.strategy: none`
- Som i SM är versionen låst (`backend.version: opensearch:3.6`, `backend.version_check.enabled: false`). Annars frågar
  Hibernate Search klustret vid start, och då startar inte tjänsten, varken REST eller lyssnarna, när sökningen är
  påslagen och OpenSearch inte svarar.
- Klientens tidsgränser sätts uttryckligen ([§12]), så att en OpenSearch som hänger inte håller relayn kvar.
- Adressen sätts per miljö i konfigurationen. Sökningen är avstängd som standard.
- Varje miljö har en egen OpenSearch-container, som SupportManagement, tills ett riktigt kluster finns ([beslut 38],
  T2). Den nås på port 9200 utan inloggning. Containern har
  `indices.query.bool.max_clause_count: 4096` ([beslut 25b]) och `action.auto_create_index: false`, så att OpenSearch
  inte skapar ett index själv när ett dokument skrivs till ett index som saknas. Testcontainern har samma värden. Ett
  riktigt kluster med inloggning får användare och lösenord via sealed secrets.
- Indexet heter `customer` och innehåller alla kommuner, med `municipalityId` som filter.

**Indexmodell**

`@Indexed` sitter på `CustomerEntity`, och en `CustomerDocumentBinder` (TypeBinder) bygger dokumentet. Bindaren läser
kundens adresser, kontakter, engagemang, noteringar, etiketter och företagsprofil genom sessionen, deduplicerade och
grupperade per namespace. Det sker med projektioner, utan att hela entiteter laddas, så `customer` behöver ingen
kollektion ([§4.2]). Grupperingen är en ren funktion som går att enhetstesta.

|                        Fält                        |                                                                                                                                                                                                                                                        Mappning                                                                                                                                                                                                                                                        |
|----------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `id`                                               | keyword, sorterbar: kundens id, som är sista sorteringsnyckel                                                                                                                                                                                                                                                                                                                                                                                                                                                          |
| `municipalityId`, `partyType`                      | keyword, filter                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        |
| `protectionLevel`                                  | keyword, projicerbar                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                   |
| `name`                                             | text (`text_sv`: standard, lowercase och light_swedish), plus `name_sort` som keyword med normalizern `name_sort`: gemener, och en teckenmappning som sorterar å, ä och ö efter z, i den ordningen                                                                                                                                                                                                                                                                                                                     |
| `careOf`, `street`, `postalCode`, `city`           | text (`text_sv`), från alla kundens adresser                                                                                                                                                                                                                                                                                                                                                                                                                                                                           |
| `contacts_global`, `contacts_ns_<namespace>`       | text via fieldTemplate: kundens egna kanalvärden och kontaktpersonernas namn, adresser och kanalvärden, högst 500 värden per fält. Först kommer kundens egna värden, från `CUSTOMER`-meddelanden och ContactSettings, sedan funktionärerna och kontaktpersonerna från REST och sist engagemangens kontaktrader, och inom varje grupp de senast ändrade först. Kontaktpersonerna på ett engagemang hamnar i engagemangets namespace, och de från REST i sitt eget. Den som saknar namespace hamnar i `contacts_global`. |
| `business`                                         | text (`text_sv`): företagsprofilens SNI-namn och verksamhetsbeskrivning ([§5.5]). Kodernas egna namn, inte sökvägens.                                                                                                                                                                                                                                                                                                                                                                                                  |
| `workplaces`                                       | text (`text_sv`): arbetsställenas namn och adresser, högst 500 värden, med huvudarbetsstället först och sedan de största ([§5.5])                                                                                                                                                                                                                                                                                                                                                                                      |
| `phones_global`, `phones_ns_<namespace>`           | keyword med normalizern `phone` (`+46` och `0046`, också med en nolla efter som i `+46 (0)70`, blir `0`, och allt utom siffror tas bort), bara kanaler av typen `PHONE`, och i `phones_global` även företagets, arbetsställenas och kontaktinställningarnas telefonnummer, högst 500 per fält. Ordningen är densamma som för kontakterna, med företagets nummer bland kundens egna och arbetsställenas sist. Ett värde utan siffror indexeras inte.                                                                    |
| `references_global`, `references_ns_<namespace>`   | keyword med `lowercase_normalizer` via fieldTemplate: engagemangens `reference` och `objectId`, alla. Engagemang utan namespace hamnar i `references_global`.                                                                                                                                                                                                                                                                                                                                                          |
| `engagements_global`, `engagements_ns_<namespace>` | text (`text_sv`) via fieldTemplate: engagemangens titel och kategori, de 1 000 senast ändrade per fält. Engagemang utan namespace hamnar i `engagements_global`.                                                                                                                                                                                                                                                                                                                                                       |
| `notes_global`, `notes_ns_<namespace>`             | text (`text_sv`) via fieldTemplate: noteringarnas ämne och text, de 200 senaste per fält. Noteringar utan namespace hamnar i `notes_global`. Bilagor indexeras inte.                                                                                                                                                                                                                                                                                                                                                   |
| `labels_global`, `labels_ns_<namespace>`           | text (`text_sv`) via fieldTemplate: namnen på kundens etiketter, alla, eftersom en kund har högst 50 ([§5.7]). Etiketter utan namespace hamnar i `labels_global`.                                                                                                                                                                                                                                                                                                                                                      |

- Namespace i fältnamnet skrivs med gemener. Det är säkert, eftersom `@ValidNamespace` bara tillåter `[\w-]{2,32}`.
- Engagemang, kontaktuppgifter, noteringar och etiketter söks i de globala fälten och i de namespaces som filtret
  anger, eller i alla namespaces när filtret saknas. Sökningen följer samma filter som listorna ([§5.1]).
- En skyddad kund indexeras som andra kunder ([beslut 39]). Skyddade kontaktpersoner indexeras också, och träffen
  visar dem med `hasProtectedContacts` (se *Svar* nedan).
- Engagemangen i ett objekt med begränsad åtkomst indexeras med titeln `Begränsad åtkomst`, utan kategori och utan
  kontaktrader. Referensen och `objectId` är sökbara som vanligt. Alla objektets kunder markeras när objektet
  begränsas, maskeras på nytt eller hävs, eftersom varje sådant meddelande skriver en rad i den tekniska loggen för dem
  ([§3.5], [beslut 124]).
- Personnummer indexeras aldrig.

**Indexering**

1. *Markering:* kunden markeras i samma transaktion som ändringen. Kundens rad i `search_index_queue` låses med
   `FOR UPDATE`, och finns den får den en högre `version`, `attempts = 0` och `prioritized` satt om markeringen är
   prioriterad. Annars skapas den med `saveAndFlush` och version 0 ([beslut 92]). `created` ändras inte, så kunden
   behåller sin plats i kön ([§4.3]). Det sker varje gång en rad skrivs till den tekniska loggen för kunden, utom
   `STALE_MESSAGE_IGNORED`. Markeringen görs i `TechnicalLogWriter`, så den täcker meddelanden, REST, noteringarna och
   den nattliga skyddskontrollen utan att varje flöde behöver komma ihåg den. Undantaget är en kontaktinställning för en
   person som inte var kund när den tillämpades, som markerar kunden efter commit ([§5.6]).

   En markering från `CONTACT_REMOVED` eller `CUSTOMER_DELETED` sätter `prioritized`, så att uppgifter om en raderad
   person försvinner ur indexet före andra ändringar ([§8.1]).

   Markeringarna samlas per transaktion och skrivs före commit i `customer_id`-ordning. Två transaktioner tar därför
   aldrig köns radlås i olika ordning. Det gäller också kunder som inte är låsta: de vars kontaktrader raderas när en
   person raderas ([§5.3]), och de som förlorar en etikett som raderas ([§5.7]). Övriga kunder är redan låsta
   ([§3.3], [§3.6]). Primärnyckeln gör att det högst finns en rad per kund, även när OpenSearch ligger nere.

2. *Relay:* `SearchIndexRelay` körs direkt efter varje commit som har markerat kunder, och var 10:e sekund som skyddsnät
   ([beslut 40]).

   - Körningen efter commit startas av markeringens transaktionssynkronisering (`afterCommit`). Den görs asynkront och
     hoppas över om relayn redan kör. Den schemalagda körningen tar då hand om resten.
   - Efter en körning som har avbrutits för att OpenSearch eller databasen inte gick att använda hoppar podden över
     körningarna efter commit i `search.relay.pause-after-outage` (förval `PT10S`, schemaläggningens intervall). Det
     är då bara den schemalagda körningen som försöker igen ([beslut 115]).
   - Båda körningarna tar samma ShedLock-lås.
   - En ändring blir sökbar inom någon sekund, eftersom OpenSearchs `refresh_interval` är 1 s.

   Varje körning tar raderna med `attempts < 5` i omgångar om högst `search.relay.batch-size` (förval 500), tills kön
   är tom: först de prioriterade och sedan övriga, de äldsta först i båda. Det görs med två frågor, `prioritized = 1`
   och sedan `prioritized = 0`, så att båda läser `idx_search_index_queue_prioritized_created_attempts` i ordning utan
   filesort och prövar `attempts` i indexet ([§4.3]).
   - Före skrivningen kontrolleras med `HEAD /_alias/customer-write` att indexets skrivnamn finns som alias. Ett index
   som saknas, t.ex. när OpenSearch-podden har startats om, räknas som ett avbrott, så att OpenSearch inte skapar ett
   index med mappningar som gissas fram ur det första dokumentet. Indexet byggs av en reindexering. Ett index som
   ändå har skapats av OpenSearch har skrivnamnet som namn, inte som alias, och räknas också som saknat.
   - I en read-only `TransactionTemplate` med `writeSync`-strategi får kunder som finns `addOrUpdate`, och kunder som
   saknas får `purge`.
   - Efter lyckad skrivning körs `delete … where customer_id = ? and version = ?`. En markering som kom in under tiden
   ligger kvar.
   - Om OpenSearch inte går att nå, eller svarar med timeout, 5xx, 429, `cluster_block_exception` eller
   `index_not_found_exception`, avbryts körningen. Det gäller också när svaret gäller ett enskilt dokument, t.ex. när
   indexet raderas mitt i en omgång. `attempts` ändras inte, och nästa körning försöker igen. Ett avbrott är inget fel
   i dokumenten. När tre schemalagda körningar i rad i samma pod har avbrutits så blir jobbets health-indikator i
   dept44, `search-index-relay`, `RESTRICTED` tills en senare körning i podden går igenom ([beslut 119]).
   - Om OpenSearch avvisar enskilda dokument, t.ex. vid ett mappningsfel, körs omgångens rader en och en. En rad som
   avvisas ensam får `attempts + 1`. Sedan avslutas körningen, så att raden inte försöks igen direkt, och nästa körning
   fortsätter med kön.
   - Ett tillfälligt databasfel, t.ex. `TransientDataAccessException` eller en förlorad anslutning, räknas som ett
   avbrott. Det gäller också Hibernates `TransactionException`, som en rollback ger när anslutningen redan är
   stängd. Andra fel, t.ex. ett undantag när dokumentet byggs, hanteras som ett avvisat dokument, så att en rad som
   alltid felar inte stoppar kön.
   - Körningen avslutas när den har hållit på i `search.relay.maximum-run-time` (förval `PT4M`), en bit under låsets
   `shedlock-lock-at-most-for`, så att två relayer aldrig skriver samtidigt. Skillnaden är den tid som den sista
   omgången har på sig, och tjänsten startar inte om `maximum-run-time` inte är kortare än låsets tid.
   - Körningen avslutas också före nästa skrivning när tråden avbryts. När tjänsten stängs väntar den upp till tio
   sekunder på att relayn efter commit släpper låset.
   - Undantagens meddelanden kan citera dokumentet, så loggen får bara deras typer, HSEARCH-koder, HTTP-status och
   OpenSearchs feltyper.

3. *Larm:* `OpenSearchHealthIndicator` finns när sökningen är påslagen. Den blir `RESTRICTED` ([beslut 119]):

   - när OpenSearch inte svarar, när klustret är rött och när indexet saknas (detaljen `index`)
   - när någon rad i kön har `attempts ≥ 5` (detaljen `queue`)
   - när en rad som relayn ska skriva har väntat längre än `search.relay.unhealthy-after` (förval `PT1H`, detaljen
     `relay`), t.ex. när relayn stannar för att disken är full eller OpenSearch svarar 429 på varje omgång. En
     reindexering håller relayns lås, så en rad som kom medan den körde har bara väntat sedan den slutade. Tiden räknas
     därför från reindexeringens slut, och under en reindexering prövas villkoret inte alls.
   - när den senaste reindexeringen har `FAILED` eller `INTERRUPTED` (detaljen `reindexing`), eftersom indexet då kan
     vara ofullständigt, tills en reindexering får `COMPLETED`
   - när podden inte kunde uppdatera mappningen efter starten (detaljen `mapping`), tills en reindexering som har startats
     senare får `COMPLETED` eller podden startas om och uppdateringen lyckas

   Den blir `DOWN` när kön eller jobben inte går att läsa ur databasen. Detaljerna anger felets typ, aldrig OpenSearchs
   meddelande. Spring Boot Admin larmar som i [§12.1]. Indikatorn ingår inte i `readiness`.

4. *Radering direkt i databasen:* når inte kön ([beslut 25a]). Träffen filtreras bort när den laddas från databasen, och
   dokumentet försvinner vid nästa reindexering. README beskriver att reindexering ska köras efter en sådan radering.

**Reindexering**

`POST /search/reindex-jobs` skapar ett reindexeringsjobb, som asynkront raderar och skapar indexet, tömmer kön och
bygger indexet med MassIndexer, i den ordningen. Svaret är 202 med jobbet i kroppen och `Location` till
`/search/reindex-jobs/{jobId}`.

- Den tar samma ShedLock-lås som relayn, så relayn pausar och kommer ikapp efteråt, och ombyggnaden kan aldrig skriva
  över nyare data. Låset tas med ShedLocks `KeepAliveLockProvider` och `search.reindex.lock-at-most-for` (förval
  `PT5M`), som förlängs så länge ombyggnaden pågår. Dör podden under ombyggnaden släpps låset inom fem minuter, men
  indexet är halvbyggt tills reindexeringen körs igen. README beskriver det.
- Om ett jobb med `RUNNING` har en `heartbeat` som är nyare än `search.reindex.lock-at-most-for` blir svaret 409 direkt.
  Annars försöker `POST` ta låset i upp till fem sekunder, eftersom relayn bara håller det en kort stund efter en
  commit, och svarar 409 om låset fortfarande är taget.
- Jobbet sparas i `search_reindex_job` ([§4.3]) med `status` `RUNNING` när låset är taget, innan svaret skickas. Det
  får `COMPLETED` när MassIndexer är klar, också när enskilda kunder inte kunde indexeras. Det får `FAILED` när indexet
  inte kunde raderas och skapas, när kön inte kunde tömmas och när MassIndexer avbryts av ett fel. `createdBy` är
  anroparen från `X-Sent-By`.
- Medan jobbet pågår skriver det `heartbeat` fem gånger per `search.reindex.lock-at-most-for`, alltså en gång i minuten
  med förvalet. Ett jobb med `RUNNING` vars `heartbeat` är äldre än `search.reindex.lock-at-most-for` har avbrutits,
  eftersom ett jobb som kör skriver den oftare, och returneras med `INTERRUPTED` och sin senaste `heartbeat` som
  `finished`. Låset släpps senast `search.reindex.lock-at-most-for` efter att jobbet slutade. När nästa jobb har tagit
  låset sparar det `INTERRUPTED` på alla jobb med `RUNNING`, eftersom låset visar att inget av dem kör.
- När ett jobb startar raderas de avslutade jobben utom de tio senaste. `GET /search/reindex-jobs` ger de sparade
  jobben, det senaste först, och ett okänt `jobId` ger 404.
- Köns rader tas bort när indexet har raderats och skapats, innan MassIndexer läser någon kund, eftersom MassIndexer
  läser allt från databasen. Det gäller även rader med `attempts ≥ 5`. Rader som läggs till under ombyggnaden ligger
  kvar. Går indexet inte att radera och skapa, t.ex. vid ett `cluster_block_exception` när disken är full, får jobbet
  `FAILED` med kön orörd, så att relayn skriver den när felet är rättat. Ett jobb som får `FAILED` senare har tömt kön
  och körs igen när felet är rättat. `OpenSearchHealthIndicator` är `RESTRICTED` tills dess.
- En egen `MassIndexingFailureHandler` lägger varje kund som MassIndexer inte kan indexera i kön med `attempts = 5`, så
  att `OpenSearchHealthIndicator` blir `RESTRICTED` och relayn inte försöker med den. Kunden står kvar där tills felet
  är rättat och den markeras på nytt. En kund som redan står i kön har markerats efter att kön tömdes, och lämnas
  orörd åt relayn.
- Ett fel som beror på att OpenSearch eller databasen inte svarar lägger ingen kund i kön, utan ger jobbet `FAILED`.
  Vid det första sådana felet avbryter `MassIndexingFailureHandler` jobbets tråd, så att MassIndexer stannar direkt i
  stället för att fortsätta med varje kund som är kvar. Avbrottet nollställs medan jobbet sparas och låset släpps,
  eftersom en virtuell tråd som är avbruten får sin databasanslutning stängd.
- MassIndexer läser kunderna med fyra trådar, så att reindexeringen lämnar anslutningar åt resten av tjänsten.
- Tills ombyggnaden är klar hittar sökningen bara de kunder som har indexerats hittills.
- Reindexering behövs när sökningen slås på första gången, efter en ändrad mappning, efter en radering direkt i
  databasen och när OpenSearch har förlorat indexet. Efter en grundladdning kan den köras för att komma ikapp snabbare
  än relayn.
- `SearchAvailability` avgör om sökningen är påslagen. Är den avstängd svarar `POST` 503, och jobben går att läsa ändå.
  Ett index som saknas eller inte går att använda ger inte 503, eftersom reindexeringen bygger det.
- `SearchSchemaInitializer` uppdaterar mappningen för ett befintligt index efter starten i en egen tråd, med upp till
  sex försök tio sekunder isär medan OpenSearch inte går att nå eller använda. Starten väntar inte på OpenSearch. Ett
  annat fel, t.ex. att OpenSearch avvisar mappningen efter en ändring som inte går att göra i ett befintligt index,
  loggas som ERROR utan nya försök, och en reindexering bygger indexet med den nya mappningen. När uppdateringen
  misslyckas blir `OpenSearchHealthIndicator` `RESTRICTED` med detaljen `mapping`. Ett index som saknas
  skapas inte, utan lämnas åt en reindexering med en WARN. Ett tomt index skulle ge `UP` medan alla dokument saknas,
  medan ett index som saknas ger `RESTRICTED` med detaljen `index`.

**Sök-endpoint:** `POST /{municipalityId}/customers/search?namespace=&page=&size=&sort=`, med `query` och `partyType` i
kroppen ([beslut 46]).

*Parametrar:*

- `query`: `@NotBlank`, `@Size(max = 255)` och högst 10 ord, där ett ord är en följd av bokstäver och siffror
  ([beslut 25b]). Fler ord ger 400.
- `partyType`: valfri.
- `namespace`: valfri, och kan anges högst 10 gånger ([§6]).
- `size`: högst 100, som för andra listor. `page × size + size` får vara högst 10 000, annars blir svaret 400.
- `sort`: tom, vilket ger relevans, sedan `name_sort` och sist `id`, eller `name`, som också slutar på `id`. Andra
  värden ger 400.

*Frågan:*

- Filter på `municipalityId`, och på `partyType` om den anges.
- En `must` med en bool av should-klausuler, där minst en ska matcha. Should-klausuler direkt bredvid ett filter är
  valfria i OpenSearch, och då träffar varje sökning alla kunder i kommunen. SM gör likadant med
  `.filter(…).must(query)`.
  - en `simple_query_string` med AND och flaggorna `AND`, `OR`, `PHRASE`, `PRECEDENCE`, `WHITESPACE` och `ESCAPE`,
    över namn, adress, `business`, `workplaces` och fälten för kontakter, engagemang, noteringar och etiketter, både
    de globala och namespace-fälten. Alla fält står i samma klausul, så att AND gäller över dem ([beslut 25b]). Utan
    negation, prefix och fuzzy söker `-x` på `x` och `anna~2` på `anna` och `2`. En fråga som bara är `*` skickas som
    `\*`, eftersom Lucene läser en ensam `*` som alla dokument oavsett flaggor. Den matchar då ingenting, liksom `~`.
  - en matchning av telefonnummer över de globala fälten och namespace-fälten för telefon, men bara när frågan består
    av siffror, blanksteg och tecknen `+`, `-`, `(` och `)`, med minst en siffra
  - en matchning av hela frågan mot referenserna i de globala fälten och namespace-fälten, t.ex. `KC-23020004` och
    `BYGG 2026-000123`

  Ett telefonnummer i en fråga med andra ord matchar bara kontaktfälten, i det format numret har där ([beslut 25b]).
  Hårda blanksteg, t.ex. U+00A0 i text som är kopierad från Word, räknas som vanliga blanksteg.

- Med filtret är namespace-fälten de angivna namespacenas, t.ex. `contacts_ns_a`, `engagements_ns_a`, `notes_ns_a`,
  `labels_ns_a`, `phones_ns_a` och `references_ns_a`, och klausulerna byggs med Hibernate Searchs DSL
  (`simpleQueryString` och `match`). Andra namespaces fält ingår aldrig.

- Utan filter ingår alla namespaces fält, med jokertecken i fältnamnet: `contacts_ns_*`, `engagements_ns_*`,
  `notes_ns_*`, `labels_ns_*`, `phones_ns_*` och `references_ns_*`. Fälten från en fieldTemplate går inte att räkna
  upp i förväg, så hela must-klausulen byggs då som ett native-predikat via `ElasticsearchExtension`: en
  `simple_query_string` med alla fält i samma klausul, och en `multi_match` för telefon och referenser, eftersom
  `match` inte tar jokertecken i fältnamn.

- `failAfter(search.timeout)`, med förvalet `PT5S` under klientens `read_timeout` ([§12]), så att en sökning som
  OpenSearch inte hinner svara på ger 504 och inte 503.

*Träffarna* ([beslut 123]):

- OpenSearch ger kundernas `id` i sökningens ordning. Sökningen görs med en `EntityManager` utan transaktion, så ingen
  databasanslutning hålls medan OpenSearch svarar.
- Träffarna läses sedan i en read-only-transaktion med en fråga per tabell: kunderna, personerna i `registry_person`,
  adresserna och kontaktpersonernas nivåer. Ordningen från OpenSearch behålls. En sida utan träffar läser ingenting ur
  databasen.
- En kund som har raderats ger ingen träff. `totalElements` är OpenSearchs antal och räknar den tills dokumentet har
  tagits bort, utom på den sista sidan, där antalet räknas fram ur träffarna.

*Svar:* `Page<CustomerSearchHit>` med `partyId`, `partyType`, `protectionLevel`, `classified`, `protectedNr`, `name`,
`addresses[]` och `hasProtectedContacts`, med värdena från databasen ([§5.4]). `hasProtectedContacts` är sant när någon
kontaktperson på kunden eller på kundens engagemang som omfattas av filtret, eller någon alls utan filter, har nivån
`UNKNOWN`, `SECRECY_MARKING` eller `PROTECTED_REGISTRATION`, räknad som i [§5.3]. `UNVERIFIED` räknas inte
([beslut 48]). En träff på en skyddad kontaktpersons namn visar därför att träffen rör en skyddad person, också när
kunden själv är oskyddad. Nivåerna läses med en fråga för hela sidan.

*Fel:* är sökningen avstängd blir svaret 503, som för reindexeringen.
Ett fel från OpenSearch prövas i den här ordningen:

1. Timeout ger 504.
2. Ett fel i frågans form, t.ex. för många delfrågor (`too_many_clauses` eller `too_many_nested_clauses`) eller 400
   från OpenSearch, ger 400 med en fast text och aldrig OpenSearchs meddelande. OpenSearch svarar 500 på för många
   delfrågor, så feltypen prövas före statusen. Med taken händer det i praktiken bara när indexet har fler namespaces
   än taket på delfrågor räcker till, eller för en fråga med tecken som tokeniseras ett och ett, t.ex. kinesiska tecken
   ([§13.3]). `simple_query_string` ger inga parsfel.
3. En OpenSearch som inte svarar, eller som svarar med 5xx, 429 eller ett `cluster_block`, ger 503, som för relayn.
4. Andra fel ger 500.

De tre första loggas på WARN och det sista på ERROR, alla utan frågan.

*Loggning:* frågesträngen loggas aldrig. Felen loggas som för relayn, med undantagens typer, HSEARCH-koder, HTTP-status
och OpenSearchs feltyper. En HSEARCH-kod läses bara i början av ett meddelande, eftersom frågan citeras längre in.
Kroppens `toString` utelämnar frågan.

[§4.2]: 04-datamodell.md#42-gemensamt-för-alla-tabeller
[§5.1]: 05-synlighet-och-kunddata.md#51-synlighet-per-namespace
[§5.4]: 05-synlighet-och-kunddata.md#54-skyddad-identitet
[§6.2]: #62-kundsökning-opensearch
[§7.1]: 07-integrationer.md#71-uppslag-av-partyid
[§7.2]: 07-integrationer.md#72-citizen-och-legalentity
[§8.2]: 08-teknisk-logg.md#82-radering-av-den-tekniska-loggen
[§12.1]: 12-drift.md#121-larm-för-dead-letter-köer
[beslut 25]: 00-beslutslogg.md#beslut-25-fritextsökning-med-hibernate-search-och-en-indexeringskö
[beslut 25a]: 00-beslutslogg.md#beslut-25a-ingen-databastrigger-för-raderingar-i-sökindexet
[beslut 25b]: 00-beslutslogg.md#beslut-25b-begränsad-frågesyntax-och-kontaktfält-per-namespace
[beslut 30]: 00-beslutslogg.md#beslut-30-de-administrativa-endpoints-ligger-i-samma-api
[beslut 38]: 00-beslutslogg.md#beslut-38-egen-opensearch-container-per-miljö
[beslut 39]: 00-beslutslogg.md#beslut-39-vad-som-är-sökbart
[beslut 40]: 00-beslutslogg.md#beslut-40-sökindexets-relay-körs-efter-commit-och-var-10e-sekund
[beslut 46]: 00-beslutslogg.md#beslut-46-sökfrågan-skickas-i-kroppen
[§3.3]: 03-meddelanden.md#33-flödet-genom-tjänsten
[§3.6]: 03-meddelanden.md#36-kundradering
[§12]: 12-drift.md
[§5.3]: 05-synlighet-och-kunddata.md#53-kunder-kontaktpersoner-och-kontaktuppgifter
[§5.2]: 05-synlighet-och-kunddata.md#52-namn-och-adress
[§4.3]: 04-datamodell.md#43-tabellerna
[§3.1]: 03-meddelanden.md#31-krav-på-det-gemensamma-formatet
[§5.5]: 05-synlighet-och-kunddata.md#55-företagsuppgifter
[beslut 61]: 00-beslutslogg.md#beslut-61-noteringar-ändras-med-optimistisk-låsning
[§8.1]: 08-teknisk-logg.md#81-utfall-i-den-tekniska-loggen
[§6]: #6-rest-api
[beslut 48]: 00-beslutslogg.md#beslut-48-okänd-skyddsstatus-när-citizen-inte-svarar
[§5.6]: 05-synlighet-och-kunddata.md#56-kontaktinställningar
[§5.7]: 05-synlighet-och-kunddata.md#57-etiketter
[§13.3]: 13-risker-och-oppna-fragor.md#133-risker
[beslut 78]: 00-beslutslogg.md#beslut-78-en-notering-har-inga-deltagare
[beslut 79]: 00-beslutslogg.md#beslut-79-noteringarnas-bilagor-lagras-i-databasen
[§9]: 09-kodstruktur.md
[beslut 92]: 00-beslutslogg.md#beslut-92-rader-skapas-med-spring-data-och-en-samtidig-dubblett-görs-om
[beslut 95]: 00-beslutslogg.md#beslut-95-partsrollerna-läses-och-ersätts-som-hela-listor
[§12.2]: 12-drift.md#122-larm-för-oklassade-partsroller
[beslut 98]: 00-beslutslogg.md#beslut-98-en-sida-skrivs-ut-som-spring-datas-pagedmodel
[beslut 99]: 00-beslutslogg.md#beslut-99-api-designen-följer-rest-på-nivå-2
[beslut 100]: 00-beslutslogg.md#beslut-100-patch-följer-json-merge-patch
[beslut 103]: 00-beslutslogg.md#beslut-103-engagemang-och-arbetsställen-har-kundens-skyddsnivå
[beslut 115]: 00-beslutslogg.md#beslut-115-relayn-avbryter-körningen-vid-första-misslyckade-publicering
[beslut 119]: 00-beslutslogg.md#beslut-119-sökindexets-larm-ger-restricted
[beslut 123]: 00-beslutslogg.md#beslut-123-sökningen-hämtar-kundernas-id-och-läser-träffarna-själv
[§3.5]: 03-meddelanden.md#35-tillämpning
[beslut 124]: 00-beslutslogg.md#beslut-124-begränsade-ärenden-i-sm-publiceras-maskerade

