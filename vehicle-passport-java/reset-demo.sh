#!/bin/bash
# Wipes all records and loads the 3 demo cars again (the old "npm run reset").
# The server must be running.
curl -X POST http://localhost:8080/api/admin/reset
echo
