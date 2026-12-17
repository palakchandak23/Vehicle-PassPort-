@echo off
REM Wipes all records and loads the 3 demo cars again (the old "npm run reset").
REM The server must be running.
curl.exe -X POST http://localhost:8080/api/admin/reset
echo.
pause
