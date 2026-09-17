# SpringBoot Backend

## To Run
- Load .env values
```bash
set -a
source .env
set +a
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
```bash
mvnw.cmd clean spring-boot:run
```


## To Connect to AWS Aurora PostgreSQL DB
- Replace YOUR_USERNAME with "postgres" in this case
```bash
psql -h astra-database-1.cluster-cte9ybe73j5t.us-east-1.rds.amazonaws.com -p 5432 -U YOUR_USERNAME -d postgres
```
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
