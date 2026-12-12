# Demo video script (target: 6 to 7 minutes)

Stage directions are in English. The text in quotation marks is what to say, in Polish.
Say it in your own words; the lines are a guide, not a text to read out.

## Before recording (not on camera)

1. Start everything: `docker compose up -d`, then wait until `docker compose ps` shows all
   16 containers as running or healthy.
2. In **Bruno**: open `bruno/Tabkeeper/opencollection.yml`. Under Preferences, Certificates, enable
   certificate verification and set the custom CA to `docker/tls/certs/ca.crt`.
3. Do a **dry run** of the REST Workflow once, so you know it passes, then **delete the
   emails in Mailpit** (`http://localhost:8025`, the bin icon) so the video shows only fresh ones.
4. Open these browser tabs, in this order, and keep them ready:
   1. Eureka `http://localhost:8761`
   2. Mailpit `http://localhost:8025`
   3. Jaeger `http://localhost:16686`
   4. Grafana `http://localhost:3000`, already logged in, dashboard Tabkeeper open
   5. Dozzle `http://localhost:9999`
   6. Swagger UI `https://localhost:8443/swagger-ui.html` (optional)
5. Have the architecture diagram (figure in chapter 2 of the report PDF) open in a viewer.
6. **Never show** the `.env` file, the Grafana password, tokens in full, or the contents of
   `docker/tls/certs/*.key`. Hide the Grafana login form by logging in beforehand.
7. Increase the Bruno and browser font size (Ctrl and +) so everything is readable.

## Timeline

| Time | Screen | Part |
|---|---|---|
| 0:00 | Architecture diagram | 1. Introduction |
| 0:40 | Eureka | 2. The running system |
| 1:10 | Bruno (REST Workflow) | 3. Main scenario |
| 3:30 | Mailpit | 4. Asynchronous notifications |
| 4:10 | Jaeger | 5. Tracing |
| 4:50 | Grafana, Dozzle | 6. Monitoring and logs |
| 5:40 | Bruno (GRPC folder) | 7. Direct gRPC |
| 6:10 | Architecture diagram | 8. Summary |

## 1. Introduction (0:00 to 0:40)

**Show:** the architecture diagram.

> "Przedstawiam Tabkeeper, aplikację do rozliczania wydatków w grupie, zrobioną w architekturze
> mikrousługowej. Klient komunikuje się tylko z bramą API przez HTTPS i REST. Brama tłumaczy
> żądania na gRPC i kieruje je do czterech usług: User, Group, Expense i Notification.
> Pierwsze trzy mają własne bazy PostgreSQL. Powiadomienia idą asynchronicznie przez RabbitMQ.
> Usługi znajdują się nawzajem przez Eurekę, a konfigurację pobierają z serwera konfiguracji."

## 2. The running system (0:40 to 1:10)

**Show:** the Eureka tab, with the registered instances visible.

> "Cały system działa w Docker Compose. Tu widać rejestr Eureki: brama i usługi zarejestrowały
> się same i tak się odnajdują, bez wpisanych na stałe adresów."

Optional, 5 seconds: switch to a terminal and show `docker compose ps` (do not scroll through logs).

## 3. Main scenario in Bruno (1:10 to 3:30)

**Show:** Bruno, folder `REST (Gateway)` then `Workflow`.

> "Do testów przygotowałem kolekcję Bruno, podzieloną na dwie części: żądania przez bramę REST
> oraz bezpośrednie wywołania gRPC poszczególnych usług. W obu jest folder Workflow z pełną
> symulacją użycia aplikacji w 26 krokach."

**Do:** right-click the `Workflow` folder, choose **Run**, start the runner. It takes a few
seconds. While it runs:

> "Scenariusz tworzy dwóch nowych użytkowników, Alicję i Bartka, i loguje ich osobno.
> Alicja zakłada grupę, wyszukuje Bartka po adresie e-mail i go zaprasza, a Bartek przyjmuje
> zaproszenie."

When it finishes, point at the green results (26 of 26 passed), then **open the individual
steps** in this order, showing the response body each time:

1. **11 Create Expense** (about 20 s):
   > "Alicja płaci wydatek 100 dolarów, podzielony 60 na 40. Usługa sprawdza, czy suma udziałów
   > równa się kwocie i czy wszyscy należą do grupy."
2. **15 Balance Before Repayment** (about 20 s):
   > "Salda nie są przechowywane, tylko liczone z historii. Bartek jest winien Alicji 40 dolarów."
3. **16 Create Repayment** (about 25 s), point at the allocations in the response:
   > "Bartek zgłasza spłatę 10 dolarów. Spłata zalicza się na najstarsze długi, metodą FIFO, i
   > odpowiedź pokazuje, którego wydatku dotyczy."
4. **20 Balance After Repayment** (about 15 s):
   > "Zostaje 30 dolarów. Gdyby spłata przekraczała dług, usługa odrzuciłaby ją i wycofała
   > transakcję."
5. Optional, 10 s, **21 Refresh Alice**:
   > "Tokeny odświeżania są jednorazowe. Użycie starego tokenu unieważnia całą sesję."

## 4. Asynchronous notifications (3:30 to 4:10)

**Show:** the Mailpit tab (reload it).

> "Te same operacje wywołały zdarzenia w RabbitMQ. Notification Service je odebrał, pobrał dane
> użytkowników przez gRPC i wysłał wiadomości. Tu jest powitanie, zaproszenie, przyjęcie
> zaproszenia, wydatek i spłata."

**Do:** open one email, for example the expense one, and show the amounts and names.

## 5. Tracing (4:10 to 4:50)

**Show:** the Jaeger tab. Service: `tabkeeper-gateway`, operation of the expense request
(`POST /api/v1/expenses`), click **Find Traces**, open the newest one.

> "Jedno żądanie ma jeden identyfikator śladu. Widać, że zapis wydatku przeszedł przez bramę,
> Expense Service, Group Service, a potem przez RabbitMQ do Notification Service, który pytał
> User Service o dane. Dzięki temu łatwo znaleźć wolny albo zepsuty krok."

## 6. Monitoring and logs (4:50 to 5:40)

**Show:** the Grafana tab, dashboard Tabkeeper (the time range of the last 15 minutes is enough).

> "Metryki trafiają do Prometheusa, a Grafana pokazuje je na pulpicie: ruch REST i gRPC,
> błędy, opóźnienia, zdarzenia RabbitMQ, trafienia pamięci podręcznej i zużycie zasobów.
> Wykres ruchu pokazuje przed chwilą wykonany scenariusz."

**Show:** the Dozzle tab, choose `expense-service`.

> "Logi można oglądać w Dozzle. Każda linia ma identyfikator śladu, więc można ją powiązać z
> wykresem z Jaegera. W logach nie ma haseł ani tokenów, a adresy e-mail są zastąpione
> znacznikiem."

## 7. Direct gRPC (5:40 to 6:10)

**Show:** Bruno, folder `GRPC (Microservices)`, expand `Group Service` or `Expense Service`.

> "Drugą część kolekcji stanowią bezpośrednie wywołania gRPC, z pominięciem bramy. Pozwalają
> sprawdzić każdą usługę osobno. Także tu usługa sama weryfikuje token i uprawnienia, więc
> brama nie jest jedynym zabezpieczeniem."

Do not run these on camera: the gRPC workflow is run interactively and needs its own login
steps, which would take too long. Showing the folder is enough.

## 8. Summary (6:10 to 6:40)

**Show:** the architecture diagram again, or Swagger UI.

> "Podsumowując: zrealizowałem wymagane elementy, czyli mikrousługi, bazy danych z
> buforowaniem, Eurekę, bramę, komunikację gRPC i RabbitMQ oraz konteneryzację. Z elementów
> dobrowolnych: centralną konfigurację, uwierzytelnianie JWT, śledzenie, architekturę
> zdarzeniową, monitoring, wersjonowanie API i HTTPS bramy. Nie zrealizowałem równoważenia
> obciążenia, a odporność na awarie i skalowanie tylko częściowo. Dziękuję."

## If something goes wrong

- **A Workflow step is red:** stop, run `docker compose ps`, restart the failing service
  (`docker compose restart <service>`), rerun the Workflow (it creates fresh users each time).
- **Certificate error in Bruno:** the custom CA is not set (step 2 above).
- **Jaeger shows no traces:** wait about 10 seconds after the run and press Find Traces again.
- **Over 7 minutes:** drop sections 2 (optional terminal), the `21 Refresh Alice` step and the
  Dozzle part first.
- Record in several short takes, one per section, and join them; you do not need one
  uninterrupted recording.
