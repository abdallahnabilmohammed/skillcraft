FROM mcr.microsoft.com/azure-sql-edge:latest
USER root
EXPOSE 1433
ENTRYPOINT ["/bin/sh", "-c"]
CMD ["if [ ! -f /var/opt/mssql/.edge_v2_init ]; then rm -rf /var/opt/mssql/data /var/opt/mssql/log /var/opt/mssql/secrets /var/opt/mssql/.system /var/opt/mssql/mssql.conf /var/opt/mssql/.edge_init || true; mkdir -p /var/opt/mssql/data /var/opt/mssql/log /var/opt/mssql/secrets; echo '[memory]' > /var/opt/mssql/mssql.conf; echo 'memorylimitmb = 512' >> /var/opt/mssql/mssql.conf; touch /var/opt/mssql/.edge_v2_init; fi; exec /opt/mssql/bin/sqlservr"]
