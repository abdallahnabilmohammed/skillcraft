FROM mcr.microsoft.com/azure-sql-edge:latest
USER root
EXPOSE 1433
ENTRYPOINT ["/bin/sh", "-c", "rm -rf /var/opt/mssql/log/core.* && mkdir -p /var/opt/mssql/data /var/opt/mssql/log /var/opt/mssql/secrets && exec /opt/mssql/bin/sqlservr"]
