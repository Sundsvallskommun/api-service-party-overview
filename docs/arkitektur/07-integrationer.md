# 7. Integrationer

Del av [arkitekturen för party-overview](README.md).

## 7.1 Uppslag av partyId

partyId är Citizens `personId` för en person och LegalEntitys id för ett företag. party-overview slår upp dem direkt mot
Citizen och LegalEntity, utan api-service-party ([beslut 56]).

|                                                                   Användning                                                                    |                                                              Endpoint                                                               |
|-------------------------------------------------------------------------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------|
| Personnummer → partyId: `PRIVATE`-parter i meddelanden och uppslag, kontaktpersoner, ett företags funktionärer och ägaren till en enskild firma | Citizen `POST /{municipalityId}/guid/batch`, med numren i kroppen                                                                   |
| Organisationsnummer → partyId: `ENTERPRISE`-parter i meddelanden och uppslag, även en enskild firmas nummer, och funktionärer som är företag    | LegalEntity `GET /{municipalityId}/{organizationNumber}/guid`                                                                       |
| Partytyp när en notering eller kontaktperson skapar kunden                                                                                      | De anrop som ändå görs: Citizen `GET /{municipalityId}/{personId}` och LegalEntity `GET /{municipalityId}/{legalEntityId}` ([§7.2]) |

- Feign med `dismiss404` → `Optional`, `@CircuitBreaker` och OAuth2, i `CitizenIntegration` och
  `LegalEntityIntegration`.
- Citizens batchsvar har ett element per nummer, med `personNumber` och `personId` som värden och `success` och
  `errorMessage`. Ett element utan `success` räknas som att numret inte finns ([§3.3]). Svarar Citizen 5xx på hela
  anropet görs meddelandet om ([§3.7]).
- Ett `ENTERPRISE`-nummer slås alltid upp mot LegalEntity, också en enskild firmas, och aldrig mot Citizen
  ([beslut 54]). LegalEntity anropas med numret i det format som C3 verifierar, och ett tolvsiffrigt nummer kortas då
  till tio siffror. 404 och 400 från LegalEntity räknas som att numret inte finns.
- Organisationsnumret står i URL:en mot LegalEntity ([beslut 32]). För en enskild firma är det ägarens personnummer.
  Anropet undantas från dept44:s payload-logg med `logbook.excluded.paths` ([§12]), och PII-maskningen är påslagen.
  Numret syns ändå i gatewayens och LegalEntitys loggar, vilket är en accepterad risk ([§13.3]).
- Integrationerna lägger aldrig legalId eller partyId i loggrader eller undantag, inte heller när ett fels detail
  innehåller numret.
- Ett IO-fel, t.ex. en timeout, blir i Feign ett `RetryableException`, vars meddelande innehåller URL:en med
  organisationsnumret eller partyId:t. PII-maskningen gäller bara loggradens meddelande och inte stacktraces ([§12]).
  Integrationerna kastar därför ett eget undantag utan URL, med IO-felet som orsak, så att startern fortfarande klassar
  det som ett avbrott ([§3.7]). dept44:s `ProblemErrorDecoder` lägger inte URL:en i sina undantag.
- legalId valideras mot formatet i [§3.1], med kontrollsiffran, innan det skickas. Ett ogiltigt värde skickas inte,
  och parten hoppas över ([§3.7]).
- 429 och 408 görs om till ett avbrott, eftersom dept44-startern annars dead-letterar en 4xx direkt ([§3.7]).
- C3 verifierar att `guid/batch` ger `personId` även för personer med skyddade personuppgifter, att Citizen svarar 5xx
  på hela anropet och inte per element när felet är tillfälligt, vilken version av LegalEntity som har
  `…/{organizationNumber}/guid`, och vilket format den tar emot för en enskild firmas nummer.

## 7.2 Citizen och LegalEntity

Citizen används på fem ställen. Klienten genereras från den version som är i produktion när C3 byggs. I dag finns
specifikationen för v3 i `api-service-messaging/src/main/resources/integrations/citizen-v3.yml`. Alla anrop som ger
personuppgifter görs med `ShowClassified=true`, vilket kräver behörighet i Metakatalogen ([§5.4]), och svaret tolkas
enligt [§5.4].

|                                        Användning                                         |              Endpoint               |
|-------------------------------------------------------------------------------------------|-------------------------------------|
| Personnummer → partyId ([§7.1])                                                           | `POST /{municipalityId}/guid/batch` |
| Skyddsstatus för nya kunder och kontaktpersoner i ett meddelande ([§3.3], steg 5)         | `POST /{municipalityId}/batch`      |
| Nattlig kontroll av skyddsstatus ([§5.4])                                                 | `POST /{municipalityId}/batch`      |
| Skyddsstatus för en person som ändringskön säger har ändrats ([§5.5])                     | `POST /{municipalityId}/batch`      |
| Partytyp, namn, adress och skyddsstatus när en notering eller kontaktperson skapar kunden | `GET /{municipalityId}/{personId}`  |

LegalEntity v2 ger namn, adresser, organisationsnummer och företagsprofilen med `GET /{municipalityId}/{legalEntityId}`.
Anropet görs när en notering eller kontaktperson skapar en kund och när ett meddelande skapar en företagskund, så att en
enskild firma känns igen ([§5.4]) och profilen sparas ([§5.5]). Det görs också när ändringskön säger att ett företag har
ändrats, och när den nattliga kontrollen hämtar en profil som saknas. Organisationsnummer slås upp med
`GET /{municipalityId}/{organizationNumber}/guid` ([§7.1]).

Svaret innehåller namn och personnummer i fritext (`officers`, `fullSignatureDescription`), som aldrig mappas.
Funktionärerna hämtas i stället med `GET /{municipalityId}/engagements/organization/{organizationNumber}`, med
organisationsnumret från svaret, varje gång profilen hämtas utom för en enskild firma ([§5.5]). Engagemangsanropets
svar har en post per funktionär i `engagements[]`, med `name`, `identity` (`code` och `type`) och `relations[]`.
Funktionärerna blir kontaktpersoner, och deras nummer slås upp till partyId och sparas aldrig. Anropet har
organisationsnumret i URL:en och undantas från payload-loggen som uppslaget i [§7.1]. C3 verifierar i testmiljön vad
`identity.code`, `identity.type` och `relations[]` innehåller ([§13.1]). Ingenting ur svaren loggas. Tomma strängar och
värden med bara blanksteg blir null.

När en notering, eller en kontaktperson som läggs till via REST, skapar en kund ([beslut 6], [§5.3]) sker följande:

1. Citizen `GET /{municipalityId}/{personId}` anropas med partyId. Svarar Citizen med en person är kunden `PRIVATE`.
   Svaret ger skyddsstatus, Citizens flaggor ([§5.4]), namn (`givenname` plus `lastname`) och folkbokföringsadressen
   (`addressType = POPULATION_REGISTRATION_ADDRESS`). Andra adresser i svaret används inte.
2. Har Citizen ingen post anropas LegalEntity `GET /{municipalityId}/{legalEntityId}`. Svarar LegalEntity är kunden
   `ENTERPRISE`, med namnet (`name`) och två adresser ([§5.2]):
   - `postAddress` som `POSTAL_ADDRESS`: `coAdress` blir `careOf`, `address1` och `address2` blir `street` med
     kommatecken emellan, och `postalCode`, `city` och `country` följer med.
   - `address` som `VISITING_ADDRESS`: `addressArea` och `adressNumber` blir `street` med mellanslag emellan, och
     `postalCode` och `city` följer med.

   Delar som saknas utelämnas ur `street`. LegalEntity kan ha hela gatuadressen i `addressArea`, t.ex.
   "SKEPPARPLATSEN 1", och en postadress med bara postnummer och ort, som för ett företagspostnummer. Arbetsställenas
   adresser i `workplaces[]` mappas på samma sätt ([§5.5]).

   Är `organizationNumber` i svaret ett personnummer (en enskild firma), får kunden ägarens skydd från folkbokföringen
   som i [§5.4]. Namn, adresser och profil sparas oavsett skydd ([§5.5]).

3. Känner varken Citizen eller LegalEntity partyId:t blir svaret 404. Svarar Citizen eller LegalEntity inte, eller med
   5xx, blir svaret 503. I båda fallen skapas ingen notering. Ett tillfälligt fel blir aldrig 404.

4. Anropen görs utanför transaktionen. Kunden låses sedan med `FOR UPDATE`, eller skapas med `saveAndFlush` om den
   saknas ([§3.6], [beslut 92]), tillsammans med de andra kunder som pekar på samma person i `registry_person`, i
   partyId-ordning. Svaret från Citizen skrivs i personens rad med ordningsvakten, och kundernas nivå räknas om
   ([§5.4]). Om ett meddelande hann skapa kunden under tiden behålls dess uppgifter, men skyddsnivån räknas om. Om
   kunden fanns men hann raderas under tiden skapas den utan svar från Citizen. En privatkund får då personens rad, som
   skapas med `UNKNOWN` om den saknas, och namn och folkbokföringsadress av den nattliga kontrollen. Ett företag får
   `registry_party_unknown`, och den nattliga kontrollen gör uppslaget ([§5.4]).

Fel från Citizen hanteras olika beroende på var anropet görs:

- *När skyddsstatus, eller en ny företagskunds organisationsnummer och ägare, hämtas i meddelandeflödet:* om Citizen
  eller LegalEntity inte svarar, svarar 5xx, 429 eller 408, eller har en öppen circuit breaker, får nya kunder och
  kontaktpersoner `UNKNOWN`, eller `UNVERIFIED` för en kontaktperson där det inte gick att avgöra om den är en enskild
  firma ([§5.3], [§5.4]). Felet kastas inte vidare, så meddelandet görs inte om och källans kö står inte still ([§3.7]).
  Felet loggas på WARN med källan och antalet berörda kunder och kontaktpersoner, men utan partyId, så att det går att
  se vilka källor som kan behöva en ny grundladdning ([§13.3]).
- *När partyId slås upp i meddelandeflödet:* ett fel görs om som andra avbrott ([§3.7]), eftersom en part utan
  partyId inte kan tillämpas. Undantaget är en ny företagskunds funktionärer, och uppslaget av deras nummer, där
  kunden i stället skapas utan profil ([§5.5]).
- *När en notering eller en kontaktperson från REST skapar kunden:* 503 när kundens partyId eller partytyp inte går att
  avgöra, enligt steg 3 ovan. Funktionärerna, deras nummer och kontaktpersonens skyddsstatus från Citizen ger aldrig
  503.
  Kunden skapas då utan profil ([§5.5]), och personens rad i `registry_person` får `UNKNOWN` ([§5.3]). För
  kontaktpersonen själv blir det däremot 503 när dess partyId, partytyp, om den är en enskild firma eller firmans ägare
  inte går att avgöra ([§5.3]).
- *I uppslaget via REST:* 503 ([§6.1]).
- *I den nattliga kontrollen:* en batch som misslyckas loggas, och dess kunder tas med nästa natt.
- *401:* betyder att behörigheten i Metakatalogen saknas. Det är ett konfigurationsfel. I meddelandeflödet blir det en
  `ClientProblem`, och meddelandet dead-letteras så att larmet går ([§12.1]). README beskriver åtgärden: registrera
  behörigheten och flytta sedan tillbaka meddelandena.

Förebilder:

- `pw-parking-permit` `integration/citizen/CitizenClient.java`
- `api-service-caremanagement` `citizen/service/CitizenService.hasProtectedIdentity`, som läser flaggorna med
  `ShowClassified=true`
- `api-service-postportalservice` `integration/legalentity/LegalEntityClient.java`
- `api-service-party` `integration/citizen/CitizenClient.java` (`guid/batch`) och
  `integration/legalentity/LegalEntityClient.java` (`…/{organizationNumber}/guid`), för uppslagen av partyId

[§3.3]: 03-meddelanden.md#33-flödet-genom-tjänsten
[§3.6]: 03-meddelanden.md#36-kundradering
[§3.7]: 03-meddelanden.md#37-felhantering
[§5.4]: 05-synlighet-och-kunddata.md#54-skyddad-identitet
[§7.2]: #72-citizen-och-legalentity
[§12]: 12-drift.md
[§12.1]: 12-drift.md#121-larm-för-dead-letter-köer
[§13.3]: 13-risker-och-oppna-fragor.md#133-risker
[beslut 6]: 00-beslutslogg.md#beslut-6-en-notering-på-en-okänd-kund-skapar-kunden
[beslut 32]: 00-beslutslogg.md#beslut-32-organisationsnummer-slås-upp-direkt-mot-legalentity
[beslut 54]: 00-beslutslogg.md#beslut-54-enskilda-firmor-kontrolleras-mot-folkbokföringen
[beslut 56]: 00-beslutslogg.md#beslut-56-party-overview-anropar-inte-api-service-party
[§7.1]: #71-uppslag-av-partyid
[§3.1]: 03-meddelanden.md#31-krav-på-det-gemensamma-formatet
[§5.3]: 05-synlighet-och-kunddata.md#53-kunder-kontaktpersoner-och-kontaktuppgifter
[§5.2]: 05-synlighet-och-kunddata.md#52-namn-och-adress
[§5.5]: 05-synlighet-och-kunddata.md#55-företagsuppgifter
[§6.1]: 06-rest-api.md#61-endpoints
[§13.1]: 13-risker-och-oppna-fragor.md#131-öppna-frågor
[beslut 92]: 00-beslutslogg.md#beslut-92-rader-skapas-med-spring-data-och-en-samtidig-dubblett-görs-om

