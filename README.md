# Investment Tracker

A Java desktop app for practising investing with **virtual money** against **real market prices and news**.
Users register, deposit virtual cash, buy and sell stocks, commodity funds, ETFs and crypto at live prices,
follow their holdings and profit or loss, and read the latest market headlines.

Built for the Software Engineering course (Sukkur IBA University) with Java 17, Swing (FlatLaf), MySQL and
Maven. Prices come from [Finnhub](https://finnhub.io) (stocks, ETFs, commodity funds, news) and
[CoinGecko](https://www.coingecko.com) (crypto). When the network is down the app falls back to a bundled
snapshot and says so in the status bar.

## Prerequisites

- **JDK 17 or newer** (`java -version`). Maven itself is not needed: the project ships the Maven wrapper
  (`mvnw` / `mvnw.cmd`).
- **MySQL 8** running locally, plus a client to run SQL files (MySQL Workbench or the `mysql` command line).
- A **free Finnhub API key** (see below). CoinGecko needs no key.
- An internet connection for live prices. Without one the app still runs on snapshot data.

## Project Summary

Investment Tracker lets users practise trading 40 stocks, ETFs, commodity funds, and crypto with virtual money
using live market quotes from Finnhub and CoinGecko alongside an automatic offline snapshot fallback. Users can
deposit virtual cash, execute trades, monitor portfolio holdings and profit/loss, and browse curated market news.

## 1. Get a free Finnhub key

1. Sign up at <https://finnhub.io/register> (free plan, no card needed).
2. After logging in, the dashboard shows your **API key**. Copy it.

The free plan allows 60 calls a minute. One Market tab refresh uses 10 calls, and News uses 1.

## 2. Create the database

Run the two scripts in `db/`, in this order:

```bash
mysql -u root -p < db/schema.sql
mysql -u root -p < db/seed.sql
```

In MySQL Workbench, open each file and run it with the lightning-bolt button instead.

- `schema.sql` creates the `investapp` database and its tables (`users`, `transactions`, `fund_transfers`).
- `seed.sql` adds a demo account: username **`demo`**, password **`demo123`**, balance $0.00. Deposit virtual
  cash on the Funds tab before buying.

Both scripts can be run again safely.

## 3. Configure

Copy the example config and fill in your own values:

```bash
cp config.example.properties config.properties      # Windows: copy config.example.properties config.properties
```

```properties
db.url=jdbc:mysql://localhost:3306/investapp
db.user=root
# your MySQL password
db.password=CHANGE_ME
# the key from step 1
finnhub.key=CHANGE_ME
```

Keep comments on their own lines: in a `.properties` file a `#` after a value becomes part of the value.

`config.properties` holds secrets, so it is listed in `.gitignore`. Never commit it. The app reads it from the
**current working directory**, so start the app from the project folder (or put the file next to the jar).

## 4. Run

From the project folder, with the wrapper:

```bash
./mvnw compile exec:java          # Windows: mvnw.cmd compile exec:java
```

Or build the runnable jar once and start it:

```bash
./mvnw package
java -jar target/investment-tracker-1.0.0.jar
```

The jar contains every dependency (FlatLaf, MySQL driver, Gson). Copy it anywhere, put `config.properties` in the
folder you start it from, and run it there.

You can also open the project in IntelliJ IDEA (File > Open > `pom.xml`) and run `com.investapp.Main`.

If MySQL is stopped or the password is wrong, the app shows a message before any window appears.

## 5. Tests

```bash
./mvnw test
```

- Unit tests (services, providers, UI text helpers) need no database or network. Providers are tested with
  saved sample responses.
- The JDBC integration tests (`JdbcIntegrationTest`) create and use a separate database named
  `investapp_test`. They connect as `root` with an empty password by default and are **skipped** when they
  can't connect. Pass your credentials to run them:

```bash
./mvnw test -Dtest.db.password=YOUR_MYSQL_PASSWORD
./mvnw test -Dtest.db.user=someuser -Dtest.db.password=... -Dtest.db.url=jdbc:mysql://localhost:3306/
```

## Offline snapshot

`src/main/resources/snapshot.json` holds one price for each of the 40 assets and 10 headlines. The app uses it
whenever a live call fails, and the status bar then reads "Offline data (snapshot from <date>)".

To refresh it from live data (a developer tool in the test sources, not part of the app):

```bash
./mvnw -q test-compile exec:java -Dexec.mainClass=com.investapp.tools.SnapshotGenerator -Dexec.classpathScope=test
```

It reads `config.properties`, calls the same Finnhub and CoinGecko providers the app uses, and rewrites
`snapshot.json` with today's date. An asset or the news list that can't be fetched keeps its previous entry.
Headlines go through the same finance filter as the News tab (falling back to Finnhub's forex, crypto and merger
feeds when the general feed has fewer than ten). Add `-Dexec.args=--news-only` to refresh only the headlines. Run
`./mvnw test` afterwards (`SnapshotStoreTest` checks that all 40 assets are present), then rebuild the jar.

## Project structure and team

```
db/                     schema.sql, seed.sql
src/main/java/com/investapp/
  Main.java             loads config, checks the database, wires everything, opens the login window
  model/                plain data: Asset, Assets (the 40-asset catalog), Quote, Holding, Trade, User, ...
  dao/                  JDBC access: Database, JdbcUserDao, JdbcAccountStore, JdbcHistoryDao
  service/              business rules: AuthService, TradingService, FundsService, PortfolioService,
                        MarketService, NewsService
  api/                  live data: FinnhubProvider, CoinGeckoProvider, FinnhubNewsProvider, SnapshotStore
  ui/                   Swing screens: LoginFrame, RegisterDialog, MainFrame, MarketPanel, AssetDialog,
                        HoldingsPanel, FundsPanel, NewsPanel, StatusBar, Theme
  util/                 AppConfig, Money, InputParser
src/main/resources/     snapshot.json (offline fallback)
src/test/java/          JUnit 5 tests; tools/SnapshotGenerator (snapshot refresh)
```

| Member | CMS ID | Module |
| --- | --- | --- |
| Ali Raza | 023-25-0202 | `api` package, `MarketService`, Market tab and asset dialog, overall integration (`Main`) |
| Prem Vishal | 023-25-0227 | `schema.sql`, the `dao` package, `TradingService` |
| Muhammad Ehsan | 023-25-0206 | Swing shell and theme (`MainFrame`, `Theme`, `StatusBar`), Holdings tab (`PortfolioService`), Funds tab (`FundsService`) |
| Adil Ali | 023-25-0200 | `AuthService`, login and registration, `NewsService` and the News tab, this README |
