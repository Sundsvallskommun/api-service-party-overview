# 5. Synlighet, kunddata och kontaktpersoner

Del av [arkitekturen för party-overview](README.md).

## 5.1 Synlighet per namespace

En kund tillhör inget namespace. Den kan ha ärenden, assets, kontrakt, kontaktpersoner, noteringar och etiketter från
många verksamheter. Namespace finns på det som hör till en verksamhet: engagemang, kontaktuppgifter, kontaktpersoner,
noteringar och etiketter ([beslut 7]). Det är alltid valfritt, och något som saknar namespace är globalt.

Ingen sökväg har namespace. Vid läsning är `namespace` ett valfritt filter som kan anges flera gånger ([§6]):

|                        Data                        |               Utan filter                |              Med filtret `namespace`               |
|----------------------------------------------------|------------------------------------------|----------------------------------------------------|
| Kund (namn, adresser, typ, skyddsnivå)             | Allt, också för en skyddad kund ([§5.4]) | Samma som utan filter                              |
| Företagsprofil ([§5.5])                            | Allt                                     | Samma som utan filter                              |
| Engagemang och deras historik                      | Alla i kommunen                          | De angivna namespacena och de som saknar namespace |
| Kontaktuppgifter och kontaktpersoner från källorna | Alla                                     | De angivna namespacena och de globala              |
| Kontaktpersoner som lagts till via REST ([§5.3])   | Alla                                     | De angivna namespacena och de globala              |
| Kontaktinställningar från ContactSettings ([§5.6]) | Alla                                     | Samma som utan filter                              |
| Noteringar med bilagor och historik                | Alla                                     | De angivna namespacena och de globala              |
| Etiketter, både kundens och katalogens ([§5.7])    | Alla                                     | De angivna namespacena och de globala              |
| Teknisk logg                                       | Allt. Filtret finns inte.                | —                                                  |

När en notering, en kontaktperson eller en etikett skapas är namespace ett valfritt fält i kroppen, och det går inte
att ändra efteråt. Namespace är ett filter och ingen behörighet. Vem som får läsa och ändra styrs av åtkomsten till
API:t ([§13.3]).

Frågan för kundens egna kontakter med filtret, `customer_id = ? and engagement_id is null and (namespace in (…) or
namespace is null)`, går via `idx_contact_customer_id_engagement_id_namespace`. Engagemangens kontakter läses via
`idx_contact_engagement_id`.

## 5.2 Namn och adress

En kund kan ha flera adresser, var och en med en typ ([beslut 57]):

|                Typ                |        Adress        |                 Kommer från                 |
|-----------------------------------|----------------------|---------------------------------------------|
| `POSTAL_ADDRESS`                  | postadress           | meddelanden, och LegalEntitys `postAddress` |
| `VISITING_ADDRESS`                | besöksadress         | meddelanden, och LegalEntitys `address`     |
| `INVOICE_ADDRESS`                 | fakturaadress        | meddelanden                                 |
| `POPULATION_REGISTRATION_ADDRESS` | folkbokföringsadress | Citizen, för en privatkund                  |
| `SEPARATE_ADDRESS`                | särskild postadress  | Citizen, för en privatkund                  |

- En privatkund har högst en adress från Citizen: den särskilda postadressen när personen har en, och annars
  folkbokföringsadressen ([§7.2]). Den nattliga kontrollen och ändringskön håller den aktuell ([§5.4], [§5.5]).
- Namn och adresser sätts från kundparten i varje tillämpat meddelande som har namn eller adresser. Det gäller bara om
  `customer.name_address_source_modified` är null eller ≤ meddelandets `sourceModified`. Då sätts
  `name_address_source_modified` till `sourceModified`.
- Ett meddelande med `object.restricted = true` ändrar aldrig namn, adresser eller `name_address_source_modified`, inte
  ens när det har namn eller adresser ([§3.5], [beslut 124]). En kund som skapas av ett sådant meddelande saknar namn
  och adresser tills ett annat meddelande eller den nattliga kontrollen fyller i dem.
- Uppgifterna ersätts som helhet: kundens adresser från källorna raderas och meddelandets skrivs. Ett meddelande som
  har namn men saknar adresser tömmer dem. Ett meddelande raderar inte adressen från Citizen ([beslut 21]).
- Adressfälten trimmas, och tomma fält blir null. Identiska adresser, med samma typ och samma fält, sparas en gång. En
  adress där alla fält utom typen är tomma sparas inte. Adresserna returneras i typernas ordning i tabellen ovan och
  sedan sorterade på gatuadress och `id`.
- En kund som skapas av en notering får sina uppgifter från Citizen eller LegalEntity, med
  `name_address_source_modified` satt till nuvarande tid ([§4.2], [§7.2]). Detsamma gäller när den nattliga kontrollen
  fyller i namn och adress från Citizen för en privatkund, eller namn och adresser för en företagskund, som aldrig har
  fått några ([§5.4]). Har registret varken namn eller adress förblir `name_address_source_modified` null, så att nästa
  meddelande eller den nattliga kontrollen kan fylla i dem.
- Namn och adresser sparas på samma sätt för en skyddad kund ([§5.4]).

## 5.3 Kunder, kontaktpersoner och kontaktuppgifter

Varje part i ett meddelande klassas efter sina roller, med partsrollerna i `party_role` för (kommun, källa)
([beslut 15]). legalId mappas för varje part utom de vars roller alla är `IGNORED` ([§3.3]). Parter med samma partyId
slås sedan ihop och klassas på sina sammanlagda roller. En part vars legalId inte går att mappa hoppas över, också när
den har en kontaktroll ([§3.7]).

- Roller och namespace jämförs utan hänsyn till skiftläge, som i den unika nyckeln i `party_role` ([§4.3]).
- Rollerna trimmas innan de jämförs och sparas, som i `PUT` ([§6.1]). En blank roll blir den tomma rollen `""`.
- En roll slås först upp med objektets namespace och sedan utan namespace. En klassning utan namespace gäller källans
  alla namespaces ([§4.3]).
- En part utan roller har den tomma rollen `""`, så att källan kan klassa parter utan roller.

Den första raden som stämmer gäller:

|                                                Partens roller                                                 |                                                                                             Resultat                                                                                             |
|---------------------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Minst en roll är `CUSTOMER`, och parten har partyId eller ett legalId som går att mappa                       | **Kund**, med engagemang, också när parten har en kontaktroll                                                                                                                                    |
| Ingen roll är `CUSTOMER`, minst en roll saknas i `party_role`, och parten har redan ett engagemang i objektet | Engagemanget står kvar oförändrat, med sin historik, tills rollen har klassats. WARN loggas.                                                                                                     |
| Minst en roll är `CONTACT_PERSON`                                                                             | **Kontaktperson** i objektet, på objektets engagemang hos varje kund, både privatkunder och företag. Blir aldrig själv kund och syns aldrig på kunden. Har objektet ingen kund ignoreras parten. |
| Övrigt                                                                                                        | Ignoreras                                                                                                                                                                                        |

En roll som ska ignoreras konfigureras som `IGNORED`. Bara en uttrycklig klassning, också `IGNORED`, tar bort ett
befintligt engagemang. I `CUSTOMER`-meddelanden är parten alltid kunden, oavsett roller ([§3.5]), och
`CONTACT_SETTING`-meddelanden klassas inte alls ([§5.6]).

**Roller som saknas.** En roll som varken har en klassning för objektets namespace eller utan namespace:

- loggas på WARN med källan och rollkoden, men utan partyId. Kontrolltecken och radavgränsare i rollkoden loggas som
  mellanslag, så att den inte kan se ut som en egen loggrad.
- sparas i `party_role` med `classification = UNCLASSIFIED`, objektets namespace och `created_by` null. Det görs i en
  egen transaktion efter klassningen, med `DeadlockRetry`. En rad som redan finns lämnas orörd, och en rad som ett
  `PUT` eller ett annat meddelande skapar samtidigt hittas i nästa försök ([beslut 92]).
- larmar via `UnclassifiedRoleHealthIndicator` tills den har klassats ([§12.2])

`UNCLASSIFIED` räknas som att rollen saknas. Ett `PUT` av källans roller ersätter också de raderna, och en roll som
fortfarande saknas sparas på nytt nästa gång den förekommer ([§6.1]). Medan rollen saknas står ett befintligt
engagemang kvar oförändrat. Aktiviteterna i meddelandena under tiden skrivs aldrig, ett nytt skydd från källan gäller
inte, och kontaktpersoner som har tagits bort i källan står kvar ([§13.3]). Undantaget är ett maskerat meddelande, som
maskerar också det engagemanget ([§3.5]). Hävs begränsningen innan rollen har klassats behåller engagemanget de
maskerade uppgifterna tills rollen har klassats och objektet kommer på nytt, men historiken visas.

För varje kunds engagemangsrad ersätts kontaktuppgifterna (`contact` med `engagement_id` = raden) med:

- en rad med `contact_type = CUSTOMER` med kundpartens egna `contactChannels`, om den har några, och
- en rad med `contact_type = CONTACT_PERSON` för varje kontaktperson i objektet, med namn, den roll som matchade,
  kontaktkanaler, en adress och kontaktpersonens partyId när det är känt.

Alla rader får engagemangets namespace.

Engagemangen i ett objekt med begränsad åtkomst har inga kontaktrader. Ett meddelande med `object.restricted = true`
tömmer dem på varje engagemang i objektet och skriver inga nya, och de kommer tillbaka med meddelandet som häver
begränsningen ([§3.5], [beslut 124]).

Kanalernas värden trimmas, ett tomt värde sparas inte, och sedan sparas en kanal med samma typ och värde en gång
([§4.2]). Det gäller alla kanaler, också de från `CUSTOMER`-meddelanden, från REST och från ContactSettings.

Kontaktpersonens adress väljs efter att adresserna har trimmats och tomma adresser tagits bort, som i [§5.2]. Det är
partens första adress av typen `POSTAL_ADDRESS`, annars den första av typen `VISITING_ADDRESS` och annars den första
av typen `INVOICE_ADDRESS` ([beslut 57]). Raden med `contact_type = CUSTOMER` har ingen adress, eftersom kundens
adresser ligger på kunden ([§5.2]).

Kontaktraderna från ett objekt visas bara på sitt engagemang: kundens egna kanaler i `Engagement.contactChannels[]` och
kontaktpersonerna i `Engagement.contactPersons[]` ([§6.1]). De slås aldrig ihop till kunden, men de är sökbara på
kunden ([beslut 22], [§6.2]). På kunden visas:

- `contactChannels[]`: kontaktuppgifterna från `CUSTOMER`-meddelanden, alltså raderna med `contact_type = CUSTOMER` utan
  `engagement_id` ([§3.5]), och kundens e-postadresser och telefonnummer i ContactSettings ([§5.6]). En kanal med samma
  typ och värde visas en gång, och telefonnummer jämförs normaliserade som i [§6.2].
- `contactPersons[]`: ett företags funktionärer från LegalEntity ([§5.5]) och kontaktpersonerna som har lagts till via
  REST.

Kanalerna sorteras på typ och sedan värde, och av två kanaler som räknas som samma visas den som kommer först.
Kontaktpersonerna sorteras på namn, med de utan namn sist, och sedan på radens `id`. Det gäller både kunden och
engagemangen.

En ändring av partsrollerna gäller från nästa meddelande om varje objekt. Befintliga engagemang och kontaktrader räknas
om vid nästa ändring i källan eller vid en grundladdning.

**Kontaktpersoners skyddsnivå** ([beslut 52]). En kontaktperson sparas oavsett skydd och har en egen skyddsnivå, med
samma värden som kundens ([§5.4]). Nivån visar att uppgifterna inte får lämnas ut utan prövning.

- En kontaktpersons legalId mappas till partyId på samma sätt som en kunds ([§3.3]), och partyId:t sparas på raden
  (`contact.party_id`).
- `contact.registry_party_id` är den person vars skydd hämtas från folkbokföringen: kontaktpersonen själv för en
  person, och ägaren för en enskild firma. En kontaktperson med `ENTERPRISE` som inte finns som kund kontrolleras som en
  ny företagskund ([§5.4]). En `ENTERPRISE`-kontaktperson som finns som kund i radens kommun, utan
  `registry_party_unknown`, slås inte upp mot LegalEntity. Raden får kundens `registry_party_id`, eller
  `fallback_protection = NONE` när kunden är ett företag som inte är en enskild firma. Har kunden
  `registry_party_unknown` slås kontaktpersonen upp som en ny företagskund.
- En kontaktperson utan `registry_party_id` får en fast nivå i `fallback_protection`: `NONE` för ett företag som inte
  är en enskild firma, och `UNVERIFIED` när skyddet inte går att kontrollera. Det gäller när kontaktpersonen saknar både
  partyId och legalId, eller när det inte gick att avgöra om ett företag är en enskild firma. `UNVERIFIED` ersätts
  aldrig av den nattliga kontrollen, bara när källan skriver om raden ([beslut 48]).
- Partens `protection` i meddelandet sparas som `party_protection`.
- Folkbokföringens status lagras en gång per person, i `registry_person`, med nivån, Citizens värden och `checked`,
  också för kunderna ([beslut 90]). Varje `registry_party_id` på en kund eller en kontaktrad har en rad där. Raden
  skapas med `UNKNOWN` när Citizen inte svarar eller saknar post. Ett svar skrivs bara om dess anrop startade senare än
  det sparade ([§5.4]).
- Kontaktraderna från källorna och LegalEntity ersätts som helhet och uppdateras aldrig. Skyddsnivån räknas fram när
  en kontaktrad läses, också för en kontaktperson från REST, som den högsta av
  `party_protection` och:
  - kundens `protection_level`, om `party_id` är kund i radens kommun
  - personens rad i `registry_person`, om raden har `registry_party_id`. Saknas personens rad räknas nivån som
    `UNKNOWN`.
  - `fallback_protection`, men bara när inget av de två ovan finns

  Citizens värden tas från personens rad ([beslut 52]).

- `registry_person` hålls aktuell av meddelandeflödet, den nattliga kontrollen och ändringskön ([§5.4], [§5.5]). En ny
  nivå syns därför direkt på personens alla kontaktrader, i alla kommuner, utan att någon kontaktrad skrivs om. De
  kunder som pekar på personen får sin nivå omräknad när raden skrivs ([§5.4]).

- Partens kontaktrader från källornas objekt hos andra kunder i kommunen raderas när parten raderas, på vilket av sätten
  i [§3.6] som helst. Partens kontaktpersoner från REST och rader som funktionär ([§5.5]) raderas bara när parten
  raderas med `CUSTOMER DELETE` eller via REST, inte vid en automatisk radering. Raderna hittas på `party_id`, och varje
  berörd kund loggas som `CONTACT_REMOVED`, med en rad per källa, och markeras för omindexering ([§8.1]).

**Kontaktpersoner som läggs till via REST** ([beslut 65]). De kan läggas till på privatkunder och företag ([§6.1]).
Tillsammans med ett företags funktionärer ([§5.5]) är de kundens enda kontaktpersoner.

- Kontaktpersonen sparas i `contact` med `source = REST`, `contact_type = CONTACT_PERSON` och utan `engagement_id`
  ([§4.3]). Meddelandena och LegalEntity ersätter bara sina egna rader och rör aldrig den.
- Namespace är valfritt och anges i kroppen, och en kontaktperson utan namespace är global. Namespace går inte att
  ändra efteråt.
- Kundens kontaktpersoner från REST hämtas med en egen endpoint och i kundens `contactPersons[]`. De följer filtret i
  [§5.1].
- Kontaktpersonen har namn, roll, kontaktkanaler och en adress. Den kan anges med partyId eller med legalId, och då med
  `partyType`. legalId mappas till partyId som i [§3.3] och sparas aldrig. `registry_party_id` och
  `fallback_protection` sätts som för en kontaktrad från ett meddelande, och skyddsnivån räknas fram på samma sätt.
- Citizen anropas när personen saknas i `registry_person` eller har `UNKNOWN`. Svarar Citizen inte får personen
  `UNKNOWN`, som i meddelandeflödet. Går legalId inte att mappa, eller känner LegalEntity inte ett angivet partyId med
  `ENTERPRISE`, blir svaret 400. Kan partyId:t, partytypen, om ett företag är en enskild firma eller en enskild firmas
  ägare inte avgöras för att Citizen eller LegalEntity inte svarar blir det 503 ([beslut 48]). En kontaktperson från
  REST får därför `UNVERIFIED` bara när den saknar id eller när en enskild firmas ägare inte finns hos Citizen.
- Finns kunden inte skapas den, som när en notering skapar en kund ([§7.2]).
- Kontaktpersonen ändras och raderas via REST med optimistisk låsning, som en notering ([beslut 61]). Varje ändring
  loggas i den tekniska loggen med `performed_by` ([§8.1]).
- En kund som har sådana kontaktpersoner raderas inte automatiskt ([§3.6]).
- Kontaktpersonen indexeras i `contacts_ns_<namespace>`, och dess telefonnummer i `phones_ns_<namespace>`. En
  kontaktperson utan namespace indexeras i `contacts_global` och `phones_global` ([§6.2]).

## 5.4 Skyddad identitet

**Underlag.** Designen följer Skatteverkets
[vägledning för offentliga aktörers hantering av skyddade personuppgifter](https://skatteverket.se/offentligaaktorer/folkbokforing/vagledningforoffentligaaktorershanteringavskyddadepersonuppgifter.4.18e1b10334ebe8bc80002541.html)
och eSams promemoria
[Skyddade personuppgifter – myndigheters hantering (ES2023-12)](https://www.esamverka.se/download/18.2d4111b018c3dd35ea14c00/1701955298915/ES2023-12%20Skyddade%20personuppgifter%20-%20myndigheters%20hantering.pdf).
Det som styr designen:

- **Skyddade personuppgifter** är två nivåer som Skatteverket beslutar om:

  - *sekretessmarkering*: en varningssignal om att en skadeprövning krävs innan uppgifterna lämnas ut
  - *skyddad folkbokföring*: den högre nivån, där den verkliga adressen inte finns i folkbokföringen

  I Navet visas sekretessmarkering med en flagga och skyddad folkbokföring med två. Systemen ska kunna skilja nivåerna
  åt.

- *Fingerade personuppgifter* beslutas av Polismyndigheten. Personen har då en annan, fullständig identitet, och den
  syns inte som skydd. party-overview hanterar dem inte särskilt.

- Inte bara adressen är skyddsvärd. Vägledningen räknar upp bland annat namn, adress, e-post, telefonnummer,
  arbetsgivare och skola. Det gäller även uppgifter som fanns innan personen fick skydd.

- Skyddet ska vara tydligt utmärkt i varje vy. Behörigheten ska vara begränsad, och man ska inte hämta eller spara fler
  uppgifter än nödvändigt.

- Skyddet kan tillkomma, ändras och upphöra. Uppgifterna ska hållas uppdaterade, och man bör undvika egna markeringar
  utöver folkbokföringens flaggor.

- En person kan ha ett skyddsbehov utan att vara markerad i folkbokföringen. Därför räknas också källsystemens uppgift
  om skydd.

party-overview sparar uppgifterna också för skyddade personer, och skyddsnivån är ett attribut som visar att de inte
får lämnas ut utan prövning ([beslut 27]). Det gäller kunder och kontaktpersoner ([§5.3]).

**Nivåer och källor.** Kundens effektiva nivå, `customer.protection_level`, är den högsta av:

|                               Källa                                |                                                       Kolumn                                                        |                                                     Uppdateras                                                      |
|--------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------|
| Folkbokföringen via Citizen, för `PRIVATE` och för enskilda firmor | `registry_person.protection` för kundens `registry_party_id`, och `UNKNOWN` när kunden har `registry_party_unknown` | när personens rad skrivs: när kunden skapas, varje natt och när ändringskön säger att personen har ändrats ([§5.5]) |
| `CUSTOMER`-meddelanden, en rad per källa                           | `customer_asserted_protection.protection`                                                                           | när ett `CUSTOMER UPDATE` tillämpas. Den högsta källans nivå gäller.                                                |
| Engagemangsmeddelanden                                             | `engagement.party_protection`                                                                                       | när objektet uppdateras. Försvinner med engagemanget.                                                               |

Ordningen är `NONE` < `UNKNOWN` < `SECRECY_MARKING` < `PROTECTED_REGISTRATION`. Nivån räknas om i samma transaktion
varje gång någon av källorna ändras. En ändrad nivå loggas som `PROTECTION_CHANGED` i den tekniska loggen. En ny kunds
första nivå loggas också så, när den inte är `NONE`, oavsett om meddelandeflödet, en notering eller en kontaktperson
från REST skapar kunden, så att loggen visar en ny kunds skydd från början. `UNKNOWN` kommer bara från
folkbokföringen. En källas `SECRECY_MARKING` eller `PROTECTED_REGISTRATION` går före den, eftersom den säger mer. Att
en källa inte anger något skydd ändrar inte `UNKNOWN`.

En kontaktperson kan också ha nivån `UNVERIFIED`, som betyder att skyddet inte går att kontrollera ([§5.3]). En kund
har aldrig den. Ordningen för kontaktpersoner är `NONE` < `UNVERIFIED` < `UNKNOWN` < `SECRECY_MARKING` <
`PROTECTED_REGISTRATION`.

**Enskilda firmor** ([beslut 54]). För en enskild firma är organisationsnumret ägarens personnummer. När en
`ENTERPRISE`-kund skapas tar party-overview reda på organisationsnumret: från meddelandet, eller från
`organizationNumber` i LegalEntitys svar på `GET /{municipalityId}/{legalEntityId}`.

- Numret är ett personnummer om det har 12 siffror, eller om det har 10 siffror och tredje siffran är 0 eller 1.
- Ett tiosiffrigt nummer får det århundrade som gör personen yngre än 100 år, enligt Skatteverkets regel för
  skiljetecknet i ett personnummer.
- Ägarens partyId slås upp via Citizen (`POST /{municipalityId}/guid/batch`) och sparas som `registry_party_id`.
  Kunden får sedan folkbokföringens skydd som en privatkund, också i den nattliga kontrollen.
- Numret sparas aldrig, varken för en enskild firma eller för andra företag. Kunden identifieras med partyId:t. För en
  privatkund är `registry_party_id` kundens eget partyId. För andra företag är den null, liksom för ett företag där det
  inte gick att avgöra om det är en enskild firma eller vem som äger den. Ett sådant företag har i stället
  `registry_party_unknown`.

**Citizen.** Citizen svarar för personer både i och utanför kommunen. Personer som är sekretessmarkerade eller har
skyddad folkbokföring filtreras bort helt, om man inte frågar med `ShowClassified=true`.

- `ShowClassified=true` fungerar bara för en applikation i API-gatewayen (WSO2) som är behörig enligt en tabell i
  Metakatalogen. Annars svarar Citizen 401, oavsett vilken person man frågar efter.
- party-overviews applikation måste därför registreras i Metakatalogen innan meddelandeflödet och noteringarna slås
  på ([§13.2]).
- Flaggorna `classified` och `protectedNR` har värdet `"J"` när de är satta och `"N"` när de inte är det.

party-overview frågar alltid med `ShowClassified=true`, i alla anrop till Citizen ([beslut 93]), och tolkar svaret så
här ([beslut 41]):

|                           `protectedNR`                           |     `classified`      | `registry_person.protection` |
|-------------------------------------------------------------------|-----------------------|------------------------------|
| `J`                                                               | valfritt              | `PROTECTED_REGISTRATION`     |
| inte `J`                                                          | `J`                   | `SECRECY_MARKING`            |
| `N` eller inget värde                                             | `N` eller inget värde | `NONE`                       |
| ett annat värde                                                   | inte `J`              | `UNKNOWN`                    |
| `N` eller inget värde                                             | ett annat värde       | `UNKNOWN`                    |
| Citizen har ingen post (204), eller personen saknas i batchsvaret |                       | `UNKNOWN`                    |

Varje flagga ger alltså sin nivå när den är `J`, ingen nivå när den är `N` eller saknas och `UNKNOWN` för ett annat
värde, och personen får den högsta av de två. Ett annat värde kan vara ett skydd som tolkningen inte känner till, och
loggas på WARN med flaggans namn men utan värdet, som finns i `registry_person`. Den nattliga kontrollen får samma
värde igen, så personen förblir `UNKNOWN` och varningen kommer tillbaka varje natt tills tolkningen har uppdaterats.
README har frågan som hittar personerna.

Ingen post tolkas som okänd status och inte som `NONE`. Utan `ShowClassified=true`, eller med en behörighet som
filtrerar i stället för att ge 401, saknas just de skyddade personerna i svaret. De ska då inte räknas som oskyddade. C3
verifierar att en saknad behörighet ger 401.

Citizens dokumentation säger inte uttryckligen vilken flagga som betyder vad. Tolkningen bygger på namngivningen, och
den verifieras mot testpersoner i C3. En felaktig tolkning skulle bara ändra vilken nivå som visas, eftersom
hanteringen nedan är densamma för båda nivåerna.

Värdena i `classified` och `protectedNR` sparas också som Citizen gav dem, i personens rad i `registry_person`
([§5.3], [beslut 41]). Värdena trimmas, och ett
tomt värde blir null. Ett värde som är längre än kolumnen kortas, och det loggas på WARN med värdets längd. Båda är
null när Citizen saknar post för personen. När Citizen inte svarar lämnas de orörda.

I övrigt hålls svaret från Citizen bara i minnet. Namn och adress ur svaret används bara när en notering eller en
kontaktperson från REST skapar en privatkund, och när den nattliga kontrollen eller ändringskön fyller i dem eller
håller adressen aktuell ([§5.2]). Ingenting ur svaret loggas.

**Okänd skyddsstatus (`UNKNOWN`).** Folkbokföringen ger kunden `UNKNOWN` när statusen inte går att få
([beslut 48]):

- Citizen svarar inte, svarar 5xx, 429 eller 408, eller har en öppen circuit breaker när ett meddelande skapar en
  privatkund eller en enskild firma vars person saknas i `registry_person` eller har `UNKNOWN`. Meddelandet tillämpas
  ändå ([beslut 48]). En saknad rad skapas med `UNKNOWN`, och en befintlig rad lämnas orörd.
- Citizen har ingen post för personen eller ägaren (se tabellen ovan).
- Det går inte att avgöra om en ny företagskund är en enskild firma, eller vem som äger den: LegalEntity eller Citizen
  svarar inte, LegalEntity känner inte partyId:t, ägarens nummer finns inte i Citizen, eller organisationsnumret, när
  det inte finns i meddelandet, saknas i LegalEntitys svar eller har fel format eller kontrollsiffra. Kunden har då
  inget `registry_party_id`, men har `registry_party_unknown`.
- Kunden fanns när statusen kontrollerades, men hann raderas innan meddelandet eller noteringen skrevs. Ett företag får
  då `registry_party_unknown`. En privatkund får personens rad, som skapas med `UNKNOWN` om den saknas.

När en notering eller en kontaktperson från REST skapar kunden blir svaret i stället 503 om Citizen eller LegalEntity
inte svarar ([§7.2]).

Så länge statusen är okänd gäller följande:

- Uppgifterna sparas och indexeras som för andra nivåer.
- Den nattliga kontrollen tar med personens rad varje natt. För en kund med `registry_party_unknown` görs uppslaget av
  organisationsnumret och ägaren om varje natt, utom under uppehållet efter 404 från LegalEntity ([beslut 64]). När
  uppslaget lyckas sätts `registry_party_unknown` till falskt. En enskild firma får då ägaren som `registry_party_id`,
  och ett annat företag har inget `registry_party_id`. När Citizen svarar ersätts `UNKNOWN` med folkbokföringens nivå.
- Frontend visar `UNKNOWN` som okänd skyddsstatus och hanterar kunden som skyddad.

401 från Citizen ger inte `UNKNOWN`. Den betyder att behörigheten i Metakatalogen saknas, vilket är ett
konfigurationsfel. Meddelandet dead-letteras så att larmet går ([§7.2]). Undantaget är när 401:orna har öppnat
circuit breakern för Citizen ([§12]). Då når anropen inte Citizen utan ger `CallNotPermittedException`, och
skyddsstatusen blir `UNKNOWN` som när Citizen inte svarar, tills circuit breakern släpper igenom ett anrop igen. De
första meddelandena har då redan dead-letterats, så larmet har gått.

**Dokumentation.** README, javadoc för enumen `ProtectionLevel` och OpenAPI-specens beskrivning av `protectionLevel`
beskriver alla fem värden. För `UNKNOWN` står när värdet uppstår, att kunden ska hanteras som skyddad och att den
nattliga kontrollen ersätter det. För `UNVERIFIED` står att det bara gäller kontaktpersoner och att skyddet inte går att
kontrollera, också för en funktionär vars nummer inte finns eller vars `identity.type` är okänt ([§5.5]). Där står
också att värdet inte ersätts förrän källan skriver om kontaktpersonen, eller för en funktionär förrän företagets
profil skrivs igen. Beskrivningen säger att en nivå som inte är `NONE` betyder att uppgifterna inte får lämnas ut utan
prövning, och att konsumenten ansvarar för prövningen. `classified` och `protectedNr` beskrivs som Citizens värden.

**Hantering när kunden är skyddad** (`protection_level ≠ NONE`, [beslut 27]):

1. Namn, adresser, kontaktuppgifter, kontaktpersoner och företagsprofil sparas och uppdateras som för en oskyddad
   kund. Ingenting töms eller raderas när ett skydd tillkommer eller upphör, bara nivån ändras.
2. Kunden indexeras i OpenSearch med alla uppgifter. Sökträffen har kundens `protectionLevel`, `classified` och
   `protectedNr`, och `hasProtectedContacts`, som visar om någon synlig kontaktperson på kunden eller på kundens
   engagemang har nivån `UNKNOWN`, `SECRECY_MARKING` eller `PROTECTED_REGISTRATION`. `UNVERIFIED` räknas inte ([§6.2],
   [beslut 48]).
3. API:et returnerar uppgifterna med `protectionLevel`, `classified` och `protectedNr`, på kunden och på varje
   kontaktperson ([§5.3]). Frontend ska visa skyddet tydligt i varje vy och lista som rör kunden eller kontaktpersonen,
   skilja nivåerna åt, också `UNKNOWN`, och se till att uppgifterna inte lämnas ut utan prövning.
4. Läsningar av skyddade kunder loggas inte särskilt ([beslut 35]).

**Ordningen mellan svar.** Skyddet hämtas utanför transaktionen och skrivs i personens rad i `registry_person`, av
meddelandeflödet, den nattliga kontrollen och ändringskön ([§3.3], [§5.5]). Ett äldre svar kan därför komma fram efter
ett nyare. `checked` är tidpunkten då anropet till Citizen startade, för det svar som gäller. Ett svar skrivs bara om
dess anrop startade senare. Annars lämnas nivån och flaggorna orörda. När Citizen inte svarar ändras inte `checked`, och
för en ny rad är den då null.

**Låsning när personens rad skrivs** ([beslut 90]). Kundens nivå lagras på kunden men beror på personens rad. Den som
skriver ett svar i `registry_person` låser därför först, med `FOR UPDATE` i partyId-ordning, alla kunder som pekar på
personerna (`idx_customer_registry_party_id`), och sedan personernas rader. I samma transaktion räknas kundernas nivå
om. En ändrad nivå loggas som `PROTECTION_CHANGED`, och kunden markeras för omindexering ([§6.2]). Meddelandeflödet
låser i samma ordning, kunderna före `registry_person` ([§3.3]). En kund som skapas medan personens rad skrivs kan få
den gamla nivån. Med READ COMMITTED låser den som skriver svaret bara de kunder som redan finns, och transaktionen som
skapar kunden kan läsa personens rad innan svaret är skrivet. Den nattliga kontrollen räknar om nivån för alla kunder
som pekar på batchens personer, också när svaret inte ändrar raden, så felet består till nästa kontroll (se nedan och
[§13.3]). En rad som skapas för en ny kund eller kontaktrad ändrar ingen annan kunds nivå och kräver inga fler lås,
eftersom en kund som pekar på personen redan har en rad. Undantaget är en kund som skrevs medan rensningen raderade
personens rad. Rensningen skapar då raden på nytt, med samma låsning (se nedan).

**Nattlig kontroll.** `ProtectionRefreshScheduler` (`@Dept44Scheduled` med ShedLock) körs en gång per natt.

- Först raderas de kunder som inte har något kvar: varken engagemang, noteringar, kontaktpersoner från REST eller
  `CUSTOMER`-data ([§3.6], [beslut 69]). En sådan kund uppstår när en person raderas och kunden därmed förlorar sin
  sista kontaktperson från REST.
  - Kunderna hämtas med keyset på `id`, i batchar om `protection.batch-size`.
  - Varje kund raderas i en egen transaktion med READ COMMITTED. Den låses som vid en radering via REST, och
    kontrollen görs om efter låset, så att en kund som har hunnit få något av dem står kvar.
  - Raderingen är automatisk och följer reglerna i [§3.6]. Den loggas som `CUSTOMER_DELETED` med kanalen `SCHEDULER`.
- Därefter gallras tombstonerna för `CUSTOMER` i `source_object` som har varit tombstones i 30 dagar, räknat från
  `modified`, eller från `created` för en rad som raderingen skapade ([§3.4], [beslut 101]). De hittas med
  `idx_source_object_object_type_deleted` och raderas i batchar om `protection.batch-size`.
- Sedan hämtas tre slags kunder ([beslut 28]):
  - företag med `registry_party_unknown`, vars uppslag av organisationsnumret och ägaren görs om
  - företagskunder som saknar företagsprofil, och så länge ändringskön inte är konfigurerad även de vars natt för
    omhämtning det är. Den avgörs av kundens id: en hash av id:t modulo antalet dagar i
    `protection.profile-refresh-interval` (förval `P30D`) är lika med körningens dagnummer modulo samma tal. Profilen
    hämtas från LegalEntity ([§5.5], [beslut 59]). En profil som inte gick att hämta på sin natt hämtas på nästa natt
    för omhämtning ([§13.3]).
  - företagskunder vars `name_address_source_modified` är null, vars namn och adresser hämtas från LegalEntity
- Kunderna gås igenom med keyset på `id` i batchar om `protection.batch-size` (förval 100), så att en batch som
  misslyckas inte väljs igen i samma körning. Urvalet går i primärnyckelns ordning utan eget index, så en körning läser
  kundtabellen en gång.
- För en kund med `registry_party_unknown` görs uppslaget av organisationsnumret och ägaren om, som när kunden skapas.
  Hittas ägaren får kunden ägaren som `registry_party_id`, och `registry_party_unknown` sätts till falskt. Ägarens rad i
  `registry_person` skapas med `UNKNOWN` om den saknas, och genomgången av `registry_person` nedan hämtar ägarens status
  samma natt. Är kunden inte en enskild firma sätts `registry_party_unknown` till falskt, och kunden har inget
  `registry_party_id`.
- Svarar LegalEntity 404 sätts `legal_entity_not_found_checked` till tidpunkten då anropet startade, och ett svar med
  företaget sätter den till null. LegalEntity anropas sedan inte för kunden förrän den natt då
  `protection.legal-entity-not-found-backoff` (förval `P7D`) har gått, räknat i nätter från datumet för 404:an i
  tjänstens tidszon ([beslut 64]). Med `P7D` anropas LegalEntity igen den sjunde natten efter, också när den nattens
  körning startar några minuter tidigare på dygnet än anropet som gav 404. Ett företag med
  `registry_party_unknown`, ett företag utan profil eller namn, och ett företag vars profil ska hämtas om, tas inte med
  under tiden. En enskild firmas ägare kontrolleras ändå, eftersom ägarens rad i `registry_person` gås igenom som andra
  personers, men profilen hämtas inte. 5xx, en timeout eller en öppen circuit breaker ändrar inte
  `legal_entity_not_found_checked`.
- Varje batch skrivs i en egen transaktion med READ COMMITTED ([§3.3]). Batchens kunder låses med `FOR UPDATE` i
  partyId-ordning, som i meddelandeflödet. En kund som har hunnit raderas hoppas över och skapas inte på nytt.
  `registry_party_id`, `registry_party_unknown`, profilen och namnet skrivs, och nivån räknas om. De kunder vars nivå
  ändrades markeras för omindexering ([§6.2]). En batch som faller på deadlock görs om ([§3.6]).
- En företagskund vars `name_address_source_modified` är null får namn, postadress och besöksadress från LegalEntitys
  svar, mappade som i [§7.2], med `name_address_source_modified` satt till nuvarande tid ([§5.2]). En enskild firma får
  aldrig ägarens namn eller adress från Citizen, bara sina egna från LegalEntity. Ifyllnaden loggas som
  `NAME_ADDRESS_FILLED`, och kunden markeras för omindexering ([§8.1]).
- Därefter raderas de rader i `registry_person` som varken någon kund eller någon kontaktrad pekar på, i batchar om
  `protection.batch-size`. Varje batch låser först kunderna och sedan kontaktraderna som pekar på batchens personer,
  med `FOR UPDATE`, och väntar då ut ett meddelande som skriver dem. Tabellerna låses i samma ordning som i
  meddelandeflödet ([§3.3]), men raderna inom en tabell i ordningen i indexet på `registry_party_id`. Låser ett
  meddelande två av dem i omvänd ordning blir det en deadlock, och batchen görs om ([§3.6]). Därefter låses raderna för
  de personer som inget pekar på, en i taget i partyId-ordning, som i meddelandeflödet. Raderingen väntar alltså aldrig
  på en persons rad, och den kontrollerar igen att ingen kund eller kontaktrad pekar på raden, så en rad som ett
  meddelande har hunnit peka på står kvar. Rensningen görs före genomgången av `registry_person`, så att Citizen
  inte anropas för en person som har förlorat sin sista kund under dagen eller i körningens första steg. Sedan skapas
  en rad med `UNKNOWN` för varje `registry_party_id` på en kund eller en kontaktrad som saknar rad. Det händer när ett
  meddelande skrev kunden eller kontaktraden samtidigt som raden rensades. Kunderna som pekar på personen låses innan
  raden skapas, som ovan, och deras nivå räknas om. Genomgången nedan ger raden folkbokföringens nivå samma natt.
- Sedan gås `registry_person` igenom med keyset på `id`, i batchar om `protection.batch-size`. De rader vars `checked`
  saknas eller är äldre än körningens start tas med. Citizen anropas en gång per kommun i batchen, med radernas
  `municipality_id`. Svaren skrivs med ordningsvakten i en transaktion per batch, med låsningen ovan: först kunderna som
  pekar på batchens personer, sedan personernas rader. Nivån räknas om för alla kunder som pekar på batchens personer,
  också när svaret inte ändrar raden, så att en kund som fick den gamla nivån medan raden skrevs får rätt nivå (se
  ovan). Svarar Citizen inte lämnas raderna och kunderna orörda.
- En privatkund som pekar på en person i batchen, och vars `name_address_source_modified` är null, får namn och
  adress från svaret, med `name_address_source_modified` satt till nuvarande tid ([§5.2]). Det gäller t.ex. en kund
  som bara har skapats av meddelanden utan namn, eller som skapades med `UNKNOWN` när en notering skapade den
  ([§7.2]). Ifyllnaden loggas som `NAME_ADDRESS_FILLED`, och kunden markeras för omindexering ([§8.1]).
- Övriga privatkunder som pekar på en person i batchen får svarets adress när deras adress från Citizen skiljer sig
  från den, också när namn och övriga adresser kommer från meddelanden ([§5.2]). Adresserna skiljer sig när typen
  eller något fält skiljer, och när bara den ena finns. En ny särskild postadress ersätter alltså
  folkbokföringsadressen, och när den tas bort kommer folkbokföringsadressen tillbaka. Har personen ingen adress i
  svaret raderas kundens adress från Citizen, men har Citizen ingen post för personen ändras den inte. Bytet ändrar
  inte `name_address_source_modified`. Det loggas som `CITIZEN_ADDRESS_UPDATED`, och kunden markeras för
  omindexering ([§8.1]).
- Ändringskön startar samma kontroll direkt för en person som har ändrats ([§5.5]).
- Nekar Citizen eller LegalEntity tjänsten åtkomst, med 401, 403 eller en nekad token, avslutas passet, eftersom varje
  senare anrop också skulle nekas ([beslut 121]). Det loggas en gång på ERROR, med integrationen och statusen, och de
  svar som batchen redan har hämtat skrivs inte.
- Ett annat 4xx gäller det som anropet frågade efter. Det loggas på WARN med integrationen och statusen, och resten av
  passet körs. Från LegalEntity hoppas bara det företaget över.
- Svarar Citizen 400 delas anropet i två, om och om igen, tills de personer som ger felet är hittade. Bara de hoppas
  över, och övriga kontrolleras ([beslut 121]). En körning delar högst 100 anrop. När de är slut, eller när Citizen
  svarar med ett annat 4xx, hoppas alla personer i anropet över. Batchens personer i andra kommuner kontrolleras ändå.
- En batch som faller av ett annat skäl än att en integration inte svarar loggas utan det den gäller och hoppas över,
  och övriga batchar körs. I passet över kunder utan innehåll och vid uppslaget av företag gäller det en enskild kund.
- En enskild kund eller person som ger ett fel namnges med sitt partyId ([beslut 122]).
- En batch som inte går att läsa, t.ex. för att anslutningen till databasen bryts, avslutar sitt pass.
- De senare passen körs i samtliga fall. Körningen slutar sedan med ett fel med antalet fel och de partyId som gav fel,
  så att jobbets health-indikator i dept44 är `RESTRICTED` tills en senare körning lyckas ([§12.3], [beslut 97]).
- En person som inte har kontrollerats i tid larmar, oavsett varför kontrollen uteblev ([§12.3], [beslut 97]).

## 5.5 Företagsuppgifter

En företagskund har en profil med uppgifter från LegalEntity, som hämtar dem från Bolagsverket och SCB:s
företagsregister ([beslut 58]). Profilen syns för alla namespaces, som kundens namn ([§5.1]).

|                                                                     Uppgift                                                                     |                               Från LegalEntity                               |                                     Kolumn ([§4.3])                                      |
|-------------------------------------------------------------------------------------------------------------------------------------------------|------------------------------------------------------------------------------|------------------------------------------------------------------------------------------|
| Juridisk form enligt SCB, t.ex. `49` "Övriga aktiebolag"                                                                                        | `legalForm`                                                                  | `legal_form_code`, `legal_form_name`                                                     |
| Företagsform enligt Bolagsverket, t.ex. "Aktiebolag"                                                                                            | `form`                                                                       | `company_form`                                                                           |
| Kommunen där företaget har sitt säte, t.ex. `2281` "Sundsvall kommun". Kan skilja sig från kundens `municipality_id`.                           | `countyMunicipalityCode`, `municipality`                                     | `registered_office_municipality_code`, `registered_office_municipality_name`             |
| Registrering och avregistrering, med orsak                                                                                                      | `registerDate`, `unRegisterDate`, `unRegisterReasonCode`, `unRegisterReason` | `registered`, `deregistered`, `deregistration_reason_code`, `deregistration_reason_name` |
| Pågående likvidation, konkurs eller rekonstruktion                                                                                              | `liquidationOrRestructuring[]`                                               | `enterprise_proceeding`                                                                  |
| Antal anställda, som storleksklass                                                                                                              | `employeeSize`                                                               | `employee_size_code`, `employee_size_name`                                               |
| Omsättning, som storleksklass, och året den gäller                                                                                              | `annualRevenue`, `revenueYear`                                               | `revenue_size_code`, `revenue_size_name`, `revenue_year`                                 |
| Antal arbetsställen                                                                                                                             | `totalWorkplaces`                                                            | `workplace_count`                                                                        |
| Verksamhetsbeskrivning                                                                                                                          | `businessDescription`                                                        | `business_description`                                                                   |
| Registrerad e-post och telefon                                                                                                                  | `eMail`, `phoneNumber`                                                       | `email`, `phone_number`                                                                  |
| Arbetsställen: CFAR-nummer, namn, om det är huvudarbetsstället, postadress och besöksadress, telefon, storleksklass för anställda och SNI-koder | `workplaces[]`                                                               | `enterprise_workplace`, `enterprise_workplace_address`, `enterprise_workplace_sni_code`  |
| SNI-kodernas sökväg, från avdelningen till koden (se nedan)                                                                                     | kommer med F3                                                                | `sni_classification`                                                                     |
| Funktionärer, t.ex. styrelseledamöter, firmatecknare och revisorer: namn och funktion                                                           | `engagements[]` från engagemangsanropet ([§7.2])                             | kontaktpersoner i `contact` med `source = LEGAL_ENTITY` (se nedan)                       |

Antalet anställda finns bara som storleksklass, t.ex. "200–499 anställda", eftersom SCB sekretesskyddar det exakta
antalet.

**SNI-koder.** SCB registrerar SNI-koder både för företaget och för vart och ett av dess arbetsställen, och företagets
koder räknas fram ur arbetsställenas. LegalEntity ger bara arbetsställenas koder. party-overview sparar dem per
arbetsställe och räknar fram företagets när profilen läses och indexeras:

- En kod med tomt `sniId` sparas inte. LegalEntity ger ett sådant element först för varje arbetsställe.
- Koden sparas utan punkter och blanksteg, så att `62.010` och `62010` blir samma kod.
- Varje kod tas med en gång. Koderna från huvudarbetsstället (`mainWorkplace = true`) kommer först, i LegalEntitys
  ordning. Saknas huvudarbetsställe hoppas steget över, och finns flera tas de i LegalEntitys ordning, som sparas i
  `enterprise_workplace.ordinal` ([§4.3]).
- Sedan kommer övriga koder, ordnade efter storleksklassen hos det största arbetsställe som har koden, störst först, och
  därefter efter kod. Storleksklassen jämförs som tal, och en klass som saknas eller inte är ett tal räknas som minst.
- Koden på plats 1 är företagets huvudnäring, och dess namn är företagets bransch.

För SCA Forest Products, med tio arbetsställen, ger det 70100, 72190, 86212 och 91012, och branschen "Verksamheter som
utövas av huvudkontor".

**SNI-kodernas sökväg** ([beslut 72]). Varje SNI-kod visas med sin sökväg i SNI, från avdelningen till koden själv. SNI
har fem nivåer:

|    Nivå     |  `level`   |     Kod      |                     Exempel                     |
|-------------|------------|--------------|-------------------------------------------------|
| Avdelning   | `SECTION`  | en bokstav   | `I` "Hotell- och restaurangverksamhet"          |
| Huvudgrupp  | `DIVISION` | två siffror  | `56` "Restaurang-, catering- och barverksamhet" |
| Grupp       | `GROUP`    | tre siffror  | `563` "Barverksamhet"                           |
| Undergrupp  | `CLASS`    | fyra siffror | `5630` "Barverksamhet"                          |
| Detaljgrupp | `SUBCLASS` | fem siffror  | `56300` "Barverksamhet"                         |

LegalEntity ger bara koden och dess namn. Sökvägen kräver en ändring i LegalEntity, F3 ([§13.1]): varje kod i
`workplaces[].sniCodes[]` ska ha kod och namn för varje nivå, från avdelningen till koden själv, i ordning. Vilka fält
som ger sökvägen verifieras när LegalEntity har ändrats.

party-overview sparar sökvägen som ett träd i `sni_classification`, med en nod per kod ([§4.3]). Noden har kod, nivå,
namn och förälderns kod. Arbetsställets kod pekar på sin nod med koden, utan FK, och företagets framräknade koder slås
upp på samma sätt.

- Sökvägen valideras innan den sparas. Första noden är en bokstav och den andra två siffror. Varje följande nod har en
  siffra mer än föräldern och börjar med förälderns kod. Sista noden är koden själv. Nivån följer av platsen i
  sökvägen.
- En sökväg som bryter mot reglerna sparas inte, och en WARN utan värden skrivs. Koden sparas ändå på arbetsstället.
- Noderna skrivs när profilen skrivs, i samma transaktion, också när bara `fetched` flyttas fram. De läses först, och
  bara de noder som saknas eller har en annan nivå, förälder eller namn skrivs, en i taget med `saveAndFlush`, sorterade
  på nivå och kod. Föräldern skrivs då före barnet, och två transaktioner låser noderna i samma ordning. En nod som en
  annan transaktion skapar samtidigt ger en dubblerad nyckel, och transaktionen görs om ([beslut 92]).
- Den senaste skrivningen vinner. En ändrad nod gäller direkt för alla kunder med koden, utan att deras profiler skrivs
  om.
- Noderna raderas aldrig. Trädet växer med klassifikationen, inte med antalet kunder.
- Sökvägarna för ett svar läses med en fråga, en rekursiv CTE från kodernas noder uppåt ([§6.1]).
- En kod som saknar nod får en tom sökväg. Det gäller alla koder tills LegalEntity ger sökvägen, och en kod vars
  sökväg inte gick att validera. Eftersom alla kunder delar trädet får koden sin sökväg så fort något företag med
  koden hämtas med en giltig sökväg.
- Sökvägen indexeras inte ([§6.2]), så en ändrad nod kräver ingen omindexering.

Arbetsställenas adresser mappas som företagets ([§7.2]). Arbetsställena läses sidvis med en egen endpoint, med
huvudarbetsstället först ([§6.1]).

**Funktionärer** ([beslut 70]). Funktionärerna hämtas med LegalEntitys engagemangsanrop varje gång profilen hämtas, med
organisationsnumret från anropet för företaget ([§7.2]). Varje post i svarets `engagements[]` blir en kontaktperson på
företagskunden, och de visas i kundens `contactPersons[]` ([§5.3]).

- Raden i `contact` har `source = LEGAL_ENTITY`, `contact_type = CONTACT_PERSON`, inget `engagement_id` och inget
  namespace. Namnet är postens `name`, och rollen är beskrivningarna i `relations[]`, i LegalEntitys ordning och med
  kommatecken emellan.
- Numret i `identity.code` är ett personnummer, som slås upp till partyId via Citizen, eller ett organisationsnummer,
  t.ex. för ett revisionsbolag, som slås upp via LegalEntity ([§7.1]). `identity.type` avgör vilket, utan hänsyn till
  skiftläge: `PERSONNUMMER` och `SAMORDNINGSNUMMER` är ett personnummer, med 10 eller 12 siffror, och
  `ORGANISATIONSNUMMER` ett organisationsnummer. Värdena bekräftas av verifieringen i [§13.1]. Numret sparas aldrig.
  `registry_party_id`, `fallback_protection` och raden i `registry_person` sätts som för andra kontaktpersoner, och
  skyddsnivån räknas fram på samma sätt.
- Ett nummer som inte finns, och ett okänt värde i `identity.type`, ger en kontaktperson utan partyId, med `UNVERIFIED`.
- 404 från engagemangsanropet ger en profil utan funktionärer. Anropet görs inte för en enskild firma, och dess profil
  har inga funktionärer.
- Svarar Citizen eller LegalEntity inte, svarar 5xx, 429 eller 408, eller har öppen circuit breaker när funktionärerna
  hämtas eller deras nummer slås upp, skrivs ingen profil den gången. En ny företagskund skapas då utan profil, i
  meddelandeflödet utan omförsök och via REST utan 503, och den nattliga kontrollen hämtar profilen ([§3.7]). Ett
  meddelande från ändringskön görs om, som när LegalEntity inte svarar.
- Funktionärerna ersätts som helhet när profilen skrivs. En funktionärs rad raderas bara när personen raderas med
  `CUSTOMER DELETE` eller via REST, inte vid en automatisk radering, och kommer då tillbaka nästa gång profilen ändras
  ([§3.6]).
- Vad `identity.code`, `identity.type` och `relations[]` innehåller verifieras i C3 ([§13.1]).

**Det som inte sparas:**

- `fullSignatureDescription`, som är fritext med namn och personnummer
- `officers`, som är fritext med funktionärernas namn
- aktiekapital, antal aktier, valuta och räkenskapsår
- kommun och län i adresserna, utöver orten
- `organizationNumber`, eftersom kunden identifieras med partyId:t ([§5.4])
- namn och adresser, som följer [§5.2]

Ingenting ur LegalEntitys svar loggas. Tomma strängar och värden med bara blanksteg blir null, övriga värden trimmas,
och ett värde som är längre än kolumnen kortas när profilen och funktionärerna skrivs, t.ex. en funktionärs
funktioner i `contact.role`.

**När profilen skrivs:**

- när en företagskund skapas, av ett meddelande eller en notering, från samma anrop till LegalEntity som avgör om
  kunden är en enskild firma ([§3.3], [§7.2]). Anropet görs därför även när organisationsnumret finns i meddelandet.
  Svarar LegalEntity inte får kunden ingen profil, men ett organisationsnummer från meddelandet räcker ändå för att
  känna igen en enskild firma.
- när ändringskön säger att företaget har ändrats (se nedan)
- i den nattliga kontrollen, för en företagskund som saknar profil, och så länge ändringskön inte är konfigurerad en
  gång per `protection.profile-refresh-interval` för varje företagskund ([§5.4], [beslut 59])

Profilen skrivs under kundens lås. Ändringskön och den nattliga kontrollen låser kunden med `FOR UPDATE`. En kund som
har hunnit raderas hoppas över och skapas inte på nytt. `fetched` är tidpunkten då anropet till LegalEntity startade,
och en profil skrivs bara om den är nyare än den sparade. Anropen görs utanför transaktionen, så två flöden kan skriva
i omvänd ordning mot den de hämtade i. Då vinner den senaste hämtningen.

`content_hash` är en SHA-256 av den mappade profilen med arbetsställen, förfaranden och funktionärer, där funktionärerna
har partyId i stället för nummer. SNI-kodernas sökvägar ingår inte, eftersom de sparas i trädet och inte i profilen.
Är den oförändrad flyttas bara `fetched` fram, utan loggrad och utan omindexering.
Annars ersätts profilen som helhet, och en profil som skrivs av ändringskön eller den nattliga kontrollen loggas som
`PROFILE_UPDATED` ([§8.1]).

**Skyddad identitet.** En enskild firmas profil är uppgifter om ägaren. Den sparas också när kunden är skyddad, och
kundens `protectionLevel` visar att den inte får lämnas ut utan prövning ([§5.4]). Firman är ändå en egen part, och en
radering av ägaren raderar den inte ([§3.6]).

**Ändringskön** ([beslut 59]). Kön finns inte ännu, och dess meddelandemodell är inte fastställd ([§13.1]). Den ska
innehålla ändringar av alla företag och personer, med lättviktig information: vad som har hänt, med vilken part och
lite metadata. party-overview kräver följande av ett meddelande:

|              Uppgift              |                                                  Krav                                                  |
|-----------------------------------|--------------------------------------------------------------------------------------------------------|
| Partens partyId                   | **krav**. Aldrig personnummer eller organisationsnummer, så att kön inte innehåller dem.               |
| Partens typ, företag eller person | **krav**                                                                                               |
| Vad som har hänt                  | **krav**. Används för att kasta händelser som inte berör party-overview, när händelsetyperna är kända. |
| Ett unikt id per meddelande       | **krav**, ett UUID, för spårbarhet. Det sparas i den tekniska loggen som `message_id` ([§4.3]).        |

Det mesta i kön berör inte party-overview. `RegistryChangeListener` slår därför först upp partyId:t i index: kunderna
med partyId:t (`idx_customer_party_id`), de enskilda firmor som personen äger (`idx_customer_registry_party_id`) och
personens rad i `registry_person` (`uq_registry_person_party_id`). Ett meddelande som inte berör något av dem kastas
utan anrop.
Ett meddelande med fel format dead-letteras direkt. Loggrader från ändringskön har kanalen `MESSAGE` och meddelandets
id, men ingen källa och ingen objekttyp.

Ett meddelande om ett **företag** som är kund uppdaterar profilen:

- LegalEntity `GET /{municipalityId}/{legalEntityId}` anropas en gång, utanför transaktionen. Profilen skrivs sedan
  för kunden i varje kommun, i en transaktion per kund.
- LegalEntitys svar avgör profilen, inte meddelandet. Därför spelar meddelandenas ordning och dubbletter ingen roll, och
  kön behöver ingen single-active-consumer.
- 404 från LegalEntity lämnar profilen orörd och loggas som `PROFILE_NOT_FOUND` i den tekniska loggen ([§8.1]).
  WARN-raden i loggen har inget id.

Ett meddelande om en **person** startar kontrollen av skyddad identitet direkt, i stället för nästa natt ([§5.4]):

- Citizen `POST /{municipalityId}/batch?ShowClassified=true` anropas en gång för personen, utanför transaktionen.
- Svaret skrivs sedan i en transaktion, med ordningsvakten och låsningen i [§5.4]: först de kunder som pekar på
  personen, alltså personen som kund i varje kommun och de enskilda firmor som personen äger, och sedan personens rad i
  `registry_person`. Kundernas nivå räknas om, och den nya nivån gäller då också för personens alla kontaktrader
  ([§5.3]).
- En privatkund vars `name_address_source_modified` är null får namn och adress från svaret, och övriga privatkunder
  får svarets adress när deras adress från Citizen skiljer sig från den, som i den nattliga kontrollen.

Meddelandet har ingen kommun, men både Citizen och LegalEntity tar en kommun i sökvägen. Anropet görs med kommunen för
den första träffen i id-ordning, eftersom svaret är detsamma för alla kommuner.

När LegalEntity eller Citizen inte svarar, eller svarar 5xx, 429 eller 408, görs meddelandet om. Till sist dead-letteras
det och larmet går ([§12.1]). Den nattliga kontrollen finns kvar som skyddsnät.

## 5.6 Kontaktinställningar

ContactSettings håller kontaktinställningar per kommun och partyId: de e-postadresser och mobilnummer som en person
eller ett företag vill bli kontaktad på. ContactSettings publicerar dem som `CONTACT_SETTING` ([§11.6], [beslut 71]).

- party-overview sparar varje inställning i `contact_setting`, en rad per kommun och partyId, också när personen inte
  är kund ([§4.3]). Tabellen har ingen FK till kunden.
- När personen är kund i kommunen visas kanalerna i kundens `contactChannels[]`, tillsammans med uppgifterna från
  `CUSTOMER`-meddelanden ([§5.3]). De har inget namespace och visas med och utan filter. De indexeras i
  `contacts_global` och `phones_global` ([§6.2]). En person som blir kund senare får dem direkt, utan nytt meddelande.
- Meddelandet klassas inte med partsrollerna, och det hoppar över uppslagen i steg 2–5 i [§3.3].
- Raden nycklas på inställningens id, som också är objektets id i `source_object`, och versionen styrs som för andra
  objekt ([§3.4]). Tombstonen innehåller därför inga personuppgifter.
- Ett `UPDATE` ersätter kanalerna. ContactSettings ska ha högst en inställning per kommun och partyId, och CS1 lägger
  till en unik nyckel för det ([§11.6]). Versionen gäller bara samma id. En rad för samma partyId med ett annat id
  ersätts därför bara om meddelandets `sourceModified` är nyare än radens `source_modified`.
- Ett `DELETE` tar bort raden med inställningens id, så ett sent `DELETE` för en borttagen inställning rör inte en ny.
- En inställning skapar ingen kund och håller ingen kund kvar vid en automatisk radering ([§3.6]).
- Finns kunden låses den med `FOR UPDATE`, ändringen loggas som `CONTACT_SETTING_UPDATED` eller
  `CONTACT_SETTING_DELETED`, och kunden markeras för omindexering ([§8.1]). Finns kunden inte skrivs ingen loggrad,
  eftersom loggen förs per kund. Kunden läses då igen efter commit, och finns den markeras den för omindexering, i en
  egen transaktion med `DeadlockRetry` ([beslut 92]). En kund som skapades samtidigt kan annars ha indexerats innan
  inställningen var committad. Markeringen efter commit är ett undantag från [beslut 25]. Dör podden innan den skrivs
  saknar sökdokumentet kanalerna tills kunden ändras igen eller indexet byggs om ([§13.3]).
- När en person raderas med `CUSTOMER DELETE` eller via REST raderas också personens rad i `contact_setting`. Den
  kommer tillbaka nästa gång inställningen ändras i ContactSettings. En automatisk radering av kunden lämnar raden.

## 5.7 Etiketter

Verksamheterna kan sätta etiketter på kunder, som etiketter i Jira ([beslut 73]). Etiketterna finns i en katalog per
kommun, `label`, och kunden pekar på sina etiketter i `customer_label` ([§4.3]).

**Katalogen**

- En etikett har kommun, namn och ett valfritt namespace. En etikett utan namespace är global. Namespace går inte att
  ändra, och det går inte att byta namn på en etikett.
- Namnet trimmas och ska sedan vara 1–64 tecken utan kontrolltecken, annars blir svaret 400. Det är unikt per kommun och
  namespace utan hänsyn till stora och små bokstäver: `VIP` och `vip` är samma etikett, men `Hög` och `Hog` är olika.
  Samma namn kan finnas globalt och i flera namespaces. Namnet visas som det skrevs när etiketten skapades.
- Medan användaren skriver hämtas förslag med `POST /{municipalityId}/labels/search?namespace=`, med texten som
  `query` i kroppen, så att den aldrig står i en URL ([§6.1], [beslut 46]). Svaret är de etiketter vars namn innehåller
  texten, utan hänsyn till stora och små bokstäver, enligt filtret i [§5.1]. `%` och `_` i `query` matchar sig själva.
- Finns ingen etikett som passar skapas den med `POST /{municipalityId}/labels`. Etiketten läses först med den unika
  nyckeln. Saknas den skapas den med `saveAndFlush`, och svaret blir 201 med `Location`. Annars fanns den redan, och
  svaret blir 303 See Other med den befintliga etikettens URI i `Location` ([beslut 73]). Skapar någon annan samma
  etikett samtidigt ger det en dubblerad nyckel, och `DeadlockRetry` gör om anropet, som då hittar etiketten och svarar
  303 ([beslut 92]).

**Kundens etiketter**

- `PUT /{municipalityId}/customers/{partyId}/labels/{labelId}` lägger etiketten på kunden, och `DELETE` på samma URI
  tar bort den ([§6.1]). Svaret på `PUT` är 201 med `Location` när etiketten läggs på och 204 när kunden redan har den.
  Då ändras ingenting och ingen loggrad skrivs.
- Etiketten ska finnas i kundens kommun, annars blir svaret 404. Namespace är ett filter och ingen behörighet, så vilken
  etikett som helst i kommunen kan läggas på ([§5.1]).
- En kund har högst 50 etiketter. `PUT` på en 51:a etikett ger 409, och etiketten läggs inte på.
- Etiketter skapar aldrig en kund, och saknas kunden blir svaret 404. De håller inte heller kvar en kund vid en
  automatisk radering ([§3.6]).
- Kunden låses med `FOR UPDATE` ([§3.6]). Sedan läses kundens etiketter, och etiketten skrivs bara om kunden inte redan
  har den. Varje etikett som läggs på eller tas bort loggas som `LABEL_ADDED` eller `LABEL_REMOVED` med
  `performed_by`, och kunden markeras för omindexering ([§8.1]).
- Kundens etiketter finns i kundens `labels[]` och under `GET /{municipalityId}/customers/{partyId}/labels`, sorterade
  på namn och enligt filtret i [§5.1]. `GET` på en enskild etikett hos kunden ger 404 när kunden inte har den.
- Namnen indexeras i `labels_ns_<namespace>`, och namnen på etiketter utan namespace i `labels_global` ([§6.2]).
- Etikettnamnen skrivs aldrig till applikationsloggen, eftersom de är fritext om kunden.

**Radering**

- När en kund raderas, på vilket av sätten i [§3.6] som helst, raderar `fk_customer_label_customer_id` kundens rader i
  `customer_label`. Etiketterna finns kvar i katalogen.
- `DELETE /{municipalityId}/labels/{labelId}` raderar etiketten för alla kunder, i en transaktion:
  1. Etiketten låses med `FOR UPDATE`. En kund som samtidigt får etiketten väntar då på FK-kontrollen.
  2. Kunderna som har etiketten läses via `idx_customer_label_label_id`.
  3. Etiketten raderas med Hibernate, och databasens kaskad, `fk_customer_label_label_id`, raderar referenserna
     ([§4.2]).
  4. Varje kund loggas som `LABEL_REMOVED` och markeras för omindexering. Markeringarna skrivs före commit i
     `customer_id`-ordning, som andra markeringar ([§6.2]).
- Samma kaskad gäller när etiketten raderas direkt i databasen med `delete from label where id = ?`. Då skrivs ingen
  loggrad, och sökindexet byggs om som efter andra raderingar direkt i databasen ([beslut 25a]).
- Läggs en etikett på en kund medan etiketten raderas misslyckas FK-kontrollen när raderingen är klar. Svaret blir 404,
  som för en okänd etikett, och ingen etikett läggs på.
- Anropen görs om vid deadlock, som andra REST-anrop som skriver ([§3.6]).

[§3.3]: 03-meddelanden.md#33-flödet-genom-tjänsten
[§5.4]: #54-skyddad-identitet
[§6]: 06-rest-api.md
[§7.2]: 07-integrationer.md#72-citizen-och-legalentity
[beslut 48]: 00-beslutslogg.md#beslut-48-okänd-skyddsstatus-när-citizen-inte-svarar
[beslut 27]: 00-beslutslogg.md#beslut-27-skyddad-identitet-med-tre-nivåer
[beslut 35]: 00-beslutslogg.md#beslut-35-ingen-särskild-loggning-av-läsningar-av-skyddade-kunder
[§13.2]: 13-risker-och-oppna-fragor.md#132-förutsättningar-före-driftsättning
[beslut 41]: 00-beslutslogg.md#beslut-41-tolkningen-av-citizens-skyddsflaggor
[§6.2]: 06-rest-api.md#62-kundsökning-opensearch
[beslut 28]: 00-beslutslogg.md#beslut-28-skyddsstatus-från-citizen-vid-skapandet-och-varje-natt
[beslut 52]: 00-beslutslogg.md#beslut-52-kontaktpersoner-kontrolleras-mot-skyddad-identitet
[beslut 54]: 00-beslutslogg.md#beslut-54-enskilda-firmor-kontrolleras-mot-folkbokföringen
[§3.6]: 03-meddelanden.md#36-kundradering
[§8.1]: 08-teknisk-logg.md#81-utfall-i-den-tekniska-loggen
[§5.3]: #53-kunder-kontaktpersoner-och-kontaktuppgifter
[beslut 57]: 00-beslutslogg.md#beslut-57-en-kund-kan-ha-flera-adresser-och-en-kontaktperson-har-en
[§5.2]: #52-namn-och-adress
[§5.5]: #55-företagsuppgifter
[§5.1]: #51-synlighet-per-namespace
[§4.3]: 04-datamodell.md#43-tabellerna
[beslut 58]: 00-beslutslogg.md#beslut-58-företagsuppgifter-lagras-i-en-egen-profil
[beslut 59]: 00-beslutslogg.md#beslut-59-ändringskön-uppdaterar-företagsprofilen-och-kontrollerar-personers-skydd
[beslut 64]: 00-beslutslogg.md#beslut-64-den-nattliga-kontrollen-väntar-efter-404-från-legalentity
[beslut 69]: 00-beslutslogg.md#beslut-69-den-nattliga-kontrollen-raderar-kunder-utan-innehåll
[§13.1]: 13-risker-och-oppna-fragor.md#131-öppna-frågor
[§12.1]: 12-drift.md#121-larm-för-dead-letter-köer
[§6.1]: 06-rest-api.md#61-endpoints
[beslut 61]: 00-beslutslogg.md#beslut-61-noteringar-ändras-med-optimistisk-låsning
[beslut 65]: 00-beslutslogg.md#beslut-65-verksamheter-lägger-till-egna-kontaktpersoner-via-rest
[§13.3]: 13-risker-och-oppna-fragor.md#133-risker
[beslut 7]: 00-beslutslogg.md#beslut-7-synlighet-för-engagemang-kontaktuppgifter-och-noteringar
[beslut 25]: 00-beslutslogg.md#beslut-25-fritextsökning-med-hibernate-search-och-en-indexeringskö
[beslut 46]: 00-beslutslogg.md#beslut-46-sökfrågan-skickas-i-kroppen
[§3.5]: 03-meddelanden.md#35-tillämpning
[beslut 15]: 00-beslutslogg.md#beslut-15-partsrollerna-avgör-vem-som-är-kund-och-kontaktperson
[§7.1]: 07-integrationer.md#71-uppslag-av-partyid
[beslut 70]: 00-beslutslogg.md#beslut-70-ett-företags-funktionärer-blir-kontaktpersoner
[beslut 22]: 00-beslutslogg.md#beslut-22-kontaktuppgifter-lagras-per-engagemang
[§11.6]: 11-publicerare.md#116-contactsettings-contact_setting
[beslut 71]: 00-beslutslogg.md#beslut-71-kontaktinställningarna-sparas-för-alla-med-partyid
[§3.4]: 03-meddelanden.md#34-versionsmatrisen
[§5.6]: #56-kontaktinställningar
[§3.7]: 03-meddelanden.md#37-felhantering
[beslut 72]: 00-beslutslogg.md#beslut-72-sni-kodernas-sökväg-kommer-från-legalentity-och-lagras-som-ett-träd
[beslut 73]: 00-beslutslogg.md#beslut-73-etiketter-finns-i-en-katalog-som-kunden-pekar-på
[§4.2]: 04-datamodell.md#42-gemensamt-för-alla-tabeller
[beslut 25a]: 00-beslutslogg.md#beslut-25a-ingen-databastrigger-för-raderingar-i-sökindexet
[§5.7]: #57-etiketter
[§12.2]: 12-drift.md#122-larm-för-oklassade-partsroller
[beslut 90]: 00-beslutslogg.md#beslut-90-folkbokföringens-status-lagras-en-gång-per-person
[beslut 92]: 00-beslutslogg.md#beslut-92-rader-skapas-med-spring-data-och-en-samtidig-dubblett-görs-om
[beslut 93]: 00-beslutslogg.md#beslut-93-citizen-anropas-med-showclassifiedtrue-i-alla-anrop
[§12]: 12-drift.md
[§12.3]: 12-drift.md#123-larm-för-den-nattliga-kontrollen
[beslut 121]: 00-beslutslogg.md#beslut-121-bara-nekad-åtkomst-avslutar-ett-pass-i-den-nattliga-kontrollen
[beslut 122]: 00-beslutslogg.md#beslut-122-den-nattliga-kontrollen-namnger-den-kund-eller-person-som-ger-ett-fel
[beslut 97]: 00-beslutslogg.md#beslut-97-den-nattliga-kontrollen-har-ett-eget-larm
[beslut 21]: 00-beslutslogg.md#beslut-21-namn-och-adress-nyast-vinner
[beslut 101]: 00-beslutslogg.md#beslut-101-en-raderad-kund-får-en-tombstone-i-30-dagar
[beslut 124]: 00-beslutslogg.md#beslut-124-begränsade-ärenden-i-sm-publiceras-maskerade

