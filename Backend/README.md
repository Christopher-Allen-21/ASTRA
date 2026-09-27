# SpringBoot Backend

## To Run
- Load .env values
  - Mac:
    ```bash
    set -a
    source .env
    set +a
    ```
  - Windows:
    ```powershell
    Get-Content .env | Where-Object { $_ -match '^([^#=]+)=(.*)$' } | ForEach-Object { [System.Environment]::SetEnvironmentVariable($matches[1].Trim(), $matches[2].Trim(), 'Process') }
    ```

- Compile new changes
```bash
./mvnw clean compile  
```

- Navigate to ./ASTRA/Backend

    - Mac: 
        ```bash 
        ./mvnw clean spring-boot:run
        ```
    - Windows: 
        ```powershell 
        ./mvnw.cmd clean spring-boot:run
        ```


## To Connect to AWS Aurora PostgreSQL DB
- Our username (-U) is "postgres" in this case
```bash
psql -h astra-database-1.cluster-cte9ybe73j5t.us-east-1.rds.amazonaws.com -p 5432 -U postgres -d postgres
```

- When prompted for password use one found in application.properties (spring.datasource.password)
- Once logged in can run SQL commands normally

- To see all databases in the Aurora cluster:
```bash
\l
```

- To exit out of postgres:
```bash
\q
```

## Automated tests

From `Backend`, run the service and REST regression tests without PostgreSQL or
loading `.env`:

```bash
bash mvnw '-Dtest=SatelliteCommandServiceTest,SatelliteServiceTest,SimulationSchedulerTest,GroundStationContactServiceTest,SatelliteCommandControllerTest,TemperatureRestTest' test
```

These tests cover command persistence and missing satellites, creation and update
behavior, scheduler failure isolation, ground-station acquisition/loss of contact,
and REST success/error responses including simulated temperatures. Repositories
are mocked; the contact and temperature integration tests use local `orekit-data`.
No server or external database is started.

The existing `DemoApplicationTests` uses `@SpringBootTest` and starts the full
application context, so running all tests with `bash mvnw test` also requires the
application's database configuration and accessible PostgreSQL instance.
