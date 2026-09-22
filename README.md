# YCSB Document Database Benchmark

This repository contains a customized version of **YCSB 0.17.0** with only two document database bindings:

* MongoDB

* CouchDB

The objective is to benchmark both databases using YCSB and maybe DLMPworkloads.

---

# Requirements

Required software:

* Java 8+

* Maven

* Docker

Check installation:

```bash
java -version

mvn -version

docker --version
```

---

# Build

Compile only the required bindings:

```powershell
mvn clean package -pl couchdb,mongodb -am -DskipTests
```

This builds:

* YCSB Core

* CouchDB binding

* MongoDB binding

---

# Docker Setup

MongoDB and CouchDB are configured using Docker Compose.

Start both databases:

```powershell
docker compose up -d
```

Check running containers:

```powershell
docker ps
```

Expected containers:

```text
benchmark-mongodb
benchmark-couchdb
```

Stop databases:

```powershell
docker compose down
```

Remove databases and persistent volumes:

```powershell
docker compose down -v
```

---

## MongoDB

MongoDB connection:

```text
mongodb://admin:admin@localhost:27017/ycsb?authSource=admin
```

Database:

```text
ycsb
```

Port:

```text
27017
```

---

## CouchDB

CouchDB connection:

```text
http://localhost:5984
```

Credentials:

```text
username: admin
password: admin
```

Database:

```text
ycsb
```

Port:

```text
5984
```

---

# Load Data

## MongoDB

```powershell
.\bin\ycsb.bat load mongodb `
 -P .\workloads\workloada `
 -p mongodb.url="mongodb://admin:admin@localhost:27017/ycsb?authSource=admin" `
 -p mongodb.database=ycsb `
 -p recordcount=1000
```

## CouchDB

```powershell
.\bin\ycsb.bat load couchdb `
 -P .\workloads\workloada `
 -p couchdb.url=http://localhost:5984 `
 -p couchdb.database=ycsb `
 -p couchdb.username=admin `
 -p couchdb.password=admin `
 -p recordcount=1000
```

---

# Run Benchmark

## MongoDB

```powershell
.\bin\ycsb.bat run mongodb `
 -P .\workloads\workloada `
 -p mongodb.url="mongodb://admin:admin@localhost:27017/ycsb?authSource=admin" `
 -p mongodb.database=ycsb `
 -p operationcount=1000
```

## CouchDB

```powershell
.\bin\ycsb.bat run couchdb `
 -P .\workloads\workloada `
 -p couchdb.url=http://localhost:5984 `
 -p couchdb.database=ycsb `
 -p couchdb.username=admin `
 -p couchdb.password=admin `
 -p operationcount=1000
```

---
