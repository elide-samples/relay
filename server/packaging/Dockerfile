FROM ubuntu:24.04
ARG ARCHIVE
ADD ${ARCHIVE} /opt/
ENV RELAY_HOST=0.0.0.0 RELAY_DATA=/data RELAY_TRANSPORT=netty
RUN install -d -m 0700 -o 10001 -g 10001 /data
USER 10001:10001
VOLUME ["/data"]
EXPOSE 8787
ENTRYPOINT ["/opt/relay-server/bin/relay"]
