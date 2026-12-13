FROM mcr.microsoft.com/azure-sql-edge:latest
USER root
EXPOSE 1433
CMD ["/bin/sh", "-c", "if [ ! -f /var/opt/mssql/.edge_init ]; then rm -rf /var/opt/mssql/* /var/opt/mssql/.[!.]* && touch /var/opt/mssql/.edge_init; fi && mkdir -p /var/opt/mssql/data /var/opt/mssql/log /var/opt/mssql/secrets && printf '[memory]\\nmemorylimitmb = 512\\n' > /var/opt/mssql/mssql.conf && exec /opt/mssql/bin/sqlservr"]
