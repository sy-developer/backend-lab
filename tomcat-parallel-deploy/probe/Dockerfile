FROM tomcat:10.1.63-jdk21-temurin-noble
WORKDIR /probe
COPY Probe.java .
RUN javac -encoding UTF-8 Probe.java
ENTRYPOINT ["java", "-Xmx96m", "Probe"]
