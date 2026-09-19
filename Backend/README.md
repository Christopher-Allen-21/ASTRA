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

- Navigate to ./ASTRA/Backend/demo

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
