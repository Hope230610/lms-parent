@echo off
REM LMS Microservices Startup Script
REM Usage: start-all.bat

set JWT_SECRET=lms-test-secret-key
set LEGACY_JWT_SECRET=star-user
set MYSQL_PASSWORD=123456

echo Starting LMS Microservices...

REM Get classpaths for each service
cd /d %~dp0

echo Building classpaths...
call mvn dependency:build-classpath -pl lms-common -Dmdep.outputFile=lms-common\classpath.txt -q
call mvn dependency:build-classpath -pl auth-service -Dmdep.outputFile=auth-service\classpath.txt -q
call mvn dependency:build-classpath -pl user-service -Dmdep.outputFile=user-service\classpath.txt -q
call mvn dependency:build-classpath -pl book-service -Dmdep.outputFile=book-service\classpath.txt -q
call mvn dependency:build-classpath -pl borrow-service -Dmdep.outputFile=borrow-service\classpath.txt -q

REM Start auth-service
echo Starting auth-service on port 8081...
start "auth-service" cmd /c "java -cp \"auth-service\target\classes;lms-common\target\classes;type auth-service\classpath.txt\" --add-opens java.base/java.lang=ALL-UNNAMED --add-opens java.base/java.util=ALL-UNNAMED com.lms.auth.AuthApplication --server.port=8081 --JWT_SECRET=%JWT_SECRET% --LEGACY_JWT_SECRET=%LEGACY_JWT_SECRET% --MYSQL_PASSWORD=%MYSQL_PASSWORD%"

REM Start user-service
echo Starting user-service on port 8082...
start "user-service" cmd /c "java -cp \"user-service\target\classes;lms-common\target\classes;type user-service\classpath.txt\" --add-opens java.base/java.lang=ALL-UNNAMED --add-opens java.base/java.util=ALL-UNNAMED com.lms.user.UserApplication --server.port=8082 --JWT_SECRET=%JWT_SECRET% --LEGACY_JWT_SECRET=%LEGACY_JWT_SECRET% --MYSQL_PASSWORD=%MYSQL_PASSWORD%"

REM Start book-service
echo Starting book-service on port 8083...
start "book-service" cmd /c "java -cp \"book-service\target\classes;lms-common\target\classes;type book-service\classpath.txt\" --add-opens java.base/java.lang=ALL-UNNAMED --add-opens java.base/java.util=ALL-UNNAMED com.lms.book.BookApplication --server.port=8083 --JWT_SECRET=%JWT_SECRET% --LEGACY_JWT_SECRET=%LEGACY_JWT_SECRET% --MYSQL_PASSWORD=%MYSQL_PASSWORD%"

REM Start borrow-service
echo Starting borrow-service on port 8084...
start "borrow-service" cmd /c "java -cp \"borrow-service\target\classes;lms-common\target\classes;type borrow-service\classpath.txt\" --add-opens java.base/java.lang=ALL-UNNAMED --add-opens java.base/java.util=ALL-UNNAMED com.lms.borrow.BorrowApplication --server.port=8084 --JWT_SECRET=%JWT_SECRET% --LEGACY_JWT_SECRET=%LEGACY_JWT_SECRET% --MYSQL_PASSWORD=%MYSQL_PASSWORD%"

echo All services starting...
echo Check ports: netstat -an | findstr "8081 8082 8083 8084"
