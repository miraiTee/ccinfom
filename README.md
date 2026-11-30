# CCINFOM: Group 10 | EDSA Traffic Monitoring 

## Members:
- Andrei Corella
- Jason Carpz
- Shanric De Leon
- Mirai Dela Cruz

## Project Overview

## Preconditions
Some dependencies are required to install for this project to work.
- Java
- MySQL Server

Compile src then run at bin

## Setup

1. Install Java and MySQL Server.
2. Create the project database: `[database name]`.
3. Run the SQL setup script: `[path to schema/setup SQL file]`.
4. Configure the database connection in `[configuration file or location]`.
5. Compile and run the application using the instructions below.

# Database Schema:

(to be inserted)

# Records:
- Count Periods
- Monitoring Devices
- Monitoring Points
- Vehicle Counts

# Reports:
- Completed Traffic Counts by Monitoring Point
- Device Counting Participation 
- Completed Interval Coverage
- Classified Vehicle Volumes

## Build and Run


```bash
    find src -name "*.java" -print0 | xargs -0 javac -d bin -cp "lib/*"
    java -cp "bin:lib/*" App
```